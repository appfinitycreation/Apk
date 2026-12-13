package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserBoardDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val backgroundType: String = "WHITE",
    val backgroundColorHex: String = "#FFFFFF",
    val pageCount: Long = 1L,
    val favorite: Boolean = false,
    val snapshotJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClassroomDoc(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val roomCode: String = "",
    val title: String = "",
    val status: String = "ACTIVE",
    val allowParticipantEdit: Boolean = true,
    val currentPageIndex: Long = 0L,
    val backgroundType: String = "WHITE",
    val backgroundColorHex: String = "#FFFFFF",
    val boardClearSeq: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val bannedUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val boardSnapshotJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClassroomEventDoc(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val eventType: String = "STROKE_BATCH",
    val pageIndex: Long = 0L,
    val payloadJson: String = "{}",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WebcamFeedDoc(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val uid: String = "",
    val displayName: String = "",
    val role: String = "PARTICIPANT",
    val cameraActive: Boolean = false,
    val micActive: Boolean = false,
    val facingFront: Boolean = true,
    val handRaised: Boolean = false,
    val audioLevel: Long = 0L,
    val audioSeq: Long = 0L,
    val frameBase64: String = "",
    val audioChunkBase64: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClassroomQaDoc(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorRole: String = "PARTICIPANT",
    val kind: String = "QUESTION",
    val text: String = "",
    val replyToAuthor: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)
