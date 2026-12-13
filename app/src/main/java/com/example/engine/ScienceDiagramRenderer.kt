package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

data class ScienceCatalogItem(
    val key: String,
    val title: String,
    val category: String,
    val accentHex: String
)

object ScienceDiagramCatalog {
    val items = listOf(
        // Biology
        ScienceCatalogItem("human_heart", "Human Heart", "Biology", "#EF4444"),
        ScienceCatalogItem("human_brain", "Human Brain", "Biology", "#EC4899"),
        ScienceCatalogItem("plant_cell", "Plant Cell", "Biology", "#10B981"),
        ScienceCatalogItem("animal_cell", "Animal Cell", "Biology", "#8B5CF6"),
        ScienceCatalogItem("photosynthesis", "Photosynthesis", "Biology", "#22C55E"),
        ScienceCatalogItem("water_cycle", "Water Cycle", "Biology", "#0EA5E9"),
        // Chemistry
        ScienceCatalogItem("atom_bohr", "Bohr Atom", "Chemistry", "#3B82F6"),
        ScienceCatalogItem("benzene_ring", "Benzene Ring", "Chemistry", "#6366F1"),
        ScienceCatalogItem("water_molecule", "H₂O Molecule", "Chemistry", "#06B6D4"),
        ScienceCatalogItem("beaker_reaction", "Lab Flask", "Chemistry", "#14B8A6"),
        // Physics & Circuits
        ScienceCatalogItem("solar_system", "Solar System", "Physics", "#F59E0B"),
        ScienceCatalogItem("prism_refraction", "Light Prism", "Physics", "#8B5CF6"),
        ScienceCatalogItem("circuit_resistor", "Resistor", "Circuits", "#1E88E5"),
        ScienceCatalogItem("circuit_battery", "Battery Cell", "Circuits", "#10B981"),
        ScienceCatalogItem("circuit_capacitor", "Capacitor", "Circuits", "#06B6D4"),
        ScienceCatalogItem("circuit_bulb", "Lamp / Bulb", "Circuits", "#FACC15"),
        // Education Stickers
        ScienceCatalogItem("sticker_bulb", "Idea Bulb", "Stickers", "#F59E0B"),
        ScienceCatalogItem("sticker_star", "Gold Star", "Stickers", "#EAB308"),
        ScienceCatalogItem("sticker_trophy", "Trophy", "Stickers", "#F59E0B"),
        ScienceCatalogItem("sticker_books", "Books", "Stickers", "#EF4444"),
        ScienceCatalogItem("sticker_globe", "Globe", "Stickers", "#0EA5E9"),
        ScienceCatalogItem("sticker_grad", "Grad Cap", "Stickers", "#3B82F6")
    )

    fun renderDiagram(
        canvas: Canvas,
        key: String,
        title: String,
        accentHex: String,
        left: Float,
        top: Float,
        width: Float,
        height: Float
    ) {
        val cx = left + width / 2f
        val cy = top + height * 0.44f
        val r = minOf(width, height) * 0.34f
        val accent = runCatching { Color.parseColor(accentHex) }.getOrDefault(Color.parseColor("#1E88E5"))

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val rect = RectF(left, top, left + width, top + height)
        canvas.drawRoundRect(rect, 20f, 20f, cardBg)
        canvas.drawRoundRect(rect, 20f, 20f, cardBorder)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(2.5f, r * 0.07f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = (height * 0.11f).coerceIn(13f, 26f)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        when (key) {
            "plant_cell" -> {
                fill.color = Color.parseColor("#BBF7D0")
                stroke.color = Color.parseColor("#15803D")
                val cellRect = RectF(cx - r * 1.1f, cy - r * 0.85f, cx + r * 1.1f, cy + r * 0.85f)
                canvas.drawRoundRect(cellRect, r * 0.28f, r * 0.28f, fill)
                canvas.drawRoundRect(cellRect, r * 0.28f, r * 0.28f, stroke)
                fill.color = Color.parseColor("#A855F7")
                canvas.drawCircle(cx - r * 0.35f, cy - r * 0.1f, r * 0.28f, fill)
                fill.color = Color.parseColor("#38BDF8")
                canvas.drawOval(RectF(cx + r * 0.05f, cy - r * 0.45f, cx + r * 0.78f, cy + r * 0.42f), fill)
                fill.color = Color.parseColor("#16A34A")
                canvas.drawOval(RectF(cx - r * 0.75f, cy + r * 0.3f, cx - r * 0.3f, cy + r * 0.55f), fill)
            }
            "animal_cell" -> {
                fill.color = Color.parseColor("#EDE9FE")
                stroke.color = Color.parseColor("#7C3AED")
                canvas.drawCircle(cx, cy, r * 0.9f, fill)
                canvas.drawCircle(cx, cy, r * 0.9f, stroke)
                fill.color = Color.parseColor("#9333EA")
                canvas.drawCircle(cx, cy, r * 0.32f, fill)
                fill.color = Color.parseColor("#F97316")
                canvas.drawOval(RectF(cx - r * 0.65f, cy - r * 0.4f, cx - r * 0.32f, cy - r * 0.18f), fill)
                canvas.drawOval(RectF(cx + r * 0.32f, cy + r * 0.15f, cx + r * 0.68f, cy + r * 0.38f), fill)
            }
            "human_heart" -> {
                fill.color = Color.parseColor("#EF4444")
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.82f)
                    cubicTo(cx - r * 1.1f, cy + r * 0.2f, cx - r * 0.9f, cy - r * 0.75f, cx, cy - r * 0.22f)
                    cubicTo(cx + r * 0.9f, cy - r * 0.75f, cx + r * 1.1f, cy + r * 0.2f, cx, cy + r * 0.82f)
                }
                canvas.drawPath(heart, fill)
                stroke.color = Color.parseColor("#2563EB")
                canvas.drawLine(cx - r * 0.25f, cy - r * 0.3f, cx - r * 0.25f, cy - r * 0.85f, stroke)
                stroke.color = Color.parseColor("#B91C1C")
                canvas.drawLine(cx + r * 0.2f, cy - r * 0.3f, cx + r * 0.35f, cy - r * 0.88f, stroke)
            }
            "human_brain" -> {
                fill.color = Color.parseColor("#F9A8D4")
                stroke.color = Color.parseColor("#DB2777")
                canvas.drawOval(RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 0.65f), fill)
                canvas.drawOval(RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 0.65f), stroke)
                canvas.drawLine(cx, cy - r * 0.68f, cx, cy + r * 0.6f, stroke)
                canvas.drawArc(RectF(cx - r * 0.65f, cy - r * 0.35f, cx - r * 0.1f, cy + r * 0.2f), 0f, 200f, false, stroke)
                canvas.drawArc(RectF(cx + r * 0.1f, cy - r * 0.35f, cx + r * 0.65f, cy + r * 0.2f), 160f, 200f, false, stroke)
            }
            "photosynthesis" -> {
                fill.color = Color.parseColor("#FACC15")
                canvas.drawCircle(cx - r * 0.7f, cy - r * 0.55f, r * 0.28f, fill)
                fill.color = Color.parseColor("#22C55E")
                val leaf = Path().apply {
                    moveTo(cx - r * 0.2f, cy + r * 0.6f)
                    quadTo(cx - r * 0.5f, cy - r * 0.2f, cx + r * 0.6f, cy - r * 0.4f)
                    quadTo(cx + r * 0.5f, cy + r * 0.5f, cx - r * 0.2f, cy + r * 0.6f)
                }
                canvas.drawPath(leaf, fill)
                stroke.color = Color.parseColor("#15803D")
                canvas.drawLine(cx - r * 0.2f, cy + r * 0.6f, cx + r * 0.45f, cy - r * 0.25f, stroke)
            }
            "water_cycle" -> {
                fill.color = Color.parseColor("#BAE6FD")
                canvas.drawCircle(cx - r * 0.3f, cy - r * 0.4f, r * 0.3f, fill)
                canvas.drawCircle(cx, cy - r * 0.5f, r * 0.36f, fill)
                canvas.drawCircle(cx + r * 0.35f, cy - r * 0.38f, r * 0.28f, fill)
                fill.color = Color.parseColor("#0284C7")
                canvas.drawRect(cx - r, cy + r * 0.45f, cx + r, cy + r * 0.78f, fill)
                stroke.color = Color.parseColor("#0EA5E9")
                canvas.drawLine(cx - r * 0.2f, cy, cx - r * 0.2f, cy + r * 0.3f, stroke)
                canvas.drawLine(cx + r * 0.2f, cy, cx + r * 0.2f, cy + r * 0.3f, stroke)
            }
            "atom_bohr" -> {
                stroke.color = Color.parseColor("#3B82F6")
                for (angle in listOf(0f, 60f, 120f)) {
                    canvas.save()
                    canvas.rotate(angle, cx, cy)
                    canvas.drawOval(RectF(cx - r, cy - r * 0.36f, cx + r, cy + r * 0.36f), stroke)
                    canvas.restore()
                }
                fill.color = Color.parseColor("#EF4444")
                canvas.drawCircle(cx, cy, r * 0.18f, fill)
            }
            "benzene_ring" -> {
                stroke.color = Color.parseColor("#312E81")
                val hex = Path()
                for (i in 0..5) {
                    val a = Math.toRadians((60 * i - 30).toDouble())
                    val px = cx + r * 0.8f * cos(a).toFloat()
                    val py = cy + r * 0.8f * sin(a).toFloat()
                    if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                hex.close()
                canvas.drawPath(hex, stroke)
                canvas.drawCircle(cx, cy, r * 0.46f, stroke)
            }
            "water_molecule" -> {
                stroke.color = Color.parseColor("#475569")
                val h1x = cx - r * 0.65f
                val h1y = cy + r * 0.42f
                val h2x = cx + r * 0.65f
                val h2y = cy + r * 0.42f
                canvas.drawLine(cx, cy - r * 0.2f, h1x, h1y, stroke)
                canvas.drawLine(cx, cy - r * 0.2f, h2x, h2y, stroke)
                fill.color = Color.parseColor("#EF4444")
                canvas.drawCircle(cx, cy - r * 0.2f, r * 0.34f, fill)
                fill.color = Color.parseColor("#38BDF8")
                canvas.drawCircle(h1x, h1y, r * 0.22f, fill)
                canvas.drawCircle(h2x, h2y, r * 0.22f, fill)
            }
            "beaker_reaction" -> {
                stroke.color = Color.parseColor("#0F766E")
                val flask = Path().apply {
                    moveTo(cx - r * 0.24f, cy - r * 0.75f)
                    lineTo(cx - r * 0.24f, cy - r * 0.2f)
                    lineTo(cx - r * 0.78f, cy + r * 0.68f)
                    lineTo(cx + r * 0.78f, cy + r * 0.68f)
                    lineTo(cx + r * 0.24f, cy - r * 0.2f)
                    lineTo(cx + r * 0.24f, cy - r * 0.75f)
                }
                fill.color = Color.parseColor("#2DD4BF")
                val liquid = Path().apply {
                    moveTo(cx - r * 0.48f, cy + r * 0.18f)
                    lineTo(cx - r * 0.75f, cy + r * 0.66f)
                    lineTo(cx + r * 0.75f, cy + r * 0.66f)
                    lineTo(cx + r * 0.48f, cy + r * 0.18f)
                    close()
                }
                canvas.drawPath(liquid, fill)
                canvas.drawPath(flask, stroke)
            }
            "solar_system" -> {
                fill.color = Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(cx - r * 1.15f, cy - r * 0.8f, cx + r * 1.15f, cy + r * 0.8f), 14f, 14f, fill)
                stroke.color = Color.parseColor("#475569")
                stroke.strokeWidth = 2f
                canvas.drawCircle(cx, cy, r * 0.45f, stroke)
                canvas.drawCircle(cx, cy, r * 0.75f, stroke)
                fill.color = Color.parseColor("#FACC15")
                canvas.drawCircle(cx, cy, r * 0.22f, fill)
                fill.color = Color.parseColor("#38BDF8")
                canvas.drawCircle(cx + r * 0.45f, cy, r * 0.09f, fill)
                fill.color = Color.parseColor("#F97316")
                canvas.drawCircle(cx - r * 0.54f, cy - r * 0.52f, r * 0.11f, fill)
            }
            "prism_refraction" -> {
                stroke.color = Color.parseColor("#334155")
                val tri = Path().apply {
                    moveTo(cx, cy - r * 0.72f)
                    lineTo(cx - r * 0.72f, cy + r * 0.62f)
                    lineTo(cx + r * 0.72f, cy + r * 0.62f)
                    close()
                }
                fill.color = Color.parseColor("#E0F2FE")
                canvas.drawPath(tri, fill)
                canvas.drawPath(tri, stroke)
                stroke.color = Color.parseColor("#94A3B8")
                canvas.drawLine(cx - r * 1.05f, cy + r * 0.1f, cx - r * 0.35f, cy, stroke)
                val colors = listOf("#EF4444", "#F59E0B", "#22C55E", "#3B82F6", "#8B5CF6")
                colors.forEachIndexed { idx, c ->
                    stroke.color = Color.parseColor(c)
                    canvas.drawLine(cx + r * 0.32f, cy - r * 0.05f, cx + r * 1.08f, cy - r * 0.28f + idx * r * 0.16f, stroke)
                }
            }
            "circuit_resistor" -> {
                stroke.color = Color.parseColor("#1E3A8A")
                val p = Path().apply {
                    moveTo(cx - r, cy)
                    lineTo(cx - r * 0.6f, cy)
                    lineTo(cx - r * 0.45f, cy - r * 0.32f)
                    lineTo(cx - r * 0.2f, cy + r * 0.32f)
                    lineTo(cx + r * 0.05f, cy - r * 0.32f)
                    lineTo(cx + r * 0.3f, cy + r * 0.32f)
                    lineTo(cx + r * 0.5f, cy - r * 0.32f)
                    lineTo(cx + r * 0.6f, cy)
                    lineTo(cx + r, cy)
                }
                canvas.drawPath(p, stroke)
            }
            "circuit_battery" -> {
                stroke.color = Color.parseColor("#047857")
                canvas.drawLine(cx - r, cy, cx - r * 0.18f, cy, stroke)
                canvas.drawLine(cx - r * 0.18f, cy - r * 0.55f, cx - r * 0.18f, cy + r * 0.55f, stroke)
                stroke.strokeWidth = stroke.strokeWidth * 1.8f
                canvas.drawLine(cx + r * 0.18f, cy - r * 0.28f, cx + r * 0.18f, cy + r * 0.28f, stroke)
                stroke.strokeWidth = stroke.strokeWidth / 1.8f
                canvas.drawLine(cx + r * 0.18f, cy, cx + r, cy, stroke)
            }
            "circuit_capacitor" -> {
                stroke.color = Color.parseColor("#0369A1")
                canvas.drawLine(cx - r, cy, cx - r * 0.15f, cy, stroke)
                canvas.drawLine(cx - r * 0.15f, cy - r * 0.55f, cx - r * 0.15f, cy + r * 0.55f, stroke)
                canvas.drawLine(cx + r * 0.15f, cy - r * 0.55f, cx + r * 0.15f, cy + r * 0.55f, stroke)
                canvas.drawLine(cx + r * 0.15f, cy, cx + r, cy, stroke)
            }
            "circuit_bulb", "sticker_bulb" -> {
                fill.color = Color.parseColor("#FEF08A")
                stroke.color = Color.parseColor("#CA8A04")
                canvas.drawCircle(cx, cy - r * 0.12f, r * 0.56f, fill)
                canvas.drawCircle(cx, cy - r * 0.12f, r * 0.56f, stroke)
                fill.color = Color.parseColor("#64748B")
                canvas.drawRoundRect(RectF(cx - r * 0.24f, cy + r * 0.42f, cx + r * 0.24f, cy + r * 0.72f), 6f, 6f, fill)
            }
            "sticker_star" -> {
                fill.color = Color.parseColor("#FACC15")
                stroke.color = Color.parseColor("#CA8A04")
                val star = createStarPath(cx, cy, r * 0.85f, r * 0.4f)
                canvas.drawPath(star, fill)
                canvas.drawPath(star, stroke)
            }
            "sticker_trophy" -> {
                fill.color = Color.parseColor("#F59E0B")
                canvas.drawRoundRect(RectF(cx - r * 0.5f, cy - r * 0.65f, cx + r * 0.5f, cy + r * 0.18f), 14f, 14f, fill)
                canvas.drawRect(cx - r * 0.14f, cy + r * 0.18f, cx + r * 0.14f, cy + r * 0.56f, fill)
                canvas.drawRoundRect(RectF(cx - r * 0.45f, cy + r * 0.56f, cx + r * 0.45f, cy + r * 0.76f), 6f, 6f, fill)
            }
            "sticker_books" -> {
                fill.color = Color.parseColor("#EF4444")
                canvas.drawRoundRect(RectF(cx - r * 0.75f, cy - r * 0.4f, cx + r * 0.75f, cy), 8f, 8f, fill)
                fill.color = Color.parseColor("#22C55E")
                canvas.drawRoundRect(RectF(cx - r * 0.68f, cy + r * 0.06f, cx + r * 0.78f, cy + r * 0.46f), 8f, 8f, fill)
            }
            "sticker_globe" -> {
                fill.color = Color.parseColor("#38BDF8")
                canvas.drawCircle(cx, cy, r * 0.72f, fill)
                fill.color = Color.parseColor("#22C55E")
                canvas.drawOval(RectF(cx - r * 0.35f, cy - r * 0.45f, cx + r * 0.1f, cy + r * 0.25f), fill)
                canvas.drawOval(RectF(cx + r * 0.1f, cy - r * 0.15f, cx + r * 0.52f, cy + r * 0.45f), fill)
            }
            else -> {
                // sticker_grad
                fill.color = Color.parseColor("#1D4ED8")
                val cap = Path().apply {
                    moveTo(cx, cy - r * 0.55f)
                    lineTo(cx + r * 0.9f, cy - r * 0.1f)
                    lineTo(cx, cy + r * 0.35f)
                    lineTo(cx - r * 0.9f, cy - r * 0.1f)
                    close()
                }
                canvas.drawPath(cap, fill)
                fill.color = Color.parseColor("#FACC15")
                canvas.drawCircle(cx + r * 0.68f, cy + r * 0.38f, r * 0.14f, fill)
            }
        }

        canvas.drawText(title, cx, top + height - height * 0.08f, labelPaint)
    }

    private fun createStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path {
        val path = Path()
        for (i in 0 until 10) {
            val radius = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 36 - 90).toDouble())
            val x = cx + radius * cos(angle).toFloat()
            val y = cy + radius * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}
