package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BoardDao {
    @Query("SELECT * FROM boards ORDER BY updatedAt DESC")
    fun observeAllBoards(): Flow<List<BoardEntity>>

    @Query("SELECT * FROM boards WHERE id = :boardId LIMIT 1")
    suspend fun getBoardById(boardId: String): BoardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoard(board: BoardEntity)

    @Query("DELETE FROM boards WHERE id = :boardId")
    suspend fun deleteBoard(boardId: String)

    @Query("UPDATE boards SET title = :title, updatedAt = :updatedAt WHERE id = :boardId")
    suspend fun renameBoard(boardId: String, title: String, updatedAt: Long)

    @Query("UPDATE boards SET favorite = :favorite, updatedAt = :updatedAt WHERE id = :boardId")
    suspend fun updateFavorite(boardId: String, favorite: Boolean, updatedAt: Long)

    @Query("UPDATE boards SET cloudSynced = :synced WHERE id = :boardId")
    suspend fun updateCloudSynced(boardId: String, synced: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(activity: ActivityLogEntity)

    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 25")
    fun observeRecentActivity(): Flow<List<ActivityLogEntity>>
}
