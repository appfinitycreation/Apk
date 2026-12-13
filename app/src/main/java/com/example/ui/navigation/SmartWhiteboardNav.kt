package com.example.ui.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ai.WhiteboardAiRepository
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.auth.onGoogleSignInClicked
import com.example.data.auth.signOut
import com.example.data.billing.BillingManager
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.WhiteboardDatabase
import com.example.data.ocr.OcrScannerHelper
import com.example.data.remote.FirestoreBoardRepository
import com.example.data.remote.LiveClassroomRepository
import com.example.domain.model.AppThemeMode
import com.example.domain.model.FormulaObject
import com.example.domain.model.TextObject
import com.example.ui.screens.ai.AiMathSolverScreen
import com.example.ui.screens.billing.SubscriptionScreen
import com.example.ui.screens.editor.WhiteboardEditorScreen
import com.example.ui.screens.export.PdfExportScreen
import com.example.ui.screens.history.HistoryScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.liveclass.LiveClassroomScreen
import com.example.ui.screens.ocr.OcrScannerScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.theme.SmartWhiteboardTheme
import com.example.ui.viewmodel.HomeHistoryViewModel
import com.example.ui.viewmodel.LiveClassroomViewModel
import com.example.ui.viewmodel.OcrAndAiViewModel
import com.example.ui.viewmodel.WhiteboardViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class EditorRoute(val boardId: String)
@Serializable data object HistoryRoute
@Serializable data object LiveClassRoute
@Serializable data object OcrRoute
@Serializable data object AiSolverRoute
@Serializable data class PdfExportRoute(val boardId: String)
@Serializable data object SettingsRoute
@Serializable data class SubscriptionRoute(val focusCategory: String = "ALL")

@Composable
fun SmartWhiteboardApp(
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()

    val db = remember { WhiteboardDatabase.getInstance(context) }
    val localRepo = remember { LocalBoardRepository(context, db.boardDao()) }
    val prefsRepo = remember { UserPreferencesRepository(context) }
    val cloudRepo = remember { FirestoreBoardRepository(context) }
    val liveRepo = remember { LiveClassroomRepository(context) }
    val ocrHelper = remember { OcrScannerHelper() }
    val aiRepo = remember { WhiteboardAiRepository() }
    val credentialManager = remember { CredentialManager.create(activityContext) }
    val billingManager = remember {
        BillingManager(context) { entitlements ->
            scope.launch {
                prefsRepo.setSubscriptionEntitlements(
                    whiteboardPro = entitlements.whiteboardProOwned,
                    whiteboardSku = entitlements.whiteboardSku,
                    liveHost = entitlements.liveHostOwned,
                    liveHostSku = entitlements.liveHostSku
                )
            }
        }
    }

    DisposableEffect(billingManager) {
        billingManager.connect()
        onDispose { billingManager.endConnection() }
    }

    val homeVm: HomeHistoryViewModel = viewModel(
        key = "home_history_vm",
        factory = viewModelFactory {
            initializer { HomeHistoryViewModel(localRepo, prefsRepo, cloudRepo) }
        }
    )
    val whiteboardVm: WhiteboardViewModel = viewModel(
        key = "whiteboard_vm",
        factory = viewModelFactory {
            initializer { WhiteboardViewModel(context, localRepo, prefsRepo, cloudRepo) }
        }
    )
    val liveVm: LiveClassroomViewModel = viewModel(
        key = "live_classroom_vm",
        factory = viewModelFactory {
            initializer { LiveClassroomViewModel(liveRepo, localRepo) }
        }
    )
    val ocrAiVm: OcrAndAiViewModel = viewModel(
        key = "ocr_ai_vm",
        factory = viewModelFactory {
            initializer { OcrAndAiViewModel(ocrHelper, aiRepo) }
        }
    )

    val authUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())

    // Non-blocking silent credential check at startup; app remains offline-usable without login
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = activityContext,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = scope
        )
    }

    fun triggerGoogleSignIn() {
        onGoogleSignInClicked(
            context = activityContext,
            credentialManager = credentialManager,
            onAuthSuccess = { onShowToast("Signed in with Google") },
            onAuthError = { msg -> onShowToast(msg) },
            scope = scope,
            onAuthCancelled = {}
        )
    }

    val useDarkTheme = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    SmartWhiteboardTheme(darkTheme = useDarkTheme) {
        val navController = rememberNavController()

        NavHost(navController = navController, startDestination = HomeRoute) {
            composable<HomeRoute> {
                HomeScreen(
                    authUser = authUser,
                    homeVm = homeVm,
                    billingManager = billingManager,
                    onOpenBoard = { boardId -> navController.navigate(EditorRoute(boardId)) },
                    onOpenLiveClass = { navController.navigate(LiveClassRoute) },
                    onOpenHistory = { navController.navigate(HistoryRoute) },
                    onOpenOcrScanner = { navController.navigate(OcrRoute) },
                    onOpenAiSolver = { navController.navigate(AiSolverRoute) },
                    onOpenPdfTools = {
                        val currentId = whiteboardVm.uiState.value.board.id
                        navController.navigate(PdfExportRoute(currentId))
                    },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenSubscriptions = { focus -> navController.navigate(SubscriptionRoute(focus)) },
                    onGoogleSignIn = ::triggerGoogleSignIn,
                    onGoogleSignOut = {
                        signOut(credentialManager, scope) {
                            onShowToast("Signed out")
                        }
                    }
                )
            }

            composable<EditorRoute> { backStackEntry ->
                val route: EditorRoute = backStackEntry.toRoute()
                WhiteboardEditorScreen(
                    boardId = route.boardId,
                    viewModel = whiteboardVm,
                    localRepo = localRepo,
                    prefsRepo = prefsRepo,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenOcrScanner = { navController.navigate(OcrRoute) },
                    onOpenAiSolver = { navController.navigate(AiSolverRoute) },
                    onOpenPdfExport = { bId -> navController.navigate(PdfExportRoute(bId)) }
                )
            }

            composable<HistoryRoute> {
                val billingState by billingManager.state.collectAsStateWithLifecycle()
                val hasWhiteboardSub = prefs.isProUnlocked || prefs.isLiveHostUnlocked || billingState.hasWhiteboardAccess
                HistoryScreen(
                    viewModel = homeVm,
                    hasWhiteboardSubscription = hasWhiteboardSub,
                    onOpenSubscriptions = { navController.navigate(SubscriptionRoute("WHITEBOARD_PRO")) },
                    onOpenBoard = { boardId -> navController.navigate(EditorRoute(boardId)) },
                    onRequestGoogleSignIn = ::triggerGoogleSignIn,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<LiveClassRoute> {
                LiveClassroomScreen(
                    authUser = authUser,
                    liveVm = liveVm,
                    whiteboardVm = whiteboardVm,
                    localRepo = localRepo,
                    prefsRepo = prefsRepo,
                    billingManager = billingManager,
                    onRequestGoogleSignIn = ::triggerGoogleSignIn,
                    onOpenSubscriptions = { navController.navigate(SubscriptionRoute("LIVE_CLASS_HOST")) },
                    onOpenOcrScanner = { navController.navigate(OcrRoute) },
                    onOpenAiSolver = { navController.navigate(AiSolverRoute) },
                    onOpenPdfExport = { bId -> navController.navigate(PdfExportRoute(bId)) },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<OcrRoute> {
                val billingState by billingManager.state.collectAsStateWithLifecycle()
                val hasWhiteboardSub = prefs.isProUnlocked || prefs.isLiveHostUnlocked || billingState.hasWhiteboardAccess
                OcrScannerScreen(
                    viewModel = ocrAiVm,
                    onInsertTextToBoard = { text ->
                        val prevRoute = navController.previousBackStackEntry?.destination?.route
                        val hasActiveBoard = prevRoute?.contains("EditorRoute") == true ||
                            prevRoute?.contains("LiveClassRoute") == true
                        if (hasActiveBoard) {
                            whiteboardVm.addText(TextObject(text = text))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.popBackStack()
                        } else if (!homeVm.canCreateWhiteboard(hasWhiteboardSub)) {
                            navController.navigate(SubscriptionRoute("WHITEBOARD_PRO")) {
                                popUpTo(OcrRoute) { inclusive = true }
                            }
                        } else {
                            whiteboardVm.addText(TextObject(text = text))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.navigate(EditorRoute("LIVE_ACTIVE")) {
                                popUpTo(OcrRoute) { inclusive = true }
                            }
                        }
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<AiSolverRoute> {
                val billingState by billingManager.state.collectAsStateWithLifecycle()
                val hasWhiteboardSub = prefs.isProUnlocked || prefs.isLiveHostUnlocked || billingState.hasWhiteboardAccess
                AiMathSolverScreen(
                    viewModel = ocrAiVm,
                    onInsertFormulaToBoard = { expr ->
                        val prevRoute = navController.previousBackStackEntry?.destination?.route
                        val hasActiveBoard = prevRoute?.contains("EditorRoute") == true ||
                            prevRoute?.contains("LiveClassRoute") == true
                        if (hasActiveBoard) {
                            whiteboardVm.addFormula(FormulaObject(expression = expr))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.popBackStack()
                        } else if (!homeVm.canCreateWhiteboard(hasWhiteboardSub)) {
                            navController.navigate(SubscriptionRoute("WHITEBOARD_PRO")) {
                                popUpTo(AiSolverRoute) { inclusive = true }
                            }
                        } else {
                            whiteboardVm.addFormula(FormulaObject(expression = expr))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.navigate(EditorRoute("LIVE_ACTIVE")) {
                                popUpTo(AiSolverRoute) { inclusive = true }
                            }
                        }
                    },
                    onInsertTextToBoard = { text ->
                        val prevRoute = navController.previousBackStackEntry?.destination?.route
                        val hasActiveBoard = prevRoute?.contains("EditorRoute") == true ||
                            prevRoute?.contains("LiveClassRoute") == true
                        if (hasActiveBoard) {
                            whiteboardVm.addText(TextObject(text = text, fontSizeSp = 20f))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.popBackStack()
                        } else if (!homeVm.canCreateWhiteboard(hasWhiteboardSub)) {
                            navController.navigate(SubscriptionRoute("WHITEBOARD_PRO")) {
                                popUpTo(AiSolverRoute) { inclusive = true }
                            }
                        } else {
                            whiteboardVm.addText(TextObject(text = text, fontSizeSp = 20f))
                            whiteboardVm.saveNow(logEdit = true)
                            navController.navigate(EditorRoute("LIVE_ACTIVE")) {
                                popUpTo(AiSolverRoute) { inclusive = true }
                            }
                        }
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<PdfExportRoute> { backStackEntry ->
                val route: PdfExportRoute = backStackEntry.toRoute()
                PdfExportScreen(
                    boardId = route.boardId,
                    localRepo = localRepo,
                    whiteboardVm = whiteboardVm,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    prefsRepo = prefsRepo,
                    billingManager = billingManager,
                    onOpenSubscriptions = { navController.navigate(SubscriptionRoute("ALL")) },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<SubscriptionRoute> { backStackEntry ->
                val route: SubscriptionRoute = backStackEntry.toRoute()
                SubscriptionScreen(
                    prefsRepo = prefsRepo,
                    billingManager = billingManager,
                    focusCategory = route.focusCategory,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
