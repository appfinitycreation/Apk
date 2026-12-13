package com.example.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

enum class OcrLanguageMode(val label: String) {
    ENGLISH("English / Latin"),
    HINDI_DEVANAGARI("Hindi / Devanagari")
}

data class OcrExtractionResult(
    val text: String,
    val lowConfidenceWarning: String? = null
)

class OcrScannerHelper {
    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val devanagariRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizeBitmap(
        bitmap: Bitmap,
        mode: OcrLanguageMode,
        isHandwritingMode: Boolean
    ): Result<OcrExtractionResult> {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = when (mode) {
                OcrLanguageMode.ENGLISH -> latinRecognizer
                OcrLanguageMode.HINDI_DEVANAGARI -> devanagariRecognizer
            }
            val visionText = recognizer.process(image).await()
            val extracted = visionText.text.trim()
            if (extracted.isEmpty()) {
                val msg = if (isHandwritingMode) {
                    "Could not clearly recognize handwriting. Try writing larger with darker ink or better lighting."
                } else {
                    "No readable text was detected in this image."
                }
                return Result.failure(IllegalStateException(msg))
            }

            // Compute average element confidence when available
            val confidences = visionText.textBlocks
                .flatMap { it.lines }
                .flatMap { it.elements }
                .mapNotNull { it.confidence }
            val avgConf = if (confidences.isNotEmpty()) confidences.average() else 1.0
            val warning = if (isHandwritingMode && avgConf < 0.65) {
                "Handwriting recognition confidence is low (${(avgConf * 100).toInt()}%). Please review and edit the text below."
            } else {
                null
            }

            Result.success(OcrExtractionResult(extracted, warning))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
