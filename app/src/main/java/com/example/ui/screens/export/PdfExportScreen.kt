package com.example.ui.screens.export

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.export.BoardRenderer
import com.example.data.export.BoardShareHelper
import com.example.data.local.LocalBoardRepository
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
import com.example.ui.screens.tools.bitmapToPngBytes
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.WhiteboardViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfExportScreen(
    boardId: String,
    localRepo: LocalBoardRepository,
    whiteboardVm: WhiteboardViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var board by remember { mutableStateOf<BoardDocument?>(null) }
    var allPages by remember { mutableStateOf(true) }
    var pageSizeMode by remember { mutableIntStateOf(0) } // 0=A4, 1=16:9, 2=Letter
    var landscape by remember { mutableStateOf(false) }
    var includeBackground by remember { mutableStateOf(true) }
    var importedPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(boardId) {
        board = if (boardId.isNotBlank()) localRepo.loadBoard(boardId) else whiteboardVm.uiState.value.board
    }

    val targetDoc = board ?: whiteboardVm.uiState.value.board
    val targetPageIndices = if (allPages) {
        targetDoc.pages.indices.toList()
    } else {
        listOf(targetDoc.currentPageIndex.coerceIn(0, targetDoc.pages.lastIndex))
    }

    val (rawW, rawH) = when (pageSizeMode) {
        1 -> 720 to 1280
        2 -> 612 to 792
        else -> 595 to 842
    }
    val outW = if (landscape) maxOf(rawW, rawH) else minOf(rawW, rawH)
    val outH = if (landscape) minOf(rawW, rawH) else maxOf(rawW, rawH)

    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            scope.launch {
                val res = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        BoardRenderer.exportBoardToPdf(
                            board = targetDoc,
                            pageIndices = targetPageIndices,
                            pageWidthPt = outW,
                            pageHeightPt = outH,
                            includeBackground = includeBackground,
                            outputStream = stream
                        ).getOrThrow()
                    }
                }
                if (res.isSuccess) {
                    localRepo.logActivity(targetDoc.id, targetDoc.title, "Exported PDF", "Exported ${targetPageIndices.size} page(s)")
                    snackbar.showSnackbar("Saved PDF successfully!")
                } else {
                    snackbar.showSnackbar("Export failed: ${res.exceptionOrNull()?.localizedMessage}")
                }
            }
        }
    }

    val pdfImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                BoardRenderer.importPdfPages(context, uri).fold(
                    onSuccess = { bitmaps ->
                        importedPages = bitmaps
                        if (bitmaps.isEmpty()) snackbar.showSnackbar("No pages found in PDF.")
                    },
                    onFailure = { e ->
                        snackbar.showSnackbar("Failed to open PDF: ${e.localizedMessage}")
                    }
                )
            }
        }
    }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("pdf_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("PDF & Export Tools", fontWeight = FontWeight.Bold) }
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
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepNavyCard,
                modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Export Board: ${targetDoc.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("${targetDoc.pages.size} total page(s)", color = TextSecondaryDark, fontSize = 12.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = allPages, onClick = { allPages = true }, label = { Text("All Pages (${targetDoc.pages.size})") })
                        FilterChip(selected = !allPages, onClick = { allPages = false }, label = { Text("Current Page") })
                    }

                    Text("Page Size", color = TextSecondaryDark, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("A4", "16:9 Slide", "Letter").forEachIndexed { idx, label ->
                            FilterChip(selected = pageSizeMode == idx, onClick = { pageSizeMode = idx }, label = { Text(label) })
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Landscape Orientation", color = Color.White)
                        Switch(checked = landscape, onCheckedChange = { landscape = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Include Board Background & Grid", color = Color.White)
                        Switch(checked = includeBackground, onCheckedChange = { includeBackground = it })
                    }

                    Button(
                        onClick = { pdfSaver.launch("${targetDoc.title.replace(" ", "_")}.pdf") },
                        modifier = Modifier.fillMaxWidth().testTag("save_pdf_document_btn")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save PDF Document")
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    BoardShareHelper.sharePdf(context, targetDoc, targetPageIndices, includeBackground)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("Share PDF", color = Color.White, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val page = targetDoc.pages.getOrElse(targetDoc.currentPageIndex) { BoardPage() }
                                    val bmp = BoardRenderer.renderPageToBitmap(page, 1080, 1600, includeBackground)
                                    BoardShareHelper.shareBitmap(context, bmp, targetDoc.title)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Share PNG", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Import PDF Pages section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepNavyCard,
                modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Import & Annotate PDF", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Open any PDF from your device and tap a page to insert it directly onto your whiteboard for annotation.", color = TextSecondaryDark, fontSize = 12.sp)
                    Button(
                        onClick = { pdfImporter.launch(arrayOf("application/pdf")) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                        modifier = Modifier.fillMaxWidth().testTag("import_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose PDF File")
                    }

                    if (importedPages.isNotEmpty()) {
                        Text("Tap a PDF page to add to active board:", color = ElectricBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(importedPages) { idx, bmp ->
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, DeepNavyBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            val bytes = bitmapToPngBytes(bmp)
                                            val path = localRepo.saveBoardImageAsset(bytes)
                                            val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                                            whiteboardVm.addImage(path, ratio, "Imported PDF Page ${idx + 1}")
                                            scope.launch { snackbar.showSnackbar("Inserted PDF Page ${idx + 1} onto board!") }
                                        }
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "PDF Page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(110.dp)
                                    )
                                    Text("Page ${idx + 1}", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
