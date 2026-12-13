package com.example.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
import com.example.domain.model.CanvasObject
import com.example.domain.model.DrawStroke
import com.example.domain.model.FormulaObject
import com.example.domain.model.ImageObject
import com.example.domain.model.PenType
import com.example.domain.model.ScienceDiagramObject
import com.example.domain.model.ShapeKind
import com.example.domain.model.ShapeObject
import com.example.domain.model.TableObject
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextObject
import com.example.engine.FormulaEngine
import com.example.engine.ScienceDiagramCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object BoardRenderer {

    fun parseColorSafe(hex: String, fallback: Int = Color.BLACK): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    fun renderPageToBitmap(
        page: BoardPage,
        widthPx: Int = 1080,
        heightPx: Int = 1600,
        includeBackground: Boolean = true
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        renderPage(canvas, page, widthPx.toFloat(), heightPx.toFloat(), includeBackground)
        return bitmap
    }

    fun renderPage(
        canvas: Canvas,
        page: BoardPage,
        width: Float,
        height: Float,
        includeBackground: Boolean = true,
        clearWithWhite: Boolean = true
    ) {
        if (includeBackground) {
            drawBackground(canvas, page.backgroundType, page.backgroundColorHex, width, height)
        } else if (clearWithWhite) {
            canvas.drawColor(Color.WHITE)
        }

        val visibleLayers = page.layers.filter { it.visible }.sortedBy { it.order }
        val layerIds = visibleLayers.map { it.id }.toSet()

        // Scale normalized canvas coordinates (reference space 1080 x 1600) cleanly
        val saveCount = canvas.save()
        val scaleX = width / 1080f
        val scaleY = height / 1600f
        val uniformScale = minOf(scaleX, scaleY)
        canvas.scale(uniformScale, uniformScale)

        // Render objects & strokes grouped by layer order
        for (layer in visibleLayers) {
            page.objects.filter { it.layerId == layer.id }.forEach { obj ->
                drawCanvasObject(canvas, obj)
            }
            page.strokes.filter { it.layerId == layer.id }.forEach { stroke ->
                drawStroke(canvas, stroke, parseColorSafe(page.backgroundColorHex, Color.WHITE))
            }
        }
        // Fallback for any orphaned items whose layerId isn't in visibleLayers
        page.objects.filter { it.layerId !in layerIds }.forEach { drawCanvasObject(canvas, it) }
        page.strokes.filter { it.layerId !in layerIds }.forEach {
            drawStroke(canvas, it, parseColorSafe(page.backgroundColorHex, Color.WHITE))
        }

        canvas.restoreToCount(saveCount)
    }

    fun drawBackground(
        canvas: Canvas,
        type: BoardBackgroundType,
        colorHex: String,
        width: Float,
        height: Float
    ) {
        val bgColor = when (type) {
            BoardBackgroundType.WHITE -> Color.WHITE
            BoardBackgroundType.BLACK -> Color.parseColor("#121212")
            BoardBackgroundType.LIGHT_GREY -> Color.parseColor("#E5E7EB")
            BoardBackgroundType.DARK_GREY -> Color.parseColor("#2B303A")
            BoardBackgroundType.CREAM -> Color.parseColor("#FDF6E3")
            else -> parseColorSafe(colorHex, Color.WHITE)
        }
        canvas.drawColor(bgColor)

        val lineColor = if (Color.luminance(bgColor) < 0.4f) {
            Color.argb(65, 255, 255, 255)
        } else {
            Color.argb(65, 100, 116, 139)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }

        when (type) {
            BoardBackgroundType.GRID -> {
                val step = 48f
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, paint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, paint)
                    y += step
                }
            }
            BoardBackgroundType.GRAPH -> {
                val minor = 24f
                val major = 120f
                var x = minor
                while (x < width) {
                    paint.strokeWidth = if ((x % major) < 1f) 2.2f else 1f
                    paint.alpha = if ((x % major) < 1f) 95 else 45
                    canvas.drawLine(x, 0f, x, height, paint)
                    x += minor
                }
                var y = minor
                while (y < height) {
                    paint.strokeWidth = if ((y % major) < 1f) 2.2f else 1f
                    paint.alpha = if ((y % major) < 1f) 95 else 45
                    canvas.drawLine(0f, y, width, y, paint)
                    y += minor
                }
            }
            BoardBackgroundType.DOTTED -> {
                paint.style = Paint.Style.FILL
                val step = 42f
                var x = step
                while (x < width) {
                    var y = step
                    while (y < height) {
                        canvas.drawCircle(x, y, 2.4f, paint)
                        y += step
                    }
                    x += step
                }
            }
            BoardBackgroundType.RULED -> {
                val step = 56f
                var y = step * 2
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, paint)
                    y += step
                }
                val marginPaint = Paint(paint).apply {
                    color = Color.argb(90, 239, 68, 68)
                    strokeWidth = 2f
                }
                canvas.drawLine(96f, 0f, 96f, height, marginPaint)
            }
            BoardBackgroundType.ISOMETRIC -> {
                val step = 64f
                var y = 0f
                while (y < height + width) {
                    canvas.drawLine(0f, y, width, y - width * 0.577f, paint)
                    canvas.drawLine(0f, y - width * 0.577f, width, y, paint)
                    y += step
                }
            }
            else -> Unit
        }
    }

    fun drawStroke(canvas: Canvas, stroke: DrawStroke, boardBgColor: Int) {
        if (stroke.points.isEmpty()) return
        val baseColor = if (stroke.eraserStroke) boardBgColor else parseColorSafe(stroke.colorHex, Color.BLACK)
        val alpha = if (stroke.eraserStroke) 255 else (stroke.opacity.coerceIn(0.05f, 1f) * 255).toInt()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = baseColor
            this.alpha = if (stroke.penType == PenType.HIGHLIGHTER && !stroke.eraserStroke) {
                minOf(alpha, 115)
            } else {
                alpha
            }
            style = Paint.Style.STROKE
            strokeCap = when (stroke.penType) {
                PenType.HIGHLIGHTER, PenType.MARKER -> Paint.Cap.SQUARE
                else -> Paint.Cap.ROUND
            }
            strokeJoin = Paint.Join.ROUND
            strokeWidth = when (stroke.penType) {
                PenType.HIGHLIGHTER -> stroke.width * 2.4f
                PenType.MARKER -> stroke.width * 1.45f
                PenType.BRUSH -> stroke.width * 1.6f
                PenType.PENCIL -> stroke.width * 0.85f
                else -> stroke.width
            }
            if (stroke.penType == PenType.PENCIL) {
                pathEffect = DashPathEffect(floatArrayOf(6f, 2f), 0f)
            } else if (stroke.penType == PenType.BRUSH) {
                maskFilter = BlurMaskFilter(2.2f, BlurMaskFilter.Blur.SOLID)
            }
            if (stroke.eraserStroke) {
                xfermode = null
            }
        }

        if (stroke.points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(stroke.points[0].x, stroke.points[0].y, paint.strokeWidth / 2f, paint)
            return
        }

        // Variable-pressure / calligraphy rendering when pressure varies or calligraphy selected
        val hasPressureVariation = stroke.points.any { it.pressure != 1f } || stroke.penType == PenType.CALLIGRAPHY
        if (hasPressureVariation && !stroke.eraserStroke && stroke.penType != PenType.HIGHLIGHTER) {
            for (i in 1 until stroke.points.size) {
                val p0 = stroke.points[i - 1]
                val p1 = stroke.points[i]
                val pressureFactor = if (stroke.penType == PenType.CALLIGRAPHY) {
                    val angle = atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                    (0.55f + 0.85f * kotlin.math.abs(sin(angle - Math.PI / 4)).toFloat())
                } else {
                    (0.45f + p1.pressure.coerceIn(0.1f, 1.5f) * 0.8f)
                }
                paint.strokeWidth = (stroke.width * pressureFactor).coerceAtLeast(1.5f)
                canvas.drawLine(p0.x, p0.y, p1.x, p1.y, paint)
            }
        } else {
            val path = Path().apply {
                moveTo(stroke.points[0].x, stroke.points[0].y)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    val midX = (prev.x + curr.x) / 2f
                    val midY = (prev.y + curr.y) / 2f
                    quadTo(prev.x, prev.y, midX, midY)
                }
                lineTo(stroke.points.last().x, stroke.points.last().y)
            }
            canvas.drawPath(path, paint)
        }
    }

    fun drawCanvasObject(canvas: Canvas, obj: CanvasObject) {
        val save = canvas.save()
        val cx = obj.x + obj.width / 2f
        val cy = obj.y + obj.height / 2f
        if (obj.rotation != 0f) {
            canvas.rotate(obj.rotation, cx, cy)
        }
        if (obj.flipH || obj.flipV) {
            canvas.scale(if (obj.flipH) -1f else 1f, if (obj.flipV) -1f else 1f, cx, cy)
        }

        when (obj) {
            is ShapeObject -> drawShapeObject(canvas, obj)
            is TextObject -> drawTextObject(canvas, obj)
            is FormulaObject -> {
                FormulaEngine.renderCentered(
                    canvas = canvas,
                    expression = obj.expression,
                    rectLeft = obj.x,
                    rectTop = obj.y,
                    rectWidth = obj.width,
                    rectHeight = obj.height,
                    textColor = parseColorSafe(obj.textColorHex, Color.parseColor("#1E3A8A")),
                    bgColor = obj.backgroundColorHex?.let { parseColorSafe(it, Color.parseColor("#EFF6FF")) }
                )
            }
            is TableObject -> drawTableObject(canvas, obj)
            is ImageObject -> drawImageObject(canvas, obj)
            is ScienceDiagramObject -> {
                ScienceDiagramCatalog.renderDiagram(
                    canvas = canvas,
                    key = obj.diagramKey,
                    title = obj.title,
                    accentHex = obj.accentHex,
                    left = obj.x,
                    top = obj.y,
                    width = obj.width,
                    height = obj.height
                )
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawShapeObject(canvas: Canvas, s: ShapeObject) {
        val alpha = (s.opacity.coerceIn(0.05f, 1f) * 255).toInt()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(s.strokeColorHex, Color.parseColor("#1E88E5"))
            this.alpha = alpha
            style = Paint.Style.STROKE
            strokeWidth = s.strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = s.fillColorHex?.let { hex ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(hex, Color.TRANSPARENT)
                this.alpha = alpha
                style = Paint.Style.FILL
            }
        }
        val rect = RectF(s.x, s.y, s.x + s.width, s.y + s.height)
        val cx = rect.centerX()
        val cy = rect.centerY()

        when (s.kind) {
            ShapeKind.CIRCLE -> {
                fillPaint?.let { canvas.drawOval(rect, it) }
                canvas.drawOval(rect, strokePaint)
            }
            ShapeKind.RECTANGLE, ShapeKind.SQUARE -> {
                fillPaint?.let { canvas.drawRect(rect, it) }
                canvas.drawRect(rect, strokePaint)
            }
            ShapeKind.ROUNDED_RECT -> {
                fillPaint?.let { canvas.drawRoundRect(rect, 28f, 28f, it) }
                canvas.drawRoundRect(rect, 28f, 28f, strokePaint)
            }
            ShapeKind.TRIANGLE -> {
                val p = Path().apply {
                    moveTo(cx, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                fillPaint?.let { canvas.drawPath(p, it) }
                canvas.drawPath(p, strokePaint)
            }
            ShapeKind.PENTAGON -> drawRegularPolygon(canvas, cx, cy, minOf(s.width, s.height) / 2f, 5, fillPaint, strokePaint)
            ShapeKind.HEXAGON -> drawRegularPolygon(canvas, cx, cy, minOf(s.width, s.height) / 2f, 6, fillPaint, strokePaint)
            ShapeKind.STAR -> {
                val p = Path()
                val outerR = minOf(s.width, s.height) / 2f
                val innerR = outerR * 0.44f
                for (i in 0 until 10) {
                    val rad = if (i % 2 == 0) outerR else innerR
                    val ang = Math.toRadians((i * 36 - 90).toDouble())
                    val px = cx + rad * cos(ang).toFloat()
                    val py = cy + rad * sin(ang).toFloat()
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                fillPaint?.let { canvas.drawPath(p, it) }
                canvas.drawPath(p, strokePaint)
            }
            ShapeKind.LINE -> {
                canvas.drawLine(rect.left, rect.bottom, rect.right, rect.top, strokePaint)
            }
            ShapeKind.CURVED_LINE -> {
                val p = Path().apply {
                    moveTo(rect.left, cy)
                    cubicTo(rect.left + s.width * 0.33f, rect.top, rect.left + s.width * 0.66f, rect.bottom, rect.right, cy)
                }
                canvas.drawPath(p, strokePaint)
            }
            ShapeKind.ARROW -> {
                drawArrowLine(canvas, rect.left, cy, rect.right, cy, strokePaint, doubleEnded = false)
            }
            ShapeKind.DOUBLE_ARROW -> {
                drawArrowLine(canvas, rect.left, cy, rect.right, cy, strokePaint, doubleEnded = true)
            }
            ShapeKind.SPEECH_BUBBLE -> {
                val body = RectF(rect.left, rect.top, rect.right, rect.bottom - s.height * 0.18f)
                val tail = Path().apply {
                    moveTo(rect.left + s.width * 0.22f, body.bottom)
                    lineTo(rect.left + s.width * 0.14f, rect.bottom)
                    lineTo(rect.left + s.width * 0.36f, body.bottom)
                    close()
                }
                fillPaint?.let {
                    canvas.drawRoundRect(body, 22f, 22f, it)
                    canvas.drawPath(tail, it)
                }
                canvas.drawRoundRect(body, 22f, 22f, strokePaint)
                canvas.drawPath(tail, strokePaint)
            }
            ShapeKind.CLOUD -> {
                val p = Path().apply {
                    addCircle(rect.left + s.width * 0.28f, cy + s.height * 0.1f, s.height * 0.28f, Path.Direction.CW)
                    addCircle(rect.left + s.width * 0.48f, cy - s.height * 0.1f, s.height * 0.34f, Path.Direction.CW)
                    addCircle(rect.left + s.width * 0.72f, cy + s.height * 0.08f, s.height * 0.28f, Path.Direction.CW)
                    addRoundRect(
                        RectF(rect.left + s.width * 0.15f, cy, rect.right - s.width * 0.15f, rect.bottom - s.height * 0.1f),
                        24f, 24f, Path.Direction.CW
                    )
                }
                fillPaint?.let { canvas.drawPath(p, it) }
                canvas.drawPath(p, strokePaint)
            }
            ShapeKind.BRACKET -> {
                val p = Path().apply {
                    moveTo(rect.right, rect.top)
                    quadTo(rect.left, rect.top, rect.left + s.width * 0.35f, cy)
                    quadTo(rect.left, rect.bottom, rect.right, rect.bottom)
                }
                canvas.drawPath(p, strokePaint)
            }
            ShapeKind.COORDINATE_AXES -> {
                drawArrowLine(canvas, cx, rect.bottom, cx, rect.top, strokePaint, doubleEnded = true)
                drawArrowLine(canvas, rect.left, cy, rect.right, cy, strokePaint, doubleEnded = true)
            }
        }
    }

    private fun drawRegularPolygon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        sides: Int,
        fillPaint: Paint?,
        strokePaint: Paint
    ) {
        val p = Path()
        for (i in 0 until sides) {
            val angle = Math.toRadians((360.0 / sides * i) - 90.0)
            val px = cx + radius * cos(angle).toFloat()
            val py = cy + radius * sin(angle).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close()
        fillPaint?.let { canvas.drawPath(p, it) }
        canvas.drawPath(p, strokePaint)
    }

    private fun drawArrowLine(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        paint: Paint,
        doubleEnded: Boolean
    ) {
        canvas.drawLine(x1, y1, x2, y2, paint)
        val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
        val headLen = maxOf(18f, hypot(x2 - x1, y2 - y1) * 0.14f).coerceAtMost(32f)
        val a1 = angle - Math.PI / 6
        val a2 = angle + Math.PI / 6
        canvas.drawLine(x2, y2, (x2 - headLen * cos(a1)).toFloat(), (y2 - headLen * sin(a1)).toFloat(), paint)
        canvas.drawLine(x2, y2, (x2 - headLen * cos(a2)).toFloat(), (y2 - headLen * sin(a2)).toFloat(), paint)
        if (doubleEnded) {
            canvas.drawLine(x1, y1, (x1 + headLen * cos(a1)).toFloat(), (y1 + headLen * sin(a1)).toFloat(), paint)
            canvas.drawLine(x1, y1, (x1 + headLen * cos(a2)).toFloat(), (y1 + headLen * sin(a2)).toFloat(), paint)
        }
    }

    private fun drawTextObject(canvas: Canvas, t: TextObject) {
        val alpha = (t.opacity.coerceIn(0.05f, 1f) * 255).toInt()
        t.backgroundColorHex?.let { bgHex ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(bgHex, Color.YELLOW)
                this.alpha = alpha
            }
            canvas.drawRoundRect(t.x, t.y, t.x + t.width, t.y + t.height, 14f, 14f, bgPaint)
        }
        val style = when {
            t.bold && t.italic -> Typeface.BOLD_ITALIC
            t.bold -> Typeface.BOLD
            t.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val family = when (t.fontFamily.lowercase()) {
            "serif" -> Typeface.SERIF
            "monospace" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(t.textColorHex, Color.BLACK)
            this.alpha = alpha
            textSize = t.fontSizeSp * 1.4f
            typeface = Typeface.create(family, style)
            isUnderlineText = t.underline
        }
        val alignment = when (t.align) {
            TextAlignMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val layout = StaticLayout.Builder
            .obtain(t.text, 0, t.text.length, textPaint, (t.width - 16f).toInt().coerceAtLeast(40))
            .setAlignment(alignment)
            .build()
        canvas.save()
        canvas.translate(t.x + 8f, t.y + 8f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawTableObject(canvas: Canvas, tbl: TableObject) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(tbl.borderColorHex, Color.parseColor("#3B82F6"))
            style = Paint.Style.STROKE
            strokeWidth = tbl.borderWidth
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = (tbl.height / tbl.rows.coerceAtLeast(1) * 0.36f).coerceIn(14f, 28f)
            textAlign = when (tbl.textAlign) {
                TextAlignMode.LEFT -> Paint.Align.LEFT
                TextAlignMode.CENTER -> Paint.Align.CENTER
                TextAlignMode.RIGHT -> Paint.Align.RIGHT
            }
        }

        val rTotal = tbl.rowWeights.take(tbl.rows).sum().coerceAtLeast(1f)
        val cTotal = tbl.columnWeights.take(tbl.columns).sum().coerceAtLeast(1f)
        val rowHeights = (0 until tbl.rows).map { r ->
            tbl.height * ((tbl.rowWeights.getOrElse(r) { 1f }) / rTotal)
        }
        val colWidths = (0 until tbl.columns).map { c ->
            tbl.width * ((tbl.columnWeights.getOrElse(c) { 1f }) / cTotal)
        }

        val mergedCovered = mutableSetOf<Pair<Int, Int>>()
        val mergeMap = tbl.merges.associateBy { it.row to it.col }
        tbl.merges.forEach { m ->
            for (r in m.row until (m.row + m.rowSpan).coerceAtMost(tbl.rows)) {
                for (c in m.col until (m.col + m.colSpan).coerceAtMost(tbl.columns)) {
                    if (r != m.row || c != m.col) mergedCovered.add(r to c)
                }
            }
        }

        var curY = tbl.y
        for (r in 0 until tbl.rows) {
            var curX = tbl.x
            for (c in 0 until tbl.columns) {
                if ((r to c) in mergedCovered) {
                    curX += colWidths[c]
                    continue
                }
                val merge = mergeMap[r to c]
                val cellW = if (merge != null) {
                    (c until (c + merge.colSpan).coerceAtMost(tbl.columns)).sumOf { colWidths[it].toDouble() }.toFloat()
                } else colWidths[c]
                val cellH = if (merge != null) {
                    (r until (r + merge.rowSpan).coerceAtMost(tbl.rows)).sumOf { rowHeights[it].toDouble() }.toFloat()
                } else rowHeights[r]

                val cellColorHex = tbl.cellColors["$r,$c"]
                bgPaint.color = if (cellColorHex != null) parseColorSafe(cellColorHex, Color.WHITE) else Color.WHITE
                canvas.drawRect(curX, curY, curX + cellW, curY + cellH, bgPaint)
                canvas.drawRect(curX, curY, curX + cellW, curY + cellH, borderPaint)

                val value = tbl.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                if (value.isNotEmpty()) {
                    textPaint.typeface = if (r == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val tx = when (tbl.textAlign) {
                        TextAlignMode.LEFT -> curX + 10f
                        TextAlignMode.CENTER -> curX + cellW / 2f
                        TextAlignMode.RIGHT -> curX + cellW - 10f
                    }
                    val ty = curY + cellH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(value, tx, ty, textPaint)
                }
                curX += colWidths[c]
            }
            curY += rowHeights[r]
        }
    }

    private fun drawImageObject(canvas: Canvas, img: ImageObject) {
        val file = File(img.filePath)
        if (!file.exists()) return
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (img.opacity.coerceIn(0.1f, 1f) * 255).toInt()
        }
        val dest = RectF(img.x, img.y, img.x + img.width, img.y + img.height)
        canvas.drawBitmap(bmp, null, dest, paint)
        bmp.recycle()
    }

    suspend fun exportBoardToPdf(
        board: BoardDocument,
        pageIndices: List<Int>,
        pageWidthPt: Int,
        pageHeightPt: Int,
        includeBackground: Boolean,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val document = PdfDocument()
            pageIndices.forEachIndexed { outIndex, pageIdx ->
                val pageModel = board.pages.getOrNull(pageIdx) ?: return@forEachIndexed
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, outIndex + 1).create()
                val pdfPage = document.startPage(pageInfo)
                renderPage(
                    canvas = pdfPage.canvas,
                    page = pageModel,
                    width = pageWidthPt.toFloat(),
                    height = pageHeightPt.toFloat(),
                    includeBackground = includeBackground
                )
                document.finishPage(pdfPage)
            }
            document.writeTo(outputStream)
            document.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveThumbnail(context: Context, boardId: String, page: BoardPage): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "boards/thumbnails").apply { mkdirs() }
                val file = File(dir, "$boardId.png")
                val bmp = renderPageToBitmap(page, 360, 520, includeBackground = true)
                FileOutputStream(file).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                }
                bmp.recycle()
                file.absolutePath
            }.getOrNull()
        }

    suspend fun importPdfPages(context: Context, pdfUri: Uri): Result<List<Bitmap>> =
        withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
                    ?: return@withContext Result.failure(IllegalStateException("Could not open PDF file."))
                renderer = PdfRenderer(pfd)
                val count = renderer.pageCount.coerceAtMost(20)
                val bitmaps = mutableListOf<Bitmap>()
                for (i in 0 until count) {
                    renderer.openPage(i).use { pdfPage ->
                        val bmp = Bitmap.createBitmap(
                            (pdfPage.width * 2).coerceIn(540, 1440),
                            (pdfPage.height * 2).coerceIn(720, 1920),
                            Bitmap.Config.ARGB_8888
                        )
                        val c = Canvas(bmp)
                        c.drawColor(Color.WHITE)
                        pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
                Result.success(bitmaps)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
}
