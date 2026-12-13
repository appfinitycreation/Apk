package com.example.engine

import com.example.domain.model.ShapeKind
import com.example.domain.model.StrokePoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class RecognizedShapeResult(
    val kind: ShapeKind,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val confidence: Float
)

object SmartShapeRecognizer {
    fun recognize(points: List<StrokePoint>): RecognizedShapeResult? {
        if (points.size < 6) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var pathLen = 0f

        for (i in points.indices) {
            val p = points[i]
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            if (i > 0) {
                pathLen += hypot(p.x - points[i - 1].x, p.y - points[i - 1].y)
            }
        }

        val width = (maxX - minX).coerceAtLeast(1f)
        val height = (maxY - minY).coerceAtLeast(1f)
        val diag = hypot(width, height)
        if (diag < 42f || pathLen < 42f) return null

        val first = points.first()
        val last = points.last()
        val endGap = hypot(last.x - first.x, last.y - first.y)
        val isClosed = endGap <= max(diag * 0.28f, 44f)

        if (!isClosed) {
            // Check straight line vs arrow
            val directLen = endGap.coerceAtLeast(1f)
            val maxDev = maxPerpendicularDistance(points, first, last)
            if (maxDev / directLen < 0.14f && pathLen / directLen < 1.25f) {
                return RecognizedShapeResult(
                    kind = ShapeKind.LINE,
                    x = minX,
                    y = minY,
                    width = width.coerceAtLeast(24f),
                    height = height.coerceAtLeast(24f),
                    confidence = 0.90f
                )
            }
            // Arrow heuristic: open stroke with slight return hook near the end
            val simplified = rdp(points, diag * 0.06f)
            if (simplified.size in 4..6 && maxDev / directLen < 0.30f) {
                return RecognizedShapeResult(
                    kind = ShapeKind.ARROW,
                    x = minX,
                    y = minY,
                    width = width.coerceAtLeast(48f),
                    height = height.coerceAtLeast(36f),
                    confidence = 0.80f
                )
            }
            return null
        }

        // Closed shape analysis
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val rx = width / 2f
        val ry = height / 2f
        val aspect = min(width, height) / max(width, height)

        // Normalized radial error to ellipse
        val ellipseErrors = points.map { p ->
            val nx = (p.x - cx) / rx.coerceAtLeast(1f)
            val ny = (p.y - cy) / ry.coerceAtLeast(1f)
            abs(hypot(nx, ny) - 1f)
        }
        val meanEllipseErr = ellipseErrors.average().toFloat()

        val simplified = rdp(points, diag * 0.055f)
        val vertexCount = (simplified.size - 1).coerceAtLeast(3)

        // Circle vs Ellipse vs Polygon
        if (meanEllipseErr < 0.16f) {
            val kind = if (aspect > 0.78f) ShapeKind.CIRCLE else ShapeKind.CIRCLE
            return RecognizedShapeResult(
                kind = kind,
                x = minX,
                y = minY,
                width = if (aspect > 0.78f) max(width, height) else width,
                height = if (aspect > 0.78f) max(width, height) else height,
                confidence = (1f - meanEllipseErr).coerceIn(0.6f, 0.96f)
            )
        }

        return when (vertexCount) {
            3 -> RecognizedShapeResult(
                kind = ShapeKind.TRIANGLE,
                x = minX,
                y = minY,
                width = width,
                height = height,
                confidence = 0.86f
            )
            4 -> RecognizedShapeResult(
                kind = if (aspect > 0.82f) ShapeKind.SQUARE else ShapeKind.RECTANGLE,
                x = minX,
                y = minY,
                width = if (aspect > 0.82f) max(width, height) else width,
                height = if (aspect > 0.82f) max(width, height) else height,
                confidence = 0.88f
            )
            5 -> RecognizedShapeResult(
                kind = ShapeKind.PENTAGON,
                x = minX,
                y = minY,
                width = width,
                height = height,
                confidence = 0.78f
            )
            6 -> RecognizedShapeResult(
                kind = ShapeKind.HEXAGON,
                x = minX,
                y = minY,
                width = width,
                height = height,
                confidence = 0.76f
            )
            else -> {
                if (meanEllipseErr < 0.25f) {
                    RecognizedShapeResult(
                        kind = ShapeKind.CIRCLE,
                        x = minX,
                        y = minY,
                        width = width,
                        height = height,
                        confidence = 0.72f
                    )
                } else {
                    RecognizedShapeResult(
                        kind = if (aspect > 0.82f) ShapeKind.SQUARE else ShapeKind.RECTANGLE,
                        x = minX,
                        y = minY,
                        width = width,
                        height = height,
                        confidence = 0.68f
                    )
                }
            }
        }
    }

    private fun maxPerpendicularDistance(
        points: List<StrokePoint>,
        start: StrokePoint,
        end: StrokePoint
    ): Float {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        var maxDist = 0f
        for (p in points) {
            val d = abs(dy * p.x - dx * p.y + end.x * start.y - end.y * start.x) / len
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun rdp(points: List<StrokePoint>, epsilon: Float): List<StrokePoint> {
        if (points.size < 3) return points
        var maxDist = 0f
        var index = 0
        val start = points.first()
        val end = points.last()
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx, dy).coerceAtLeast(1f)

        for (i in 1 until points.lastIndex) {
            val p = points[i]
            val d = abs(dy * p.x - dx * p.y + end.x * start.y - end.y * start.x) / len
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdp(points.subList(0, index + 1), epsilon)
            val right = rdp(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }
}
