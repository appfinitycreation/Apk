package com.example.ui.screens.editor

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.auth.findActivity
import com.example.data.export.BoardRenderer
import com.example.data.export.BoardShareHelper
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.EditorTool
import com.example.domain.model.FormulaObject
import com.example.domain.model.TableObject
import com.example.domain.model.TextObject
import com.example.ui.screens.tools.CameraCaptureDialog
import com.example.ui.screens.tools.CropBitmapDialog
import com.example.ui.screens.tools.PresentationModeDialog
import com.example.ui.screens.tools.WebImageSearchSheet
import com.example.ui.screens.tools.bitmapToPngBytes
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.viewmodel.SaveStatus
import com.example.ui.viewmodel.WhiteboardViewModel
import kotlinx.coroutines.launch

private val FloatingPillBg = Color(0xFFF3F5F9)
private val FloatingPillBorder = Color(0xFFDCE3EE)
private val FloatingPillSelectedBg = Color(0xFFE1E8F3)
private val FloatingDockRightBg = Color(0xFFE9EEF6)
private val FloatingInkDark = Color(0xFF1E293B)
private val FloatingInkMuted = Color(0xFF94A3B8)

data class DockExtraAction(
    val icon: ImageVector,
    val label: String,
    val tag: String,
    val selected: Boolean = false,
    val dotColor: Color? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenWhiteboardWorkspace(
    viewModel: WhiteboardViewModel,
    localRepo: LocalBoardRepository,
    prefsRepo: UserPreferencesRepository,
    onBackClick: () -> Unit,
    onOpenOcrScanner: () -> Unit,
    onOpenAiSolver: () -> Unit,
    onOpenPdfExport: (String) -> Unit,
    backButtonTag: String = "editor_back_btn",
    topMiddleIcon: ImageVector = Icons.Rounded.Edit,
    topMiddleContentDescription: String = "Board Title & Save Status",
    topMiddleTag: String = "editor_board_title",
    onTopMiddleClick: (() -> Unit)? = null,
    canClearBoard: Boolean = true,
    clearButtonTag: String = "toolbar_clear_btn",
    onConfirmClearBoard: (() -> Unit)? = null,
    alertBannerText: String? = null,
    isErrorAlert: Boolean = false,
    extraDockAction: DockExtraAction? = null,
    extraShareSheetActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    extraOverflowMenuItems: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val config = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())

    // Keep system status bar icons legible against the current board background
    val isLightCanvas = remember(state.currentPage.backgroundType, state.currentPage.backgroundColorHex) {
        when (state.currentPage.backgroundType) {
            BoardBackgroundType.BLACK, BoardBackgroundType.DARK_GREY -> false
            BoardBackgroundType.WHITE, BoardBackgroundType.LIGHT_GREY, BoardBackgroundType.CREAM -> true
            else -> {
                val c = BoardRenderer.parseColorSafe(state.currentPage.backgroundColorHex, android.graphics.Color.WHITE)
                ColorUtils.calculateLuminance(c) > 0.45
            }
        }
    }
    DisposableEffect(isLightCanvas, activity) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        val prevLightStatus = controller?.isAppearanceLightStatusBars ?: false
        controller?.isAppearanceLightStatusBars = isLightCanvas
        onDispose {
            controller?.isAppearanceLightStatusBars = prevLightStatus
        }
    }

    // Reset forced orientation cleanly when leaving workspace
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showPenSheet by remember { mutableStateOf(false) }
    var smartShapesTab by remember { mutableStateOf<Int?>(null) }
    var textFormulaTab by remember { mutableStateOf<Int?>(null) }
    var editingTextObj by remember { mutableStateOf<TextObject?>(null) }
    var editingFormulaObj by remember { mutableStateOf<FormulaObject?>(null) }
    var showTableSheet by remember { mutableStateOf(false) }
    var editingTableObj by remember { mutableStateOf<TableObject?>(null) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showBgSheet by remember { mutableStateOf(false) }
    var scienceModalStickersOnly by remember { mutableStateOf<Boolean?>(null) }
    var utilSheetMode by remember { mutableStateOf<String?>(null) } // "eraser", "laser", "ruler"
    var showExpandedTools by remember { mutableStateOf(false) }
    var showCustomizeModal by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showPresentationMode by remember { mutableStateOf(false) }
    var showCameraDialog by remember { mutableStateOf(false) }
    var showWebImageSheet by remember { mutableStateOf(false) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp ->
                pendingCropBitmap = bmp
            }
        }
    }

    fun handleToolTap(tool: EditorTool) {
        if (state.readOnlyMode &&
            tool != EditorTool.HAND_PAN &&
            tool != EditorTool.CUSTOMIZE &&
            tool != EditorTool.HELP &&
            tool != EditorTool.LASER
        ) {
            return
        }
        viewModel.selectTool(tool)
        when (tool) {
            EditorTool.PEN -> showPenSheet = true
            EditorTool.SMART_DRAW -> smartShapesTab = 0
            EditorTool.SHAPES -> smartShapesTab = 1
            EditorTool.ERASER -> utilSheetMode = "eraser"
            EditorTool.BOARD_COLOR -> showBgSheet = true
            EditorTool.TEXT -> {
                editingTextObj = null
                textFormulaTab = 0
            }
            EditorTool.FORMULA -> {
                editingFormulaObj = null
                textFormulaTab = 1
            }
            EditorTool.TABLE -> {
                editingTableObj = null
                showTableSheet = true
            }
            EditorTool.LAYERS -> showLayersSheet = true
            EditorTool.IMAGE -> photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            EditorTool.WEB_IMAGE -> showWebImageSheet = true
            EditorTool.CAMERA -> showCameraDialog = true
            EditorTool.OCR_SCANNER -> onOpenOcrScanner()
            EditorTool.STICKERS -> scienceModalStickersOnly = true
            EditorTool.SCIENCE -> scienceModalStickersOnly = false
            EditorTool.LASER -> utilSheetMode = "laser"
            EditorTool.RULER -> {
                if (!state.rulerState.visible) viewModel.toggleRuler()
                utilSheetMode = "ruler"
            }
            EditorTool.LASSO -> Unit
            EditorTool.HAND_PAN -> Unit
            EditorTool.CUSTOMIZE -> showCustomizeModal = true
            EditorTool.HELP -> showHelpDialog = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-Screen Edge-to-Edge Drawing Surface
        WhiteboardCanvas(
            page = state.currentPage,
            activeTool = state.activeTool,
            penConfig = state.penConfig,
            eraserMode = state.eraserMode,
            eraserSize = state.eraserSize,
            rulerState = state.rulerState,
            laserConfig = state.laserConfig,
            selectedObjectIds = state.selectedObjectIds,
            selectedStrokeIds = state.selectedStrokeIds,
            smartDrawPrompt = state.smartDrawPrompt,
            zoom = state.zoom,
            panOffset = state.panOffset,
            readOnly = state.readOnlyMode,
            onCommitStroke = viewModel::commitStroke,
            onSelectAt = viewModel::selectObjectAt,
            onSelectElementAt = viewModel::selectElementAt,
            onClearSelection = viewModel::clearSelection,
            onEditObject = { obj ->
                if (!state.readOnlyMode) {
                    when (obj) {
                        is TextObject -> {
                            editingTextObj = obj
                            textFormulaTab = 0
                        }
                        is FormulaObject -> {
                            editingFormulaObj = obj
                            textFormulaTab = 1
                        }
                        is TableObject -> {
                            editingTableObj = obj
                            showTableSheet = true
                        }
                        else -> Unit
                    }
                }
            },
            onSelectLasso = viewModel::selectLassoPolygon,
            onSnapshotDragUndo = viewModel::snapshotForDragUndo,
            onMoveSelection = viewModel::moveSelection,
            onScaleSelection = { factor -> viewModel.scaleSelection(factor, recordUndo = true) },
            onScaleSelectionAround = viewModel::scaleSelectionAround,
            onRotateSelectionAround = viewModel::rotateSelectionAround,
            onCommitDragTransform = viewModel::commitDragTransform,
            onUpdateObjectDirect = viewModel::updateObject,
            onViewportChange = viewModel::updateViewport,
            onUpdateRuler = viewModel::updateRuler,
            onAcceptSmartDraw = viewModel::acceptSmartShape,
            onDismissSmartDraw = viewModel::dismissSmartShape,
            onRotateSelected = viewModel::rotateSelectedObject,
            onFlipSelected = viewModel::flipSelectedObject,
            onToggleLockSelected = viewModel::toggleLockSelectedObject,
            onBringFront = viewModel::bringSelectedToFront,
            onSendBack = viewModel::sendSelectedToBack,
            onDuplicateSelected = viewModel::duplicateSelection,
            onDeleteSelected = viewModel::deleteSelection,
            topOverlayOffset = 66.dp,
            bottomOverlayOffset = 98.dp
        )

        // Safe-area overlay container protects top/bottom/landscape-nav edges while canvas stays edge-to-edge
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // 2. Top-Left Floating Stack: Back Circle + Page Counter Pill (1/1)
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 14.dp, top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FloatingCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tag = backButtonTag,
                    onClick = onBackClick
                )

                Surface(
                    onClick = { showPageManager = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF8E95A2).copy(alpha = 0.88f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(width = 46.dp, height = 42.dp)
                        .testTag("page_counter_chip")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "${state.board.currentPageIndex + 1}/${state.board.pages.size}",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Optional slim alert pill only if readOnlyMode or error
            alertBannerText?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isErrorAlert) Color(0xFFFEE2E2) else Color(0xFFFEF9C3),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp, start = 70.dp, end = 70.dp)
                        .border(
                            1.dp,
                            if (isErrorAlert) Color(0xFFFCA5A5) else Color(0xFFFDE047),
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Text(
                        msg,
                        color = if (isErrorAlert) Color(0xFF991B1B) else Color(0xFF854D0E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // 3. Top-Right Floating Stack: [Rotate, Middle Action, Menu] + [+] Add Page
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 14.dp, top = 10.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FloatingCircleIconButton(
                        icon = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate Screen",
                        tag = "editor_rotate_screen_btn",
                        onClick = {
                            activity?.let { act ->
                                val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
                                act.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            }
                        }
                    )

                    FloatingCircleIconButton(
                        icon = topMiddleIcon,
                        contentDescription = topMiddleContentDescription,
                        tag = topMiddleTag,
                        onClick = {
                            if (onTopMiddleClick != null) onTopMiddleClick() else showRenameDialog = true
                        }
                    )

                    Box {
                        FloatingCircleIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "More Options",
                            tag = "editor_more_menu_btn",
                            onClick = { showOverflowMenu = true }
                        )
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            extraOverflowMenuItems?.invoke(this) { showOverflowMenu = false }
                            DropdownMenuItem(
                                text = { Text("Save Board Now (${if (state.saveStatus == SaveStatus.SAVED) "Saved" else "Unsaved"})") },
                                onClick = { showOverflowMenu = false; viewModel.saveNow(logEdit = true) }
                            )
                            DropdownMenuItem(
                                text = { Text("Pages Overview (${state.board.currentPageIndex + 1}/${state.board.pages.size})") },
                                onClick = { showOverflowMenu = false; showPageManager = true }
                            )
                            DropdownMenuItem(
                                text = { Text("All Whiteboard Tools") },
                                enabled = !state.readOnlyMode,
                                onClick = { showOverflowMenu = false; showExpandedTools = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Board Background & Grid") },
                                enabled = !state.readOnlyMode,
                                onClick = { showOverflowMenu = false; showBgSheet = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Presentation Mode") },
                                onClick = { showOverflowMenu = false; showPresentationMode = true }
                            )
                            DropdownMenuItem(
                                text = { Text("AI Math Solver") },
                                onClick = { showOverflowMenu = false; viewModel.saveNow(false); onOpenAiSolver() }
                            )
                            DropdownMenuItem(
                                text = { Text("OCR Text Scanner") },
                                onClick = { showOverflowMenu = false; viewModel.saveNow(false); onOpenOcrScanner() }
                            )
                            DropdownMenuItem(
                                text = { Text("PDF Export / Import") },
                                onClick = { showOverflowMenu = false; viewModel.saveNow(false); onOpenPdfExport(state.board.id) }
                            )
                            DropdownMenuItem(
                                text = { Text("Customize Toolbar") },
                                onClick = { showOverflowMenu = false; showCustomizeModal = true }
                            )
                        }
                    }
                }

                // Soft Rounded-Square (+) Add Page button
                Surface(
                    onClick = { if (!state.readOnlyMode) viewModel.addPage() },
                    enabled = !state.readOnlyMode,
                    shape = RoundedCornerShape(14.dp),
                    color = FloatingPillBg,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .border(1.dp, FloatingPillBorder, RoundedCornerShape(14.dp))
                        .testTag("add_page_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add Page",
                            tint = if (state.readOnlyMode) FloatingInkMuted else FloatingInkDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // 4. Bottom Floating Dock Pill (identical across Whiteboard & Live Class)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                AnimatedVisibility(
                    visible = !state.toolbarCollapsed,
                    enter = fadeIn() + scaleIn(initialScale = 0.94f),
                    exit = fadeOut() + scaleOut(targetScale = 0.94f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    val activeColor = remember(state.penConfig.colorHex) {
                        Color(BoardRenderer.parseColorSafe(state.penConfig.colorHex, android.graphics.Color.BLUE))
                    }
                    val customShortcuts = remember(prefs.toolbarShortcutIds) {
                        prefs.toolbarShortcutIds
                            .mapNotNull { EditorTool.fromId(it) }
                            .filter { it != EditorTool.PEN && it != EditorTool.HAND_PAN }
                            .distinct()
                            .take(10)
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = FloatingPillBg.copy(alpha = 0.97f),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .border(1.dp, FloatingPillBorder, RoundedCornerShape(24.dp))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DockItem(
                                    icon = Icons.Rounded.Share,
                                    label = "Share",
                                    tag = "toolbar_share_btn",
                                    onClick = { showShareSheet = true }
                                )
                                DockItem(
                                    icon = Icons.AutoMirrored.Rounded.Undo,
                                    label = "Undo",
                                    enabled = !state.readOnlyMode && state.canUndo,
                                    tag = "toolbar_undo_btn",
                                    onClick = { viewModel.undo() }
                                )
                                DockItem(
                                    icon = Icons.AutoMirrored.Rounded.Redo,
                                    label = "Redo",
                                    enabled = !state.readOnlyMode && state.canRedo,
                                    tag = "toolbar_redo_btn",
                                    onClick = { viewModel.redo() }
                                )
                                DockItem(
                                    icon = Icons.Rounded.DeleteOutline,
                                    label = "Clear",
                                    enabled = canClearBoard && !state.readOnlyMode,
                                    tag = clearButtonTag,
                                    onClick = { showClearConfirm = true }
                                )
                                DockItem(
                                    icon = Icons.Rounded.Create,
                                    label = "Pen",
                                    enabled = !state.readOnlyMode,
                                    selected = state.activeTool == EditorTool.PEN,
                                    dotColor = activeColor,
                                    tag = "tool_btn_pen",
                                    onClick = { handleToolTap(EditorTool.PEN) }
                                )
                                DockItem(
                                    icon = Icons.Rounded.OpenWith,
                                    label = "Move",
                                    selected = state.activeTool == EditorTool.HAND_PAN,
                                    tag = "tool_btn_hand_pan",
                                    onClick = { handleToolTap(EditorTool.HAND_PAN) }
                                )
                                extraDockAction?.let { extra ->
                                    DockItem(
                                        icon = extra.icon,
                                        label = extra.label,
                                        selected = extra.selected,
                                        dotColor = extra.dotColor,
                                        tag = extra.tag,
                                        onClick = extra.onClick
                                    )
                                }
                                DockItem(
                                    icon = Icons.Rounded.PictureAsPdf,
                                    label = "PDF",
                                    tag = "toolbar_pdf_btn",
                                    onClick = {
                                        viewModel.saveNow(false)
                                        onOpenPdfExport(state.board.id)
                                    }
                                )
                                DockItem(
                                    icon = Icons.Rounded.Save,
                                    label = "Save",
                                    tag = "toolbar_save_btn",
                                    onClick = { viewModel.saveNow(logEdit = true) }
                                )

                                customShortcuts.forEach { tool ->
                                    DockItem(
                                        icon = iconForEditorTool(tool),
                                        label = tool.label.substringBefore(" /"),
                                        enabled = !state.readOnlyMode || tool == EditorTool.CUSTOMIZE || tool == EditorTool.HELP || tool == EditorTool.LASER,
                                        selected = state.activeTool == tool,
                                        tag = "tool_btn_${tool.id}",
                                        onClick = { handleToolTap(tool) }
                                    )
                                }

                                DockItem(
                                    icon = Icons.Rounded.Apps,
                                    label = "More",
                                    enabled = !state.readOnlyMode,
                                    tag = "toolbar_more_btn",
                                    onClick = { showExpandedTools = true }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(42.dp)
                                    .background(FloatingPillBorder)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .background(FloatingDockRightBg)
                                    .clickable { viewModel.toggleToolbarCollapsed() }
                                    .padding(horizontal = 12.dp)
                                    .testTag("toolbar_collapse_btn"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Collapse",
                                    tint = FloatingInkDark,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    "Collapse",
                                    color = FloatingInkDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.toolbarCollapsed,
                    enter = fadeIn() + scaleIn(initialScale = 0.88f),
                    exit = fadeOut() + scaleOut(targetScale = 0.88f),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = FloatingPillBg.copy(alpha = 0.96f),
                        shadowElevation = 8.dp,
                        modifier = Modifier.border(1.dp, FloatingPillBorder, RoundedCornerShape(22.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            IconButton(
                                onClick = { if (!state.readOnlyMode) handleToolTap(EditorTool.PEN) },
                                enabled = !state.readOnlyMode,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Create,
                                    contentDescription = "Pen Settings",
                                    tint = Color(BoardRenderer.parseColorSafe(state.penConfig.colorHex, android.graphics.Color.BLUE)),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { viewModel.toggleToolbarCollapsed() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("toolbar_expand_btn"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Expand Toolbar",
                                    tint = FloatingInkDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Expand",
                                    color = FloatingInkDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            overlayContent?.invoke(this)
        }
    }

    // Expanded All-20 Tools Drawer
    if (showExpandedTools) {
        ModalBottomSheet(
            onDismissRequest = { showExpandedTools = false },
            containerColor = DeepNavySurface,
            contentColor = Color.White
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp)) {
                Text("All Whiteboard Tools", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                EditorTool.customizableTools.chunked(4).forEach { rowTools ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTools.forEach { tool ->
                            Surface(
                                onClick = {
                                    showExpandedTools = false
                                    handleToolTap(tool)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = DeepNavyCard,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                                    .border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
                                    .testTag("drawer_tool_${tool.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(iconForEditorTool(tool), contentDescription = tool.label, tint = ElectricBlue, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text(tool.label, fontSize = 10.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        repeat(4 - rowTools.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (showShareSheet) {
        ModalBottomSheet(onDismissRequest = { showShareSheet = false }, containerColor = DeepNavySurface, contentColor = Color.White) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Share Whiteboard", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                extraShareSheetActions?.invoke(this) { showShareSheet = false }
                Button(
                    onClick = {
                        showShareSheet = false
                        scope.launch {
                            val bmp = BoardRenderer.renderPageToBitmap(state.currentPage, 1080, 1600, true)
                            BoardShareHelper.shareBitmap(context, bmp, state.board.title)
                            viewModel.logExport("Shared", "Shared current page as PNG")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Share Current Page as PNG Image") }
                Button(
                    onClick = {
                        showShareSheet = false
                        scope.launch {
                            BoardShareHelper.sharePdf(context, state.board, state.board.pages.indices.toList(), true)
                            viewModel.logExport("Shared", "Shared ${state.board.pages.size}-page PDF")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Share All Pages as PDF") }
                Button(
                    onClick = {
                        showShareSheet = false
                        scope.launch {
                            BoardShareHelper.shareEditableBoardFile(context, state.board)
                            viewModel.logExport("Shared", "Shared editable .swb.json file")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Share Editable Board File (.swb.json)") }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showPenSheet) {
        PenSettingsSheet(
            penConfig = state.penConfig,
            onUpdatePen = viewModel::updatePenConfig,
            onDismiss = { showPenSheet = false }
        )
    }

    smartShapesTab?.let { tab ->
        SmartDrawAndShapesSheet(
            initialTab = tab,
            smartDrawEnabled = state.smartDrawEnabled,
            onToggleSmartDraw = viewModel::setSmartDrawEnabled,
            onInsertShape = { kind -> viewModel.addShape(kind) },
            onDismiss = { smartShapesTab = null }
        )
    }

    textFormulaTab?.let { tab ->
        TextAndFormulaSheet(
            initialTab = tab,
            editingText = editingTextObj,
            editingFormula = editingFormulaObj,
            onSaveText = { txt ->
                if (editingTextObj != null) viewModel.updateObject(txt) else viewModel.addText(txt)
            },
            onSaveFormula = { fm ->
                if (editingFormulaObj != null) viewModel.updateObject(fm) else viewModel.addFormula(fm)
            },
            onDismiss = {
                textFormulaTab = null
                editingTextObj = null
                editingFormulaObj = null
            }
        )
    }

    if (showTableSheet) {
        TableEditorSheet(
            editingTable = editingTableObj,
            onSaveTable = { tbl ->
                if (editingTableObj != null) viewModel.updateObject(tbl) else viewModel.addTable(tbl)
            },
            onDismiss = {
                showTableSheet = false
                editingTableObj = null
            }
        )
    }

    if (showLayersSheet) {
        LayersManagerSheet(
            layers = state.currentPage.layers,
            activeLayerId = state.currentPage.activeLayerId,
            onSelectLayer = viewModel::selectActiveLayer,
            onAddLayer = viewModel::addLayer,
            onToggleVisible = viewModel::toggleLayerVisibility,
            onToggleLock = viewModel::toggleLayerLock,
            onMoveUp = viewModel::moveLayerUp,
            onRenameLayer = viewModel::renameLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showBgSheet) {
        BoardBackgroundSheet(
            currentType = state.currentPage.backgroundType,
            currentHex = state.currentPage.backgroundColorHex,
            onSelectBackground = viewModel::setBackground,
            onDismiss = { showBgSheet = false }
        )
    }

    scienceModalStickersOnly?.let { stickersOnly ->
        ScienceAndStickersSheet(
            stickersOnly = stickersOnly,
            onSelectItem = viewModel::addScienceDiagram,
            onDismiss = { scienceModalStickersOnly = null }
        )
    }

    utilSheetMode?.let { mode ->
        EraserLaserRulerSheet(
            mode = mode,
            eraserMode = state.eraserMode,
            eraserSize = state.eraserSize,
            laserConfig = state.laserConfig,
            rulerState = state.rulerState,
            onSetEraserMode = viewModel::setEraserMode,
            onSetEraserSize = viewModel::setEraserSize,
            onUpdateLaser = viewModel::updateLaserConfig,
            onUpdateRuler = viewModel::updateRuler,
            onDismiss = { utilSheetMode = null }
        )
    }

    if (showCustomizeModal) {
        CustomizeShortcutsDialog(
            currentShortcutIds = prefs.toolbarShortcutIds,
            onSave = { ids ->
                scope.launch { prefsRepo.saveToolbarShortcuts(ids) }
                showCustomizeModal = false
            },
            onDismiss = { showCustomizeModal = false }
        )
    }

    if (showHelpDialog) {
        HelpGuideDialog(onDismiss = { showHelpDialog = false })
    }

    if (showPageManager) {
        PageManagerSheet(
            pages = state.board.pages,
            currentPageIndex = state.board.currentPageIndex,
            onSelectPage = viewModel::goToPage,
            onAddPage = { if (!state.readOnlyMode) viewModel.addPage() },
            onDuplicatePage = { if (!state.readOnlyMode) viewModel.duplicatePage(it) },
            onMovePage = { f, t -> if (!state.readOnlyMode) viewModel.movePage(f, t) },
            onDeletePage = { if (!state.readOnlyMode) viewModel.deletePage(it) },
            onDismiss = { showPageManager = false }
        )
    }

    if (showPresentationMode) {
        PresentationModeDialog(
            title = state.board.title,
            pages = state.board.pages,
            initialPageIndex = state.board.currentPageIndex,
            onDismiss = { showPresentationMode = false }
        )
    }

    if (showCameraDialog) {
        CameraCaptureDialog(
            onCaptured = { bmp ->
                showCameraDialog = false
                pendingCropBitmap = bmp
            },
            onDismiss = { showCameraDialog = false }
        )
    }

    if (showWebImageSheet) {
        WebImageSearchSheet(
            onImageSelected = { bytes, attribution ->
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                val path = localRepo.saveBoardImageAsset(bytes)
                val ratio = if (bmp != null && bmp.height > 0) bmp.width.toFloat() / bmp.height else 1.35f
                viewModel.addImage(path, ratio, attribution)
            },
            onDismiss = { showWebImageSheet = false }
        )
    }

    pendingCropBitmap?.let { bmp ->
        CropBitmapDialog(
            sourceBitmap = bmp,
            onConfirm = { cropped ->
                val bytes = bitmapToPngBytes(cropped)
                val path = localRepo.saveBoardImageAsset(bytes)
                val ratio = cropped.width.toFloat() / cropped.height.coerceAtLeast(1)
                viewModel.addImage(path, ratio)
                pendingCropBitmap = null
            },
            onDismiss = { pendingCropBitmap = null }
        )
    }

    if (showRenameDialog) {
        var newName by remember { mutableStateOf(state.board.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            title = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Board Details")
                    Text(
                        when (state.saveStatus) {
                            SaveStatus.SAVED -> "Saved"
                            SaveStatus.SAVING -> "Saving…"
                            SaveStatus.UNSAVED -> "Unsaved"
                        },
                        color = if (state.saveStatus == SaveStatus.SAVED) EmeraldLive else ElectricBlue,
                        fontSize = 12.sp
                    )
                }
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Board Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameBoard(newName)
                    viewModel.saveNow(logEdit = true)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Clear Current Page?") },
            text = { Text("This clears all strokes and objects on the current page. You can Undo right after if needed.") },
            confirmButton = {
                Button(onClick = {
                    if (onConfirmClearBoard != null) onConfirmClearBoard() else viewModel.clearCurrentPage()
                    showClearConfirm = false
                }) { Text("Clear Page") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FloatingCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = FloatingPillBg,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(46.dp)
            .border(1.dp, FloatingPillBorder, CircleShape)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = FloatingInkDark,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    tag: String,
    enabled: Boolean = true,
    selected: Boolean = false,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    val contentTint = if (!enabled) FloatingInkMuted.copy(alpha = 0.65f) else FloatingInkDark
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) FloatingPillSelectedBg else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(21.dp)
            )
            dotColor?.let { dot ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dot)
                        .border(1.dp, Color.White, CircleShape)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = contentTint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
