package com.example.ui.screens.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.billing.BillingManager
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.PenType
import com.example.ui.screens.editor.CustomizeShortcutsDialog
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.TextSecondaryDark
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefsRepo: UserPreferencesRepository,
    billingManager: BillingManager,
    onOpenSubscriptions: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val billingState by billingManager.state.collectAsStateWithLifecycle()

    var showCustomize by remember { mutableStateOf(false) }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf("") }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("Settings", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Subscriptions & Plans Card
            val hasWhiteboardSub = prefs.isProUnlocked || billingState.hasWhiteboardAccess
            val hasHostSub = prefs.isLiveHostUnlocked || billingState.isLiveHostOwned
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepNavyCard,
                modifier = Modifier.fillMaxWidth().border(1.dp, GoldPremium.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = GoldPremium)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                hasHostSub -> "Live Class Host + Whiteboard Pro Active"
                                hasWhiteboardSub -> "Smart Whiteboard Pro Active"
                                else -> "Subscription Plans"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Text(
                        "Whiteboard Pro (after 5 free boards): ₹49/mo or ₹499/yr\nLive Class Host (joining is free): ₹499/mo or ₹4999/yr",
                        color = TextSecondaryDark,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Button(
                        onClick = onOpenSubscriptions,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPremium, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().testTag("settings_upgrade_btn")
                    ) {
                        Text(
                            if (hasHostSub || hasWhiteboardSub) "Manage Subscription Plans" else "View Plans & Subscribe",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Language Picker
            SettingsSectionCard("Language") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = prefs.language == lang,
                            onClick = {
                                scope.launch { prefsRepo.setLanguage(lang) }
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.code))
                            },
                            label = { Text(lang.displayName, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Theme Picker
            SettingsSectionCard("Appearance Theme") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { scope.launch { prefsRepo.setThemeMode(mode) } },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Default Pen & Board
            SettingsSectionCard("Default Pen & Canvas") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PenType.entries.forEach { pt ->
                        FilterChip(
                            selected = prefs.defaultPenType == pt,
                            onClick = { scope.launch { prefsRepo.setDefaultPen(pt, prefs.defaultPenColorHex, prefs.defaultPenSize) } },
                            label = { Text(pt.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Default Pen Size: ${prefs.defaultPenSize.toInt()} px", color = TextSecondaryDark, fontSize = 12.sp)
                Slider(
                    value = prefs.defaultPenSize,
                    onValueChange = { sz ->
                        scope.launch { prefsRepo.setDefaultPen(prefs.defaultPenType, prefs.defaultPenColorHex, sz) }
                    },
                    valueRange = 2f..24f
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        BoardBackgroundType.WHITE,
                        BoardBackgroundType.GRID,
                        BoardBackgroundType.RULED,
                        BoardBackgroundType.DOTTED,
                        BoardBackgroundType.BLACK
                    ).forEach { bg ->
                        FilterChip(
                            selected = prefs.defaultBoardType == bg,
                            onClick = { scope.launch { prefsRepo.setDefaultBoard(bg, bg.defaultHex) } },
                            label = { Text(bg.displayName, fontSize = 11.sp) }
                        )
                    }
                }
            }

            // Autosave & Export
            SettingsSectionCard("Autosave & Export") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto Save Boards", color = Color.White)
                    Switch(
                        checked = prefs.autosaveEnabled,
                        onCheckedChange = { en -> scope.launch { prefsRepo.setAutosave(en, prefs.autosaveIntervalSec) } }
                    )
                }
                Text("Autosave Delay: ${prefs.autosaveIntervalSec}s", color = TextSecondaryDark, fontSize = 12.sp)
                Slider(
                    value = prefs.autosaveIntervalSec.toFloat(),
                    onValueChange = { sec -> scope.launch { prefsRepo.setAutosave(prefs.autosaveEnabled, sec.toInt()) } },
                    valueRange = 3f..30f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("HIGH", "STANDARD").forEach { q ->
                        FilterChip(
                            selected = prefs.exportQuality == q,
                            onClick = { scope.launch { prefsRepo.setExportQuality(q) } },
                            label = { Text("PDF Quality: $q", fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { showCustomize = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Customize Editor Shortcuts (${prefs.toolbarShortcutIds.size}/10)", color = Color.White)
                }
            }

            // About & Policies
            SettingsSectionCard("Legal & Support") {
                val entries = listOf(
                    "Privacy Policy" to "Smart Whiteboard stores your local boards privately on your device. When you choose to sign in with Google, only your synced boards and active Live Classroom sessions are stored securely under your authenticated account.",
                    "Terms & Conditions" to "Smart Whiteboard is intended for classroom teaching, study notes, and collaborative diagramming. Hosts control Live Classroom access and participant permissions.",
                    "Help & Support" to "Need help? Use Customize in the editor bottom bar to pin up to 10 favorite tools, pinch with 2 fingers to zoom, and toggle Smart Draw to convert hand sketches into crisp geometry.",
                    "About App" to "Smart Whiteboard v1.0.0\nNative Android Jetpack Compose Whiteboard, OCR Scanner, PDF Suite & AI Classroom Engine."
                )
                entries.forEach { (title, body) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                infoDialogTitle = title
                                infoDialogBody = body
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(title, color = Color.White, fontSize = 14.sp)
                        Text("View", color = ElectricBlue, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (showCustomize) {
        CustomizeShortcutsDialog(
            currentShortcutIds = prefs.toolbarShortcutIds,
            onSave = { ids ->
                scope.launch { prefsRepo.saveToolbarShortcuts(ids) }
                showCustomize = false
            },
            onDismiss = { showCustomize = false }
        )
    }

    infoDialogTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Text(infoDialogBody) },
            confirmButton = { Button(onClick = { infoDialogTitle = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsSectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DeepNavyCard,
        modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = ElectricBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            content()
        }
    }
}
