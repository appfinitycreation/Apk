package com.example.engine

import com.example.domain.model.BoardPage
import com.example.domain.model.CanvasObject
import com.example.domain.model.DrawStroke
import com.example.domain.model.PenType
import java.util.UUID
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class SelectionBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

object StrokeTransformEngine {

    private const val MIN_BOUNDS_SIZE = 44f

    fun effectiveStrokeWidth(stroke: DrawStroke): Float {
        return when (stroke.penType) {
            PenType.HIGHLIGHTER -> stroke.width * 2.4f
            PenType.MARKER -> stroke.width * 1.45f
            PenType.BRUSH -> stroke.width * 1.6f
            PenType.PENCIL -> stroke.width * 0.85f
            else -> stroke.width
        }
    }

    fun computeStrokeBounds(strokes: List<DrawStroke>): SelectionBounds? {
        val validStrokes = strokes.filter { !it.eraserStroke && it.points.isNotEmpty() }
        if (validStrokes.isEmpty()) return null

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxPad = 14f

        for (stroke in validStrokes) {
            maxPad = max(maxPad, effectiveStrokeWidth(stroke) / 2f + 10f)
            for (pt in stroke.points) {
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
        }
        if (!minX.isFinite() || !minY.isFinite()) return null

        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val halfW = max((maxX - minX) / 2f + maxPad, MIN_BOUNDS_SIZE / 2f)
        val halfH = max((maxY - minY) / 2f + maxPad, MIN_BOUNDS_SIZE / 2f)
        return SelectionBounds(
            left = cx - halfW,
            top = cy - halfH,
            right = cx + halfW,
            bottom = cy + halfH
        )
    }

    fun computeObjectBounds(objects: List<CanvasObject>): SelectionBounds? {
        if (objects.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (obj in objects) {
            if (obj.rotation == 0f) {
                minX = min(minX, obj.x)
                minY = min(minY, obj.y)
                maxX = max(maxX, obj.x + obj.width)
                maxY = max(maxY, obj.y + obj.height)
            } else {
                val cx = obj.x + obj.width / 2f
                val cy = obj.y + obj.height / 2f
                val rad = Math.toRadians(obj.rotation.toDouble())
                val c = cos(rad).toFloat()
                val s = sin(rad).toFloat()
                val hw = obj.width / 2f
                val hh = obj.height / 2f
                val corners = arrayOf(
                    -hw to -hh,
                    hw to -hh,
                    -hw to hh,
                    hw to hh
                )
                for ((dx, dy) in corners) {
                    val rx = cx + dx * c - dy * s
                    val ry = cy + dx * s + dy * c
                    minX = min(minX, rx)
                    minY = min(minY, ry)
                    maxX = max(maxX, rx)
                    maxY = max(maxY, ry)
                }
            }
        }
        if (!minX.isFinite() || !minY.isFinite()) return null
        return SelectionBounds(minX, minY, maxX, maxY)
    }

    fun computeSelectionBounds(
        page: BoardPage,
        selectedObjectIds: Set<String>,
        selectedStrokeIds: Set<String>
    ): SelectionBounds? {
        val objBounds = if (selectedObjectIds.isNotEmpty()) {
            computeObjectBounds(page.objects.filter { it.id in selectedObjectIds })
        } else null
        val strokeBounds = if (selectedStrokeIds.isNotEmpty()) {
            computeStrokeBounds(page.strokes.filter { it.id in selectedStrokeIds })
        } else null

        return when {
            objBounds != null && strokeBounds != null -> SelectionBounds(
                left = min(objBounds.left, strokeBounds.left),
                top = min(objBounds.top, strokeBounds.top),
                right = max(objBounds.right, strokeBounds.right),
                bottom = max(objBounds.bottom, strokeBounds.bottom)
            )
            objBounds != null -> objBounds
            else -> strokeBounds
        }
    }

    fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val abx = bx - ax
        val aby = by - ay
        val apx = px - ax
        val apy = py - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 0.0001f) return hypot(apx, apy)
        val t = ((apx * abx + apy * aby) / abLenSq).coerceIn(0f, 1f)
        val closestX = ax + t * abx
        val closestY = ay + t * aby
        return hypot(px - closestX, py - closestY)
    }

    fun hitTestStroke(
        stroke: DrawStroke,
        x: Float,
        y: Float,
        extraTolerance: Float = 26f
    ): Boolean {
        if (stroke.eraserStroke || stroke.points.isEmpty()) return false
        val tol = effectiveStrokeWidth(stroke) / 2f + extraTolerance

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (pt in stroke.points) {
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
        }
        if (x < minX - tol || x > maxX + tol || y < minY - tol || y > maxY + tol) return false

        if (stroke.points.size == 1) {
            val p = stroke.points[0]
            return hypot(x - p.x, y - p.y) <= tol
        }

        for (i in 1 until stroke.points.size) {
            val a = stroke.points[i - 1]
            val b = stroke.points[i]
            if (distanceToSegment(x, y, a.x, a.y, b.x, b.y) <= tol) {
                return true
            }
        }
        return false
    }

    fun hitTestObject(
        obj: CanvasObject,
        x: Float,
        y: Float,
        extraTolerance: Float = 10f
    ): Boolean {
        val (lx, ly) = if (obj.rotation != 0f) {
            val cx = obj.x + obj.width / 2f
            val cy = obj.y + obj.height / 2f
            val rad = Math.toRadians(-obj.rotation.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val dx = x - cx
            val dy = y - cy
            (cx + dx * c - dy * s) to (cy + dx * s + dy * c)
        } else {
            x to y
        }
        return lx in (obj.x - extraTolerance)..(obj.x + obj.width + extraTolerance) &&
            ly in (obj.y - extraTolerance)..(obj.y + obj.height + extraTolerance)
    }

    fun findTopHitElement(
        page: BoardPage,
        x: Float,
        y: Float,
        strokeTolerance: Float = 26f
    ): Pair<CanvasObject?, DrawStroke?> {
        val visibleLayers = page.layers.filter { it.visible }.map { it.id }.toSet()
        val hitObj = page.objects.lastOrNull { obj ->
            (visibleLayers.isEmpty() || obj.layerId in visibleLayers) && hitTestObject(obj, x, y)
        }
        if (hitObj != null) return hitObj to null

        val hitStroke = page.strokes.lastOrNull { stroke ->
            (visibleLayers.isEmpty() || stroke.layerId in visibleLayers) &&
                hitTestStroke(stroke, x, y, strokeTolerance)
        }
        return null to hitStroke
    }

    fun scaleStroke(
        stroke: DrawStroke,
        pivotX: Float,
        pivotY: Float,
        factor: Float
    ): DrawStroke {
        if (stroke.points.isEmpty()) return stroke
        return stroke.copy(
            width = (stroke.width * factor).coerceIn(1.5f, 48f),
            points = stroke.points.map { pt ->
                pt.copy(
                    x = pivotX + (pt.x - pivotX) * factor,
                    y = pivotY + (pt.y - pivotY) * factor
                )
            }
        )
    }

    fun rotateStroke(
        stroke: DrawStroke,
        pivotX: Float,
        pivotY: Float,
        deltaDeg: Float
    ): DrawStroke {
        if (stroke.points.isEmpty() || deltaDeg == 0f) return stroke
        val rad = Math.toRadians(deltaDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        return stroke.copy(
            points = stroke.points.map { pt ->
                val dx = pt.x - pivotX
                val dy = pt.y - pivotY
                pt.copy(
                    x = pivotX + dx * cosA - dy * sinA,
                    y = pivotY + dx * sinA + dy * cosA
                )
            }
        )
    }

    fun flipStroke(
        stroke: DrawStroke,
        pivotX: Float,
        pivotY: Float,
        horizontal: Boolean
    ): DrawStroke {
        if (stroke.points.isEmpty()) return stroke
        return stroke.copy(
            points = stroke.points.map { pt ->
                if (horizontal) {
                    pt.copy(x = pivotX - (pt.x - pivotX))
                } else {
                    pt.copy(y = pivotY - (pt.y - pivotY))
                }
            }
        )
    }

    fun duplicateStroke(stroke: DrawStroke, offset: Float = 28f): DrawStroke {
        return stroke.copy(
            id = UUID.randomUUID().toString(),
            points = stroke.points.map { it.copy(x = it.x + offset, y = it.y + offset) }
        )
    }

    fun scaleCanvasObject(
        obj: CanvasObject,
        pivotX: Float,
        pivotY: Float,
        factor: Float
    ): CanvasObject {
        if (obj.locked) return obj
        val newW = (obj.width * factor).coerceIn(36f, 2600f)
        val newH = (obj.height * factor).coerceIn(32f, 2600f)
        val effX = if (obj.width > 0f) newW / obj.width else factor
        val effY = if (obj.height > 0f) newH / obj.height else factor
        val oldCx = obj.x + obj.width / 2f
        val oldCy = obj.y + obj.height / 2f
        val newCx = pivotX + (oldCx - pivotX) * effX
        val newCy = pivotY + (oldCy - pivotY) * effY
        return obj.resizedTo(newCx - newW / 2f, newCy - newH / 2f, newW, newH)
    }

    fun rotateCanvasObjectAround(
        obj: CanvasObject,
        pivotX: Float,
        pivotY: Float,
        deltaDeg: Float
    ): CanvasObject {
        if (obj.locked) return obj
        val oldCx = obj.x + obj.width / 2f
        val oldCy = obj.y + obj.height / 2f
        val rad = Math.toRadians(deltaDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val dx = oldCx - pivotX
        val dy = oldCy - pivotY
        val newCx = pivotX + dx * cosA - dy * sinA
        val newCy = pivotY + dx * sinA + dy * cosA
        return obj
            .movedBy(newCx - oldCx, newCy - oldCy)
            .rotatedTo((obj.rotation + deltaDeg) % 360f)
    }
}
