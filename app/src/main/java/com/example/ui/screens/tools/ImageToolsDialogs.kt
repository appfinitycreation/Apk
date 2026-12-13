package com.example.ui.screens.tools

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.export.BoardRenderer
import com.example.data.remote.WebImageRepository
import com.example.data.remote.WebImageResult
import com.example.domain.model.BoardPage
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.TextSecondaryDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.math.min

@Composable
fun CropBitmapDialog(
    sourceBitmap: Bitmap,
    onConfirm: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    var workingBitmap by remember(sourceBitmap) { mutableStateOf(sourceBitmap) }
    var aspectMode by remember { mutableIntStateOf(0) } // 0=Full, 1=1:1, 2=16:9, 3=4:3

    fun applyCropAndRotate(bmp: Bitmap, mode: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val targetRatio = when (mode) {
            1 -> 1f
            2 -> 16f / 9f
            3 -> 4f / 3f
            else -> return bmp
        }
        val currentRatio = w.toFloat() / h.coerceAtLeast(1)
        val cropW: Int
        val cropH: Int
        if (currentRatio > targetRatio) {
            cropH = h
            cropW = (h * targetRatio).toInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetRatio).toInt().coerceIn(1, h)
        }
        val startX = ((w - cropW) / 2).coerceAtLeast(0)
        val startY = ((h - cropH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(bmp, startX, startY, cropW, cropH)
    }

    val previewBitmap = remember(workingBitmap, aspectMode) {
        applyCropAndRotate(workingBitmap, aspectMode)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = DeepNavySurface,
            modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Prepare & Crop Image", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepNavyCard),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Cropped Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Original", "1:1", "16:9", "4:3").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = aspectMode == idx,
                            onClick = { aspectMode = idx },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(onClick = {
                        val m = Matrix().apply { postRotate(90f) }
                        workingBitmap = Bitmap.createBitmap(workingBitmap, 0, 0, workingBitmap.width, workingBitmap.height, m, true)
                    }) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("Rotate", color = Color.White)
                    }
                    Button(
                        onClick = { onConfirm(previewBitmap) },
                        modifier = Modifier.testTag("confirm_insert_image_btn")
                    ) {
                        Text("Insert to Board")
                    }
                }
            }
        }
    }
}

@Composable
fun CameraCaptureDialog(
    onCaptured: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val imageCapture = remember { ImageCapture.Builder().build() }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) errorMsg = "Camera permission is required to capture photos for your whiteboard."
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize().background(DeepNavyBg),
            color = DeepNavyBg
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Camera Capture", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(DeepNavyCard),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = capturedBitmap
                    when {
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Captured Photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        hasPermission -> {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).also { previewView ->
                                        val future = ProcessCameraProvider.getInstance(ctx)
                                        future.addListener({
                                            runCatching {
                                                val provider = future.get()
                                                val preview = Preview.Builder().build().apply {
                                                    surfaceProvider = previewView.surfaceProvider
                                                }
                                                provider.unbindAll()
                                                provider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                                    preview,
                                                    imageCapture
                                                )
                                            }.onFailure { e ->
                                                errorMsg = e.localizedMessage ?: "Camera unavailable on this device."
                                            }
                                        }, ContextCompat.getMainExecutor(ctx))
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(errorMsg ?: "Camera access needed", color = TextSecondaryDark)
                                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                                    Text("Grant Camera Permission")
                                }
                            }
                        }
                    }
                    errorMsg?.let { msg ->
                        if (hasPermission && capturedBitmap == null) {
                            Surface(color = Color.Black.copy(alpha = 0.7f), shape = RoundedCornerShape(12.dp)) {
                                Text(msg, color = Color(0xFFF87171), modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (capturedBitmap == null) {
                        Button(
                            onClick = {
                                imageCapture.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val buffer = image.planes[0].buffer
                                            val bytes = ByteArray(buffer.remaining())
                                            buffer.get(bytes)
                                            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                            val rot = image.imageInfo.rotationDegrees.toFloat()
                                            capturedBitmap = if (decoded != null && rot != 0f) {
                                                val m = Matrix().apply { postRotate(rot) }
                                                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                                            } else decoded
                                            image.close()
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            errorMsg = exception.localizedMessage ?: "Capture failed."
                                        }
                                    }
                                )
                            },
                            enabled = hasPermission,
                            modifier = Modifier.testTag("camera_shutter_btn")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Take Photo")
                            Spacer(Modifier.width(6.dp))
                            Text("Capture Photo")
                        }
                    } else {
                        OutlinedButton(onClick = { capturedBitmap = null }) {
                            Text("Retake", color = Color.White)
                        }
                        Button(onClick = { capturedBitmap?.let(onCaptured) }) {
                            Text("Use Photo")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebImageSearchSheet(
    onImageSelected: (bytes: ByteArray, attribution: String) -> Unit,
    onDismiss: () -> Unit
) {
    val repo = remember { WebImageRepository() }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WebImageResult>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var downloadingUrl by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepNavySurface,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Web Educational Images (Wikimedia Commons)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search diagrams, maps, science…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("web_image_search_input")
                )
                Button(
                    onClick = {
                        scope.launch {
                            isLoading = true
                            errorMsg = null
                            repo.search(query).fold(
                                onSuccess = {
                                    results = it
                                    if (it.isEmpty()) errorMsg = "No Creative Commons images matched \"$query\"."
                                },
                                onFailure = { e ->
                                    errorMsg = "Web image search unavailable: ${e.localizedMessage ?: "Check internet connection"}"
                                }
                            )
                            isLoading = false
                        }
                    },
                    enabled = query.isNotBlank() && !isLoading,
                    modifier = Modifier.testTag("web_image_search_btn")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search")
                }
            }

            if (isLoading) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricBlue)
                }
            } else if (errorMsg != null) {
                Text(errorMsg.orEmpty(), color = Color(0xFFFCA5A5), fontSize = 13.sp)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(results, key = { it.pageId }) { item ->
                        Surface(
                            onClick = {
                                if (downloadingUrl == null) {
                                    downloadingUrl = item.fullUrl
                                    scope.launch {
                                        repo.downloadImageBytes(item.fullUrl).fold(
                                            onSuccess = { bytes ->
                                                onImageSelected(bytes, "${item.artist} (${item.licenseName})")
                                                onDismiss()
                                            },
                                            onFailure = { e ->
                                                errorMsg = "Download failed: ${e.localizedMessage}"
                                            }
                                        )
                                        downloadingUrl = null
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = DeepNavyCard,
                            modifier = Modifier.border(1.dp, DeepNavyBorder, RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(105.dp).clip(RoundedCornerShape(8.dp))) {
                                    AsyncImage(
                                        model = item.thumbUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    if (downloadingUrl == item.fullUrl) {
                                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(item.title, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Text("${item.licenseName} • ${item.artist}", fontSize = 9.sp, color = TextSecondaryDark, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PresentationModeDialog(
    title: String,
    pages: List<BoardPage>,
    initialPageIndex: Int,
    onDismiss: () -> Unit
) {
    var currentIdx by remember { mutableIntStateOf(initialPageIndex.coerceIn(0, pages.lastIndex)) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var hideChrome by remember { mutableStateOf(false) }
    var spotlightPos by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec++
        }
    }

    val mins = elapsedSec / 60
    val secs = elapsedSec % 60
    val page = pages.getOrElse(currentIdx) { BoardPage() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { spotlightPos = it },
                            onDrag = { change, _ ->
                                spotlightPos = change.position
                                change.consume()
                            },
                            onDragEnd = { spotlightPos = null },
                            onDragCancel = { spotlightPos = null }
                        )
                    }
            ) {
                drawIntoCanvas { canvas ->
                    BoardRenderer.renderPage(canvas.nativeCanvas, page, size.width, size.height, includeBackground = true)
                }
                spotlightPos?.let { pos ->
                    drawCircle(color = Color.Red.copy(alpha = 0.35f), radius = 34f, center = pos)
                    drawCircle(color = Color.Red, radius = 14f, center = pos)
                }
            }

            if (!hideChrome) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepNavySurface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "%02d:%02d".format(mins, secs),
                            color = EmeraldLive,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        IconButton(onClick = { hideChrome = true }) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hide Controls", tint = Color.White)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Exit Presentation", tint = Color.White)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = DeepNavySurface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 22.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        IconButton(onClick = { if (currentIdx > 0) currentIdx-- }, enabled = currentIdx > 0) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous Slide", tint = Color.White)
                        }
                        Text("${currentIdx + 1} / ${pages.size}", color = Color.White, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { if (currentIdx < pages.lastIndex) currentIdx++ }, enabled = currentIdx < pages.lastIndex) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next Slide", tint = Color.White)
                        }
                    }
                }
            } else {
                IconButton(
                    onClick = { hideChrome = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepNavySurface.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "Show Controls", tint = Color.White)
                }
            }
        }
    }
}

fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
    val maxDim = 1600
    val scale = min(maxDim.toFloat() / bitmap.width.coerceAtLeast(1), maxDim.toFloat() / bitmap.height.coerceAtLeast(1))
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
    } else {
        bitmap
    }
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.PNG, 92, out)
    return out.toByteArray()
}
