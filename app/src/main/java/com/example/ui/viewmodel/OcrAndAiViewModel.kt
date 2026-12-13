package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.MathSolutionResult
import com.example.data.ai.WhiteboardAiRepository
import com.example.data.ocr.OcrLanguageMode
import com.example.data.ocr.OcrScannerHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface OcrUiState {
    data object Idle : OcrUiState
    data object Scanning : OcrUiState
    data class Success(val text: String, val warning: String? = null) : OcrUiState
    data class Error(val message: String) : OcrUiState
}

sealed interface MathAiUiState {
    data object Idle : MathAiUiState
    data object Loading : MathAiUiState
    data class Success(val result: MathSolutionResult) : MathAiUiState
    data class Error(val message: String) : MathAiUiState
}

data class AiChatMessage(
    val isUser: Boolean,
    val text: String
)

class OcrAndAiViewModel(
    private val ocrHelper: OcrScannerHelper,
    private val aiRepo: WhiteboardAiRepository
) : ViewModel() {

    private val _sourceBitmap = MutableStateFlow<Bitmap?>(null)
    val sourceBitmap: StateFlow<Bitmap?> = _sourceBitmap.asStateFlow()

    private val _ocrLanguage = MutableStateFlow(OcrLanguageMode.ENGLISH)
    val ocrLanguage: StateFlow<OcrLanguageMode> = _ocrLanguage.asStateFlow()

    private val _ocrState = MutableStateFlow<OcrUiState>(OcrUiState.Idle)
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _mathState = MutableStateFlow<MathAiUiState>(MathAiUiState.Idle)
    val mathState: StateFlow<MathAiUiState> = _mathState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    fun setOcrLanguage(mode: OcrLanguageMode) {
        _ocrLanguage.value = mode
        _sourceBitmap.value?.let { scanBitmap(it, isHandwriting = false) }
    }

    fun scanBitmap(bitmap: Bitmap, isHandwriting: Boolean) {
        _sourceBitmap.value = bitmap
        _ocrState.value = OcrUiState.Scanning
        viewModelScope.launch {
            val result = ocrHelper.recognizeBitmap(bitmap, _ocrLanguage.value, isHandwriting)
            result.fold(
                onSuccess = { res ->
                    _ocrState.value = OcrUiState.Success(res.text, res.lowConfidenceWarning)
                },
                onFailure = { e ->
                    _ocrState.value = OcrUiState.Error(
                        e.localizedMessage ?: "Failed to extract text from image."
                    )
                }
            )
        }
    }

    fun rotateSourceBitmap(degrees: Float = 90f, isHandwriting: Boolean = false) {
        val current = _sourceBitmap.value ?: return
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
        scanBitmap(rotated, isHandwriting)
    }

    fun updateExtractedText(newText: String) {
        val current = _ocrState.value
        val warning = (current as? OcrUiState.Success)?.warning
        _ocrState.value = OcrUiState.Success(newText, warning)
    }

    fun solveMath(equation: String, image: Bitmap? = null) {
        _mathState.value = MathAiUiState.Loading
        viewModelScope.launch {
            val result = aiRepo.solveMath(equation, image)
            result.fold(
                onSuccess = { _mathState.value = MathAiUiState.Success(it) },
                onFailure = { e ->
                    _mathState.value = MathAiUiState.Error(
                        e.localizedMessage ?: "AI Math Solver encountered an error."
                    )
                }
            )
        }
    }

    fun sendAssistantPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        _chatError.value = null
        _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = true, text = trimmed)
        _streamingReply.value = ""
        viewModelScope.launch {
            val result = aiRepo.askAssistantStream(trimmed) { partial ->
                _streamingReply.value = partial
            }
            _streamingReply.value = null
            result.fold(
                onSuccess = { reply ->
                    _chatMessages.value = _chatMessages.value + AiChatMessage(isUser = false, text = reply)
                },
                onFailure = { e ->
                    _chatError.value = e.localizedMessage ?: "AI Assistant request failed."
                }
            )
        }
    }
}
