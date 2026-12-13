package com.example.ui.screens.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.GraphPoint
import com.example.ui.screens.tools.CameraCaptureDialog
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.MathAiUiState
import com.example.ui.viewmodel.OcrAndAiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiMathSolverScreen(
    viewModel: OcrAndAiViewModel,
    onInsertFormulaToBoard: (String) -> Unit,
    onInsertTextToBoard: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val mathState by viewModel.mathState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Math Solver, 1=AI Assistant
    var equationInput by remember { mutableStateOf("x^2 - 5x + 6 = 0") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showCamera by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { bmp ->
                attachedBitmap = bmp
                viewModel.solveMath(equationInput, bmp)
            }
        }
    }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("ai_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("AI Math & Study Assistant", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = DeepNavyCard,
                contentColor = ElectricBlue
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Math Solver") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("AI Assistant") })
            }

            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = equationInput,
                        onValueChange = { equationInput = it },
                        label = { Text("Type equation or word problem") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("math_equation_input")
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.solveMath(equationInput, attachedBitmap) },
                            modifier = Modifier.weight(1.3f).testTag("solve_math_btn")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Solve")
                        }
                        OutlinedButton(
                            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = "Photo", tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("Photo", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { showCamera = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Camera", tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("Scan", color = Color.White)
                        }
                    }

                    when (val st = mathState) {
                        is MathAiUiState.Idle -> {
                            Surface(shape = RoundedCornerShape(14.dp), color = DeepNavyCard, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "Enter an equation or snap a photo of a math problem for step-by-step solving and function graphing.",
                                    color = TextSecondaryDark,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                        is MathAiUiState.Loading -> {
                            Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = ElectricBlue)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Solving step-by-step…", color = TextSecondaryDark)
                                }
                            }
                        }
                        is MathAiUiState.Error -> {
                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF450A0A), modifier = Modifier.fillMaxWidth()) {
                                Text(st.message, color = Color(0xFFFCA5A5), modifier = Modifier.padding(14.dp))
                            }
                        }
                        is MathAiUiState.Success -> {
                            val res = st.result
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = DeepNavyCard,
                                modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Problem: ${res.problemStatement}", fontWeight = FontWeight.Bold, color = Color.White)
                                    res.steps.forEachIndexed { idx, step ->
                                        Text("${idx + 1}. $step", color = Color(0xFFE2E8F0), fontSize = 13.sp)
                                    }
                                    Surface(shape = RoundedCornerShape(10.dp), color = EmeraldLive.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "Answer: ${res.finalAnswer}",
                                            color = EmeraldLive,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    if (res.graphPoints.size >= 2) {
                                        Text(res.graphTitle.ifBlank { "Function Graph" }, fontWeight = FontWeight.SemiBold, color = ElectricBlue, fontSize = 13.sp)
                                        FunctionGraphView(points = res.graphPoints)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onInsertFormulaToBoard(res.formulaForBoard.ifBlank { res.finalAnswer }) },
                                            modifier = Modifier.weight(1f).testTag("add_formula_board_btn")
                                        ) { Text("Add Formula") }
                                        OutlinedButton(
                                            onClick = {
                                                val full = buildString {
                                                    appendLine(res.problemStatement)
                                                    res.steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
                                                    append("Answer: ${res.finalAnswer}")
                                                }
                                                onInsertTextToBoard(full)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Add Steps", color = Color.White) }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // AI Assistant tab
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Explain Quadratic Equations",
                            "Generate Geometry Notes",
                            "Quiz Me on Trigonometry"
                        ).forEach { chip ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.sendAssistantPrompt(chip) },
                                label = { Text(chip, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        chatMessages.forEach { msg ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (msg.isUser) ElectricBlue.copy(alpha = 0.25f) else DeepNavyCard,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        if (msg.isUser) "You" else "AI Assistant",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.isUser) ElectricBlue else EmeraldLive
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(msg.text, color = Color.White, fontSize = 13.sp)
                                    if (!msg.isUser) {
                                        Spacer(Modifier.height(6.dp))
                                        OutlinedButton(onClick = { onInsertTextToBoard(msg.text) }) {
                                            Text("Add to Board", fontSize = 11.sp, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                        streamingReply?.let { partial ->
                            if (partial.isNotEmpty()) {
                                Surface(shape = RoundedCornerShape(14.dp), color = DeepNavyCard, modifier = Modifier.fillMaxWidth()) {
                                    Text(partial, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                                }
                            } else {
                                CircularProgressIndicator(color = ElectricBlue)
                            }
                        }
                        chatError?.let { err ->
                            Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            label = { Text("Ask anything for your lesson…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("ai_chat_input")
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val text = chatInput
                                chatInput = ""
                                viewModel.sendAssistantPrompt(text)
                            },
                            enabled = chatInput.isNotBlank() && streamingReply == null,
                            modifier = Modifier.background(ElectricBlue, RoundedCornerShape(12.dp)).testTag("ai_chat_send_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White)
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
                attachedBitmap = bmp
                viewModel.solveMath(equationInput, bmp)
            },
            onDismiss = { showCamera = false }
        )
    }
}

@Composable
private fun FunctionGraphView(points: List<GraphPoint>) {
    Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth().height(180.dp)) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }.let { if (it == minX) minX + 1f else it }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }.let { if (it == minY) minY + 1f else it }

            fun toScreen(pt: GraphPoint): Offset {
                val sx = (pt.x - minX) / (maxX - minX) * size.width
                val sy = size.height - (pt.y - minY) / (maxY - minY) * size.height
                return Offset(sx, sy)
            }

            if (0f in minY..maxY) {
                val zy = size.height - (0f - minY) / (maxY - minY) * size.height
                drawLine(Color(0xFFCBD5E1), Offset(0f, zy), Offset(size.width, zy), strokeWidth = 2f)
            }
            if (0f in minX..maxX) {
                val zx = (0f - minX) / (maxX - minX) * size.width
                drawLine(Color(0xFFCBD5E1), Offset(zx, 0f), Offset(zx, size.height), strokeWidth = 2f)
            }

            val sorted = points.sortedBy { it.x }
            val path = Path().apply {
                val p0 = toScreen(sorted.first())
                moveTo(p0.x, p0.y)
                sorted.drop(1).forEach {
                    val p = toScreen(it)
                    lineTo(p.x, p.y)
                }
            }
            drawPath(path, color = ElectricBlue, style = Stroke(width = 4f))
        }
    }
}
