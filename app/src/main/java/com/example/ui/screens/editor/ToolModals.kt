package com.example.ui.screens.editor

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.export.BoardRenderer
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardLayer
import com.example.domain.model.EditorTool
import com.example.engine.ScienceCatalogItem
import com.example.engine.ScienceDiagramCatalog
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.EraserMode
import com.example.ui.viewmodel.LaserConfig
import com.example.ui.viewmodel.RulerState

fun iconForEditorTool(tool: EditorTool): ImageVector = when (tool) {
    EditorTool.PEN -> Icons.Rounded.Brush
    EditorTool.SMART_DRAW -> Icons.Rounded.AutoFixHigh
    EditorTool.SHAPES -> Icons.Rounded.Category
    EditorTool.ERASER -> Icons.Rounded.CleaningServices
    EditorTool.BOARD_COLOR -> Icons.Rounded.Palette
    EditorTool.TEXT -> Icons.Rounded.TextFields
    EditorTool.FORMULA -> Icons.Rounded.Functions
    EditorTool.TABLE -> Icons.Rounded.TableChart
    EditorTool.LAYERS -> Icons.Rounded.Layers
    EditorTool.IMAGE -> Icons.Rounded.Image
    EditorTool.WEB_IMAGE -> Icons.Rounded.Public
    EditorTool.CAMERA -> Icons.Rounded.CameraAlt
    EditorTool.OCR_SCANNER -> Icons.Rounded.DocumentScanner
    EditorTool.STICKERS -> Icons.Rounded.EmojiEmotions
    EditorTool.SCIENCE -> Icons.Rounded.Biotech
    EditorTool.LASER -> Icons.Rounded.Highlight
    EditorTool.RULER -> Icons.Rounded.Straighten
    EditorTool.LASSO -> Icons.Rounded.Gesture
    EditorTool.HAND_PAN -> Icons.Rounded.PanTool
    EditorTool.CUSTOMIZE -> Icons.Rounded.Tune
    EditorTool.HELP -> Icons.Rounded.HelpOutline
}

@Composable
fun CustomizeShortcutsDialog(
    currentShortcutIds: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedIds = remember {
        mutableStateListOf<String>().apply {
            addAll(currentShortcutIds.distinct().take(10))
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DeepNavySurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DeepNavyBorder, RoundedCornerShape(22.dp))
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Add Shortcuts", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Surface(shape = RoundedCornerShape(10.dp), color = ElectricBlue.copy(alpha = 0.2f)) {
                        Text(
                            "${selectedIds.size}/10",
                            color = ElectricBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Select up to 10 tools for your quick bottom bar",
                    color = TextSecondaryDark,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(EditorTool.customizableTools) { tool ->
                        val isChecked = tool.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isChecked) {
                                        selectedIds.remove(tool.id)
                                    } else if (selectedIds.size < 10) {
                                        selectedIds.add(tool.id)
                                    }
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                                .testTag("shortcut_row_${tool.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(iconForEditorTool(tool), contentDescription = tool.label, tint = ElectricBlue, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(tool.label, color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked && selectedIds.size < 10 && tool.id !in selectedIds) {
                                        selectedIds.add(tool.id)
                                    } else if (!checked) {
                                        selectedIds.remove(tool.id)
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = ElectricBlue, checkmarkColor = Color.White)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("shortcuts_cancel_btn")) {
                        Text("Cancel", color = TextSecondaryDark)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(selectedIds.toList()) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.testTag("shortcuts_done_btn")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersManagerSheet(
    layers: List<BoardLayer>,
    activeLayerId: String,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (String) -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onRenameLayer: (String, String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newLayerName by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepNavySurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Layers (${layers.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newLayerName,
                    onValueChange = { newLayerName = it },
                    label = { Text("New Layer Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onAddLayer(newLayerName)
                        newLayerName = ""
                    },
                    modifier = Modifier.testTag("add_layer_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                    Text("Add")
                }
            }

            layers.sortedByDescending { it.order }.forEach { layer ->
                val active = layer.id == activeLayerId
                Surface(
                    onClick = { onSelectLayer(layer.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) ElectricBlue.copy(alpha = 0.2f) else DeepNavyCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (active) ElectricBlue else DeepNavyBorder, RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(layer.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(if (active) "Active Layer" else "Tap to draw on this layer", fontSize = 11.sp, color = TextSecondaryDark)
                        }
                        IconButton(onClick = { onToggleVisible(layer.id) }) {
                            Icon(if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = "Visibility", tint = Color.White)
                        }
                        IconButton(onClick = { onToggleLock(layer.id) }) {
                            Icon(if (layer.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, contentDescription = "Lock", tint = if (layer.locked) Color(0xFFFACC15) else Color.White)
                        }
                        IconButton(onClick = { onMoveUp(layer.id) }) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", tint = Color.White)
                        }
                        if (layers.size > 1) {
                            IconButton(onClick = { onDeleteLayer(layer.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete Layer", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardBackgroundSheet(
    currentType: BoardBackgroundType,
    currentHex: String,
    onSelectBackground: (BoardBackgroundType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var customHex by remember { mutableStateOf(currentHex) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepNavySurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Board Background", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            BoardBackgroundType.entries.chunked(3).forEach { rowTypes ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTypes.forEach { bgType ->
                        val selected = currentType == bgType
                        Surface(
                            onClick = {
                                onSelectBackground(bgType, bgType.defaultHex)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = DeepNavyCard,
                            modifier = Modifier
                                .weight(1f)
                                .border(if (selected) 2.dp else 1.dp, if (selected) ElectricBlue else DeepNavyBorder, RoundedCornerShape(12.dp))
                                .testTag("bg_type_${bgType.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(BoardRenderer.parseColorSafe(bgType.defaultHex)))
                                        .border(1.dp, DeepNavyBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bgType in listOf(BoardBackgroundType.GRID, BoardBackgroundType.DOTTED, BoardBackgroundType.RULED, BoardBackgroundType.GRAPH, BoardBackgroundType.ISOMETRIC)) {
                                        Icon(Icons.Rounded.GridOn, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(bgType.displayName, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                    repeat(3 - rowTypes.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customHex,
                    onValueChange = { customHex = it.take(9) },
                    label = { Text("Custom Color HEX (e.g. #E0F2FE)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    val clean = if (customHex.startsWith("#")) customHex else "#$customHex"
                    runCatching { android.graphics.Color.parseColor(clean) }.onSuccess {
                        onSelectBackground(BoardBackgroundType.CUSTOM, clean.uppercase())
                        onDismiss()
                    }
                }) { Text("Apply") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScienceAndStickersSheet(
    stickersOnly: Boolean,
    onSelectItem: (ScienceCatalogItem) -> Unit,
    onDismiss: () -> Unit
) {
    val categories = if (stickersOnly) listOf("Stickers") else listOf("All", "Biology", "Chemistry", "Physics", "Circuits", "Stickers")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == "All") ScienceDiagramCatalog.items
        else ScienceDiagramCatalog.items.filter { it.category == selectedCategory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepNavySurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (stickersOnly) "Stickers & Stamps" else "Science Diagrams & Stickers", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                }
            }

            filtered.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { item ->
                        Surface(
                            onClick = {
                                onSelectItem(item)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = DeepNavyCard,
                            modifier = Modifier.weight(1f).border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                    drawIntoCanvas { canvas ->
                                        ScienceDiagramCatalog.renderDiagram(
                                            canvas = canvas.nativeCanvas,
                                            key = item.key,
                                            title = item.title,
                                            accentHex = item.accentHex,
                                            left = 0f,
                                            top = 0f,
                                            width = size.width,
                                            height = size.height
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(item.category, fontSize = 11.sp, color = TextSecondaryDark)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EraserLaserRulerSheet(
    mode: String, // "eraser", "laser", "ruler"
    eraserMode: EraserMode,
    eraserSize: Float,
    laserConfig: LaserConfig,
    rulerState: RulerState,
    onSetEraserMode: (EraserMode) -> Unit,
    onSetEraserSize: (Float) -> Unit,
    onUpdateLaser: ((LaserConfig) -> LaserConfig) -> Unit,
    onUpdateRuler: ((RulerState) -> RulerState) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepNavySurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (mode) {
                        "eraser" -> "Eraser Settings"
                        "laser" -> "Laser Pointer"
                        else -> "Digital Ruler"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            when (mode) {
                "eraser" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = eraserMode == EraserMode.STROKE,
                            onClick = { onSetEraserMode(EraserMode.STROKE) },
                            label = { Text("Stroke Eraser") }
                        )
                        FilterChip(
                            selected = eraserMode == EraserMode.OBJECT,
                            onClick = { onSetEraserMode(EraserMode.OBJECT) },
                            label = { Text("Object + Stroke Eraser") }
                        )
                    }
                    Text("Eraser Size: ${eraserSize.toInt()} px")
                    Slider(value = eraserSize, onValueChange = onSetEraserSize, valueRange = 10f..85f)
                }
                "laser" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("#EF4444", "#22C55E", "#3B82F6", "#F59E0B").forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(BoardRenderer.parseColorSafe(hex)))
                                    .border(if (laserConfig.colorHex == hex) 3.dp else 1.dp, Color.White, CircleShape)
                                    .clickable { onUpdateLaser { it.copy(colorHex = hex) } }
                            )
                        }
                    }
                    Text("Beam Size: ${laserConfig.size.toInt()} px")
                    Slider(
                        value = laserConfig.size,
                        onValueChange = { s -> onUpdateLaser { it.copy(size = s) } },
                        valueRange = 6f..32f
                    )
                }
                else -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Ruler on Canvas")
                        Switch(checked = rulerState.visible, onCheckedChange = { v -> onUpdateRuler { it.copy(visible = v) } })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Snap Strokes to Ruler Edge")
                        Switch(checked = rulerState.snapEnabled, onCheckedChange = { s -> onUpdateRuler { it.copy(snapEnabled = s) } })
                    }
                    Text("Angle: ${rulerState.angleDeg.toInt()}°")
                    Slider(
                        value = rulerState.angleDeg,
                        onValueChange = { a -> onUpdateRuler { it.copy(angleDeg = a) } },
                        valueRange = -90f..90f
                    )
                    Text("Length Scale: ${(rulerState.scaleCm * 100).toInt()}%")
                    Slider(
                        value = rulerState.scaleCm,
                        onValueChange = { sc -> onUpdateRuler { it.copy(scaleCm = sc) } },
                        valueRange = 0.6f..1.5f
                    )
                }
            }
        }
    }
}

@Composable
fun HelpGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepNavySurface,
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCBD5E1),
        title = { Text("Whiteboard Quick Guide", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("• Draw freely with Pen, Pencil, Marker, Highlighter, Brush or Calligraphy.")
                Text("• Use 2 fingers anytime to pinch-zoom and pan around the board.")
                Text("• Enable Smart Draw to convert rough hand shapes into crisp geometry.")
                Text("• Tap Text, Formula, Table, or Science diagrams to insert & edit objects.")
                Text("• Tap Customize to choose up to 10 favorite shortcut tools on your bar.")
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Got it") }
        }
    )
}
