package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BoardEntity
import com.example.data.local.FREE_WHITEBOARD_LIMIT
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.FirestoreBoardRepository
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
import com.example.domain.model.FormulaObject
import com.example.domain.model.ShapeKind
import com.example.domain.model.ShapeObject
import com.example.domain.model.TableObject
import com.example.domain.model.TextObject
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BoardSortOption(val label: String) {
    LAST_MODIFIED("Last Modified"),
    NAME_ASC("Name (A-Z)"),
    FAVORITES_FIRST("Favorites First")
}

data class HistoryUiState(
    val boards: List<BoardEntity> = emptyList(),
    val recentActivity: List<ActivityLogEntity> = emptyList(),
    val searchQuery: String = "",
    val sortOption: BoardSortOption = BoardSortOption.LAST_MODIFIED,
    val gridView: Boolean = true,
    val syncStatusMessage: String? = null,
    val storageUsedBytes: Long = 0L
)

class HomeHistoryViewModel(
    private val localRepo: LocalBoardRepository,
    val prefsRepo: UserPreferencesRepository,
    private val cloudRepo: FirestoreBoardRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserPreferences()
    )

    private val _searchQuery = MutableStateFlow("")
    private val _sortOption = MutableStateFlow(BoardSortOption.LAST_MODIFIED)
    private val _gridView = MutableStateFlow(true)
    private val _syncMessage = MutableStateFlow<String?>(null)

    val historyState: StateFlow<HistoryUiState> = combine(
        localRepo.allBoards,
        localRepo.recentActivity,
        _searchQuery,
        _sortOption,
        _gridView
    ) { boards, activity, query, sort, grid ->
        val filtered = boards.filter {
            query.isBlank() || it.title.contains(query, ignoreCase = true)
        }
        val sorted = when (sort) {
            BoardSortOption.LAST_MODIFIED -> filtered.sortedByDescending { it.updatedAt }
            BoardSortOption.NAME_ASC -> filtered.sortedBy { it.title.lowercase() }
            BoardSortOption.FAVORITES_FIRST -> filtered.sortedWith(
                compareByDescending<BoardEntity> { it.favorite }.thenByDescending { it.updatedAt }
            )
        }
        HistoryUiState(
            boards = sorted,
            recentActivity = activity,
            searchQuery = query,
            sortOption = sort,
            gridView = grid,
            syncStatusMessage = _syncMessage.value,
            storageUsedBytes = localRepo.getBoardStorageBytes()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = HistoryUiState()
    )

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSortOption(option: BoardSortOption) {
        _sortOption.value = option
    }

    fun toggleViewMode() {
        _gridView.value = !_gridView.value
    }

    fun effectiveBoardsUsed(): Int =
        maxOf(preferences.value.freeWhiteboardsUsed, historyState.value.boards.size)

    fun canCreateWhiteboard(hasWhiteboardSubscription: Boolean): Boolean =
        SubscriptionAccessGate.canCreateNewWhiteboard(
            hasWhiteboardSubscription = hasWhiteboardSubscription,
            freeBoardsUsed = effectiveBoardsUsed()
        )

    fun createNewBoard(
        title: String,
        bgType: BoardBackgroundType,
        bgHex: String,
        hasWhiteboardSubscription: Boolean,
        onRequireSubscription: () -> Unit,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val currentCount = historyState.value.boards.size
            val used = maxOf(preferences.value.freeWhiteboardsUsed, currentCount)
            if (!SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription, used)) {
                onRequireSubscription()
                return@launch
            }
            val doc = localRepo.createNewBoard(title, bgType, bgHex)
            prefsRepo.recordWhiteboardCreated(currentCount)
            onCreated(doc.id)
        }
    }

    fun createFromTemplate(
        templateName: String,
        hasWhiteboardSubscription: Boolean,
        onRequireSubscription: () -> Unit,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val currentCount = historyState.value.boards.size
            val used = maxOf(preferences.value.freeWhiteboardsUsed, currentCount)
            if (!SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription, used)) {
                onRequireSubscription()
                return@launch
            }
            val page = when (templateName) {
                "Quadratic Formula Lesson" -> BoardPage(
                    name = "Quadratic Formula",
                    backgroundType = BoardBackgroundType.GRID,
                    objects = listOf(
                        TextObject(x = 80f, y = 70f, width = 760f, height = 90f, text = "Quadratic Formula Lesson", fontSizeSp = 32f, bold = true, textColorHex = "#1E3A8A"),
                        FormulaObject(x = 80f, y = 180f, width = 740f, height = 160f, expression = "x = (-b ± √(b^2 - 4ac)) / (2a)"),
                        ShapeObject(x = 560f, y = 400f, width = 340f, height = 300f, kind = ShapeKind.COORDINATE_AXES, strokeColorHex = "#7C3AED")
                    )
                )
                "Marks & Grade Table" -> BoardPage(
                    name = "Class Report",
                    backgroundType = BoardBackgroundType.RULED,
                    objects = listOf(
                        TextObject(x = 80f, y = 70f, width = 620f, height = 80f, text = "Student Assessment Summary", fontSizeSp = 28f, bold = true),
                        TableObject(x = 80f, y = 190f, width = 820f, height = 420f)
                    )
                )
                "Graph & Geometry Sheet" -> BoardPage(
                    name = "Geometry Sheet",
                    backgroundType = BoardBackgroundType.GRAPH,
                    objects = listOf(
                        ShapeObject(x = 120f, y = 160f, width = 420f, height = 420f, kind = ShapeKind.COORDINATE_AXES, strokeColorHex = "#1E88E5"),
                        ShapeObject(x = 600f, y = 200f, width = 320f, height = 280f, kind = ShapeKind.TRIANGLE, strokeColorHex = "#10B981")
                    )
                )
                else -> BoardPage(
                    name = "Cornell Study Notes",
                    backgroundType = BoardBackgroundType.RULED,
                    objects = listOf(
                        TextObject(x = 80f, y = 70f, width = 780f, height = 85f, text = "Topic & Key Questions", fontSizeSp = 28f, bold = true, backgroundColorHex = "#FEF08A")
                    )
                )
            }
            val doc = localRepo.createNewBoard(
                title = templateName,
                backgroundType = page.backgroundType,
                backgroundColorHex = page.backgroundColorHex,
                initialPages = listOf(page)
            )
            prefsRepo.recordWhiteboardCreated(currentCount)
            onCreated(doc.id)
        }
    }

    fun renameBoard(boardId: String, title: String) {
        viewModelScope.launch { localRepo.renameBoard(boardId, title) }
    }

    fun toggleFavorite(boardId: String, favorite: Boolean) {
        viewModelScope.launch { localRepo.toggleFavorite(boardId, favorite) }
    }

    fun duplicateBoard(
        boardId: String,
        hasWhiteboardSubscription: Boolean,
        onRequireSubscription: () -> Unit
    ) {
        viewModelScope.launch {
            val currentCount = historyState.value.boards.size
            val used = maxOf(preferences.value.freeWhiteboardsUsed, currentCount)
            if (!SubscriptionAccessGate.canCreateNewWhiteboard(hasWhiteboardSubscription, used)) {
                onRequireSubscription()
                return@launch
            }
            localRepo.duplicateBoard(boardId)
            prefsRepo.recordWhiteboardCreated(currentCount)
        }
    }

    fun deleteBoard(boardId: String) {
        viewModelScope.launch {
            localRepo.deleteBoard(boardId)
            if (Firebase.auth.currentUser != null) {
                cloudRepo.deleteCloudBoard(boardId)
            }
        }
    }

    suspend fun loadBoardDocument(boardId: String): BoardDocument? = localRepo.loadBoard(boardId)

    fun syncAllToCloud() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid == null) {
            _syncMessage.value = "Sign in with Google on the Home screen to sync boards to your cloud account."
            return
        }
        viewModelScope.launch {
            _syncMessage.value = "Syncing boards…"
            val boards = historyState.value.boards
            var syncedCount = 0
            for (entity in boards) {
                val doc = localRepo.decodeDocument(entity)
                if (cloudRepo.syncBoardToCloud(doc).isSuccess) {
                    syncedCount++
                }
            }
            _syncMessage.value = "Synced $syncedCount board(s) to cloud."
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }
}

object SubscriptionAccessGate {
    fun canCreateNewWhiteboard(hasWhiteboardSubscription: Boolean, freeBoardsUsed: Int): Boolean =
        hasWhiteboardSubscription || freeBoardsUsed < FREE_WHITEBOARD_LIMIT

    fun remainingFreeWhiteboards(hasWhiteboardSubscription: Boolean, freeBoardsUsed: Int): Int =
        if (hasWhiteboardSubscription) Int.MAX_VALUE else (FREE_WHITEBOARD_LIMIT - freeBoardsUsed).coerceAtLeast(0)

    fun canHostLiveClass(hasLiveHostSubscription: Boolean): Boolean = hasLiveHostSubscription

    fun canJoinLiveClassAsParticipant(): Boolean = true
}
