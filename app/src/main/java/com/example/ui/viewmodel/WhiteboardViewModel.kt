package com.example.ui.viewmodel

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.export.BoardRenderer
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.FirestoreBoardRepository
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardLayer
import com.example.domain.model.BoardPage
import com.example.domain.model.CanvasObject
import com.example.domain.model.DrawStroke
import com.example.domain.model.EditorTool
import com.example.domain.model.FormulaObject
import com.example.domain.model.ImageObject
import com.example.domain.model.PenType
import com.example.domain.model.ScienceDiagramObject
import com.example.domain.model.ShapeKind
import com.example.domain.model.ShapeObject
import com.example.domain.model.StrokePoint
import com.example.domain.model.TableObject
import com.example.domain.model.TextObject
import com.example.engine.RecognizedShapeResult
import com.example.engine.ScienceCatalogItem
import com.example.engine.SmartShapeRecognizer
import com.example.engine.StrokeTransformEngine
import com.example.engine.UndoRedoManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class EraserMode { STROKE, OBJECT }
enum class SaveStatus { SAVED, SAVING, UNSAVED }

data class PenConfig(
    val penType: PenType = PenType.PEN,
    val colorHex: String = "#1E88E5",
    val width: Float = 6f,
    val opacity: Float = 1f,
    val recentColors: List<String> = listOf("#1E88E5", "#EF4444", "#22C55E", "#8B5CF6", "#FACC15")
)

data class RulerState(
    val visible: Boolean = false,
    val centerX: Float = 540f,
    val centerY: Float = 720f,
    val angleDeg: Float = -12f,
    val scaleCm: Float = 1f,
    val snapEnabled: Boolean = true
)

data class LaserConfig(
    val colorHex: String = "#EF4444",
    val size: Float = 14f
)

data class SmartDrawPrompt(
    val sourceStrokeId: String,
    val recognized: RecognizedShapeResult
)

data class WhiteboardUiState(
    val board: BoardDocument = BoardDocument(),
    val activeTool: EditorTool = EditorTool.PEN,
    val penConfig: PenConfig = PenConfig(),
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserSize: Float = 26f,
    val smartDrawEnabled: Boolean = true,
    val smartDrawPrompt: SmartDrawPrompt? = null,
    val selectedObjectIds: Set<String> = emptySet(),
    val selectedStrokeIds: Set<String> = emptySet(),
    val clipboardObjects: List<CanvasObject> = emptyList(),
    val rulerState: RulerState = RulerState(),
    val laserConfig: LaserConfig = LaserConfig(),
    val zoom: Float = 1f,
    val panOffset: Offset = Offset.Zero,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val toolbarCollapsed: Boolean = false,
    val readOnlyMode: Boolean = false
) {
    val currentPage: BoardPage
        get() = board.pages.getOrElse(board.currentPageIndex) {
            board.pages.firstOrNull() ?: BoardPage()
        }
}

class WhiteboardViewModel(
    private val context: Context,
    private val localRepo: LocalBoardRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val cloudRepo: FirestoreBoardRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(WhiteboardUiState())
    val uiState: StateFlow<WhiteboardUiState> = _uiState.asStateFlow()

    private val undoRedo = UndoRedoManager(50)
    private var autosaveJob: Job? = null
    private var autosaveEnabled = true
    private var autosaveDelayMs = 1500L

    var onCollaborationEvent: ((eventType: String, pageIndex: Int, payloadJson: String) -> Unit)? = null

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                autosaveEnabled = prefs.autosaveEnabled
                autosaveDelayMs = (prefs.autosaveIntervalSec.coerceIn(3, 60) * 1000L).coerceAtMost(4000L)
                val current = _uiState.value
                _uiState.value = current.copy(
                    penConfig = current.penConfig.copy(
                        penType = prefs.defaultPenType,
                        colorHex = prefs.defaultPenColorHex,
                        width = prefs.defaultPenSize
                    ),
                    smartDrawEnabled = prefs.smartDrawEnabled
                )
            }
        }
    }

    fun loadBoard(boardId: String) {
        viewModelScope.launch {
            val loaded = localRepo.loadBoard(boardId)
            val prefs = prefsRepo.preferences.first()
            val board = if (loaded != null) {
                loaded
            } else {
                val existingCount = localRepo.allBoards.first().size
                localRepo.createNewBoard(
                    title = "Untitled Board",
                    backgroundType = prefs.defaultBoardType,
                    backgroundColorHex = prefs.defaultBoardColorHex
                ).also {
                    prefsRepo.recordWhiteboardCreated(existingCount)
                }
            }
            undoRedo.clearAll()
            _uiState.value = _uiState.value.copy(
                board = board,
                selectedObjectIds = emptySet(),
                selectedStrokeIds = emptySet(),
                smartDrawPrompt = null,
                zoom = 1f,
                panOffset = Offset.Zero,
                canUndo = false,
                canRedo = false,
                saveStatus = SaveStatus.SAVED,
                readOnlyMode = false
            )
        }
    }

    fun loadCollaborativeBoard(board: BoardDocument, readOnly: Boolean) {
        undoRedo.clearAll()
        _uiState.value = _uiState.value.copy(
            board = board,
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            smartDrawPrompt = null,
            readOnlyMode = readOnly,
            saveStatus = SaveStatus.SAVED
        )
    }

    fun setReadOnlyMode(readOnly: Boolean) {
        _uiState.value = _uiState.value.copy(readOnlyMode = readOnly)
    }

    fun selectTool(tool: EditorTool) {
        val clearSelection = tool == EditorTool.ERASER || tool == EditorTool.LASER
        _uiState.value = _uiState.value.copy(
            activeTool = tool,
            selectedObjectIds = if (clearSelection) emptySet() else _uiState.value.selectedObjectIds,
            selectedStrokeIds = if (clearSelection) emptySet() else _uiState.value.selectedStrokeIds
        )
    }

    fun toggleToolbarCollapsed() {
        _uiState.value = _uiState.value.copy(toolbarCollapsed = !_uiState.value.toolbarCollapsed)
    }

    fun updatePenConfig(transform: (PenConfig) -> PenConfig) {
        val updated = transform(_uiState.value.penConfig)
        val recent = if (updated.colorHex != _uiState.value.penConfig.colorHex) {
            (listOf(updated.colorHex) + updated.recentColors).distinct().take(6)
        } else {
            updated.recentColors
        }
        _uiState.value = _uiState.value.copy(penConfig = updated.copy(recentColors = recent))
    }

    fun setEraserMode(mode: EraserMode) {
        _uiState.value = _uiState.value.copy(eraserMode = mode)
    }

    fun setEraserSize(size: Float) {
        _uiState.value = _uiState.value.copy(eraserSize = size.coerceIn(8f, 90f))
    }

    fun setSmartDrawEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(smartDrawEnabled = enabled)
        viewModelScope.launch { prefsRepo.setSmartDrawEnabled(enabled) }
    }

    fun toggleRuler() {
        val current = _uiState.value.rulerState
        _uiState.value = _uiState.value.copy(rulerState = current.copy(visible = !current.visible))
    }

    fun updateRuler(transform: (RulerState) -> RulerState) {
        _uiState.value = _uiState.value.copy(rulerState = transform(_uiState.value.rulerState))
    }

    fun updateLaserConfig(transform: (LaserConfig) -> LaserConfig) {
        _uiState.value = _uiState.value.copy(laserConfig = transform(_uiState.value.laserConfig))
    }

    fun updateViewport(zoom: Float, panOffset: Offset) {
        _uiState.value = _uiState.value.copy(
            zoom = zoom.coerceIn(0.35f, 5.0f),
            panOffset = panOffset
        )
    }

    fun resetViewport() {
        _uiState.value = _uiState.value.copy(zoom = 1f, panOffset = Offset.Zero)
    }

    private fun isActiveLayerLocked(): Boolean {
        val page = _uiState.value.currentPage
        return page.layers.firstOrNull { it.id == page.activeLayerId }?.locked == true
    }

    private fun mutateCurrentPage(
        recordUndo: Boolean = true,
        transform: (BoardPage) -> BoardPage
    ) {
        if (_uiState.value.readOnlyMode) return
        val state = _uiState.value
        val idx = state.board.currentPageIndex.coerceIn(0, state.board.pages.lastIndex)
        val currentPage = state.board.pages[idx]
        if (recordUndo) {
            undoRedo.recordBeforeMutation(currentPage)
        }
        val updatedPage = transform(currentPage)
        val newPages = state.board.pages.toMutableList().apply { set(idx, updatedPage) }
        val newBoard = state.board.copy(pages = newPages, updatedAt = System.currentTimeMillis())
        _uiState.value = state.copy(
            board = newBoard,
            canUndo = undoRedo.canUndo(updatedPage.id),
            canRedo = undoRedo.canRedo(updatedPage.id),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun commitStroke(rawPoints: List<StrokePoint>) {
        if (_uiState.value.readOnlyMode || rawPoints.isEmpty() || isActiveLayerLocked()) return
        val state = _uiState.value

        if (state.activeTool == EditorTool.ERASER) {
            applyEraserAt(rawPoints)
            return
        }

        // Straight-line snap assistance when digital ruler is visible
        val points = if (state.rulerState.visible && state.rulerState.snapEnabled && rawPoints.size >= 2) {
            snapPointsToRulerIfNear(rawPoints, state.rulerState)
        } else {
            rawPoints
        }

        val pen = state.penConfig
        val stroke = DrawStroke(
            id = UUID.randomUUID().toString(),
            layerId = state.currentPage.activeLayerId,
            penType = pen.penType,
            colorHex = pen.colorHex,
            width = pen.width,
            opacity = pen.opacity,
            points = points,
            eraserStroke = false
        )

        mutateCurrentPage { page ->
            page.copy(strokes = page.strokes + stroke)
        }

        onCollaborationEvent?.invoke(
            "STROKE_BATCH",
            state.board.currentPageIndex,
            json.encodeToString(stroke)
        )

        if (state.activeTool == EditorTool.SMART_DRAW ||
            (state.activeTool == EditorTool.PEN && state.smartDrawEnabled)
        ) {
            val recognized = SmartShapeRecognizer.recognize(points)
            if (recognized != null && recognized.confidence >= 0.72f) {
                _uiState.value = _uiState.value.copy(
                    smartDrawPrompt = SmartDrawPrompt(stroke.id, recognized)
                )
            } else {
                _uiState.value = _uiState.value.copy(smartDrawPrompt = null)
            }
        }
    }

    private fun snapPointsToRulerIfNear(
        points: List<StrokePoint>,
        ruler: RulerState
    ): List<StrokePoint> {
        val rad = Math.toRadians(ruler.angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val first = points.first()
        val distToLine = kotlin.math.abs((first.x - ruler.centerX) * (-dy) + (first.y - ruler.centerY) * dx)
        if (distToLine > 95f) return points

        val last = points.last()
        val t1 = (first.x - ruler.centerX) * dx + (first.y - ruler.centerY) * dy
        val t2 = (last.x - ruler.centerX) * dx + (last.y - ruler.centerY) * dy
        val p1 = first.copy(x = ruler.centerX + dx * t1, y = ruler.centerY + dy * t1)
        val p2 = last.copy(x = ruler.centerX + dx * t2, y = ruler.centerY + dy * t2)
        return listOf(p1, p2)
    }

    fun acceptSmartShape() {
        val prompt = _uiState.value.smartDrawPrompt ?: return
        val pen = _uiState.value.penConfig
        val shape = ShapeObject(
            layerId = _uiState.value.currentPage.activeLayerId,
            x = prompt.recognized.x,
            y = prompt.recognized.y,
            width = prompt.recognized.width,
            height = prompt.recognized.height,
            kind = prompt.recognized.kind,
            strokeColorHex = pen.colorHex,
            strokeWidth = pen.width
        )
        mutateCurrentPage { page ->
            page.copy(
                strokes = page.strokes.filterNot { it.id == prompt.sourceStrokeId },
                objects = page.objects + shape
            )
        }
        onCollaborationEvent?.invoke(
            "OBJECT_UPSERT",
            _uiState.value.board.currentPageIndex,
            json.encodeToString<CanvasObject>(shape)
        )
        _uiState.value = _uiState.value.copy(
            smartDrawPrompt = null,
            selectedObjectIds = setOf(shape.id)
        )
    }

    fun dismissSmartShape() {
        _uiState.value = _uiState.value.copy(smartDrawPrompt = null)
    }

    private fun applyEraserAt(points: List<StrokePoint>) {
        val radius = _uiState.value.eraserSize
        val mode = _uiState.value.eraserMode
        val page = _uiState.value.currentPage
        val hitStrokes = page.strokes.filter { stroke ->
            stroke.points.any { sp -> points.any { ep -> hypot(sp.x - ep.x, sp.y - ep.y) <= radius } }
        }
        val hitObjects = if (mode == EraserMode.OBJECT) {
            page.objects.filter { obj ->
                !obj.locked && points.any { ep ->
                    ep.x in (obj.x - radius)..(obj.x + obj.width + radius) &&
                        ep.y in (obj.y - radius)..(obj.y + obj.height + radius)
                }
            }
        } else emptyList()

        if (hitStrokes.isEmpty() && hitObjects.isEmpty()) return

        val hitStrokeIds = hitStrokes.map { it.id }.toSet()
        val hitObjIds = hitObjects.map { it.id }.toSet()
        mutateCurrentPage { p ->
            p.copy(
                strokes = p.strokes.filterNot { it.id in hitStrokeIds },
                objects = p.objects.filterNot { it.id in hitObjIds }
            )
        }
        hitObjIds.forEach { id ->
            onCollaborationEvent?.invoke("OBJECT_DELETE", _uiState.value.board.currentPageIndex, id)
        }
    }

    fun addShape(kind: ShapeKind) {
        if (isActiveLayerLocked()) return
        val pen = _uiState.value.penConfig
        val obj = ShapeObject(
            layerId = _uiState.value.currentPage.activeLayerId,
            kind = kind,
            strokeColorHex = pen.colorHex,
            strokeWidth = pen.width.coerceIn(3f, 16f)
        )
        insertObject(obj)
    }

    fun addText(textObj: TextObject) {
        if (isActiveLayerLocked()) return
        insertObject(textObj.copy(layerId = _uiState.value.currentPage.activeLayerId))
    }

    fun addFormula(formulaObj: FormulaObject) {
        if (isActiveLayerLocked()) return
        insertObject(formulaObj.copy(layerId = _uiState.value.currentPage.activeLayerId))
    }

    fun addTable(tableObj: TableObject) {
        if (isActiveLayerLocked()) return
        insertObject(tableObj.copy(layerId = _uiState.value.currentPage.activeLayerId))
    }

    fun addImage(filePath: String, aspectRatio: Float = 1.35f, attribution: String? = null) {
        if (isActiveLayerLocked()) return
        val w = 380f
        val h = (w / aspectRatio.coerceIn(0.4f, 2.5f)).coerceIn(140f, 520f)
        val img = ImageObject(
            layerId = _uiState.value.currentPage.activeLayerId,
            filePath = filePath,
            width = w,
            height = h,
            attribution = attribution
        )
        insertObject(img)
    }

    fun addScienceDiagram(item: ScienceCatalogItem) {
        if (isActiveLayerLocked()) return
        val obj = ScienceDiagramObject(
            layerId = _uiState.value.currentPage.activeLayerId,
            diagramKey = item.key,
            category = item.category,
            title = item.title,
            accentHex = item.accentHex
        )
        insertObject(obj)
    }

    private fun insertObject(obj: CanvasObject) {
        mutateCurrentPage { page ->
            page.copy(objects = page.objects + obj)
        }
        _uiState.value = _uiState.value.copy(selectedObjectIds = setOf(obj.id))
        onCollaborationEvent?.invoke(
            "OBJECT_UPSERT",
            _uiState.value.board.currentPageIndex,
            json.encodeToString<CanvasObject>(obj)
        )
    }

    fun updateObject(updated: CanvasObject, recordUndo: Boolean = true) {
        mutateCurrentPage(recordUndo = recordUndo) { page ->
            page.copy(objects = page.objects.map { if (it.id == updated.id) updated else it })
        }
        onCollaborationEvent?.invoke(
            "OBJECT_UPSERT",
            _uiState.value.board.currentPageIndex,
            json.encodeToString<CanvasObject>(updated)
        )
    }

    fun selectObjectAt(canvasPos: Offset): CanvasObject? {
        val page = _uiState.value.currentPage
        val visibleLayers = page.layers.filter { it.visible }.map { it.id }.toSet()
        val hit = page.objects.lastOrNull { obj ->
            (visibleLayers.isEmpty() || obj.layerId in visibleLayers) &&
                StrokeTransformEngine.hitTestObject(obj, canvasPos.x, canvasPos.y)
        }
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = if (hit != null) setOf(hit.id) else emptySet(),
            selectedStrokeIds = emptySet()
        )
        return hit
    }

    fun selectElementAt(canvasPos: Offset, strokeTolerance: Float = 26f): Boolean {
        val page = _uiState.value.currentPage
        val (hitObj, hitStroke) = StrokeTransformEngine.findTopHitElement(
            page = page,
            x = canvasPos.x,
            y = canvasPos.y,
            strokeTolerance = strokeTolerance
        )
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = if (hitObj != null) setOf(hitObj.id) else emptySet(),
            selectedStrokeIds = if (hitStroke != null) setOf(hitStroke.id) else emptySet()
        )
        return hitObj != null || hitStroke != null
    }

    fun clearSelection() {
        if (_uiState.value.selectedObjectIds.isEmpty() && _uiState.value.selectedStrokeIds.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet()
        )
    }

    fun selectSingleObject(objectId: String?) {
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = if (objectId != null) setOf(objectId) else emptySet(),
            selectedStrokeIds = emptySet()
        )
    }

    fun selectLassoPolygon(polygon: List<Offset>) {
        if (polygon.size < 3) return
        val page = _uiState.value.currentPage
        val objIds = page.objects.filter { obj ->
            val center = Offset(obj.x + obj.width / 2f, obj.y + obj.height / 2f)
            isPointInPolygon(center, polygon)
        }.map { it.id }.toSet()

        val strokeIds = page.strokes.filter { stroke ->
            stroke.points.any { pt -> isPointInPolygon(Offset(pt.x, pt.y), polygon) }
        }.map { it.id }.toSet()

        _uiState.value = _uiState.value.copy(
            selectedObjectIds = objIds,
            selectedStrokeIds = strokeIds
        )
    }

    private fun isPointInPolygon(point: Offset, polygon: List<Offset>): Boolean {
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            if (((pi.y > point.y) != (pj.y > point.y)) &&
                (point.x < (pj.x - pi.x) * (point.y - pi.y) / ((pj.y - pi.y).takeIf { it != 0f } ?: 0.0001f) + pi.x)
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    fun moveSelection(dx: Float, dy: Float, recordUndo: Boolean = false) {
        val state = _uiState.value
        if (state.selectedObjectIds.isEmpty() && state.selectedStrokeIds.isEmpty()) return
        mutateCurrentPage(recordUndo = recordUndo) { page ->
            page.copy(
                objects = page.objects.map { obj ->
                    if (obj.id in state.selectedObjectIds && !obj.locked) obj.movedBy(dx, dy) else obj
                },
                strokes = page.strokes.map { stroke ->
                    if (stroke.id in state.selectedStrokeIds) {
                        stroke.copy(points = stroke.points.map { it.copy(x = it.x + dx, y = it.y + dy) })
                    } else stroke
                }
            )
        }
    }

    fun snapshotForDragUndo() {
        undoRedo.recordBeforeMutation(_uiState.value.currentPage)
    }

    fun resizeSelectedObject(newWidth: Float, newHeight: Float) {
        val id = _uiState.value.selectedObjectIds.firstOrNull() ?: return
        val obj = _uiState.value.currentPage.objects.firstOrNull { it.id == id } ?: return
        if (obj.locked) return
        updateObject(obj.resizedTo(obj.x, obj.y, newWidth, newHeight))
    }

    fun scaleSelection(factor: Float, recordUndo: Boolean = true) {
        val state = _uiState.value
        val bounds = StrokeTransformEngine.computeSelectionBounds(
            state.currentPage,
            state.selectedObjectIds,
            state.selectedStrokeIds
        ) ?: return
        scaleSelectionAround(bounds.centerX, bounds.centerY, factor, recordUndo)
        if (recordUndo) commitDragTransform()
    }

    fun scaleSelectionAround(
        pivotX: Float,
        pivotY: Float,
        factor: Float,
        recordUndo: Boolean = false
    ) {
        val state = _uiState.value
        if (state.selectedObjectIds.isEmpty() && state.selectedStrokeIds.isEmpty()) return
        val bounds = StrokeTransformEngine.computeSelectionBounds(
            state.currentPage,
            state.selectedObjectIds,
            state.selectedStrokeIds
        ) ?: return
        val minDim = minOf(bounds.width, bounds.height)
        val maxDim = maxOf(bounds.width, bounds.height)
        val safeFactor = when {
            factor < 1f && minDim * factor < 26f -> (26f / minDim).coerceAtLeast(1f)
            factor > 1f && maxDim * factor > 3600f -> (3600f / maxDim).coerceAtMost(1f)
            else -> factor
        }.coerceIn(0.25f, 4.0f)
        if (kotlin.math.abs(safeFactor - 1f) < 0.0005f) return

        mutateCurrentPage(recordUndo = recordUndo) { page ->
            page.copy(
                objects = page.objects.map { obj ->
                    if (obj.id in state.selectedObjectIds && !obj.locked) {
                        StrokeTransformEngine.scaleCanvasObject(obj, pivotX, pivotY, safeFactor)
                    } else obj
                },
                strokes = page.strokes.map { stroke ->
                    if (stroke.id in state.selectedStrokeIds) {
                        StrokeTransformEngine.scaleStroke(stroke, pivotX, pivotY, safeFactor)
                    } else stroke
                }
            )
        }
    }

    fun rotateSelectedObject(deltaDeg: Float) {
        rotateSelection(deltaDeg, recordUndo = true)
    }

    fun rotateSelection(deltaDeg: Float, recordUndo: Boolean = true) {
        val state = _uiState.value
        val bounds = StrokeTransformEngine.computeSelectionBounds(
            state.currentPage,
            state.selectedObjectIds,
            state.selectedStrokeIds
        ) ?: return
        rotateSelectionAround(bounds.centerX, bounds.centerY, deltaDeg, recordUndo)
        if (recordUndo) commitDragTransform()
    }

    fun rotateSelectionAround(
        pivotX: Float,
        pivotY: Float,
        deltaDeg: Float,
        recordUndo: Boolean = false
    ) {
        val state = _uiState.value
        if (state.selectedObjectIds.isEmpty() && state.selectedStrokeIds.isEmpty()) return
        mutateCurrentPage(recordUndo = recordUndo) { page ->
            page.copy(
                objects = page.objects.map { obj ->
                    if (obj.id in state.selectedObjectIds && !obj.locked) {
                        StrokeTransformEngine.rotateCanvasObjectAround(obj, pivotX, pivotY, deltaDeg)
                    } else obj
                },
                strokes = page.strokes.map { stroke ->
                    if (stroke.id in state.selectedStrokeIds) {
                        StrokeTransformEngine.rotateStroke(stroke, pivotX, pivotY, deltaDeg)
                    } else stroke
                }
            )
        }
    }

    fun commitDragTransform() {
        val state = _uiState.value
        val page = state.currentPage
        page.objects.filter { it.id in state.selectedObjectIds }.forEach { obj ->
            onCollaborationEvent?.invoke(
                "OBJECT_UPSERT",
                state.board.currentPageIndex,
                json.encodeToString<CanvasObject>(obj)
            )
        }
        page.strokes.filter { it.id in state.selectedStrokeIds }.forEach { stroke ->
            onCollaborationEvent?.invoke(
                "STROKE_BATCH",
                state.board.currentPageIndex,
                json.encodeToString(stroke)
            )
        }
    }

    fun flipSelectedObject(horizontal: Boolean) {
        val state = _uiState.value
        if (state.selectedObjectIds.isEmpty() && state.selectedStrokeIds.isEmpty()) return
        val bounds = StrokeTransformEngine.computeSelectionBounds(
            state.currentPage,
            state.selectedObjectIds,
            state.selectedStrokeIds
        ) ?: return
        mutateCurrentPage { page ->
            page.copy(
                objects = page.objects.map { obj ->
                    if (obj.id in state.selectedObjectIds && !obj.locked) obj.flipped(horizontal) else obj
                },
                strokes = page.strokes.map { stroke ->
                    if (stroke.id in state.selectedStrokeIds) {
                        StrokeTransformEngine.flipStroke(stroke, bounds.centerX, bounds.centerY, horizontal)
                    } else stroke
                }
            )
        }
        commitDragTransform()
    }

    fun toggleLockSelectedObject() {
        val id = _uiState.value.selectedObjectIds.firstOrNull() ?: return
        val obj = _uiState.value.currentPage.objects.firstOrNull { it.id == id } ?: return
        updateObject(obj.toggledLock())
    }

    fun bringSelectedToFront() {
        val id = _uiState.value.selectedObjectIds.firstOrNull() ?: return
        mutateCurrentPage { page ->
            val target = page.objects.firstOrNull { it.id == id } ?: return@mutateCurrentPage page
            page.copy(objects = page.objects.filterNot { it.id == id } + target)
        }
    }

    fun sendSelectedToBack() {
        val id = _uiState.value.selectedObjectIds.firstOrNull() ?: return
        mutateCurrentPage { page ->
            val target = page.objects.firstOrNull { it.id == id } ?: return@mutateCurrentPage page
            page.copy(objects = listOf(target) + page.objects.filterNot { it.id == id })
        }
    }

    fun copySelection() {
        val selected = _uiState.value.currentPage.objects.filter { it.id in _uiState.value.selectedObjectIds }
        _uiState.value = _uiState.value.copy(clipboardObjects = selected)
    }

    fun cutSelection() {
        copySelection()
        deleteSelection()
    }

    fun pasteSelection() {
        val clip = _uiState.value.clipboardObjects
        if (clip.isEmpty()) return
        val clones = clip.map { it.duplicated() }
        mutateCurrentPage { page ->
            page.copy(objects = page.objects + clones)
        }
        _uiState.value = _uiState.value.copy(selectedObjectIds = clones.map { it.id }.toSet())
    }

    fun duplicateSelection() {
        val state = _uiState.value
        val selectedObjs = state.currentPage.objects.filter { it.id in state.selectedObjectIds }
        val selectedStrokes = state.currentPage.strokes.filter { it.id in state.selectedStrokeIds }
        if (selectedObjs.isEmpty() && selectedStrokes.isEmpty()) return
        val clonedObjs = selectedObjs.map { it.duplicated() }
        val clonedStrokes = selectedStrokes.map { StrokeTransformEngine.duplicateStroke(it) }
        mutateCurrentPage { page ->
            page.copy(
                objects = page.objects + clonedObjs,
                strokes = page.strokes + clonedStrokes
            )
        }
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = clonedObjs.map { it.id }.toSet(),
            selectedStrokeIds = clonedStrokes.map { it.id }.toSet()
        )
        clonedObjs.forEach { obj ->
            onCollaborationEvent?.invoke(
                "OBJECT_UPSERT",
                state.board.currentPageIndex,
                json.encodeToString<CanvasObject>(obj)
            )
        }
        clonedStrokes.forEach { stroke ->
            onCollaborationEvent?.invoke(
                "STROKE_BATCH",
                state.board.currentPageIndex,
                json.encodeToString(stroke)
            )
        }
    }

    fun deleteSelection() {
        val state = _uiState.value
        if (state.selectedObjectIds.isEmpty() && state.selectedStrokeIds.isEmpty()) return
        mutateCurrentPage { page ->
            page.copy(
                objects = page.objects.filterNot { it.id in state.selectedObjectIds },
                strokes = page.strokes.filterNot { it.id in state.selectedStrokeIds }
            )
        }
        state.selectedObjectIds.forEach { id ->
            onCollaborationEvent?.invoke("OBJECT_DELETE", state.board.currentPageIndex, id)
        }
        state.selectedStrokeIds.forEach { id ->
            onCollaborationEvent?.invoke("OBJECT_DELETE", state.board.currentPageIndex, id)
        }
        _uiState.value = _uiState.value.copy(selectedObjectIds = emptySet(), selectedStrokeIds = emptySet())
    }

    fun setBackground(type: BoardBackgroundType, colorHex: String) {
        mutateCurrentPage { page ->
            page.copy(backgroundType = type, backgroundColorHex = colorHex)
        }
    }

    fun clearCurrentPage() {
        mutateCurrentPage { page ->
            page.copy(strokes = emptyList(), objects = emptyList())
        }
        _uiState.value = _uiState.value.copy(
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            smartDrawPrompt = null
        )
        onCollaborationEvent?.invoke("BOARD_CLEAR", _uiState.value.board.currentPageIndex, "{}")
    }

    // Layers management
    fun addLayer(name: String) {
        mutateCurrentPage { page ->
            val maxOrder = page.layers.maxOfOrNull { it.order } ?: 0
            val newLayer = BoardLayer(
                id = "layer_${UUID.randomUUID().toString().take(6)}",
                name = name.ifBlank { "Layer ${page.layers.size + 1}" },
                order = maxOrder + 1
            )
            page.copy(layers = page.layers + newLayer, activeLayerId = newLayer.id)
        }
    }

    fun selectActiveLayer(layerId: String) {
        mutateCurrentPage(recordUndo = false) { page -> page.copy(activeLayerId = layerId) }
    }

    fun renameLayer(layerId: String, newName: String) {
        mutateCurrentPage { page ->
            page.copy(layers = page.layers.map { if (it.id == layerId) it.copy(name = newName) else it })
        }
    }

    fun toggleLayerVisibility(layerId: String) {
        mutateCurrentPage { page ->
            page.copy(layers = page.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleLayerLock(layerId: String) {
        mutateCurrentPage { page ->
            page.copy(layers = page.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it })
        }
    }

    fun moveLayerUp(layerId: String) {
        mutateCurrentPage { page ->
            val sorted = page.layers.sortedBy { it.order }.toMutableList()
            val idx = sorted.indexOfFirst { it.id == layerId }
            if (idx in 0 until sorted.lastIndex) {
                val tmp = sorted[idx]
                sorted[idx] = sorted[idx + 1]
                sorted[idx + 1] = tmp
                page.copy(layers = sorted.mapIndexed { i, l -> l.copy(order = i) })
            } else page
        }
    }

    fun deleteLayer(layerId: String) {
        mutateCurrentPage { page ->
            if (page.layers.size <= 1) return@mutateCurrentPage page
            val remaining = page.layers.filterNot { it.id == layerId }
            val nextActive = if (page.activeLayerId == layerId) remaining.last().id else page.activeLayerId
            page.copy(
                layers = remaining,
                activeLayerId = nextActive,
                strokes = page.strokes.filterNot { it.layerId == layerId },
                objects = page.objects.filterNot { it.layerId == layerId }
            )
        }
    }

    // Multi-page management
    fun addPage() {
        val cur = _uiState.value.currentPage
        val newIndex = _uiState.value.board.pages.size
        val newPage = BoardPage(
            name = "Page ${newIndex + 1}",
            backgroundType = cur.backgroundType,
            backgroundColorHex = cur.backgroundColorHex
        )
        val newPages = _uiState.value.board.pages + newPage
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(pages = newPages, currentPageIndex = newIndex),
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            saveStatus = SaveStatus.UNSAVED
        )
        onCollaborationEvent?.invoke("PAGE_SYNC", newIndex, newIndex.toString())
        scheduleAutosave()
    }

    fun duplicatePage(index: Int) {
        val pages = _uiState.value.board.pages
        val target = pages.getOrNull(index) ?: return
        val copy = target.copy(
            id = UUID.randomUUID().toString(),
            name = "${target.name} (Copy)",
            objects = target.objects.map { it.duplicated() }
        )
        val newPages = pages.toMutableList().apply { add(index + 1, copy) }
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(pages = newPages, currentPageIndex = index + 1),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun deletePage(index: Int) {
        val pages = _uiState.value.board.pages
        if (pages.size <= 1 || index !in pages.indices) return
        val removed = pages[index]
        undoRedo.clearPage(removed.id)
        val newPages = pages.toMutableList().apply { removeAt(index) }
        val nextIdx = _uiState.value.board.currentPageIndex.coerceIn(0, newPages.lastIndex)
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(pages = newPages, currentPageIndex = nextIdx),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val pages = _uiState.value.board.pages.toMutableList()
        if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) return
        val item = pages.removeAt(fromIndex)
        pages.add(toIndex, item)
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(pages = pages, currentPageIndex = toIndex),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun goToPage(index: Int) {
        val pages = _uiState.value.board.pages
        if (index !in pages.indices) return
        val pageId = pages[index].id
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(currentPageIndex = index),
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            smartDrawPrompt = null,
            canUndo = undoRedo.canUndo(pageId),
            canRedo = undoRedo.canRedo(pageId)
        )
        onCollaborationEvent?.invoke("PAGE_SYNC", index, index.toString())
    }

    fun undo() {
        val state = _uiState.value
        val previous = undoRedo.undo(state.currentPage) ?: return
        val idx = state.board.currentPageIndex
        val newPages = state.board.pages.toMutableList().apply { set(idx, previous) }
        _uiState.value = state.copy(
            board = state.board.copy(pages = newPages, updatedAt = System.currentTimeMillis()),
            canUndo = undoRedo.canUndo(previous.id),
            canRedo = undoRedo.canRedo(previous.id),
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            smartDrawPrompt = null,
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun redo() {
        val state = _uiState.value
        val next = undoRedo.redo(state.currentPage) ?: return
        val idx = state.board.currentPageIndex
        val newPages = state.board.pages.toMutableList().apply { set(idx, next) }
        _uiState.value = state.copy(
            board = state.board.copy(pages = newPages, updatedAt = System.currentTimeMillis()),
            canUndo = undoRedo.canUndo(next.id),
            canRedo = undoRedo.canRedo(next.id),
            selectedObjectIds = emptySet(),
            selectedStrokeIds = emptySet(),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    fun renameBoard(newTitle: String) {
        val trimmed = newTitle.trim().take(120)
        if (trimmed.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(title = trimmed),
            saveStatus = SaveStatus.UNSAVED
        )
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        if (!autosaveEnabled) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(autosaveDelayMs)
            saveNow(logEdit = false)
        }
    }

    fun saveNow(logEdit: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(saveStatus = SaveStatus.SAVING)
            val board = _uiState.value.board
            val firstPage = board.pages.firstOrNull() ?: BoardPage()
            val thumbPath = BoardRenderer.saveThumbnail(context, board.id, firstPage)
            localRepo.saveBoard(
                board = board,
                thumbnailPath = thumbPath,
                logAction = if (logEdit) "Edited" else null,
                logDetail = if (logEdit) "Saved ${board.pages.size} page(s)" else null
            )
            if (cloudRepo != null && Firebase.auth.currentUser != null) {
                val res = cloudRepo.syncBoardToCloud(board)
                if (res.isSuccess) {
                    localRepo.saveBoard(board.copy(cloudSynced = true), thumbnailPath = thumbPath)
                }
            }
            _uiState.value = _uiState.value.copy(saveStatus = SaveStatus.SAVED)
        }
    }

    fun applyRemoteStroke(pageIndex: Int, strokeJson: String) {
        val stroke = runCatching { json.decodeFromString<DrawStroke>(strokeJson) }.getOrNull() ?: return
        val pages = _uiState.value.board.pages.toMutableList()
        while (pages.size <= pageIndex) {
            pages.add(BoardPage(name = "Page ${pages.size + 1}"))
        }
        val target = pages[pageIndex]
        val updatedStrokes = if (target.strokes.any { it.id == stroke.id }) {
            target.strokes.map { if (it.id == stroke.id) stroke else it }
        } else {
            target.strokes + stroke
        }
        pages[pageIndex] = target.copy(strokes = updatedStrokes)
        _uiState.value = _uiState.value.copy(board = _uiState.value.board.copy(pages = pages))
    }

    fun applyRemoteObjectUpsert(pageIndex: Int, objJson: String) {
        val obj = runCatching { json.decodeFromString<CanvasObject>(objJson) }.getOrNull() ?: return
        val pages = _uiState.value.board.pages.toMutableList()
        while (pages.size <= pageIndex) {
            pages.add(BoardPage(name = "Page ${pages.size + 1}"))
        }
        val target = pages[pageIndex]
        val updatedObjs = if (target.objects.any { it.id == obj.id }) {
            target.objects.map { if (it.id == obj.id) obj else it }
        } else {
            target.objects + obj
        }
        pages[pageIndex] = target.copy(objects = updatedObjs)
        _uiState.value = _uiState.value.copy(board = _uiState.value.board.copy(pages = pages))
    }

    fun applyRemoteObjectDelete(pageIndex: Int, objId: String) {
        val pages = _uiState.value.board.pages.toMutableList()
        val target = pages.getOrNull(pageIndex) ?: return
        pages[pageIndex] = target.copy(
            objects = target.objects.filterNot { it.id == objId },
            strokes = target.strokes.filterNot { it.id == objId }
        )
        _uiState.value = _uiState.value.copy(board = _uiState.value.board.copy(pages = pages))
    }

    fun applyRemoteClear(pageIndex: Int) {
        val pages = _uiState.value.board.pages.toMutableList()
        val target = pages.getOrNull(pageIndex) ?: return
        pages[pageIndex] = target.copy(strokes = emptyList(), objects = emptyList())
        _uiState.value = _uiState.value.copy(board = _uiState.value.board.copy(pages = pages))
    }

    fun applyRemotePageSwitch(pageIndex: Int) {
        val pages = _uiState.value.board.pages.toMutableList()
        while (pages.size <= pageIndex) {
            pages.add(BoardPage(name = "Page ${pages.size + 1}"))
        }
        _uiState.value = _uiState.value.copy(
            board = _uiState.value.board.copy(pages = pages, currentPageIndex = pageIndex)
        )
    }

    fun logExport(action: String, detail: String) {
        viewModelScope.launch {
            localRepo.logActivity(_uiState.value.board.id, _uiState.value.board.title, action, detail)
        }
    }
}
