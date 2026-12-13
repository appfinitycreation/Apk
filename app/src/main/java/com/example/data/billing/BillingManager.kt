package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.aptoide.sdk.billing.AcknowledgeParams
import com.aptoide.sdk.billing.AptoideBillingClient
import com.aptoide.sdk.billing.AptoideBillingClient.BillingResponseCode
import com.aptoide.sdk.billing.AptoideBillingClient.FeatureType
import com.aptoide.sdk.billing.AptoideBillingClient.ProductType
import com.aptoide.sdk.billing.BillingFlowParams
import com.aptoide.sdk.billing.BillingResult
import com.aptoide.sdk.billing.ProductDetails
import com.aptoide.sdk.billing.Purchase
import com.aptoide.sdk.billing.PurchasesUpdatedListener
import com.aptoide.sdk.billing.QueryProductDetailsParams
import com.aptoide.sdk.billing.QueryPurchasesParams
import com.aptoide.sdk.billing.listeners.AptoideBillingClientStateListener
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SubscriptionCategory {
    WHITEBOARD_PRO,
    LIVE_CLASS_HOST
}

data class SubscriptionPlanSpec(
    val skuId: String,
    val category: SubscriptionCategory,
    val title: String,
    val periodTitle: String,
    val isoPeriod: String,
    val priceInr: Int,
    val badge: String? = null,
    val subtitle: String,
    val features: List<String>
)

data class BillingEntitlements(
    val whiteboardProOwned: Boolean,
    val whiteboardSku: String?,
    val liveHostOwned: Boolean,
    val liveHostSku: String?
)

data class BillingUiState(
    val connected: Boolean = false,
    val aptoideKeyConfigured: Boolean = false,
    val subscriptionsSupported: Boolean = false,
    val productsBySku: Map<String, ProductDetails> = emptyMap(),
    val isProOwned: Boolean = false,
    val activeWhiteboardSku: String? = null,
    val isLiveHostOwned: Boolean = false,
    val activeLiveHostSku: String? = null,
    val purchasingSku: String? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false
) {
    val hasWhiteboardAccess: Boolean get() = isProOwned || isLiveHostOwned
    val hasLiveHostAccess: Boolean get() = isLiveHostOwned
}

class BillingManager(
    context: Context,
    private val onEntitlementsChanged: (BillingEntitlements) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(
        BillingUiState(aptoideKeyConfigured = isPublicKeyConfigured(BuildConfig.APTOIDE_PUBLIC_KEY))
    )
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private var billingClient: AptoideBillingClient? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        _state.value = _state.value.copy(purchasingSku = null)
        when (billingResult.responseCode) {
            BillingResponseCode.OK -> {
                val safeList = purchases.orEmpty()
                acknowledgeAll(safeList)
                applyOwnedPurchases(safeList, fromPurchaseFlow = true)
            }
            BillingResponseCode.ITEM_ALREADY_OWNED -> {
                _state.value = _state.value.copy(
                    statusMessage = "Plan is already active on your Aptoide account. Refreshing entitlements...",
                    isError = false
                )
                refreshPurchases()
            }
            BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(
                    statusMessage = "Subscription checkout cancelled.",
                    isError = false
                )
            }
            BillingResponseCode.BILLING_UNAVAILABLE,
            BillingResponseCode.SERVICE_UNAVAILABLE -> {
                _state.value = _state.value.copy(
                    statusMessage = "Aptoide / AppCoins billing service unavailable. Install Aptoide or AppCoins Wallet on this device.",
                    isError = true
                )
            }
            else -> {
                _state.value = _state.value.copy(
                    statusMessage = billingResult.debugMessage.orEmpty().ifBlank {
                        "Aptoide billing error (code ${billingResult.responseCode})."
                    },
                    isError = true
                )
            }
        }
    }

    private fun buildClientIfNeeded(): AptoideBillingClient? {
        billingClient?.let { return it }
        val key = BuildConfig.APTOIDE_PUBLIC_KEY.trim()
        if (!isPublicKeyConfigured(key)) {
            _state.value = _state.value.copy(
                connected = false,
                aptoideKeyConfigured = false,
                statusMessage = null,
                isError = false
            )
            return null
        }

        return runCatching {
            AptoideBillingClient.newBuilder(appContext)
                .setListener(purchasesUpdatedListener)
                .setPublicKey(key)
                .build()
                .also { billingClient = it }
        }.onFailure { err ->
            _state.value = _state.value.copy(
                connected = false,
                statusMessage = err.localizedMessage ?: "Failed to initialize AptoideBillingClient.",
                isError = true
            )
        }.getOrNull()
    }

    fun connect() {
        val client = buildClientIfNeeded() ?: return
        if (client.isReady) {
            checkSubsSupportAndQuery(client)
            return
        }
        runCatching {
            client.startConnection(object : AptoideBillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingResponseCode.OK) {
                        _state.value = _state.value.copy(
                            connected = true,
                            aptoideKeyConfigured = true,
                            isError = false
                        )
                        checkSubsSupportAndQuery(client)
                    } else {
                        _state.value = _state.value.copy(
                            connected = false,
                            statusMessage = result.debugMessage.orEmpty().ifBlank {
                                "Aptoide billing setup unavailable (code ${result.responseCode}). Ensure Aptoide/AppCoins Wallet is installed."
                            },
                            isError = false
                        )
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.value = _state.value.copy(connected = false)
                }
            })
        }.onFailure { err ->
            _state.value = _state.value.copy(
                connected = false,
                statusMessage = err.localizedMessage ?: "Aptoide service connection failed.",
                isError = true
            )
        }
    }

    private fun checkSubsSupportAndQuery(client: AptoideBillingClient) {
        val subsResult = runCatching {
            client.isFeatureSupported(FeatureType.SUBSCRIPTIONS)
        }.getOrNull()
        val subsSupported = subsResult?.responseCode == BillingResponseCode.OK
        _state.value = _state.value.copy(subscriptionsSupported = subsSupported)
        queryCatalogAndOwned(client)
    }

    fun refreshPurchases() {
        val client = buildClientIfNeeded()
        if (client == null || !client.isReady) {
            connect()
            return
        }
        queryCatalogAndOwned(client)
    }

    private fun queryCatalogAndOwned(client: AptoideBillingClient) {
        val products = SUBSCRIPTION_PLANS.map { spec ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(spec.skuId)
                .setProductType(ProductType.SUBS)
                .build()
        }
        val detailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(products)
            .build()

        client.queryProductDetailsAsync(detailsParams) { result, detailsResult ->
            if (result.responseCode == BillingResponseCode.OK) {
                val map = detailsResult.productDetailsList.associateBy { it.productId }
                _state.value = _state.value.copy(
                    productsBySku = map,
                    statusMessage = null,
                    isError = false
                )
            }
        }

        val ownedParams = QueryPurchasesParams.newBuilder()
            .setProductType(ProductType.SUBS)
            .build()
        client.queryPurchasesAsync(ownedParams) { result, purchasesList ->
            if (result.responseCode == BillingResponseCode.OK) {
                acknowledgeAll(purchasesList)
                applyOwnedPurchases(purchasesList, fromPurchaseFlow = false)
            }
        }
    }

    private fun acknowledgeAll(purchases: List<Purchase>) {
        val client = billingClient ?: return
        purchases.forEach { purchase ->
            if (purchase.purchaseToken.isNotBlank()) {
                val params = AcknowledgeParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                client.acknowledgeAsync(params) { _, _ -> }
            }
        }
    }

    private fun applyOwnedPurchases(purchases: List<Purchase>, fromPurchaseFlow: Boolean) {
        val activeSkus = purchases.flatMap { it.products }.toSet()

        val liveHostSku = when {
            SKU_LIVE_HOST_YEARLY in activeSkus -> SKU_LIVE_HOST_YEARLY
            SKU_LIVE_HOST_MONTHLY in activeSkus -> SKU_LIVE_HOST_MONTHLY
            else -> null
        }
        val whiteboardSku = when {
            SKU_WHITEBOARD_YEARLY in activeSkus -> SKU_WHITEBOARD_YEARLY
            SKU_WHITEBOARD_MONTHLY in activeSkus -> SKU_WHITEBOARD_MONTHLY
            else -> null
        }
        val liveHostOwned = liveHostSku != null
        val whiteboardOwned = whiteboardSku != null || liveHostOwned

        val entitlements = BillingEntitlements(
            whiteboardProOwned = whiteboardOwned,
            whiteboardSku = whiteboardSku,
            liveHostOwned = liveHostOwned,
            liveHostSku = liveHostSku
        )
        onEntitlementsChanged(entitlements)

        val banner = when {
            fromPurchaseFlow && liveHostOwned -> "Live Class Host & Whiteboard Pro unlocked!"
            fromPurchaseFlow && whiteboardOwned -> "Whiteboard Pro subscription unlocked!"
            else -> _state.value.statusMessage
        }

        _state.value = _state.value.copy(
            isProOwned = whiteboardOwned,
            activeWhiteboardSku = whiteboardSku,
            isLiveHostOwned = liveHostOwned,
            activeLiveHostSku = liveHostSku,
            statusMessage = banner,
            isError = false
        )
    }

    fun purchasePlan(activity: Activity, skuId: String) {
        val current = _state.value
        if (!current.aptoideKeyConfigured) {
            _state.value = current.copy(
                statusMessage = "Subscription billing is not active in this build yet. Please install from Aptoide Store or contact support.",
                isError = true
            )
            return
        }
        val client = buildClientIfNeeded()
        if (client == null || !client.isReady) {
            connect()
            _state.value = _state.value.copy(
                statusMessage = "Connecting to Aptoide Billing service. Please ensure Aptoide / AppCoins Wallet is installed and retry.",
                isError = false
            )
            return
        }

        val productDetails = current.productsBySku[skuId]
        if (productDetails != null) {
            launchFlowForProduct(activity, client, productDetails, skuId)
            return
        }

        // Re-query SKU on demand in case catalog wasn't loaded yet
        _state.value = current.copy(purchasingSku = skuId, statusMessage = null, isError = false)
        val query = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(skuId)
                        .setProductType(ProductType.SUBS)
                        .build()
                )
            )
            .build()

        client.queryProductDetailsAsync(query) { result, detailsResult ->
            val fetched = detailsResult.productDetailsList.firstOrNull { it.productId == skuId }
            if (result.responseCode == BillingResponseCode.OK && fetched != null) {
                _state.value = _state.value.copy(
                    productsBySku = _state.value.productsBySku + (skuId to fetched)
                )
                launchFlowForProduct(activity, client, fetched, skuId)
            } else {
                _state.value = _state.value.copy(
                    purchasingSku = null,
                    statusMessage = "This subscription plan is currently unavailable. Please update the app or try again later.",
                    isError = true
                )
            }
        }
    }

    private fun launchFlowForProduct(
        activity: Activity,
        client: AptoideBillingClient,
        productDetails: ProductDetails,
        skuId: String
    ) {
        _state.value = _state.value.copy(purchasingSku = skuId, statusMessage = null, isError = false)
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(productDetails)
                        .build()
                )
            )
            .build()

        // Aptoide Billing SDK recommends launching flow on a worker thread for web/wallet payflow prep
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { client.launchBillingFlow(activity, flowParams) }.getOrNull()
            }
            if (result == null) {
                _state.value = _state.value.copy(
                    purchasingSku = null,
                    statusMessage = "Unable to open Aptoide checkout dialog on this device.",
                    isError = true
                )
            } else if (result.responseCode != BillingResponseCode.OK) {
                _state.value = _state.value.copy(
                    purchasingSku = null,
                    statusMessage = result.debugMessage.orEmpty().ifBlank {
                        "Aptoide checkout returned code ${result.responseCode}."
                    },
                    isError = result.responseCode != BillingResponseCode.USER_CANCELED
                )
            }
        }
    }

    fun launchUpgrade(activity: Activity) {
        purchasePlan(activity, SKU_WHITEBOARD_MONTHLY)
    }

    fun formattedPriceFor(plan: SubscriptionPlanSpec): String {
        val pd = _state.value.productsBySku[plan.skuId]
        val phase = pd?.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.firstOrNull()
        val liveFiat = phase?.fiatFormattedPrice?.takeIf { it.isNotBlank() }
        val liveFormatted = phase?.formattedPrice?.takeIf { it.isNotBlank() }
        return liveFiat ?: liveFormatted ?: "₹${plan.priceInr}"
    }

    fun endConnection() {
        runCatching { billingClient?.endConnection() }
        scope.cancel()
    }

    companion object {
        const val SKU_WHITEBOARD_MONTHLY = "whiteboard_pro_monthly"
        const val SKU_WHITEBOARD_YEARLY = "whiteboard_pro_yearly"
        const val SKU_LIVE_HOST_MONTHLY = "live_class_host_monthly"
        const val SKU_LIVE_HOST_YEARLY = "live_class_host_yearly"

        val SUBSCRIPTION_PLANS: List<SubscriptionPlanSpec> = listOf(
            SubscriptionPlanSpec(
                skuId = SKU_WHITEBOARD_MONTHLY,
                category = SubscriptionCategory.WHITEBOARD_PRO,
                title = "Whiteboard Pro Monthly",
                periodTitle = "₹49 / month",
                isoPeriod = "P1M",
                priceInr = 49,
                badge = null,
                subtitle = "Full Smart Whiteboard Pro toolkit billed monthly",
                features = listOf(
                    "Unlimited boards, pages & HD multi-page PDF export",
                    "AI Math Solver & OCR (English + Hindi Devanagari)",
                    "Smart Shape Draw, Science diagrams & cloud backup"
                )
            ),
            SubscriptionPlanSpec(
                skuId = SKU_WHITEBOARD_YEARLY,
                category = SubscriptionCategory.WHITEBOARD_PRO,
                title = "Whiteboard Pro Yearly",
                periodTitle = "₹499 / year",
                isoPeriod = "P1Y",
                priceInr = 499,
                badge = "Save 15%",
                subtitle = "12 months of Whiteboard Pro (₹41.5/mo effective)",
                features = listOf(
                    "All Whiteboard Pro tools for 1 full year",
                    "Save ₹89 compared to monthly ₹49 billing",
                    "Priority cloud sync across Android devices"
                )
            ),
            SubscriptionPlanSpec(
                skuId = SKU_LIVE_HOST_MONTHLY,
                category = SubscriptionCategory.LIVE_CLASS_HOST,
                title = "Live Class Host Monthly",
                periodTitle = "₹499 / month",
                isoPeriod = "P1M",
                priceInr = 499,
                badge = "Includes Whiteboard Pro",
                subtitle = "Host real-time Live Classroom sessions every month",
                features = listOf(
                    "Host unlimited Live Whiteboard classrooms",
                    "Round Webcam + Live Mic Q&A with students",
                    "Full Host controls + Includes Whiteboard Pro"
                )
            ),
            SubscriptionPlanSpec(
                skuId = SKU_LIVE_HOST_YEARLY,
                category = SubscriptionCategory.LIVE_CLASS_HOST,
                title = "Live Class Host Yearly",
                periodTitle = "₹4999 / year",
                isoPeriod = "P1Y",
                priceInr = 4999,
                badge = "Best Value • Save 17%",
                subtitle = "Annual Live Classroom Teacher & Coaching License",
                features = listOf(
                    "Unlimited Live Classes, Webcam & Voice Q&A for 1 year",
                    "Save ₹989 compared to monthly ₹499 Host plan",
                    "Includes full Whiteboard Pro tools for all boards"
                )
            )
        )

        fun isPublicKeyConfigured(rawKey: String): Boolean {
            val trimmed = rawKey.trim()
            if (trimmed.isEmpty() || trimmed == "YOUR_APTOIDE_CONNECT_PUBLIC_KEY") return false
            return runCatching {
                Base64.decode(trimmed, Base64.DEFAULT).size >= 64
            }.getOrDefault(false)
        }
    }
}
