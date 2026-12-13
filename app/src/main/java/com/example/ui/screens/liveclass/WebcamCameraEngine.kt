package com.example.ui.screens.liveclass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * Binds CameraX preview and low-bandwidth square frame sampling for Live Classroom webcam streaming.
 */
@Composable
fun LiveCameraStreamer(
    active: Boolean,
    facingFront: Boolean,
    showLocalPreview: Boolean,
    modifier: Modifier = Modifier,
    onFrameEncoded: (String) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFrame by rememberUpdatedState(onFrameEncoded)
    val currentOnError by rememberUpdatedState(onCameraError)
    val executor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            executor.shutdown()
        }
    }

    LaunchedEffect(active, facingFront) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                provider.unbindAll()
                if (!active) return@runCatching

                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                var lastSentAt = 0L
                analysis.setAnalyzer(executor) { proxy ->
                    try {
                        val now = System.currentTimeMillis()
                        if (now - lastSentAt >= 480L) {
                            lastSentAt = now
                            val encoded = encodeSquareFrame(proxy, mirrorHorizontal = facingFront)
                            if (encoded.isNotEmpty()) {
                                ContextCompat.getMainExecutor(context).execute {
                                    currentOnFrame(encoded)
                                }
                            }
                        }
                    } finally {
                        proxy.close()
                    }
                }

                val selector = if (facingFront) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }.onFailure { err ->
                currentOnError(err.localizedMessage ?: "Camera unavailable.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    if (active) {
        Box(modifier = modifier.alpha(if (showLocalPreview) 1f else 0f)) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun encodeSquareFrame(proxy: ImageProxy, mirrorHorizontal: Boolean): String {
    val raw = runCatching { proxy.toBitmap() }.getOrNull() ?: return ""
    val matrix = Matrix().apply {
        val deg = proxy.imageInfo.rotationDegrees.toFloat()
        if (deg != 0f) postRotate(deg)
        if (mirrorHorizontal) postScale(-1f, 1f)
    }
    val oriented = if (!matrix.isIdentity) {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    } else {
        raw
    }
    val side = min(oriented.width, oriented.height).coerceAtLeast(1)
    val x = ((oriented.width - side) / 2).coerceAtLeast(0)
    val y = ((oriented.height - side) / 2).coerceAtLeast(0)
    val cropped = Bitmap.createBitmap(oriented, x, y, side, side)
    val scaled = Bitmap.createScaledBitmap(cropped, 160, 160, true)

    val stream = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 46, stream)
    val bytes = stream.toByteArray()

    if (oriented !== raw) oriented.recycle()
    if (cropped !== oriented) cropped.recycle()
    if (scaled !== cropped) scaled.recycle()
    raw.recycle()

    return Base64.encodeToString(bytes, Base64.NO_WRAP)
}

fun decodeWebcamFrame(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
