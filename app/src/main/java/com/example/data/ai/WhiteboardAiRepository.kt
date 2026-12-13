package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "WhiteboardAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GraphPoint(val x: Float, val y: Float)

data class MathSolutionResult(
    val problemStatement: String,
    val steps: List<String>,
    val finalAnswer: String,
    val formulaForBoard: String,
    val graphTitle: String,
    val graphPoints: List<GraphPoint>
)

class WhiteboardAiRepository {
    private val mathSchema = Schema.obj(
        properties = mapOf(
            "problemStatement" to Schema.string(description = "Normalized math equation or expression"),
            "steps" to Schema.array(
                items = Schema.string(),
                description = "Clear, concise step-by-step mathematical solution"
            ),
            "finalAnswer" to Schema.string(description = "Final simplified answer"),
            "formulaForBoard" to Schema.string(description = "Concise readable equation summary for whiteboard insertion"),
            "graphTitle" to Schema.string(description = "Title for plot if applicable, e.g. y = x^2 - 5x + 6"),
            "graphPoints" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "x" to Schema.double(),
                        "y" to Schema.double()
                    )
                ),
                description = "Up to 25 (x, y) coordinates to plot the function curve if applicable, or empty array"
            )
        ),
        optionalProperties = listOf("graphTitle", "graphPoints")
    )

    private fun mathConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = mathSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryMathModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = mathConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMathModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = mathConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun solveMath(equation: String, image: Bitmap? = null): Result<MathSolutionResult> {
        return try {
            val promptContent = content {
                if (image != null) {
                    image(image)
                }
                val extra = if (equation.isNotBlank()) "Problem: $equation" else "Read and solve the math problem shown in the image."
                text(
                    """
                    Solve the mathematics problem accurately step-by-step for a student on a smart whiteboard.
                    $extra
                    Provide clear numbered-style steps, the final answer, a clean formula summary, and if it is a 2D function or equation in x, provide 15-25 (x, y) sample points around its key roots/vertex.
                    """.trimIndent()
                )
            }
            val jsonText = runWithFallback(primaryMathModel, fallbackMathModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val obj = JSONObject(jsonText)
            val stepsJson = obj.optJSONArray("steps")
            val steps = buildList {
                if (stepsJson != null) {
                    for (i in 0 until stepsJson.length()) {
                        add(stepsJson.getString(i))
                    }
                }
            }
            val pointsJson = obj.optJSONArray("graphPoints")
            val points = buildList {
                if (pointsJson != null) {
                    for (i in 0 until pointsJson.length()) {
                        val pt = pointsJson.optJSONObject(i) ?: continue
                        add(GraphPoint(pt.optDouble("x", 0.0).toFloat(), pt.optDouble("y", 0.0).toFloat()))
                    }
                }
            }
            Result.success(
                MathSolutionResult(
                    problemStatement = obj.optString("problemStatement", equation),
                    steps = steps,
                    finalAnswer = obj.optString("finalAnswer", ""),
                    formulaForBoard = obj.optString("formulaForBoard", equation),
                    graphTitle = obj.optString("graphTitle", ""),
                    graphPoints = points
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Math solver timed out", e)
            Result.failure(Exception("AI Math Solver timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Math solver failed", e)
            Result.failure(e)
        }
    }

    suspend fun askAssistantStream(
        prompt: String,
        onChunk: (String) -> Unit
    ): Result<String> {
        return try {
            val fullText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(
                    """
                    You are a helpful classroom whiteboard teaching assistant. Give clear, concise, well-structured explanations suitable for placing on a classroom whiteboard.
                    Request: $prompt
                    """.trimIndent()
                ).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
                accumulated.toString()
            }
            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("Assistant returned an empty response."))
            } else {
                Result.success(fullText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Assistant timed out", e)
            Result.failure(Exception("AI Assistant timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Assistant failed", e)
            Result.failure(e)
        }
    }
}
