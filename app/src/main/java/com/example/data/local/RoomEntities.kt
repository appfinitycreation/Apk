package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "boards")
data class BoardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val backgroundType: String,
    val backgroundColorHex: String,
    val pageCount: Int,
    val favorite: Boolean,
    val cloudSynced: Boolean,
    val pagesJson: String,
    val thumbnailPath: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val boardId: String,
    val boardTitle: String,
    val actionType: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)
