package com.example.ui.screens.editor

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.export.BoardRenderer
import com.example.domain.model.BoardPage
import com.example.domain.model.CanvasObject
import com.example.domain.model.DrawStroke
import com.example.domain.model.EditorTool
import com.example.domain.model.FormulaObject
import com.example.domain.model.PenType
import com.example.domain.model.StrokePoint
import com.example.domain.model.TableObject
import com.example.domain.model.TextObject
import com.example.engine.StrokeTransformEngine
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.viewmodel.EraserMode
import com.example.ui.viewmodel.LaserConfig
import com.example.ui.viewmodel.PenConfig
import com.example.ui.viewmodel.RulerState
import com.example.ui.viewmodel.SmartDrawPrompt
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

private data class LaserTrailPoint(val x: Float, val y: Float, val timeMs: Long)

@Composable
fun WhiteboardCanvas(
    page: BoardPage,
    activeTool: EditorTool,
    penConfig: PenConfig,
    eraserMode: EraserMode,
    eraserSize: Float,
    rulerState: RulerState,
    laserConfig: LaserConfig,
    selectedObjectIds: Set<String>,
    selectedStrokeIds: Set<String>,
    smartDrawPrompt: SmartDrawPrompt?,
    zoom: Float,
    panOffset: Offset,
    readOnly: Boolean,
    onCommitStroke: (List<StrokePoint>) -> Unit,
    onSelectAt: (Offset) -> CanvasObject?,
    onSelectElementAt: (Offset, Float) -> Boolean = { pos, _ -> onSelectAt(pos) != null },
    onClearSelection: () -> Unit = {},
    onEditObject: (CanvasObject) -> Unit,
    onSelectLasso: (List<Offset>) -> Unit,
    onSnapshotDragUndo: () -> Unit,
    onMoveSelection: (dx: Float, dy: Float, recordUndo: Boolean) -> Unit,
    onScaleSelection: (Float) -> Unit = {},
    onScaleSelectionAround: (pivotX: Float, pivotY: Float, factor: Float, recordUndo: Boolean) -> Unit = { _, _, _, _ -> },
    onRotateSelectionAround: (pivotX: Float, pivotY: Float, deltaDeg: Float, recordUndo: Boolean) -> Unit = { _, _, _, _ -> },
    onCommitDragTransform: () -> Unit = {},
    onUpdateObjectDirect: (CanvasObject, Boolean) -> Unit,
    onViewportChange: (Float, Offset) -> Unit,
    onUpdateRuler: ((RulerState) -> RulerState) -> Unit,
    onAcceptSmartDraw: () -> Unit,
    onDismissSmartDraw: () -> Unit,
    onRotateSelected: (Float) -> Unit,
    onFlipSelected: (Boolean) -> Unit,
    onToggleLockSelected: () -> Unit,
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    topOverlayOffset: Dp = 12.dp,
    bottomOverlayOffset: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize(1080, 1600)) }
    val activeStrokePoints = remember { mutableStateListOf<StrokePoint>() }
    val lassoPolygon = remember { mutableStateListOf<Offset>() }
    val laserTrail = remember { mutableStateListOf<LaserTrailPoint>() }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(45L)
            if (laserTrail.isNotEmpty()) {
                val cutoff = System.currentTimeMillis() - 1500L
                laserTrail.removeAll { it.timeMs < cutoff }
                nowMs = System.currentTimeMillis()
            }
        }
    }

    val selectedObject = remember(page.objects, selectedObjectIds) {
        page.objects.firstOrNull { it.id in selectedObjectIds }
    }
    val hasSelection = selectedObjectIds.isNotEmpty() || selectedStrokeIds.isNotEmpty()
    val selectionBounds = remember(page.objects, page.strokes, selectedObjectIds, selectedStrokeIds) {
        StrokeTransformEngine.computeSelectionBounds(page, selectedObjectIds, selectedStrokeIds)
    }

    val uniformScale = remember(canvasSize) {
        minOf(canvasSize.width.coerceAtLeast(1) / 1080f, canvasSize.height.coerceAtLeast(1) / 1600f)
    }

    // Capture live values via rememberUpdatedState so pointerInput never restarts mid-gesture
    val latestPage by rememberUpdatedState(page)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(panOffset)
    val latestUniformScale by rememberUpdatedState(uniformScale)
    val latestSelectedObjectIds by rememberUpdatedState(selectedObjectIds)
    val latestSelectedStrokeIds by rememberUpdatedState(selectedStrokeIds)
    val latestRulerState by rememberUpdatedState(rulerState)
    val latestOnCommitStroke by rememberUpdatedState(onCommitStroke)
    val latestOnSelectElementAt by rememberUpdatedState(onSelectElementAt)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)
    val latestOnSelectLasso by rememberUpdatedState(onSelectLasso)
    val latestOnSnapshotDragUndo by rememberUpdatedState(onSnapshotDragUndo)
    val latestOnMoveSelection by rememberUpdatedState(onMoveSelection)
    val latestOnScaleSelectionAround by rememberUpdatedState(onScaleSelectionAround)
    val latestOnRotateSelectionAround by rememberUpdatedState(onRotateSelectionAround)
    val latestOnCommitDragTransform by rememberUpdatedState(onCommitDragTransform)
    val latestOnUpdateObjectDirect by rememberUpdatedState(onUpdateObjectDirect)
    val latestOnViewportChange by rememberUpdatedState(onViewportChange)
    val latestOnUpdateRuler by rememberUpdatedState(onUpdateRuler)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .onSizeChanged { canvasSize = it }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("whiteboard_drawing_canvas")
                .pointerInput(activeTool, readOnly) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var currentZoom = latestZoom
                        var currentPan = latestPan
                        val curUniform = latestUniformScale
                        val startEffScale = (curUniform * currentZoom).coerceAtLeast(0.05f)

                        fun toBoard(screenPos: Offset, z: Float = currentZoom, p: Offset = currentPan): Offset {
                            val eff = (curUniform * z).coerceAtLeast(0.05f)
                            return Offset((screenPos.x - p.x) / eff, (screenPos.y - p.y) / eff)
                        }

                        val startBoard = toBoard(down.position)
                        val startScreenPos = down.position
                        val touchSlopPx = viewConfiguration.touchSlop.coerceAtLeast(20f)
                        val strokeTolBoard = (28f / startEffScale).coerceIn(18f, 48f)

                        var isMultiTouch = false
                        // dragMode: 0=draw/lasso/laser, 1=pan canvas, 2=move selection, 3=scale corner, 4=move ruler, 5=rotate knob
                        var dragMode = 0
                        var activeCornerIndex = 3
                        var pivotBoardX = startBoard.x
                        var pivotBoardY = startBoard.y
                        var lastDragAngleDeg = 0f
                        var lastRadiusFromPivot = 1f
                        var dragUndoRecorded = false
                        var didPinchOrPanMultiTouch = false

                        var lastBoardPos = startBoard
                        var lastScreenPos = down.position
                        var maxDragDistScreen = 0f

                        val selObjIdsSnapshot = latestSelectedObjectIds
                        val selStrokeIdsSnapshot = latestSelectedStrokeIds
                        val hadSelectionBeforeDown = selObjIdsSnapshot.isNotEmpty() || selStrokeIdsSnapshot.isNotEmpty()
                        val pageSnapshot = latestPage
                        val currentBounds = StrokeTransformEngine.computeSelectionBounds(
                            pageSnapshot,
                            selObjIdsSnapshot,
                            selStrokeIdsSnapshot
                        )
                        val currentSelObj = pageSnapshot.objects.firstOrNull { it.id in selObjIdsSnapshot }
                        val isSingleUnlockedUnrotatedObj = currentSelObj != null &&
                            !currentSelObj.locked &&
                            currentSelObj.rotation == 0f &&
                            selObjIdsSnapshot.size == 1 &&
                            selStrokeIdsSnapshot.isEmpty()
                        val hasUnlockedOrStrokeSelection = selStrokeIdsSnapshot.isNotEmpty() ||
                            pageSnapshot.objects.any { it.id in selObjIdsSnapshot && !it.locked }

                        // 1. Check active selection rotation knob or corner zoom handles first
                        var hitHandle = false
                        if (!readOnly &&
                            activeTool != EditorTool.ERASER &&
                            activeTool != EditorTool.LASER &&
                            currentBounds != null &&
                            hasUnlockedOrStrokeSelection
                        ) {
                            val selLeftScr = currentBounds.left * startEffScale + currentPan.x
                            val selTopScr = currentBounds.top * startEffScale + currentPan.y
                            val selRightScr = currentBounds.right * startEffScale + currentPan.x
                            val selBottomScr = currentBounds.bottom * startEffScale + currentPan.y
                            val rotKnobScr = Offset((selLeftScr + selRightScr) / 2f, selTopScr - 46f)
                            val cornerScrs = listOf(
                                Offset(selLeftScr, selTopScr),
                                Offset(selRightScr, selTopScr),
                                Offset(selLeftScr, selBottomScr),
                                Offset(selRightScr, selBottomScr)
                            )

                            if (hypot(down.position.x - rotKnobScr.x, down.position.y - rotKnobScr.y) <= 44f) {
                                dragMode = 5
                                pivotBoardX = currentBounds.centerX
                                pivotBoardY = currentBounds.centerY
                                lastDragAngleDeg = Math.toDegrees(
                                    atan2((startBoard.y - pivotBoardY).toDouble(), (startBoard.x - pivotBoardX).toDouble())
                                ).toFloat()
                                hitHandle = true
                            } else {
                                val cornerIdx = cornerScrs.indexOfFirst { c ->
                                    hypot(down.position.x - c.x, down.position.y - c.y) <= 44f
                                }
                                if (cornerIdx >= 0) {
                                    dragMode = 3
                                    activeCornerIndex = cornerIdx
                                    pivotBoardX = currentBounds.centerX
                                    pivotBoardY = currentBounds.centerY
                                    lastRadiusFromPivot = hypot(
                                        startBoard.x - pivotBoardX,
                                        startBoard.y - pivotBoardY
                                    ).coerceAtLeast(16f)
                                    hitHandle = true
                                }
                            }
                        }

                        // 2. Otherwise dispatch based on activeTool
                        if (!hitHandle) {
                            if (readOnly) {
                                dragMode = 1
                            } else if (activeTool == EditorTool.HAND_PAN) {
                                if (currentBounds != null && hasUnlockedOrStrokeSelection &&
                                    startBoard.x in (currentBounds.left - 18f)..(currentBounds.right + 18f) &&
                                    startBoard.y in (currentBounds.top - 18f)..(currentBounds.bottom + 18f)
                                ) {
                                    dragMode = 2
                                } else {
                                    val (hitObj, hitStroke) = StrokeTransformEngine.findTopHitElement(
                                        pageSnapshot, startBoard.x, startBoard.y, strokeTolBoard
                                    )
                                    if ((hitObj != null && !hitObj.locked) || hitStroke != null) {
                                        latestOnSelectElementAt(startBoard, strokeTolBoard)
                                        dragMode = 2
                                    } else {
                                        dragMode = 1
                                    }
                                }
                            } else if (latestRulerState.visible &&
                                activeTool == EditorTool.RULER &&
                                hypot(startBoard.x - latestRulerState.centerX, startBoard.y - latestRulerState.centerY) <= 180f
                            ) {
                                dragMode = 4
                            } else if (activeTool == EditorTool.LASER) {
                                laserTrail.add(LaserTrailPoint(startBoard.x, startBoard.y, System.currentTimeMillis()))
                                dragMode = 0
                            } else if (activeTool == EditorTool.LASSO) {
                                if (currentBounds != null && hasUnlockedOrStrokeSelection &&
                                    startBoard.x in (currentBounds.left - 16f)..(currentBounds.right + 16f) &&
                                    startBoard.y in (currentBounds.top - 16f)..(currentBounds.bottom + 16f)
                                ) {
                                    dragMode = 2
                                } else {
                                    lassoPolygon.clear()
                                    lassoPolygon.add(startBoard)
                                    dragMode = 0
                                }
                            } else if (activeTool != EditorTool.PEN &&
                                activeTool != EditorTool.SMART_DRAW &&
                                activeTool != EditorTool.ERASER
                            ) {
                                if (currentBounds != null && hasUnlockedOrStrokeSelection &&
                                    startBoard.x in (currentBounds.left - 16f)..(currentBounds.right + 16f) &&
                                    startBoard.y in (currentBounds.top - 16f)..(currentBounds.bottom + 16f)
                                ) {
                                    dragMode = 2
                                } else {
                                    val hitSelected = latestOnSelectElementAt(startBoard, strokeTolBoard)
                                    dragMode = if (hitSelected) 2 else 1
                                }
                            } else {
                                // PEN, SMART_DRAW, or ERASER
                                activeStrokePoints.clear()
                                val p = if (down.type == PointerType.Stylus) down.pressure.coerceIn(0.15f, 1.5f) else 1f
                                activeStrokePoints.add(
                                    StrokePoint(startBoard.x, startBoard.y, pressure = p, timestamp = down.uptimeMillis)
                                )
                                dragMode = 0
                            }
                        }

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                isMultiTouch = true
                                didPinchOrPanMultiTouch = true
                                activeStrokePoints.clear()
                                lassoPolygon.clear()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val prevZoom = currentZoom
                                val nextZoom = (prevZoom * zoomChange).coerceIn(0.35f, 5.0f)
                                val scaleFactor = if (prevZoom > 0f) nextZoom / prevZoom else 1f
                                if (centroid != Offset.Unspecified) {
                                    currentPan = centroid + panChange - (centroid - currentPan) * scaleFactor
                                } else {
                                    currentPan += panChange
                                }
                                currentZoom = nextZoom
                                latestOnViewportChange(currentZoom, currentPan)
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            if (isMultiTouch) {
                                if (pressed.isEmpty()) {
                                    break
                                } else {
                                    event.changes.forEach { it.consume() }
                                    continue
                                }
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) break

                            val screenPos = change.position
                            maxDragDistScreen = max(
                                maxDragDistScreen,
                                hypot(screenPos.x - startScreenPos.x, screenPos.y - startScreenPos.y)
                            )
                            val boardPos = toBoard(screenPos)
                            val deltaBoard = boardPos - lastBoardPos
                            val deltaScreen = screenPos - lastScreenPos

                            when (dragMode) {
                                1 -> {
                                    currentPan += deltaScreen
                                    latestOnViewportChange(currentZoom, currentPan)
                                }
                                2 -> {
                                    if (maxDragDistScreen > 4f) {
                                        if (!dragUndoRecorded) {
                                            latestOnSnapshotDragUndo()
                                            dragUndoRecorded = true
                                        }
                                        latestOnMoveSelection(deltaBoard.x, deltaBoard.y, false)
                                    }
                                }
                                3 -> {
                                    if (!dragUndoRecorded) {
                                        latestOnSnapshotDragUndo()
                                        dragUndoRecorded = true
                                    }
                                    if (isSingleUnlockedUnrotatedObj && activeCornerIndex == 3) {
                                        val liveObj = latestPage.objects.firstOrNull { it.id == currentSelObj!!.id }
                                        if (liveObj != null && !liveObj.locked) {
                                            val resized = liveObj.resizedTo(
                                                liveObj.x,
                                                liveObj.y,
                                                (boardPos.x - liveObj.x).coerceAtLeast(48f),
                                                (boardPos.y - liveObj.y).coerceAtLeast(40f)
                                            )
                                            latestOnUpdateObjectDirect(resized, false)
                                        }
                                    } else {
                                        val newRadius = hypot(
                                            boardPos.x - pivotBoardX,
                                            boardPos.y - pivotBoardY
                                        ).coerceAtLeast(18f)
                                        val stepFactor = (newRadius / lastRadiusFromPivot).coerceIn(0.84f, 1.20f)
                                        lastRadiusFromPivot = newRadius
                                        latestOnScaleSelectionAround(pivotBoardX, pivotBoardY, stepFactor, false)
                                    }
                                }
                                4 -> {
                                    latestOnUpdateRuler { r ->
                                        r.copy(centerX = r.centerX + deltaBoard.x, centerY = r.centerY + deltaBoard.y)
                                    }
                                }
                                5 -> {
                                    if (!dragUndoRecorded) {
                                        latestOnSnapshotDragUndo()
                                        dragUndoRecorded = true
                                    }
                                    val newAngleDeg = Math.toDegrees(
                                        atan2((boardPos.y - pivotBoardY).toDouble(), (boardPos.x - pivotBoardX).toDouble())
                                    ).toFloat()
                                    val deltaDeg = ((newAngleDeg - lastDragAngleDeg + 540f) % 360f) - 180f
                                    lastDragAngleDeg = newAngleDeg
                                    latestOnRotateSelectionAround(pivotBoardX, pivotBoardY, deltaDeg, false)
                                }
                                else -> {
                                    when (activeTool) {
                                        EditorTool.LASER -> {
                                            laserTrail.add(LaserTrailPoint(boardPos.x, boardPos.y, System.currentTimeMillis()))
                                        }
                                        EditorTool.LASSO -> {
                                            lassoPolygon.add(boardPos)
                                        }
                                        else -> {
                                            val pressure = if (change.type == PointerType.Stylus) {
                                                change.pressure.coerceIn(0.15f, 1.5f)
                                            } else {
                                                1f
                                            }
                                            activeStrokePoints.add(
                                                StrokePoint(
                                                    x = boardPos.x,
                                                    y = boardPos.y,
                                                    pressure = pressure,
                                                    timestamp = change.uptimeMillis
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            lastBoardPos = boardPos
                            lastScreenPos = screenPos
                            change.consume()
                        } while (true)

                        if (!didPinchOrPanMultiTouch && !readOnly) {
                            val wasSingleTap = maxDragDistScreen <= touchSlopPx
                            when {
                                dragUndoRecorded -> {
                                    latestOnCommitDragTransform()
                                }
                                dragMode == 1 && wasSingleTap && hadSelectionBeforeDown -> {
                                    latestOnClearSelection()
                                }
                                dragMode == 0 && (activeTool == EditorTool.PEN || activeTool == EditorTool.SMART_DRAW) -> {
                                    if (wasSingleTap) {
                                        val hit = latestOnSelectElementAt(startBoard, strokeTolBoard)
                                        if (hit) {
                                            activeStrokePoints.clear()
                                        } else if (hadSelectionBeforeDown) {
                                            activeStrokePoints.clear()
                                            latestOnClearSelection()
                                        } else if (activeStrokePoints.isNotEmpty()) {
                                            latestOnCommitStroke(activeStrokePoints.toList())
                                            activeStrokePoints.clear()
                                        }
                                    } else {
                                        if (hadSelectionBeforeDown) {
                                            latestOnClearSelection()
                                        }
                                        if (activeStrokePoints.isNotEmpty()) {
                                            latestOnCommitStroke(activeStrokePoints.toList())
                                            activeStrokePoints.clear()
                                        }
                                    }
                                }
                                dragMode == 0 && activeTool == EditorTool.ERASER -> {
                                    if (activeStrokePoints.isNotEmpty()) {
                                        latestOnCommitStroke(activeStrokePoints.toList())
                                        activeStrokePoints.clear()
                                    }
                                }
                                dragMode == 0 && activeTool == EditorTool.LASSO -> {
                                    if (lassoPolygon.size >= 3 && !wasSingleTap) {
                                        latestOnSelectLasso(lassoPolygon.toList())
                                    } else {
                                        latestOnSelectElementAt(startBoard, strokeTolBoard)
                                    }
                                    lassoPolygon.clear()
                                }
                            }
                        } else {
                            activeStrokePoints.clear()
                            lassoPolygon.clear()
                        }
                    }
                }
        ) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                // Draw full-bleed background first
                BoardRenderer.drawBackground(native, page.backgroundType, page.backgroundColorHex, size.width, size.height)

                native.save()
                native.translate(panOffset.x, panOffset.y)
                native.scale(zoom, zoom)

                // Draw committed objects and strokes using exact 1080x1600 board scaling
                BoardRenderer.renderPage(
                    canvas = native,
                    page = page,
                    width = size.width,
                    height = size.height,
                    includeBackground = false,
                    clearWithWhite = false
                )

                // Draw in-progress stroke directly inside scaled board coordinates
                native.save()
                native.scale(uniformScale, uniformScale)
                if (activeStrokePoints.isNotEmpty()) {
                    val previewStroke = DrawStroke(
                        layerId = page.activeLayerId,
                        penType = if (activeTool == EditorTool.ERASER) PenType.PEN else penConfig.penType,
                        colorHex = if (activeTool == EditorTool.ERASER) page.backgroundColorHex else penConfig.colorHex,
                        width = if (activeTool == EditorTool.ERASER) eraserSize else penConfig.width,
                        opacity = if (activeTool == EditorTool.ERASER) 0.85f else penConfig.opacity,
                        points = activeStrokePoints.toList(),
                        eraserStroke = activeTool == EditorTool.ERASER
                    )
                    BoardRenderer.drawStroke(
                        native,
                        previewStroke,
                        BoardRenderer.parseColorSafe(page.backgroundColorHex)
                    )
                }

                // Draw digital ruler overlay when visible
                if (rulerState.visible) {
                    drawDigitalRuler(native, rulerState)
                }
                native.restore()
                native.restore()
            }

            // Draw selection box, 4 corner zoom/resize handles & top rotation knob
            val effScale = uniformScale * zoom
            selectionBounds?.let { bounds ->
                val left = bounds.left * effScale + panOffset.x
                val top = bounds.top * effScale + panOffset.y
                val w = bounds.width * effScale
                val h = bounds.height * effScale
                drawRect(
                    color = ElectricBlue,
                    topLeft = Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(w, h),
                    style = Stroke(
                        width = 3.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )

                // 4 Corner Zoom/Resize Handles
                listOf(
                    Offset(left, top),
                    Offset(left + w, top),
                    Offset(left, top + h),
                    Offset(left + w, top + h)
                ).forEach { corner ->
                    drawCircle(color = Color.White, radius = 12f, center = corner)
                    drawCircle(color = ElectricBlue, radius = 12f, center = corner, style = Stroke(3.2f))
                }

                // Top-Center Rotation Knob & Stem
                val topMid = Offset(left + w / 2f, top)
                val rotKnob = Offset(left + w / 2f, top - 46f)
                drawLine(color = ElectricBlue, start = topMid, end = rotKnob, strokeWidth = 3f)
                drawCircle(color = Color.White, radius = 14f, center = rotKnob)
                drawCircle(color = EmeraldLive, radius = 14f, center = rotKnob, style = Stroke(3.5f))
                drawCircle(color = EmeraldLive, radius = 4f, center = rotKnob)
            }

            // Lasso polygon overlay
            if (lassoPolygon.size > 1) {
                val path = Path().apply {
                    val first = lassoPolygon.first()
                    moveTo(first.x * effScale + panOffset.x, first.y * effScale + panOffset.y)
                    lassoPolygon.drop(1).forEach {
                        lineTo(it.x * effScale + panOffset.x, it.y * effScale + panOffset.y)
                    }
                }
                drawPath(
                    path = path,
                    color = Color(0xFF00BCD4),
                    style = Stroke(width = 3.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f))
                )
            }

            // Laser fading trail
            if (laserTrail.size > 1) {
                val laserColor = Color(BoardRenderer.parseColorSafe(laserConfig.colorHex, android.graphics.Color.RED))
                for (i in 1 until laserTrail.size) {
                    val p0 = laserTrail[i - 1]
                    val p1 = laserTrail[i]
                    val age = (nowMs - p1.timeMs).coerceIn(0L, 1500L)
                    val alpha = (1f - age / 1500f).coerceIn(0f, 1f)
                    drawLine(
                        color = laserColor.copy(alpha = alpha),
                        start = Offset(p0.x * effScale + panOffset.x, p0.y * effScale + panOffset.y),
                        end = Offset(p1.x * effScale + panOffset.x, p1.y * effScale + panOffset.y),
                        strokeWidth = laserConfig.size * alpha
                    )
                }
                val head = laserTrail.last()
                drawCircle(
                    color = laserColor.copy(alpha = 0.35f),
                    radius = laserConfig.size * 1.6f,
                    center = Offset(head.x * effScale + panOffset.x, head.y * effScale + panOffset.y)
                )
                drawCircle(
                    color = laserColor,
                    radius = laserConfig.size * 0.65f,
                    center = Offset(head.x * effScale + panOffset.x, head.y * effScale + panOffset.y)
                )
            }
        }

        // Smart Draw floating recognition bar
        AnimatedVisibility(
            visible = smartDrawPrompt != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = topOverlayOffset)
        ) {
            smartDrawPrompt?.let { prompt ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepNavySurface,
                    shadowElevation = 8.dp,
                    modifier = Modifier.border(1.dp, ElectricBlue, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = EmeraldLive)
                        Column {
                            Text(
                                "Detected ${prompt.recognized.kind.displayName}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("Convert hand drawing?", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Button(
                            onClick = onAcceptSmartDraw,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                            modifier = Modifier.testTag("smart_draw_convert_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = "Convert", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Convert", fontSize = 12.sp)
                        }
                        IconButton(onClick = onDismissSmartDraw, modifier = Modifier.testTag("smart_draw_dismiss_button")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Keep Stroke", tint = Color(0xFF94A3B8))
                        }
                    }
                }
            }
        }

        // Contextual Transform Action Bar for selected stroke(s) or object(s)
        AnimatedVisibility(
            visible = hasSelection && !readOnly,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = if (smartDrawPrompt != null) topOverlayOffset + 64.dp else topOverlayOffset)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepNavyCard.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val obj = selectedObject
                    if (obj is TextObject || obj is FormulaObject || obj is TableObject) {
                        OutlinedButton(
                            onClick = { onEditObject(obj) },
                            modifier = Modifier.testTag("edit_selected_object_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit", fontSize = 12.sp, color = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { onScaleSelection(0.84f) },
                        modifier = Modifier.testTag("selection_zoom_out_btn")
                    ) {
                        Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom Out Selection", tint = Color.White)
                    }
                    IconButton(
                        onClick = { onScaleSelection(1.20f) },
                        modifier = Modifier.testTag("selection_zoom_in_btn")
                    ) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom In Selection", tint = Color.White)
                    }
                    IconButton(onClick = { onRotateSelected(-15f) }, modifier = Modifier.testTag("rotate_left_btn")) {
                        Icon(Icons.Rounded.RotateLeft, contentDescription = "Rotate Left", tint = Color.White)
                    }
                    IconButton(onClick = { onRotateSelected(15f) }, modifier = Modifier.testTag("rotate_right_btn")) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate Right", tint = Color.White)
                    }
                    IconButton(onClick = { onFlipSelected(true) }, modifier = Modifier.testTag("flip_h_btn")) {
                        Icon(Icons.Rounded.Flip, contentDescription = "Flip Horizontal", tint = Color.White)
                    }
                    if (obj != null && selectedStrokeIds.isEmpty()) {
                        IconButton(onClick = onBringFront, modifier = Modifier.testTag("bring_front_btn")) {
                            Icon(Icons.Rounded.FlipToFront, contentDescription = "Bring Front", tint = Color.White)
                        }
                        IconButton(onClick = onSendBack, modifier = Modifier.testTag("send_back_btn")) {
                            Icon(Icons.Rounded.FlipToBack, contentDescription = "Send Back", tint = Color.White)
                        }
                        IconButton(onClick = onToggleLockSelected, modifier = Modifier.testTag("lock_obj_btn")) {
                            Icon(
                                if (obj.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = "Toggle Lock",
                                tint = if (obj.locked) Color(0xFFFACC15) else Color.White
                            )
                        }
                    }
                    IconButton(onClick = onDuplicateSelected, modifier = Modifier.testTag("duplicate_obj_btn")) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = Color.White)
                    }
                    IconButton(onClick = onDeleteSelected, modifier = Modifier.testTag("delete_obj_btn")) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444))
                    }
                    IconButton(onClick = onClearSelection, modifier = Modifier.testTag("clear_selection_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Done Selecting", tint = Color(0xFF94A3B8))
                    }
                }
            }
        }

        // Zoom badge when zoomed/panned
        if (zoom != 1f || panOffset != Offset.Zero) {
            Surface(
                onClick = { onViewportChange(1f, Offset.Zero) },
                shape = RoundedCornerShape(12.dp),
                color = DeepNavyCard.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 14.dp, bottom = bottomOverlayOffset)
                    .testTag("reset_zoom_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Reset Zoom", tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${(zoom * 100).toInt()}% • Reset", color = Color.White, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun drawDigitalRuler(canvas: android.graphics.Canvas, ruler: RulerState) {
    val len = 620f * ruler.scaleCm.coerceIn(0.6f, 1.5f)
    val thick = 88f
    canvas.save()
    canvas.translate(ruler.centerX, ruler.centerY)
    canvas.rotate(ruler.angleDeg)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(215, 224, 242, 254)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0284C7")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    val rect = RectF(-len / 2f, -thick / 2f, len / 2f, thick / 2f)
    canvas.drawRoundRect(rect, 12f, 12f, bgPaint)
    canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

    val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#0F172A")
        strokeWidth = 2f
        textSize = 16f
        textAlign = Paint.Align.CENTER
    }
    var x = -len / 2f + 24f
    var cm = 0
    while (x <= len / 2f - 24f) {
        val major = cm % 2 == 0
        val tickH = if (major) 26f else 15f
        canvas.drawLine(x, -thick / 2f, x, -thick / 2f + tickH, tickPaint)
        if (major) {
            canvas.drawText("${cm / 2}", x, -thick / 2f + 44f, tickPaint)
        }
        x += 20f
        cm++
    }
    canvas.drawText("${ruler.angleDeg.toInt()}°", 0f, thick / 2f - 14f, tickPaint)
    canvas.restore()
}
