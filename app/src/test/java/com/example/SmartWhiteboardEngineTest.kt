package com.example

import com.example.data.billing.BillingManager
import com.example.domain.model.BoardPage
import com.example.domain.model.DrawStroke
import com.example.domain.model.ShapeKind
import com.example.domain.model.StrokePoint
import com.example.engine.FormulaEngine
import com.example.engine.MathNode
import com.example.engine.SmartShapeRecognizer
import com.example.engine.StrokeTransformEngine
import com.example.engine.UndoRedoManager
import com.example.ui.viewmodel.SubscriptionAccessGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SmartWhiteboardEngineTest {

    @Test
    fun recognizesCircleStroke() {
        val points = (0..36).map { deg ->
            val rad = Math.toRadians(deg * 10.0)
            StrokePoint(
                x = 500f + 120f * cos(rad).toFloat(),
                y = 500f + 120f * sin(rad).toFloat()
            )
        }
        val res = SmartShapeRecognizer.recognize(points)
        assertNotNull(res)
        assertEquals(ShapeKind.CIRCLE, res?.kind)
        assertTrue((res?.confidence ?: 0f) >= 0.72f)
    }

    @Test
    fun recognizesStraightLineStroke() {
        val points = (0..15).map { i ->
            StrokePoint(x = 100f + i * 25f, y = 200f + i * 10f)
        }
        val res = SmartShapeRecognizer.recognize(points)
        assertNotNull(res)
        assertEquals(ShapeKind.LINE, res?.kind)
    }

    @Test
    fun formulaParserBuildsFractionAndSqrt() {
        val node = FormulaEngine.parse("x = (-b ± √(b^2 - 4ac)) / (2a)")
        assertTrue(node is MathNode.Row)
        val fracNode = FormulaEngine.parse("frac(a + b, c)")
        assertTrue(fracNode is MathNode.Fraction)
    }

    @Test
    fun undoRedoRestoresPages() {
        val mgr = UndoRedoManager()
        val emptyPage = BoardPage(id = "p1")
        mgr.recordBeforeMutation(emptyPage)
        val afterDraw = emptyPage.copy(strokes = listOf(DrawStroke(id = "s1")))
        assertTrue(mgr.canUndo("p1"))
        val undone = mgr.undo(afterDraw)
        assertNotNull(undone)
        assertEquals(0, undone?.strokes?.size)
        assertTrue(mgr.canRedo("p1"))
        val redone = mgr.redo(undone!!)
        assertEquals(1, redone?.strokes?.size)
        assertNull(mgr.redo(redone!!))
    }

    @Test
    fun hitTestsScalesAndRotatesStrokeCleanly() {
        val stroke = DrawStroke(
            id = "st1",
            width = 6f,
            points = listOf(StrokePoint(100f, 100f), StrokePoint(200f, 100f))
        )
        val page = BoardPage(strokes = listOf(stroke))

        assertTrue(StrokeTransformEngine.hitTestStroke(stroke, 150f, 112f, extraTolerance = 20f))
        assertFalse(StrokeTransformEngine.hitTestStroke(stroke, 150f, 220f, extraTolerance = 20f))

        val (_, hitStroke) = StrokeTransformEngine.findTopHitElement(page, 150f, 105f)
        assertEquals("st1", hitStroke?.id)

        val bounds = StrokeTransformEngine.computeStrokeBounds(listOf(stroke))!!
        assertEquals(150f, bounds.centerX, 0.5f)
        assertEquals(100f, bounds.centerY, 0.5f)

        val scaled = StrokeTransformEngine.scaleStroke(stroke, bounds.centerX, bounds.centerY, 2f)
        assertEquals(50f, scaled.points[0].x, 0.5f)
        assertEquals(250f, scaled.points[1].x, 0.5f)

        val rotated = StrokeTransformEngine.rotateStroke(stroke, bounds.centerX, bounds.centerY, 90f)
        assertEquals(150f, rotated.points[0].x, 0.5f)
        assertEquals(50f, rotated.points[0].y, 0.5f)
        assertEquals(150f, rotated.points[1].x, 0.5f)
        assertEquals(150f, rotated.points[1].y, 0.5f)
    }

    @Test
    fun aptoideSubscriptionPlansMatchPricing() {
        val bySku = BillingManager.SUBSCRIPTION_PLANS.associateBy { it.skuId }
        assertEquals(4, bySku.size)
        assertEquals(49, bySku[BillingManager.SKU_WHITEBOARD_MONTHLY]?.priceInr)
        assertEquals(499, bySku[BillingManager.SKU_WHITEBOARD_YEARLY]?.priceInr)
        assertEquals(499, bySku[BillingManager.SKU_LIVE_HOST_MONTHLY]?.priceInr)
        assertEquals(4999, bySku[BillingManager.SKU_LIVE_HOST_YEARLY]?.priceInr)
        assertFalse(BillingManager.isPublicKeyConfigured("YOUR_APTOIDE_CONNECT_PUBLIC_KEY"))
        assertFalse(BillingManager.isPublicKeyConfigured(""))
    }

    @Test
    fun freeWhiteboardLimitAndLiveClassGating() {
        // First 5 whiteboards are free
        for (used in 0 until 5) {
            assertTrue(SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription = false, freeBoardsUsed = used))
        }
        assertEquals(5, SubscriptionAccessGate.remainingFreeWhiteboards(hasWhiteboardSubscription = false, freeBoardsUsed = 0))
        assertEquals(1, SubscriptionAccessGate.remainingFreeWhiteboards(hasWhiteboardSubscription = false, freeBoardsUsed = 4))
        assertEquals(0, SubscriptionAccessGate.remainingFreeWhiteboards(hasWhiteboardSubscription = false, freeBoardsUsed = 5))

        // After 5 whiteboards, creating another requires subscription
        assertFalse(SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription = false, freeBoardsUsed = 5))
        assertTrue(SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription = true, freeBoardsUsed = 12))

        // Hosting live class requires Live Host subscription; joining as participant is always free
        assertFalse(SubscriptionAccessGate.canHostLiveClass(hasLiveHostSubscription = false))
        assertTrue(SubscriptionAccessGate.canHostLiveClass(hasLiveHostSubscription = true))
        assertTrue(SubscriptionAccessGate.canJoinLiveClassAsParticipant())
    }
}
