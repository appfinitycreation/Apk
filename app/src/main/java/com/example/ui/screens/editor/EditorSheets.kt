package com.example.ui.screens.editor

import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.export.BoardRenderer
import com.example.domain.model.FormulaObject
import com.example.domain.model.PenType
import com.example.domain.model.ShapeKind
import com.example.domain.model.TableCellMerge
import com.example.domain.model.TableObject
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextObject
import com.example.engine.FormulaEngine
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.PenConfig
import kotlin.math.sin

val PRESET_PALETTE = listOf(
    "#EF4444", "#F97316", "#FACC15", "#22C55E", "#1E88E5", "#8B5CF6", "#EC4899",
    "#0F172A", "#FFFFFF", "#64748B", "#06B6D4", "#84CC16", "#C084FC", "#92400E"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PenSettingsSheet(
    penConfig: PenConfig,
    onUpdatePen: ((PenConfig) -> PenConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var hexInput by remember(penConfig.colorHex) { mutableStateOf(penConfig.colorHex) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Pen Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            // Pen Types row
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PenType.entries.forEach { type ->
                    val selected = penConfig.penType == type
                    Surface(
                        onClick = { onUpdatePen { it.copy(penType = type) } },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ElectricBlue else DeepNavyCard,
                        modifier = Modifier.testTag("pen_type_${type.name.lowercase()}")
                    ) {
                        Text(
                            type.displayName,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            // Live Stroke Preview
            Text("Stroke Preview", fontSize = 12.sp, color = TextSecondaryDark)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DeepNavyCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(68.dp)) {
                    val col = Color(BoardRenderer.parseColorSafe(penConfig.colorHex, android.graphics.Color.CYAN))
                        .copy(alpha = if (penConfig.penType == PenType.HIGHLIGHTER) minOf(penConfig.opacity, 0.45f) else penConfig.opacity)
                    val path = Path().apply {
                        val startX = 48f
                        val endX = size.width - 48f
                        val midY = size.height / 2f
                        moveTo(startX, midY)
                        val steps = 36
                        for (i in 1..steps) {
                            val t = i / steps.toFloat()
                            val px = startX + (endX - startX) * t
                            val py = midY + sin(t * Math.PI * 2.5).toFloat() * (size.height * 0.24f)
                            lineTo(px, py)
                        }
                    }
                    drawPath(
                        path = path,
                        color = col,
                        style = Stroke(width = (penConfig.width * 1.4f).coerceIn(2f, 38f), cap = StrokeCap.Round)
                    )
                }
            }

            // Color Grid
            Text("Color", fontSize = 12.sp, color = TextSecondaryDark)
            PRESET_PALETTE.chunked(7).forEach { rowColors ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    rowColors.forEach { hex ->
                        val isSelected = penConfig.colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(BoardRenderer.parseColorSafe(hex)))
                                .border(if (isSelected) 3.dp else 1.dp, if (isSelected) Color.White else DeepNavyBorder, CircleShape)
                                .clickable {
                                    hexInput = hex
                                    onUpdatePen { it.copy(colorHex = hex) }
                                }
                                .testTag("pen_color_${hex.drop(1)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = if (hex == "#FFFFFF" || hex == "#FACC15") Color.Black else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Thickness & Opacity
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Thickness", fontSize = 13.sp)
                    Text("${penConfig.width.toInt()} px", fontSize = 13.sp, color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = penConfig.width,
                    onValueChange = { w -> onUpdatePen { it.copy(width = w) } },
                    valueRange = 2f..42f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ElectricBlue)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", fontSize = 13.sp)
                    Text("${(penConfig.opacity * 100).toInt()}%", fontSize = 13.sp, color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = penConfig.opacity,
                    onValueChange = { o -> onUpdatePen { it.copy(opacity = o) } },
                    valueRange = 0.1f..1f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ElectricBlue)
                )
            }

            // Recent Colors + HEX input
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recent Colors", fontSize = 12.sp, color = TextSecondaryDark)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        penConfig.recentColors.take(5).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(BoardRenderer.parseColorSafe(hex)))
                                    .border(1.dp, DeepNavyBorder, CircleShape)
                                    .clickable {
                                        hexInput = hex
                                        onUpdatePen { it.copy(colorHex = hex) }
                                    }
                            )
                        }
                    }
                }
                Row(modifier = Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it.take(9) },
                        label = { Text("HEX") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val clean = if (hexInput.startsWith("#")) hexInput else "#$hexInput"
                            runCatching { android.graphics.Color.parseColor(clean) }.onSuccess {
                                onUpdatePen { c -> c.copy(colorHex = clean.uppercase()) }
                            }
                        },
                        modifier = Modifier.testTag("apply_hex_color_btn")
                    ) { Text("Set", fontSize = 12.sp) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartDrawAndShapesSheet(
    initialTab: Int,
    smartDrawEnabled: Boolean,
    onToggleSmartDraw: (Boolean) -> Unit,
    onInsertShape: (ShapeKind) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Smart Draw") }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("Shapes") }
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DeepNavyCard,
                modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Shape Recognition", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("Convert rough hand-drawn circles, lines, arrows, triangles & rectangles", fontSize = 12.sp, color = TextSecondaryDark)
                    }
                    Switch(
                        checked = smartDrawEnabled,
                        onCheckedChange = onToggleSmartDraw,
                        modifier = Modifier.testTag("smart_draw_toggle")
                    )
                }
            }

            Text("Shape Library", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            ShapeKind.entries.chunked(4).forEach { rowShapes ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowShapes.forEach { kind ->
                        Surface(
                            onClick = {
                                onInsertShape(kind)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = DeepNavyCard,
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, DeepNavyBorder, RoundedCornerShape(12.dp))
                                .testTag("shape_btn_${kind.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(shapeGlyph(kind), fontSize = 20.sp, color = ElectricBlue)
                                Spacer(Modifier.height(4.dp))
                                Text(kind.displayName, fontSize = 11.sp, color = Color.White, maxLines = 1)
                            }
                        }
                    }
                    repeat(4 - rowShapes.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun shapeGlyph(kind: ShapeKind): String = when (kind) {
    ShapeKind.CIRCLE -> "◯"
    ShapeKind.RECTANGLE -> "▭"
    ShapeKind.ROUNDED_RECT -> "▢"
    ShapeKind.TRIANGLE -> "△"
    ShapeKind.SQUARE -> "□"
    ShapeKind.PENTAGON -> "⬠"
    ShapeKind.HEXAGON -> "⬡"
    ShapeKind.STAR -> "☆"
    ShapeKind.ARROW -> "→"
    ShapeKind.DOUBLE_ARROW -> "↔"
    ShapeKind.LINE -> "╱"
    ShapeKind.CURVED_LINE -> "∿"
    ShapeKind.SPEECH_BUBBLE -> "💬"
    ShapeKind.CLOUD -> "☁"
    ShapeKind.BRACKET -> "{"
    ShapeKind.COORDINATE_AXES -> "┼"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextAndFormulaSheet(
    initialTab: Int,
    editingText: TextObject?,
    editingFormula: FormulaObject?,
    onSaveText: (TextObject) -> Unit,
    onSaveFormula: (FormulaObject) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(if (editingFormula != null) 1 else initialTab) }

    // Text states
    var textValue by remember { mutableStateOf(editingText?.text ?: "") }
    var fontFamily by remember { mutableStateOf(editingText?.fontFamily ?: "Poppins") }
    var fontSizeSp by remember { mutableFloatStateOf(editingText?.fontSizeSp ?: 28f) }
    var bold by remember { mutableStateOf(editingText?.bold ?: false) }
    var italic by remember { mutableStateOf(editingText?.italic ?: false) }
    var underline by remember { mutableStateOf(editingText?.underline ?: false) }
    var align by remember { mutableStateOf(editingText?.align ?: TextAlignMode.LEFT) }
    var textColorHex by remember { mutableStateOf(editingText?.textColorHex ?: "#0F172A") }
    var bgColorHex by remember { mutableStateOf(editingText?.backgroundColorHex) }

    // Formula states
    var expr by remember { mutableStateOf(editingFormula?.expression ?: "x = (-b ± √(b^2 - 4ac)) / (2a)") }
    var formulaTab by remember { mutableIntStateOf(0) }

    val formulaCategories = listOf(
        "Basic" to listOf("frac(a, b)", "x^2", "x_n", "√(x)", "±", "≠", "≤", "≥", "≈"),
        "Calculus" to listOf("∫", "∑", "lim", "dx", "dy/dx", "∞", "∂", "∆"),
        "Greek/Trig" to listOf("π", "θ", "α", "β", "γ", "sin(θ)", "cos(θ)", "tan(θ)", "∠", "°")
    )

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Text Editor") })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Formula") })
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            if (tab == 0) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    label = { Text("Enter whiteboard text (English, हिन्दी, etc.)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("text_editor_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Poppins", "Serif", "Monospace").forEach { fam ->
                            FilterChip(selected = fontFamily == fam, onClick = { fontFamily = fam }, label = { Text(fam, fontSize = 11.sp) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(14f) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease Size", tint = Color.White)
                        }
                        Text("${fontSizeSp.toInt()}", fontWeight = FontWeight.Bold)
                        IconButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(72f) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase Size", tint = Color.White)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = bold, onClick = { bold = !bold }, label = { Icon(Icons.Rounded.FormatBold, contentDescription = "Bold") })
                    FilterChip(selected = italic, onClick = { italic = !italic }, label = { Icon(Icons.Rounded.FormatItalic, contentDescription = "Italic") })
                    FilterChip(selected = underline, onClick = { underline = !underline }, label = { Icon(Icons.Rounded.FormatUnderlined, contentDescription = "Underline") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = align == TextAlignMode.LEFT, onClick = { align = TextAlignMode.LEFT }, label = { Icon(Icons.Rounded.FormatAlignLeft, contentDescription = "Left") })
                    FilterChip(selected = align == TextAlignMode.CENTER, onClick = { align = TextAlignMode.CENTER }, label = { Icon(Icons.Rounded.FormatAlignCenter, contentDescription = "Center") })
                    FilterChip(selected = align == TextAlignMode.RIGHT, onClick = { align = TextAlignMode.RIGHT }, label = { Icon(Icons.Rounded.FormatAlignRight, contentDescription = "Right") })
                }

                Text("Text Color", fontSize = 12.sp, color = TextSecondaryDark)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("#0F172A", "#FFFFFF", "#EF4444", "#1E88E5", "#22C55E", "#8B5CF6", "#F97316").forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(BoardRenderer.parseColorSafe(hex)))
                                .border(if (textColorHex == hex) 3.dp else 1.dp, if (textColorHex == hex) ElectricBlue else DeepNavyBorder, CircleShape)
                                .clickable { textColorHex = hex }
                        )
                    }
                }

                Text("Highlight Background", fontSize = 12.sp, color = TextSecondaryDark)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(DeepNavyCard)
                            .border(if (bgColorHex == null) 3.dp else 1.dp, if (bgColorHex == null) ElectricBlue else DeepNavyBorder, CircleShape)
                            .clickable { bgColorHex = null },
                        contentAlignment = Alignment.Center
                    ) { Text("Ø", fontSize = 12.sp, color = TextSecondaryDark) }

                    listOf("#FEF08A", "#FBCFE8", "#BAE6FD", "#BBF7D0").forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(BoardRenderer.parseColorSafe(hex)))
                                .border(if (bgColorHex == hex) 3.dp else 1.dp, if (bgColorHex == hex) ElectricBlue else DeepNavyBorder, CircleShape)
                                .clickable { bgColorHex = hex }
                        )
                    }
                }

                Button(
                    onClick = {
                        val obj = (editingText ?: TextObject()).copy(
                            text = textValue.ifBlank { "Sample Text" },
                            fontFamily = fontFamily,
                            fontSizeSp = fontSizeSp,
                            bold = bold,
                            italic = italic,
                            underline = underline,
                            align = align,
                            textColorHex = textColorHex,
                            backgroundColorHex = bgColorHex
                        )
                        onSaveText(obj)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("insert_text_button")
                ) {
                    Text(if (editingText == null) "Insert Text to Board" else "Update Text")
                }
            } else {
                // Visual Formula Preview
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth().height(92.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                        drawIntoCanvas { canvas ->
                            FormulaEngine.renderCentered(
                                canvas = canvas.nativeCanvas,
                                expression = expr,
                                rectLeft = 0f,
                                rectTop = 0f,
                                rectWidth = size.width,
                                rectHeight = size.height,
                                textColor = android.graphics.Color.parseColor("#1E3A8A"),
                                bgColor = null
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = expr,
                    onValueChange = { expr = it },
                    label = { Text("Formula Expression (e.g. a/b, √(x^2+y^2), ∑)") },
                    modifier = Modifier.fillMaxWidth().testTag("formula_expression_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    formulaCategories.forEachIndexed { idx, (label, _) ->
                        FilterChip(selected = formulaTab == idx, onClick = { formulaTab = idx }, label = { Text(label, fontSize = 11.sp) })
                    }
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    formulaCategories[formulaTab].second.forEach { sym ->
                        OutlinedButton(onClick = { expr += sym }) {
                            Text(sym, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Quadratic" to "x = (-b ± √(b^2 - 4ac)) / (2a)",
                        "Pythagoras" to "a^2 + b^2 = c^2",
                        "Integral" to "∫ x^2 dx = x^3 / 3 + C"
                    ).forEach { (lbl, preset) ->
                        FilterChip(selected = false, onClick = { expr = preset }, label = { Text(lbl, fontSize = 11.sp) })
                    }
                }

                Button(
                    onClick = {
                        val obj = (editingFormula ?: FormulaObject()).copy(expression = expr.ifBlank { "E = mc^2" })
                        onSaveFormula(obj)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("insert_formula_button")
                ) {
                    Text(if (editingFormula == null) "Insert Formula to Board" else "Update Formula")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableEditorSheet(
    editingTable: TableObject?,
    onSaveTable: (TableObject) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableIntStateOf(editingTable?.rows ?: 4) }
    var cols by remember { mutableIntStateOf(editingTable?.columns ?: 3) }
    val cellValues = remember {
        mutableStateMapOf<Pair<Int, Int>, String>().apply {
            val base = editingTable ?: TableObject()
            for (r in 0 until base.rows) {
                for (c in 0 until base.columns) {
                    put(r to c, base.cells.getOrNull(r)?.getOrNull(c).orEmpty())
                }
            }
        }
    }
    val cellColors = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(editingTable?.cellColors ?: mapOf("0,0" to "#F3E8FF", "0,1" to "#F3E8FF", "0,2" to "#F3E8FF"))
        }
    }
    var merges by remember { mutableStateOf(editingTable?.merges ?: emptyList()) }
    var borderWidth by remember { mutableFloatStateOf(editingTable?.borderWidth ?: 2.5f) }
    var borderColorHex by remember { mutableStateOf(editingTable?.borderColorHex ?: "#3B82F6") }
    var textAlign by remember { mutableStateOf(editingTable?.textAlign ?: TextAlignMode.CENTER) }
    var selectedCell by remember { mutableStateOf(0 to 0) }
    var cellTextField by remember { mutableStateOf(cellValues[0 to 0].orEmpty()) }

    fun selectCell(r: Int, c: Int) {
        selectedCell = r to c
        cellTextField = cellValues[r to c].orEmpty()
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
                Text("Table Creator", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            // Rows & Columns controls
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rows: ", fontSize = 13.sp)
                    IconButton(onClick = { if (rows > 1) rows-- }) { Icon(Icons.Rounded.Remove, contentDescription = "Delete Row", tint = Color.White) }
                    Text("$rows", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { if (rows < 10) rows++ }) { Icon(Icons.Rounded.Add, contentDescription = "Add Row", tint = Color.White) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cols: ", fontSize = 13.sp)
                    IconButton(onClick = { if (cols > 1) cols-- }) { Icon(Icons.Rounded.Remove, contentDescription = "Delete Column", tint = Color.White) }
                    Text("$cols", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { if (cols < 8) cols++ }) { Icon(Icons.Rounded.Add, contentDescription = "Add Column", tint = Color.White) }
                }
            }

            // Interactive mini-grid preview for selecting & editing cells
            Column(modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(10.dp)).padding(6.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0 until cols) {
                            val isSel = selectedCell == (r to c)
                            val bg = cellColors["$r,$c"]?.let { Color(BoardRenderer.parseColorSafe(it)) } ?: Color.White
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .background(bg)
                                    .border(if (isSel) 2.5.dp else 0.8.dp, if (isSel) ElectricBlue else Color(0xFF94A3B8))
                                    .clickable { selectCell(r, c) }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    cellValues[r to c].orEmpty().ifBlank { "-" },
                                    color = Color(0xFF0F172A),
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = cellTextField,
                onValueChange = {
                    cellTextField = it
                    cellValues[selectedCell] = it
                },
                label = { Text("Cell (${selectedCell.first + 1}, ${selectedCell.second + 1}) Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("table_cell_input")
            )

            // Merge, Split, Cell Color, Border, Alignment
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val (r, c) = selectedCell
                    if (c + 1 < cols) {
                        merges = merges + TableCellMerge(r, c, 1, 2)
                    }
                }) { Text("Merge Right", fontSize = 11.sp, color = Color.White) }
                OutlinedButton(onClick = {
                    merges = merges.filterNot { it.row == selectedCell.first && it.col == selectedCell.second }
                }) { Text("Split Cell", fontSize = 11.sp, color = Color.White) }
                listOf("#FFFFFF", "#F3E8FF", "#BBF7D0", "#FEF08A", "#BAE6FD").forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(BoardRenderer.parseColorSafe(hex)))
                            .border(1.dp, Color.White, CircleShape)
                            .clickable { cellColors["${selectedCell.first},${selectedCell.second}"] = hex }
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = textAlign == TextAlignMode.LEFT, onClick = { textAlign = TextAlignMode.LEFT }, label = { Icon(Icons.Rounded.FormatAlignLeft, contentDescription = "Left") })
                    FilterChip(selected = textAlign == TextAlignMode.CENTER, onClick = { textAlign = TextAlignMode.CENTER }, label = { Icon(Icons.Rounded.FormatAlignCenter, contentDescription = "Center") })
                    FilterChip(selected = textAlign == TextAlignMode.RIGHT, onClick = { textAlign = TextAlignMode.RIGHT }, label = { Icon(Icons.Rounded.FormatAlignRight, contentDescription = "Right") })
                }
                Text("Border: ${borderWidth.toInt()}px", fontSize = 12.sp)
            }
            Slider(
                value = borderWidth,
                onValueChange = { borderWidth = it },
                valueRange = 1f..8f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ElectricBlue)
            )

            Button(
                onClick = {
                    val grid = (0 until rows).map { r ->
                        (0 until cols).map { c -> cellValues[r to c].orEmpty() }
                    }
                    val tbl = (editingTable ?: TableObject()).copy(
                        rows = rows,
                        columns = cols,
                        cells = grid,
                        cellColors = cellColors.toMap(),
                        merges = merges,
                        borderWidth = borderWidth,
                        borderColorHex = borderColorHex,
                        textAlign = textAlign,
                        rowWeights = List(rows) { 1f },
                        columnWeights = List(cols) { 1f }
                    )
                    onSaveTable(tbl)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().testTag("insert_table_button")
            ) {
                Text(if (editingTable == null) "Insert Table to Board" else "Update Table")
            }
        }
    }
}
