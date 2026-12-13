package com.example.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PenType(val displayName: String) {
    PEN("Pen"),
    PENCIL("Pencil"),
    MARKER("Marker"),
    HIGHLIGHTER("Highlighter"),
    BRUSH("Brush"),
    CALLIGRAPHY("Calligraphy")
}

@Serializable
enum class BoardBackgroundType(val displayName: String, val defaultHex: String) {
    WHITE("White", "#FFFFFF"),
    BLACK("Black", "#121212"),
    LIGHT_GREY("Light Grey", "#E5E7EB"),
    DARK_GREY("Dark Grey", "#2B303A"),
    CREAM("Cream", "#FDF6E3"),
    CUSTOM("Custom", "#FFFFFF"),
    GRID("Grid Paper", "#FFFFFF"),
    DOTTED("Dotted Paper", "#FFFFFF"),
    RULED("Ruled Paper", "#FFFFFF"),
    GRAPH("Graph Paper", "#F8FAFC"),
    ISOMETRIC("Isometric Grid", "#FFFFFF")
}

@Serializable
enum class ShapeKind(val displayName: String) {
    CIRCLE("Circle"),
    RECTANGLE("Rectangle"),
    ROUNDED_RECT("Rounded"),
    TRIANGLE("Triangle"),
    SQUARE("Square"),
    PENTAGON("Pentagon"),
    HEXAGON("Hexagon"),
    STAR("Star"),
    ARROW("Arrow"),
    DOUBLE_ARROW("Double Arrow"),
    LINE("Line"),
    CURVED_LINE("Curved Line"),
    SPEECH_BUBBLE("Speech Bubble"),
    CLOUD("Cloud"),
    BRACKET("Bracket"),
    COORDINATE_AXES("Axes")
}

@Serializable
enum class TextAlignMode { LEFT, CENTER, RIGHT }

@Serializable
enum class EditorTool(val id: String, val label: String) {
    PEN("pen", "Pen"),
    SMART_DRAW("smart_draw", "Smart Draw"),
    SHAPES("shapes", "Shapes"),
    ERASER("eraser", "Eraser"),
    BOARD_COLOR("board_color", "Board Color"),
    TEXT("text", "Text"),
    FORMULA("formula", "Formula"),
    TABLE("table", "Table"),
    LAYERS("layers", "Layers"),
    IMAGE("image", "Image"),
    WEB_IMAGE("web_image", "Web Image"),
    CAMERA("camera", "Camera"),
    OCR_SCANNER("ocr_scanner", "OCR Scanner"),
    STICKERS("stickers", "Stickers"),
    SCIENCE("science", "Science"),
    LASER("laser", "Laser"),
    RULER("ruler", "Ruler"),
    LASSO("lasso", "Lasso"),
    HAND_PAN("hand_pan", "Hand / Pan"),
    CUSTOMIZE("customize", "Customize"),
    HELP("help", "Help");

    companion object {
        val defaultShortcuts: List<EditorTool> = listOf(
            PEN, SMART_DRAW, SHAPES, ERASER, TEXT, FORMULA, TABLE, LAYERS
        )

        val customizableTools: List<EditorTool> = entries.filter { it != PEN }

        fun fromId(id: String): EditorTool? = entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val tilt: Float = 0f,
    val timestamp: Long = 0L
)

@Serializable
data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val layerId: String = "layer_1",
    val penType: PenType = PenType.PEN,
    val colorHex: String = "#1E88E5",
    val width: Float = 6f,
    val opacity: Float = 1f,
    val points: List<StrokePoint> = emptyList(),
    val eraserStroke: Boolean = false
)

@Serializable
data class BoardLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Layer 1",
    val visible: Boolean = true,
    val locked: Boolean = false,
    val order: Int = 0
)

@Serializable
data class TableCellMerge(
    val row: Int,
    val col: Int,
    val rowSpan: Int = 1,
    val colSpan: Int = 1
)

@Serializable
sealed interface CanvasObject {
    val id: String
    val layerId: String
    val x: Float
    val y: Float
    val width: Float
    val height: Float
    val rotation: Float
    val opacity: Float
    val locked: Boolean
    val flipH: Boolean
    val flipV: Boolean

    fun movedBy(dx: Float, dy: Float): CanvasObject
    fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float): CanvasObject
    fun rotatedTo(newRotation: Float): CanvasObject
    fun duplicated(newId: String = UUID.randomUUID().toString()): CanvasObject
    fun toggledLock(): CanvasObject
    fun flipped(horizontal: Boolean): CanvasObject
}

@Serializable
data class ShapeObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 180f,
    override val y: Float = 220f,
    override val width: Float = 220f,
    override val height: Float = 180f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val kind: ShapeKind = ShapeKind.RECTANGLE,
    val strokeColorHex: String = "#1E88E5",
    val fillColorHex: String? = null,
    val strokeWidth: Float = 5f
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float) =
        copy(x = newX, y = newY, width = newWidth.coerceAtLeast(36f), height = newHeight.coerceAtLeast(36f))
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class TextObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 140f,
    override val y: Float = 200f,
    override val width: Float = 360f,
    override val height: Float = 120f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val text: String = "Double tap to edit",
    val fontFamily: String = "Poppins",
    val fontSizeSp: Float = 26f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: TextAlignMode = TextAlignMode.LEFT,
    val textColorHex: String = "#111827",
    val backgroundColorHex: String? = null
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float) =
        copy(x = newX, y = newY, width = newWidth.coerceAtLeast(80f), height = newHeight.coerceAtLeast(48f))
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class FormulaObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 140f,
    override val y: Float = 220f,
    override val width: Float = 420f,
    override val height: Float = 130f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val expression: String = "x = (-b ± √(b^2 - 4ac)) / (2a)",
    val textColorHex: String = "#1E3A8A",
    val backgroundColorHex: String? = "#EFF6FF"
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float) =
        copy(x = newX, y = newY, width = newWidth.coerceAtLeast(120f), height = newHeight.coerceAtLeast(60f))
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class TableObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 100f,
    override val y: Float = 180f,
    override val width: Float = 520f,
    override val height: Float = 260f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val rows: Int = 4,
    val columns: Int = 3,
    val cells: List<List<String>> = listOf(
        listOf("Subject", "Marks", "Grade"),
        listOf("Maths", "95", "A+"),
        listOf("Science", "88", "A"),
        listOf("English", "90", "A+")
    ),
    val cellColors: Map<String, String> = mapOf(
        "0,0" to "#F3E8FF", "0,1" to "#F3E8FF", "0,2" to "#F3E8FF"
    ),
    val merges: List<TableCellMerge> = emptyList(),
    val borderColorHex: String = "#3B82F6",
    val borderWidth: Float = 2.5f,
    val textAlign: TextAlignMode = TextAlignMode.CENTER,
    val columnWeights: List<Float> = listOf(1f, 1f, 1f),
    val rowWeights: List<Float> = listOf(1f, 1f, 1f, 1f)
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float) =
        copy(x = newX, y = newY, width = newWidth.coerceAtLeast(180f), height = newHeight.coerceAtLeast(120f))
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class ImageObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 140f,
    override val y: Float = 180f,
    override val width: Float = 360f,
    override val height: Float = 260f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val filePath: String = "",
    val attribution: String? = null,
    val lockAspectRatio: Boolean = true
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float): CanvasObject {
        val safeW = newWidth.coerceAtLeast(64f)
        val safeH = if (lockAspectRatio && width > 0f && height > 0f) {
            (safeW * (height / width)).coerceAtLeast(64f)
        } else {
            newHeight.coerceAtLeast(64f)
        }
        return copy(x = newX, y = newY, width = safeW, height = safeH)
    }
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class ScienceDiagramObject(
    override val id: String = UUID.randomUUID().toString(),
    override val layerId: String = "layer_1",
    override val x: Float = 150f,
    override val y: Float = 180f,
    override val width: Float = 280f,
    override val height: Float = 240f,
    override val rotation: Float = 0f,
    override val opacity: Float = 1f,
    override val locked: Boolean = false,
    override val flipH: Boolean = false,
    override val flipV: Boolean = false,
    val diagramKey: String = "plant_cell",
    val category: String = "Biology",
    val title: String = "Plant Cell",
    val accentHex: String = "#10B981"
) : CanvasObject {
    override fun movedBy(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    override fun resizedTo(newX: Float, newY: Float, newWidth: Float, newHeight: Float) =
        copy(x = newX, y = newY, width = newWidth.coerceAtLeast(72f), height = newHeight.coerceAtLeast(72f))
    override fun rotatedTo(newRotation: Float) = copy(rotation = newRotation)
    override fun duplicated(newId: String) = copy(id = newId, x = x + 32f, y = y + 32f)
    override fun toggledLock() = copy(locked = !locked)
    override fun flipped(horizontal: Boolean) = if (horizontal) copy(flipH = !flipH) else copy(flipV = !flipV)
}

@Serializable
data class BoardPage(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Page 1",
    val backgroundType: BoardBackgroundType = BoardBackgroundType.WHITE,
    val backgroundColorHex: String = "#FFFFFF",
    val layers: List<BoardLayer> = listOf(
        BoardLayer(id = "layer_bg", name = "Background", visible = true, locked = true, order = 0),
        BoardLayer(id = "layer_1", name = "Drawing Layer", visible = true, locked = false, order = 1)
    ),
    val activeLayerId: String = "layer_1",
    val strokes: List<DrawStroke> = emptyList(),
    val objects: List<CanvasObject> = emptyList()
)

@Serializable
data class BoardDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Board",
    val pages: List<BoardPage> = listOf(BoardPage()),
    val currentPageIndex: Int = 0,
    val favorite: Boolean = false,
    val cloudSynced: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class AppThemeMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System Default");

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)"),
    BENGALI("bn", "বাংলা (Bengali)"),
    URDU("ur", "اردو (Urdu)"),
    TAMIL("ta", "தமிழ் (Tamil)"),
    TELUGU("te", "తెలుగు (Telugu)"),
    MARATHI("mr", "मराठी (Marathi)"),
    GUJARATI("gu", "ગુજરાતી (Gujarati)");

    companion object {
        fun fromCode(code: String) = entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}
