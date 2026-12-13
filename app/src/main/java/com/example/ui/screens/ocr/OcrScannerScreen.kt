package com.example.ui.screens.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ocr.OcrLanguageMode
import com.example.ui.screens.tools.CameraCaptureDialog
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.OcrAndAiViewModel
import com.example.ui.viewmodel.OcrUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScannerScreen(
    viewModel: OcrAndAiViewModel,
    onInsertTextToBoard: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val sourceBitmap by viewModel.sourceBitmap.collectAsStateWithLifecycle()
    val languageMode by viewModel.ocrLanguage.collectAsStateWithLifecycle()
    val ocrState by viewModel.ocrState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Image, 1=Camera, 2=Handwriting
    var showCamera by remember { mutableStateOf(false) }

    // Handwriting strokes on built-in pad
    val padStrokes = remember { mutableStateListOf<List<Offset>>() }
    val activePadStroke = remember { mutableStateListOf<Offset>() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { bmp ->
                viewModel.scanBitmap(bmp, isHandwriting = false)
            }
        }
    }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("ocr_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("OCR Text Scanner", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = DeepNavyCard,
                contentColor = ElectricBlue
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Image OCR") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1; showCamera = true }, text = { Text("Camera Scan") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Handwriting") })
            }

            // Language selector
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OcrLanguageMode.entries.forEach { mode ->
                    FilterChip(
                        selected = languageMode == mode,
                        onClick = { viewModel.setOcrLanguage(mode) },
                        label = { Text(mode.label, fontSize = 12.sp) }
                    )
                }
            }

            if (selectedTab == 2) {
                Text("Write clearly with dark ink below, then tap Scan Handwriting:", color = TextSecondaryDark, fontSize = 12.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activePadStroke.clear()
                                        activePadStroke.add(offset)
                                    },
                                    onDrag = { change, _ ->
                                        activePadStroke.add(change.position)
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (activePadStroke.isNotEmpty()) {
                                            padStrokes.add(activePadStroke.toList())
                                            activePadStroke.clear()
                                        }
                                    }
                                )
                            }
                    ) {
                        fun drawList(pts: List<Offset>) {
                            if (pts.size < 2) return
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, Color.Black, style = Stroke(width = 8f, cap = StrokeCap.Round))
                        }
                        padStrokes.forEach { drawList(it) }
                        drawList(activePadStroke)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { padStrokes.clear() }, modifier = Modifier.weight(1f)) {
                        Text("Clear Pad", color = Color.White)
                    }
                    Button(
                        onClick = {
                            if (padStrokes.isNotEmpty()) {
                                val bmp = renderPadToBitmap(padStrokes.toList())
                                viewModel.scanBitmap(bmp, isHandwriting = true)
                            }
                        },
                        enabled = padStrokes.isNotEmpty(),
                        modifier = Modifier.weight(1.4f).testTag("scan_handwriting_btn")
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Handwriting")
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("ocr_pick_image_btn")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Image")
                    }
                    OutlinedButton(
                        onClick = { showCamera = true },
                        modifier = Modifier.weight(1f).testTag("ocr_camera_btn")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("Camera", color = Color.White)
                    }
                }

                sourceBitmap?.let { bmp ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepNavyCard)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "OCR Source Image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            onClick = { viewModel.rotateSourceBitmap(90f) },
                            shape = RoundedCornerShape(10.dp),
                            color = DeepNavySurface.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90", tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("Rotate", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Results Section
            when (val st = ocrState) {
                is OcrUiState.Idle -> {
                    Surface(shape = RoundedCornerShape(14.dp), color = DeepNavyCard, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Select an image, take a photo, or write on the handwriting pad to extract editable text.",
                            color = TextSecondaryDark,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is OcrUiState.Scanning -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = ElectricBlue)
                    }
                }
                is OcrUiState.Error -> {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF450A0A), modifier = Modifier.fillMaxWidth()) {
                        Text(st.message, color = Color(0xFFFCA5A5), modifier = Modifier.padding(14.dp))
                    }
                }
                is OcrUiState.Success -> {
                    st.warning?.let { warn ->
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF422006), modifier = Modifier.fillMaxWidth()) {
                            Text(warn, color = Color(0xFFFDE047), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                    OutlinedTextField(
                        value = st.text,
                        onValueChange = viewModel::updateExtractedText,
                        label = { Text("Recognized Text (Editable)") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("ocr_result_input")
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(st.text))
                                scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                            },
                            modifier = Modifier.weight(1f).testTag("ocr_copy_btn")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Copy", color = Color.White)
                        }
                        Button(
                            onClick = { onInsertTextToBoard(st.text) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                            modifier = Modifier.weight(1.4f).testTag("ocr_insert_board_btn")
                        ) {
                            Text("Insert to Board")
                        }
                    }
                }
            }
        }
    }

    if (showCamera) {
        CameraCaptureDialog(
            onCaptured = { bmp ->
                showCamera = false
                viewModel.scanBitmap(bmp, isHandwriting = false)
            },
            onDismiss = { showCamera = false }
        )
    }
}

private fun renderPadToBitmap(strokes: List<List<Offset>>): Bitmap {
    val bmp = Bitmap.createBitmap(1000, 460, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    strokes.forEach { pts ->
        if (pts.size >= 2) {
            val path = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            canvas.drawPath(path, paint)
        }
    }
    return bmp
}
