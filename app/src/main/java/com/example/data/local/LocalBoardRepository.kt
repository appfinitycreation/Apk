package com.example.data.local

import android.content.Context
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class LocalBoardRepository(
    private val context: Context,
    private val dao: BoardDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    val allBoards: Flow<List<BoardEntity>> = dao.observeAllBoards()
    val recentActivity: Flow<List<ActivityLogEntity>> = dao.observeRecentActivity()

    suspend fun loadBoard(boardId: String): BoardDocument? = withContext(Dispatchers.IO) {
        val entity = dao.getBoardById(boardId) ?: return@withContext null
        decodeDocument(entity)
    }

    fun decodeDocument(entity: BoardEntity): BoardDocument {
        val pages = runCatching {
            json.decodeFromString<List<BoardPage>>(entity.pagesJson)
        }.getOrElse {
            listOf(
                BoardPage(
                    backgroundType = runCatching { BoardBackgroundType.valueOf(entity.backgroundType) }
                        .getOrDefault(BoardBackgroundType.WHITE),
                    backgroundColorHex = entity.backgroundColorHex
                )
            )
        }.ifEmpty { listOf(BoardPage()) }
        return BoardDocument(
            id = entity.id,
            title = entity.title,
            pages = pages,
            currentPageIndex = 0,
            favorite = entity.favorite,
            cloudSynced = entity.cloudSynced,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }

    fun encodePages(pages: List<BoardPage>): String = json.encodeToString(pages)

    fun decodePages(pagesJson: String): List<BoardPage> =
        runCatching { json.decodeFromString<List<BoardPage>>(pagesJson) }.getOrDefault(listOf(BoardPage()))

    suspend fun createNewBoard(
        title: String,
        backgroundType: BoardBackgroundType,
        backgroundColorHex: String,
        initialPages: List<BoardPage>? = null
    ): BoardDocument = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val pages = initialPages ?: listOf(
            BoardPage(
                name = "Page 1",
                backgroundType = backgroundType,
                backgroundColorHex = backgroundColorHex
            )
        )
        val doc = BoardDocument(
            id = id,
            title = title.ifBlank { "Untitled Board" },
            pages = pages,
            currentPageIndex = 0,
            favorite = false,
            cloudSynced = false,
            createdAt = now,
            updatedAt = now
        )
        saveBoard(doc, thumbnailPath = null, logAction = "Created", logDetail = "New board created")
        doc
    }

    suspend fun saveBoard(
        board: BoardDocument,
        thumbnailPath: String? = null,
        logAction: String? = null,
        logDetail: String? = null
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getBoardById(board.id)
        val firstPage = board.pages.firstOrNull() ?: BoardPage()
        val entity = BoardEntity(
            id = board.id,
            title = board.title,
            backgroundType = firstPage.backgroundType.name,
            backgroundColorHex = firstPage.backgroundColorHex,
            pageCount = board.pages.size,
            favorite = board.favorite,
            cloudSynced = board.cloudSynced,
            pagesJson = json.encodeToString(board.pages),
            thumbnailPath = thumbnailPath ?: existing?.thumbnailPath,
            createdAt = existing?.createdAt ?: board.createdAt,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertBoard(entity)
        if (logAction != null) {
            dao.insertActivity(
                ActivityLogEntity(
                    boardId = board.id,
                    boardTitle = board.title,
                    actionType = logAction,
                    detail = logDetail ?: "Updated board"
                )
            )
        }
    }

    suspend fun renameBoard(boardId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim().take(120)
        if (trimmed.isEmpty()) return@withContext
        dao.renameBoard(boardId, trimmed, System.currentTimeMillis())
        dao.insertActivity(
            ActivityLogEntity(
                boardId = boardId,
                boardTitle = trimmed,
                actionType = "Renamed",
                detail = "Board renamed to $trimmed"
            )
        )
    }

    suspend fun toggleFavorite(boardId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.updateFavorite(boardId, favorite, System.currentTimeMillis())
    }

    suspend fun duplicateBoard(boardId: String): BoardDocument? = withContext(Dispatchers.IO) {
        val original = loadBoard(boardId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = UUID.randomUUID().toString(),
            title = "${original.title} (Copy)",
            cloudSynced = false,
            createdAt = now,
            updatedAt = now
        )
        saveBoard(copy, logAction = "Created", logDetail = "Duplicated from ${original.title}")
        copy
    }

    suspend fun deleteBoard(boardId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getBoardById(boardId)
        existing?.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteBoard(boardId)
    }

    suspend fun logActivity(boardId: String, boardTitle: String, actionType: String, detail: String) =
        withContext(Dispatchers.IO) {
            dao.insertActivity(
                ActivityLogEntity(
                    boardId = boardId,
                    boardTitle = boardTitle,
                    actionType = actionType,
                    detail = detail
                )
            )
        }

    fun getBoardsAssetsDir(): File = File(context.filesDir, "boards").apply { mkdirs() }

    fun saveBoardImageAsset(bytes: ByteArray, extension: String = "png"): String {
        val dir = File(getBoardsAssetsDir(), "images").apply { mkdirs() }
        val file = File(dir, "img_${UUID.randomUUID()}.$extension")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun getBoardStorageBytes(): Long {
        return getBoardsAssetsDir().walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
