package com.example.ui.screens.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.auth.findActivity
import com.example.data.billing.BillingManager
import com.example.data.billing.SubscriptionCategory
import com.example.data.billing.SubscriptionPlanSpec
import com.example.data.local.FREE_WHITEBOARD_LIMIT
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.TextSecondaryDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionScreen(
    prefsRepo: UserPreferencesRepository,
    billingManager: BillingManager,
    focusCategory: String = "ALL",
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val billingState by billingManager.state.collectAsStateWithLifecycle()
    var selectedTab by remember(focusCategory) {
        mutableStateOf(
            if (focusCategory == SubscriptionCategory.LIVE_CLASS_HOST.name) {
                SubscriptionCategory.LIVE_CLASS_HOST
            } else {
                SubscriptionCategory.WHITEBOARD_PRO
            }
        )
    }

    LaunchedEffect(Unit) {
        billingManager.refreshPurchases()
    }

    val isWhiteboardActive = billingState.hasWhiteboardAccess || prefs.isProUnlocked
    val isLiveHostActive = billingState.hasLiveHostAccess || prefs.isLiveHostUnlocked
    val freeUsed = prefs.freeWhiteboardsUsed.coerceAtMost(FREE_WHITEBOARD_LIMIT)

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DeepNavySurface,
                    titleContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("subs_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("Subscriptions", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        onClick = { billingManager.refreshPurchases() },
                        modifier = Modifier.testTag("subs_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Restore Purchases", tint = EmeraldLive)
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Status / Entitlement Hero Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepNavyCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isLiveHostActive) EmeraldLive else if (isWhiteboardActive) GoldPremium else DeepNavyBorder,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(DeepNavyCard, Color(0xFF172554))
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isLiveHostActive || isWhiteboardActive) Icons.Rounded.Verified else Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = if (isLiveHostActive) EmeraldLive else GoldPremium,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isLiveHostActive -> "Live Class Host + Whiteboard Pro Active"
                                        isWhiteboardActive -> "Whiteboard Pro Subscription Active"
                                        else -> "Choose Your Smart Whiteboard Plan"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    if (!isWhiteboardActive) {
                                        "5 free whiteboards ($freeUsed/$FREE_WHITEBOARD_LIMIT used) • Subscribe for unlimited access"
                                    } else {
                                        "Unlimited whiteboards unlocked"
                                    },
                                    color = Color(0xFF93C5FD),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EntitlementBadgeChip(
                                label = if (isWhiteboardActive) "Whiteboard Pro: Active" else "Whiteboard Pro: ₹49/mo",
                                active = isWhiteboardActive,
                                modifier = Modifier.weight(1f)
                            )
                            EntitlementBadgeChip(
                                label = if (isLiveHostActive) "Live Host: Active" else "Live Host: ₹499/mo",
                                active = isLiveHostActive,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Category Switcher (Whiteboard Plans vs Live Class Host Plans)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlanCategoryTab(
                        title = "Whiteboard Pro",
                        subtitle = "₹49/mo · ₹499/yr",
                        icon = Icons.Rounded.WorkspacePremium,
                        selected = selectedTab == SubscriptionCategory.WHITEBOARD_PRO,
                        accent = GoldPremium,
                        tag = "subs_tab_whiteboard",
                        modifier = Modifier.weight(1f)
                    ) { selectedTab = SubscriptionCategory.WHITEBOARD_PRO }

                    PlanCategoryTab(
                        title = "Live Class Host",
                        subtitle = "₹499/mo · ₹4999/yr",
                        icon = Icons.Rounded.Groups,
                        selected = selectedTab == SubscriptionCategory.LIVE_CLASS_HOST,
                        accent = EmeraldLive,
                        tag = "subs_tab_live_host",
                        modifier = Modifier.weight(1f)
                    ) { selectedTab = SubscriptionCategory.LIVE_CLASS_HOST }
                }

                // Billing Feedback Banner
                billingState.statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (billingState.isError) Color(0xFF450A0A) else Color(0xFF172554),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (billingState.isError) Color(0xFFEF4444) else ElectricBlue.copy(alpha = 0.6f),
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Text(
                            msg,
                            color = if (billingState.isError) Color(0xFFFCA5A5) else Color(0xFFDBEAFE),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Plans for Selected Category
                val filteredPlans = BillingManager.SUBSCRIPTION_PLANS.filter { it.category == selectedTab }
                filteredPlans.forEach { plan ->
                    val isOwned = plan.skuId == billingState.activeWhiteboardSku ||
                        plan.skuId == billingState.activeLiveHostSku ||
                        plan.skuId == prefs.whiteboardPlanSku ||
                        plan.skuId == prefs.liveHostPlanSku
                    val isBusy = billingState.purchasingSku == plan.skuId
                    val livePrice = billingManager.formattedPriceFor(plan)
                    val periodSuffix = if (plan.isoPeriod == "P1M") "/month" else "/year"

                    PlanCard(
                        plan = plan,
                        displayPrice = "$livePrice $periodSuffix",
                        isOwned = isOwned,
                        isBusy = isBusy,
                        accentColor = if (plan.category == SubscriptionCategory.LIVE_CLASS_HOST) EmeraldLive else GoldPremium,
                        onSubscribe = {
                            val act = context.findActivity()
                            if (act != null) {
                                billingManager.purchasePlan(act, plan.skuId)
                            }
                        }
                    )
                }

                if (selectedTab == SubscriptionCategory.LIVE_CLASS_HOST) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF064E3B).copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldLive.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            "Note: Students joining a Live Class with a Room Code stay 100% FREE. Subscription is only required to host live sessions (and includes Whiteboard Pro).",
                            color = Color(0xFFA7F3D0),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Restore Purchases Button
                OutlinedButton(
                    onClick = { billingManager.refreshPurchases() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("subs_restore_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Restore / Sync Purchases", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun EntitlementBadgeChip(label: String, active: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) EmeraldLive.copy(alpha = 0.22f) else DeepNavyBg.copy(alpha = 0.7f),
        modifier = modifier.border(
            1.dp,
            if (active) EmeraldLive else DeepNavyBorder,
            RoundedCornerShape(10.dp)
        )
    ) {
        Text(
            label,
            color = if (active) Color(0xFFA7F3D0) else Color(0xFFCBD5E1),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PlanCategoryTab(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else DeepNavyCard,
        modifier = modifier
            .height(64.dp)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else DeepNavyBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(subtitle, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PlanCard(
    plan: SubscriptionPlanSpec,
    displayPrice: String,
    isOwned: Boolean,
    isBusy: Boolean,
    accentColor: Color,
    onSubscribe: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DeepNavyCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isOwned || plan.badge != null) 1.4.dp else 1.dp,
                color = if (isOwned) EmeraldLive else if (plan.badge != null) accentColor.copy(alpha = 0.8f) else DeepNavyBorder,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(plan.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (plan.isoPeriod == "P1M") "Monthly Plan" else "Annual Plan",
                        color = TextSecondaryDark,
                        fontSize = 11.sp
                    )
                }
                plan.badge?.let { badge ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.2f),
                        modifier = Modifier.border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            badge,
                            color = accentColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                displayPrice,
                color = accentColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(plan.subtitle, color = Color(0xFFCBD5E1), fontSize = 12.sp)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.features.forEach { feat ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldLive,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(feat, color = Color(0xFFE2E8F0), fontSize = 12.sp)
                    }
                }
            }

            Button(
                onClick = onSubscribe,
                enabled = !isOwned && !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isOwned) EmeraldLive else accentColor,
                    contentColor = if (accentColor == GoldPremium && !isOwned) Color.Black else Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("subscribe_btn_${plan.skuId}")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        text = if (isOwned) "Current Active Plan" else "Subscribe ${plan.periodTitle}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
