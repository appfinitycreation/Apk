package com.example.ui.screens.home

import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.billing.BillingManager
import com.example.data.export.BoardShareHelper
import com.example.data.local.FREE_WHITEBOARD_LIMIT
import com.example.domain.model.AppLanguage
import com.example.domain.model.BoardBackgroundType
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.LiveRed
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletHistory
import com.example.ui.viewmodel.HomeHistoryViewModel
import com.example.ui.viewmodel.SubscriptionAccessGate
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    authUser: FirebaseUser?,
    homeVm: HomeHistoryViewModel,
    billingManager: BillingManager,
    onOpenBoard: (String) -> Unit,
    onOpenLiveClass: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenOcrScanner: () -> Unit,
    onOpenAiSolver: () -> Unit,
    onOpenPdfTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSubscriptions: (String) -> Unit = {},
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val prefs by homeVm.preferences.collectAsStateWithLifecycle()
    val historyState by homeVm.historyState.collectAsStateWithLifecycle()
    val billingState by billingManager.state.collectAsStateWithLifecycle()

    val hasWhiteboardSub = prefs.isProUnlocked || prefs.isLiveHostUnlocked || billingState.hasWhiteboardAccess
    val usedFreeBoards = maxOf(prefs.freeWhiteboardsUsed, historyState.boards.size)
    val remainingFree = SubscriptionAccessGate.remainingFreeWhiteboards(hasWhiteboardSub, usedFreeBoards)
    val canCreateNewBoard = SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSub, usedFreeBoards)

    var showLanguageMenu by remember { mutableStateOf(false) }
    var showNewBoardDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(DeepNavyBg, Color(0xFF0B1426), Color(0xFF121936))
                    )
                )
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Row: Language Dropdown + Settings Gear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Surface(
                            onClick = { showLanguageMenu = true },
                            shape = RoundedCornerShape(22.dp),
                            color = DeepNavyCard.copy(alpha = 0.85f),
                            modifier = Modifier
                                .border(1.dp, DeepNavyBorder, RoundedCornerShape(22.dp))
                                .testTag("home_language_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = "Language", tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(prefs.language.displayName.substringBefore(" ("), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        DropdownMenu(expanded = showLanguageMenu, onDismissRequest = { showLanguageMenu = false }) {
                            AppLanguage.entries.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.displayName) },
                                    onClick = {
                                        showLanguageMenu = false
                                        scope.launch { homeVm.prefsRepo.setLanguage(lang) }
                                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.code))
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(DeepNavyCard.copy(alpha = 0.7f))
                            .testTag("home_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings), tint = Color.White)
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Glowing Whiteboard Logo + Title
                HeroWhiteboardBadge()
                Spacer(Modifier.height(10.dp))
                Text(
                    "Smart WhiteBoard",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.tagline),
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(22.dp))

                // Primary Hero Action Buttons
                HeroGradientCard(
                    title = stringResource(R.string.new_board),
                    subtitle = when {
                        hasWhiteboardSub -> stringResource(R.string.new_board_subtitle)
                        remainingFree > 0 -> "$remainingFree of $FREE_WHITEBOARD_LIMIT free whiteboards left"
                        else -> "5 free whiteboards used • Subscribe ₹49/mo"
                    },
                    icon = Icons.Rounded.AddBox,
                    gradient = listOf(ElectricBlueBright, ElectricBlue, Color(0xFF1565C0)),
                    badge = if (!hasWhiteboardSub && remainingFree == 0) "PRO" else null,
                    tag = "home_new_board_btn",
                    onClick = {
                        if (canCreateNewBoard) {
                            showNewBoardDialog = true
                        } else {
                            onOpenSubscriptions("WHITEBOARD_PRO")
                        }
                    }
                )

                Spacer(Modifier.height(14.dp))

                HeroGradientCard(
                    title = stringResource(R.string.live_class),
                    subtitle = stringResource(R.string.live_class_subtitle),
                    icon = Icons.Rounded.Groups,
                    gradient = listOf(EmeraldLive, Color(0xFF00A884), EmeraldDark),
                    badge = stringResource(R.string.live_badge),
                    tag = "home_live_class_btn",
                    onClick = onOpenLiveClass
                )

                Spacer(Modifier.height(14.dp))

                HeroGradientCard(
                    title = stringResource(R.string.history),
                    subtitle = stringResource(R.string.history_subtitle),
                    icon = Icons.Rounded.History,
                    gradient = listOf(VioletBright, VioletHistory, Color(0xFF4F46E5)),
                    tag = "home_history_btn",
                    onClick = onOpenHistory
                )

                Spacer(Modifier.height(18.dp))

                // 4 Quick Tiles Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickTile(
                        title = stringResource(R.string.templates),
                        icon = Icons.Rounded.Layers,
                        tint = CyanAccent,
                        tag = "home_templates_tile",
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canCreateNewBoard) {
                            showTemplatesDialog = true
                        } else {
                            onOpenSubscriptions("WHITEBOARD_PRO")
                        }
                    }

                    QuickTile(
                        title = stringResource(R.string.pdf_tools),
                        icon = Icons.Rounded.PictureAsPdf,
                        tint = Color(0xFFEF5350),
                        tag = "home_pdf_tile",
                        modifier = Modifier.weight(1f)
                    ) { onOpenPdfTools() }

                    QuickTile(
                        title = stringResource(R.string.ocr_scanner),
                        icon = Icons.Rounded.DocumentScanner,
                        tint = Color(0xFF38BDF8),
                        tag = "home_ocr_tile",
                        modifier = Modifier.weight(1f)
                    ) { onOpenOcrScanner() }

                    QuickTile(
                        title = stringResource(R.string.ai_solver),
                        icon = Icons.Rounded.AutoAwesome,
                        tint = VioletBright,
                        tag = "home_ai_tile",
                        modifier = Modifier.weight(1f)
                    ) { onOpenAiSolver() }
                }

                Spacer(Modifier.height(20.dp))

                // Google Sign-In / Account Pill
                if (authUser == null) {
                    Surface(
                        onClick = onGoogleSignIn,
                        shape = RoundedCornerShape(28.dp),
                        color = DeepNavySurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .border(1.2.dp, Color(0xFF94A3B8), RoundedCornerShape(28.dp))
                            .testTag("home_google_signin_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text("G", color = Color(0xFF4285F4), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.sign_in_google),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = DeepNavyCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EmeraldLive.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                            .testTag("home_account_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    authUser.displayName ?: "Signed in",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    authUser.email ?: "Cloud sync active",
                                    color = EmeraldLive,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onGoogleSignOut, modifier = Modifier.testTag("home_signout_btn")) {
                                Text(stringResource(R.string.sign_out), color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Bottom Utility Pills: Rate App, Share App, Remove Ads
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BottomPill(
                        label = stringResource(R.string.rate_app),
                        icon = Icons.Rounded.Star,
                        tint = GoldPremium,
                        tag = "home_rate_btn",
                        modifier = Modifier.weight(1f)
                    ) { showRateDialog = true }

                    BottomPill(
                        label = stringResource(R.string.share_app),
                        icon = Icons.Rounded.Share,
                        tint = Color(0xFFCBD5E1),
                        tag = "home_share_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        BoardShareHelper.shareText(
                            context,
                            "Smart Whiteboard",
                            "Check out Smart Whiteboard — Draw, Solve Math with AI, Scan OCR & Teach Live Classes!"
                        )
                    }

                    val isAnySubActive = prefs.isProUnlocked || prefs.isLiveHostUnlocked || billingState.hasWhiteboardAccess
                    BottomPill(
                        label = when {
                            prefs.isLiveHostUnlocked || billingState.isLiveHostOwned -> "Host Pro"
                            isAnySubActive -> "Pro Active"
                            else -> "Plans ₹49+"
                        },
                        icon = Icons.Rounded.WorkspacePremium,
                        tint = GoldPremium,
                        tag = "home_premium_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        onOpenSubscriptions("ALL")
                    }
                }
            }
        }
    }

    if (showNewBoardDialog) {
        var boardTitle by remember { mutableStateOf("Math Class Board") }
        var selectedBg by remember { mutableStateOf(prefs.defaultBoardType) }
        AlertDialog(
            onDismissRequest = { showNewBoardDialog = false },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            title = { Text(stringResource(R.string.create_board), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = boardTitle,
                        onValueChange = { boardTitle = it },
                        label = { Text(stringResource(R.string.board_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_board_name_input")
                    )
                    Text(stringResource(R.string.board_background), color = TextSecondaryDark, fontSize = 12.sp)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BoardBackgroundType.WHITE,
                            BoardBackgroundType.GRID,
                            BoardBackgroundType.DOTTED,
                            BoardBackgroundType.RULED,
                            BoardBackgroundType.GRAPH,
                            BoardBackgroundType.CREAM,
                            BoardBackgroundType.BLACK
                        ).forEach { bg ->
                            FilterChip(
                                selected = selectedBg == bg,
                                onClick = { selectedBg = bg },
                                label = { Text(bg.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewBoardDialog = false
                        homeVm.createNewBoard(
                            title = boardTitle,
                            bgType = selectedBg,
                            bgHex = selectedBg.defaultHex,
                            hasWhiteboardSubscription = hasWhiteboardSub,
                            onRequireSubscription = { onOpenSubscriptions("WHITEBOARD_PRO") },
                            onCreated = onOpenBoard
                        )
                    },
                    modifier = Modifier.testTag("confirm_create_board_btn")
                ) { Text("Open Board") }
            },
            dismissButton = {
                TextButton(onClick = { showNewBoardDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showTemplatesDialog) {
        val templates = listOf(
            "Quadratic Formula Lesson",
            "Marks & Grade Table",
            "Graph & Geometry Sheet",
            "Cornell Study Notes"
        )
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            title = { Text("Choose a Classroom Template", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    templates.forEach { tpl ->
                        Surface(
                            onClick = {
                                showTemplatesDialog = false
                                homeVm.createFromTemplate(
                                    templateName = tpl,
                                    hasWhiteboardSubscription = hasWhiteboardSub,
                                    onRequireSubscription = { onOpenSubscriptions("WHITEBOARD_PRO") },
                                    onCreated = onOpenBoard
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = DeepNavyCard,
                            modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(12.dp))
                        ) {
                            Text(tpl, color = Color.White, modifier = Modifier.padding(14.dp), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showRateDialog) {
        AlertDialog(
            onDismissRequest = { showRateDialog = false },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Enjoying Smart Whiteboard?", fontWeight = FontWeight.Bold) },
            text = { Text("Rate us on Google Play Store to support more free classroom & STEM drawing tools.") },
            confirmButton = {
                Button(onClick = {
                    showRateDialog = false
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
                        )
                    }
                }) { Text("Open Play Store") }
            },
            dismissButton = {
                TextButton(onClick = { showRateDialog = false }) { Text("Later") }
            }
        )
    }
}

@Composable
private fun HeroWhiteboardBadge() {
    Canvas(modifier = Modifier.size(76.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFE0F2FE), Color(0xFFBAE6FD))),
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.78f, h * 0.62f),
            cornerRadius = CornerRadius(24f, 24f)
        )
        drawRoundRect(
            color = Color(0xFF38BDF8),
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.78f, h * 0.62f),
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 5f)
        )
        val wave = Path().apply {
            moveTo(w * 0.22f, h * 0.54f)
            cubicTo(w * 0.34f, h * 0.24f, w * 0.44f, h * 0.68f, w * 0.66f, h * 0.38f)
        }
        drawPath(wave, color = ElectricBlue, style = Stroke(width = 8f, cap = StrokeCap.Round))
        drawLine(Color(0xFF2563EB), Offset(w * 0.64f, h * 0.44f), Offset(w * 0.88f, h * 0.16f), strokeWidth = 12f, cap = StrokeCap.Round)
    }
}

@Composable
private fun HeroGradientCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: List<Color>,
    badge: String? = null,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(gradient))
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    badge?.let { b ->
                        Surface(shape = RoundedCornerShape(12.dp), color = DeepNavyBg.copy(alpha = 0.72f)) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(LiveRed))
                                Spacer(Modifier.width(4.dp))
                                Text(b, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Text(subtitle, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = DeepNavyCard.copy(alpha = 0.88f),
        modifier = modifier
            .height(84.dp)
            .border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, color = Color(0xFFE2E8F0), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BottomPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = DeepNavyCard.copy(alpha = 0.85f),
        modifier = modifier
            .height(44.dp)
            .border(1.dp, DeepNavyBorder, RoundedCornerShape(20.dp))
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
