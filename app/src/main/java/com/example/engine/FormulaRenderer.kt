package com.example.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.max

sealed interface MathNode {
    data class Row(val items: List<MathNode>) : MathNode
    data class Atom(val text: String) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode) : MathNode
    data class SupSub(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
}

object FormulaEngine {
    fun parse(raw: String): MathNode {
        val cleaned = raw
            .replace("\\frac", "frac")
            .replace("\\sqrt", "√")
            .replace("\\int", "∫")
            .replace("\\sum", "∑")
            .replace("\\pi", "π")
            .replace("\\theta", "θ")
            .replace("\\alpha", "α")
            .replace("\\beta", "β")
            .replace("\\pm", "±")
            .replace("\\leq", "≤")
            .replace("\\geq", "≥")
            .replace("\\neq", "≠")
            .replace("\\approx", "≈")
            .replace("\\infty", "∞")
            .trim()
        if (cleaned.isEmpty()) return MathNode.Atom(" ")
        return Parser(cleaned).parseExpression()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parseExpression(): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < s.length) {
                val ch = s[pos]
                if (ch == ')' || ch == '}') break
                if (ch == '=') {
                    pos++
                    items.add(MathNode.Atom(" = "))
                    continue
                }
                if (ch == ' ') {
                    pos++
                    items.add(MathNode.Atom(" "))
                    continue
                }
                items.add(parseTerm())
            }
            return if (items.size == 1) items[0] else MathNode.Row(items)
        }

        private fun parseTerm(): MathNode {
            var left = parseFactor()
            skipSpaces()
            while (pos < s.length && s[pos] == '/') {
                pos++ // consume '/'
                skipSpaces()
                val right = parseFactor()
                left = MathNode.Fraction(left, right)
                skipSpaces()
            }
            return left
        }

        private fun parseFactor(): MathNode {
            skipSpaces()
            if (pos >= s.length) return MathNode.Atom("")
            var base: MathNode = when {
                s.startsWith("frac(", pos) -> {
                    pos += 5
                    val num = parseGroupUntil(',')
                    if (pos < s.length && s[pos] == ',') pos++
                    val den = parseExpression()
                    if (pos < s.length && s[pos] == ')') pos++
                    MathNode.Fraction(num, den)
                }
                s[pos] == '√' -> {
                    pos++
                    skipSpaces()
                    val inner = if (pos < s.length && (s[pos] == '(' || s[pos] == '{')) {
                        parseBracedOrParen()
                    } else {
                        parseAtom()
                    }
                    MathNode.Sqrt(inner)
                }
                s[pos] == '(' -> parseBracedOrParen()
                s[pos] == '{' -> parseBracedOrParen()
                else -> parseAtom()
            }

            while (pos < s.length && (s[pos] == '^' || s[pos] == '_')) {
                val op = s[pos++]
                val script = if (pos < s.length && (s[pos] == '(' || s[pos] == '{')) {
                    parseBracedOrParen()
                } else {
                    parseSingleScriptAtom()
                }
                base = if (op == '^') {
                    when (base) {
                        is MathNode.SupSub -> base.copy(sup = script)
                        else -> MathNode.SupSub(base, sup = script)
                    }
                } else {
                    when (base) {
                        is MathNode.SupSub -> base.copy(sub = script)
                        else -> MathNode.SupSub(base, sub = script)
                    }
                }
            }
            return base
        }

        private fun parseGroupUntil(delimiter: Char): MathNode {
            val start = pos
            var depth = 0
            while (pos < s.length) {
                val c = s[pos]
                if (c == '(' || c == '{') depth++
                else if (c == ')' || c == '}') {
                    if (depth == 0) break
                    depth--
                } else if (c == delimiter && depth == 0) break
                pos++
            }
            return parse(s.substring(start, pos))
        }

        private fun parseBracedOrParen(): MathNode {
            val open = s[pos]
            val close = if (open == '(') ')' else '}'
            pos++
            val inner = parseExpression()
            if (pos < s.length && s[pos] == close) pos++
            return inner
        }

        private fun parseAtom(): MathNode {
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos]
                if (c == ' ' || c == '/' || c == '^' || c == '_' || c == ')' || c == '}' || c == '(' || c == '{' || c == '=' || c == '√') {
                    break
                }
                if ((c == '+' || c == '-' || c == '±') && sb.isNotEmpty()) break
                sb.append(c)
                pos++
                if (c == '+' || c == '-' || c == '±' || c == '∫' || c == '∑') break
            }
            return MathNode.Atom(sb.toString())
        }

        private fun parseSingleScriptAtom(): MathNode {
            if (pos >= s.length) return MathNode.Atom("")
            val sb = StringBuilder()
            while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '-')) {
                sb.append(s[pos++])
            }
            return MathNode.Atom(sb.toString().ifEmpty { s[pos++].toString() })
        }

        private fun skipSpaces() {
            while (pos < s.length && s[pos] == ' ') pos++
        }
    }

    data class BoxSize(val width: Float, val height: Float, val baseline: Float)

    fun measure(node: MathNode, paint: Paint, fontSize: Float): BoxSize {
        paint.textSize = fontSize
        val fm = paint.fontMetrics
        val lineHeight = fm.descent - fm.ascent
        val baseOffset = -fm.ascent

        return when (node) {
            is MathNode.Atom -> {
                val w = paint.measureText(node.text)
                BoxSize(w, lineHeight, baseOffset)
            }
            is MathNode.Row -> {
                val sizes = node.items.map { measure(it, paint, fontSize) }
                val totalW = sizes.sumOf { it.width.toDouble() }.toFloat()
                val maxAbove = sizes.maxOfOrNull { it.baseline } ?: baseOffset
                val maxBelow = sizes.maxOfOrNull { it.height - it.baseline } ?: fm.descent
                BoxSize(totalW, maxAbove + maxBelow, maxAbove)
            }
            is MathNode.Fraction -> {
                val subSize = fontSize * 0.80f
                val num = measure(node.numerator, paint, subSize)
                val den = measure(node.denominator, paint, subSize)
                val pad = fontSize * 0.25f
                val gap = fontSize * 0.16f
                val w = max(num.width, den.width) + pad * 2
                val h = num.height + gap * 2 + den.height
                val midBaseline = num.height + gap + fontSize * 0.22f
                BoxSize(w, h, midBaseline)
            }
            is MathNode.Sqrt -> {
                val inner = measure(node.radicand, paint, fontSize * 0.94f)
                val hookW = fontSize * 0.52f
                val topPad = fontSize * 0.20f
                BoxSize(inner.width + hookW + 8f, inner.height + topPad, inner.baseline + topPad)
            }
            is MathNode.SupSub -> {
                val baseSize = measure(node.base, paint, fontSize)
                val scriptFont = fontSize * 0.65f
                val supSize = node.sup?.let { measure(it, paint, scriptFont) }
                val subSize = node.sub?.let { measure(it, paint, scriptFont) }
                val scriptW = max(supSize?.width ?: 0f, subSize?.width ?: 0f)
                val extraTop = if (supSize != null) supSize.height * 0.45f else 0f
                val extraBottom = if (subSize != null) subSize.height * 0.40f else 0f
                BoxSize(
                    width = baseSize.width + scriptW + 2f,
                    height = baseSize.height + extraTop + extraBottom,
                    baseline = baseSize.baseline + extraTop
                )
            }
        }
    }

    fun draw(canvas: Canvas, node: MathNode, x: Float, baselineY: Float, paint: Paint, fontSize: Float) {
        paint.textSize = fontSize
        when (node) {
            is MathNode.Atom -> {
                canvas.drawText(node.text, x, baselineY, paint)
            }
            is MathNode.Row -> {
                var curX = x
                for (item in node.items) {
                    val sz = measure(item, paint, fontSize)
                    draw(canvas, item, curX, baselineY, paint, fontSize)
                    curX += sz.width
                }
            }
            is MathNode.Fraction -> {
                val subSize = fontSize * 0.80f
                val num = measure(node.numerator, paint, subSize)
                val den = measure(node.denominator, paint, subSize)
                val pad = fontSize * 0.25f
                val gap = fontSize * 0.16f
                val totalW = max(num.width, den.width) + pad * 2
                val barY = baselineY - fontSize * 0.28f

                val numX = x + (totalW - num.width) / 2f
                val numBaseline = barY - gap - (num.height - num.baseline)
                draw(canvas, node.numerator, numX, numBaseline, paint, subSize)

                val prevStroke = paint.strokeWidth
                paint.strokeWidth = max(2f, fontSize * 0.065f)
                canvas.drawLine(x + 4f, barY, x + totalW - 4f, barY, paint)
                paint.strokeWidth = prevStroke

                val denX = x + (totalW - den.width) / 2f
                val denBaseline = barY + gap + den.baseline
                draw(canvas, node.denominator, denX, denBaseline, paint, subSize)
            }
            is MathNode.Sqrt -> {
                val innerSize = fontSize * 0.94f
                val inner = measure(node.radicand, paint, innerSize)
                val hookW = fontSize * 0.52f
                val topY = baselineY - inner.baseline - fontSize * 0.14f
                val bottomY = baselineY + (inner.height - inner.baseline)

                val prevStroke = paint.strokeWidth
                val prevStyle = paint.style
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(2f, fontSize * 0.065f)

                val path = android.graphics.Path().apply {
                    moveTo(x + 2f, topY + inner.height * 0.55f)
                    lineTo(x + hookW * 0.42f, bottomY - 2f)
                    lineTo(x + hookW * 0.88f, topY)
                    lineTo(x + hookW + inner.width + 6f, topY)
                }
                canvas.drawPath(path, paint)

                paint.style = prevStyle
                paint.strokeWidth = prevStroke
                draw(canvas, node.radicand, x + hookW, baselineY, paint, innerSize)
            }
            is MathNode.SupSub -> {
                val baseSize = measure(node.base, paint, fontSize)
                draw(canvas, node.base, x, baselineY, paint, fontSize)
                val scriptFont = fontSize * 0.65f
                val scriptX = x + baseSize.width + 2f
                node.sup?.let {
                    draw(canvas, it, scriptX, baselineY - fontSize * 0.42f, paint, scriptFont)
                }
                node.sub?.let {
                    draw(canvas, it, scriptX, baselineY + fontSize * 0.24f, paint, scriptFont)
                }
            }
        }
    }

    fun renderCentered(
        canvas: Canvas,
        expression: String,
        rectLeft: Float,
        rectTop: Float,
        rectWidth: Float,
        rectHeight: Float,
        textColor: Int,
        bgColor: Int?
    ) {
        if (bgColor != null) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                rectLeft,
                rectTop,
                rectLeft + rectWidth,
                rectTop + rectHeight,
                18f,
                18f,
                bgPaint
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        val node = parse(expression)
        var fontSize = (rectHeight * 0.42f).coerceIn(18f, 54f)
        var measured = measure(node, paint, fontSize)
        val maxW = (rectWidth - 28f).coerceAtLeast(40f)
        val maxH = (rectHeight - 20f).coerceAtLeast(30f)
        if (measured.width > maxW || measured.height > maxH) {
            val scale = minOf(maxW / measured.width.coerceAtLeast(1f), maxH / measured.height.coerceAtLeast(1f))
            fontSize = (fontSize * scale).coerceAtLeast(14f)
            measured = measure(node, paint, fontSize)
        }
        val startX = rectLeft + (rectWidth - measured.width) / 2f
        val startBaseline = rectTop + (rectHeight - measured.height) / 2f + measured.baseline
        draw(canvas, node, startX, startBaseline, paint, fontSize)
    }
}
