package com.example.ui.screens.history

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.BoardShareHelper
import com.example.data.local.BoardEntity
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.BoardSortOption
import com.example.ui.viewmodel.HomeHistoryViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HomeHistoryViewModel,
    hasWhiteboardSubscription: Boolean = false,
    onOpenSubscriptions: () -> Unit = {},
    onOpenBoard: (String) -> Unit,
    onRequestGoogleSignIn: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.historyState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Boards, 1=Recent Activity, 2=Cloud Sync
    var renamingBoard by remember { mutableStateOf<BoardEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingBoard by remember { mutableStateOf<BoardEntity?>(null) }

    val fmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }

    Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("history_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = { Text("My Boards & History", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = viewModel::toggleViewMode, modifier = Modifier.testTag("history_view_toggle")) {
                        Icon(if (state.gridView) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = "Toggle View", tint = Color.White)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = DeepNavyCard, contentColor = ElectricBlue) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("My Boards (${state.boards.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Activity") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Cloud Sync") })
            }

            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        label = { Text("Search boards…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("history_search_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardSortOption.entries.forEach { opt ->
                            FilterChip(
                                selected = state.sortOption == opt,
                                onClick = { viewModel.setSortOption(opt) },
                                label = { Text(opt.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    if (state.boards.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No saved boards yet. Create a new board from Home!", color = TextSecondaryDark)
                        }
                    } else if (state.gridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.boards, key = { it.id }) { entity ->
                                BoardCardItem(
                                    entity = entity,
                                    dateLabel = fmt.format(Date(entity.updatedAt)),
                                    onOpen = { onOpenBoard(entity.id) },
                                    onToggleFav = { viewModel.toggleFavorite(entity.id, !entity.favorite) },
                                    onRename = {
                                        renamingBoard = entity
                                        renameText = entity.title
                                    },
                                    onDuplicate = {
                                        viewModel.duplicateBoard(
                                            boardId = entity.id,
                                            hasWhiteboardSubscription = hasWhiteboardSubscription,
                                            onRequireSubscription = onOpenSubscriptions
                                        )
                                    },
                                    onShare = {
                                        scope.launch {
                                            viewModel.loadBoardDocument(entity.id)?.let { doc ->
                                                BoardShareHelper.sharePdf(context, doc, doc.pages.indices.toList(), true)
                                            }
                                        }
                                    },
                                    onDelete = { deletingBoard = entity }
                                )
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.boards, key = { it.id }) { entity ->
                                BoardCardItem(
                                    entity = entity,
                                    dateLabel = fmt.format(Date(entity.updatedAt)),
                                    onOpen = { onOpenBoard(entity.id) },
                                    onToggleFav = { viewModel.toggleFavorite(entity.id, !entity.favorite) },
                                    onRename = {
                                        renamingBoard = entity
                                        renameText = entity.title
                                    },
                                    onDuplicate = {
                                        viewModel.duplicateBoard(
                                            boardId = entity.id,
                                            hasWhiteboardSubscription = hasWhiteboardSubscription,
                                            onRequireSubscription = onOpenSubscriptions
                                        )
                                    },
                                    onShare = {
                                        scope.launch {
                                            viewModel.loadBoardDocument(entity.id)?.let { doc ->
                                                BoardShareHelper.sharePdf(context, doc, doc.pages.indices.toList(), true)
                                            }
                                        }
                                    },
                                    onDelete = { deletingBoard = entity }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    if (state.recentActivity.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Recent edits, renames, and exports appear here.", color = TextSecondaryDark)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.recentActivity, key = { it.id }) { log ->
                                Surface(
                                    onClick = { onOpenBoard(log.boardId) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavyCard,
                                    modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(12.dp))
                                ) {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${log.actionType}: ${log.boardTitle}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text(log.detail, color = TextSecondaryDark, fontSize = 12.sp)
                                        }
                                        Text(fmt.format(Date(log.timestamp)), color = TextSecondaryDark, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val user = Firebase.auth.currentUser
                    val kbUsed = (state.storageUsedBytes / 1024L).coerceAtLeast(0L)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = DeepNavyCard,
                        modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Cloud Backup & Sync", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Local board storage used: $kbUsed KB • ${state.boards.size} board(s)", color = TextSecondaryDark, fontSize = 13.sp)
                            if (user == null) {
                                Text("Sign in with Google to synchronize your boards across devices.", color = Color(0xFFFDE047), fontSize = 13.sp)
                                Button(onClick = onRequestGoogleSignIn, modifier = Modifier.fillMaxWidth().testTag("history_signin_btn")) {
                                    Text("Sign in with Google")
                                }
                            } else {
                                Text("Signed in as ${user.displayName ?: user.email ?: user.uid}", color = ElectricBlue, fontSize = 13.sp)
                                Button(onClick = viewModel::syncAllToCloud, modifier = Modifier.fillMaxWidth().testTag("history_sync_now_btn")) {
                                    Icon(Icons.Rounded.CloudSync, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sync All Boards Now")
                                }
                            }
                            state.syncStatusMessage?.let { msg ->
                                Text(msg, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    renamingBoard?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingBoard = null },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            title = { Text("Rename Board") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("Board Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameBoard(target.id, renameText)
                    renamingBoard = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingBoard = null }) { Text("Cancel") }
            }
        )
    }

    deletingBoard?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingBoard = null },
            containerColor = DeepNavySurface,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Delete \"${target.title}\"?") },
            text = { Text("This permanently deletes the board from this device and your cloud sync.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteBoard(target.id)
                    deletingBoard = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingBoard = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BoardCardItem(
    entity: BoardEntity,
    dateLabel: String,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val thumbBmp = remember(entity.thumbnailPath, entity.updatedAt) {
        entity.thumbnailPath?.let { path ->
            if (File(path).exists()) BitmapFactory.decodeFile(path) else null
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DeepNavyCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DeepNavyBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("history_board_card_${entity.id}")
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
            ) {
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp.asImageBitmap(),
                        contentDescription = entity.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
                IconButton(
                    onClick = onToggleFav,
                    modifier = Modifier.align(Alignment.TopEnd).size(34.dp)
                ) {
                    Icon(
                        if (entity.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (entity.favorite) GoldPremium else Color(0xFF475569)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entity.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${entity.pageCount} pg • $dateLabel", color = TextSecondaryDark, fontSize = 10.sp, maxLines = 1)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menuOpen = false; onRename() })
                        DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { menuOpen = false; onDuplicate() })
                        DropdownMenuItem(text = { Text("Share PDF") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menuOpen = false; onShare() })
                        DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
        }
    }
}
