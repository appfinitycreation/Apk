package com.example.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferencesRepository
import com.example.ui.viewmodel.WhiteboardViewModel

@Composable
fun WhiteboardEditorScreen(
    boardId: String,
    viewModel: WhiteboardViewModel,
    localRepo: LocalBoardRepository,
    prefsRepo: UserPreferencesRepository,
    onNavigateBack: () -> Unit,
    onOpenOcrScanner: () -> Unit,
    onOpenAiSolver: () -> Unit,
    onOpenPdfExport: (String) -> Unit
) {
    LaunchedEffect(boardId) {
        if (boardId != "LIVE_ACTIVE") {
            viewModel.loadBoard(boardId)
        }
    }

    FullScreenWhiteboardWorkspace(
        viewModel = viewModel,
        localRepo = localRepo,
        prefsRepo = prefsRepo,
        onBackClick = {
            viewModel.saveNow(logEdit = false)
            onNavigateBack()
        },
        onOpenOcrScanner = onOpenOcrScanner,
        onOpenAiSolver = onOpenAiSolver,
        onOpenPdfExport = onOpenPdfExport
    )
}
