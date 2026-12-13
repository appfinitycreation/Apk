package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class LiveClassroomRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to use Live Classroom.")
    }

    fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }

    suspend fun createClassroom(
        title: String,
        allowParticipantEdit: Boolean,
        backgroundType: String,
        backgroundColorHex: String,
        boardSnapshotJson: String
    ): Result<ClassroomDoc> {
        val code = generateRoomCode()
        val docPath = "classrooms/$code"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in with Google to host a Live Classroom.")
            val uid = user.uid
            val hostName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Teacher").take(80)
            val safeTitle = title.trim().ifBlank { "Live Class" }.take(100)
            val payload = mapOf(
                "hostId" to uid,
                "hostName" to hostName,
                "roomCode" to code,
                "title" to safeTitle,
                "status" to "ACTIVE",
                "allowParticipantEdit" to allowParticipantEdit,
                "currentPageIndex" to 0L,
                "backgroundType" to backgroundType.take(32),
                "backgroundColorHex" to backgroundColorHex.take(16),
                "boardClearSeq" to 0L,
                "memberUids" to listOf(uid),
                "bannedUids" to emptyList<String>(),
                "participantNames" to mapOf(uid to hostName),
                "boardSnapshotJson" to boardSnapshotJson.take(790_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("classrooms").document(code).set(payload).await()
            val created = db.collection("classrooms").document(code).get().await()
                .toObject(ClassroomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: ClassroomDoc(
                    id = code,
                    hostId = uid,
                    hostName = hostName,
                    roomCode = code,
                    title = safeTitle,
                    status = "ACTIVE",
                    allowParticipantEdit = allowParticipantEdit,
                    backgroundType = backgroundType,
                    backgroundColorHex = backgroundColorHex,
                    memberUids = listOf(uid),
                    participantNames = mapOf(uid to hostName),
                    boardSnapshotJson = boardSnapshotJson
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinClassroom(rawRoomCode: String): Result<ClassroomDoc> {
        val code = rawRoomCode.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        val docPath = "classrooms/$code"
        return try {
            require(code.length in 4..24) { "Room code must be 4-24 characters." }
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in with Google to join a Live Classroom.")
            val uid = user.uid
            val name = (user.displayName?.takeIf { it.isNotBlank() } ?: "Student").take(80)
            val docRef = db.collection("classrooms").document(code)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                return Result.failure(IllegalArgumentException("Classroom '$code' was not found."))
            }
            val room = snapshot.toObject(ClassroomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not parse classroom data."))
            if (room.status != "ACTIVE") {
                return Result.failure(IllegalStateException("This Live Classroom has already ended."))
            }
            if (uid in room.bannedUids) {
                return Result.failure(IllegalStateException("You were removed from this classroom by the host."))
            }
            if (uid != room.hostId) {
                val updatedMembers = (room.memberUids + uid).distinct().take(50)
                val updatedNames = room.participantNames.toMutableMap().apply { put(uid, name) }
                docRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "participantNames" to updatedNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val fresh = docRef.get().await()
                .toObject(ClassroomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: room
            Result.success(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeClassroom(roomCode: String): Flow<ClassroomDoc?> = flow {
        requireUserId()
        val path = "classrooms/$roomCode"
        emitAll(
            db.collection("classrooms").document(roomCode)
                .snapshots()
                .map { it.toObject(ClassroomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeClassroomEvents(roomCode: String): Flow<List<ClassroomEventDoc>> = flow {
        val uid = requireUserId()
        val path = "classrooms/$roomCode/events"
        emitAll(
            db.collection("classrooms").document(roomCode).collection("events")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClassroomEventDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun emitEvent(
        room: ClassroomDoc,
        eventType: String,
        pageIndex: Int,
        payloadJson: String
    ): Result<Unit> {
        val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "classrooms/${room.roomCode}/events/$eventId"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Must be signed in to send whiteboard updates.")
            val uid = user.uid
            val authorName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Member").take(80)
            val members = (room.memberUids + room.hostId + uid).distinct().take(50)
            db.collection("classrooms").document(room.roomCode)
                .collection("events").document(eventId)
                .set(
                    mapOf(
                        "roomCode" to room.roomCode,
                        "hostId" to room.hostId,
                        "authorId" to uid,
                        "authorName" to authorName,
                        "eventType" to eventType,
                        "pageIndex" to pageIndex.coerceIn(0, 200).toLong(),
                        "payloadJson" to payloadJson.take(195_000),
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeWebcamFeeds(roomCode: String): Flow<List<WebcamFeedDoc>> = flow {
        val uid = requireUserId()
        val path = "classrooms/$roomCode/webcamFeeds"
        emitAll(
            db.collection("classrooms").document(roomCode).collection("webcamFeeds")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WebcamFeedDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun publishWebcamFeed(
        room: ClassroomDoc,
        cameraActive: Boolean,
        micActive: Boolean,
        facingFront: Boolean,
        handRaised: Boolean,
        audioLevel: Int,
        audioSeq: Long,
        frameBase64: String,
        audioChunkBase64: String
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Must be signed in to use Live Webcam."))
        val uid = user.uid
        val path = "classrooms/${room.roomCode}/webcamFeeds/$uid"
        return try {
            val displayName = (room.participantNames[uid]
                ?: user.displayName
                ?: if (uid == room.hostId) "Host" else "Participant")
                .trim()
                .ifBlank { "Member" }
                .take(80)
            val role = if (uid == room.hostId) "HOST" else "PARTICIPANT"
            val members = (room.memberUids + room.hostId + uid).distinct().take(50)
            db.collection("classrooms").document(room.roomCode)
                .collection("webcamFeeds").document(uid)
                .set(
                    mapOf(
                        "roomCode" to room.roomCode,
                        "hostId" to room.hostId,
                        "uid" to uid,
                        "displayName" to displayName,
                        "role" to role,
                        "cameraActive" to cameraActive,
                        "micActive" to micActive,
                        "facingFront" to facingFront,
                        "handRaised" to handRaised,
                        "audioLevel" to audioLevel.coerceIn(0, 100).toLong(),
                        "audioSeq" to audioSeq.coerceAtLeast(0L),
                        "frameBase64" to if (cameraActive) frameBase64.take(98_000) else "",
                        "audioChunkBase64" to if (micActive) audioChunkBase64.take(38_000) else "",
                        "memberUids" to members,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyWebcamFeed(roomCode: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "classrooms/$roomCode/webcamFeeds/$uid"
        return try {
            db.collection("classrooms").document(roomCode)
                .collection("webcamFeeds").document(uid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeQaMessages(roomCode: String): Flow<List<ClassroomQaDoc>> = flow {
        val uid = requireUserId()
        val path = "classrooms/$roomCode/qa"
        emitAll(
            db.collection("classrooms").document(roomCode).collection("qa")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClassroomQaDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun postQaMessage(
        room: ClassroomDoc,
        kind: String,
        rawText: String,
        replyToAuthor: String = ""
    ): Result<Unit> {
        val msgId = "qa_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "classrooms/${room.roomCode}/qa/$msgId"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in to post in Live Q&A.")
            val uid = user.uid
            val cleanText = rawText.trim().take(600)
            require(cleanText.isNotEmpty()) { "Question or answer cannot be empty." }
            val cleanKind = if (kind == "ANSWER") "ANSWER" else "QUESTION"
            val authorName = (room.participantNames[uid]
                ?: user.displayName
                ?: if (uid == room.hostId) "Host" else "Participant")
                .trim()
                .ifBlank { "Member" }
                .take(80)
            val authorRole = if (uid == room.hostId) "HOST" else "PARTICIPANT"
            val members = (room.memberUids + room.hostId + uid).distinct().take(50)
            db.collection("classrooms").document(room.roomCode)
                .collection("qa").document(msgId)
                .set(
                    mapOf(
                        "roomCode" to room.roomCode,
                        "hostId" to room.hostId,
                        "authorId" to uid,
                        "authorName" to authorName,
                        "authorRole" to authorRole,
                        "kind" to cleanKind,
                        "text" to cleanText,
                        "replyToAuthor" to replyToAuthor.trim().take(80),
                        "memberUids" to members,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateHostSnapshot(
        roomCode: String,
        currentPageIndex: Int,
        boardSnapshotJson: String
    ): Result<Unit> {
        val path = "classrooms/$roomCode"
        return try {
            requireUserId()
            db.collection("classrooms").document(roomCode).update(
                mapOf(
                    "currentPageIndex" to currentPageIndex.coerceIn(0, 200).toLong(),
                    "boardSnapshotJson" to boardSnapshotJson.take(790_000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setAllowParticipantEdit(roomCode: String, allowEdit: Boolean): Result<Unit> {
        val path = "classrooms/$roomCode"
        return try {
            requireUserId()
            db.collection("classrooms").document(roomCode).update(
                mapOf(
                    "allowParticipantEdit" to allowEdit,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearBoardAsHost(room: ClassroomDoc, emptySnapshotJson: String): Result<Unit> {
        val path = "classrooms/${room.roomCode}"
        return try {
            requireUserId()
            db.collection("classrooms").document(room.roomCode).update(
                mapOf(
                    "boardClearSeq" to (room.boardClearSeq + 1L),
                    "boardSnapshotJson" to emptySnapshotJson.take(790_000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeParticipant(room: ClassroomDoc, targetUid: String): Result<Unit> {
        val path = "classrooms/${room.roomCode}"
        return try {
            requireUserId()
            if (targetUid == room.hostId) return Result.success(Unit)
            val newMembers = room.memberUids.filter { it != targetUid }
            val newBanned = (room.bannedUids + targetUid).distinct().take(50)
            val newNames = room.participantNames.toMutableMap().apply { remove(targetUid) }
            db.collection("classrooms").document(room.roomCode).update(
                mapOf(
                    "memberUids" to newMembers,
                    "bannedUids" to newBanned,
                    "participantNames" to newNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveClassroom(room: ClassroomDoc): Result<Unit> {
        val path = "classrooms/${room.roomCode}"
        return try {
            val uid = requireUserId()
            if (uid == room.hostId) return Result.success(Unit)
            val newMembers = room.memberUids.filter { it != uid }
            val newNames = room.participantNames.toMutableMap().apply { remove(uid) }
            db.collection("classrooms").document(room.roomCode).update(
                mapOf(
                    "memberUids" to newMembers,
                    "participantNames" to newNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun endClassroom(roomCode: String): Result<Unit> {
        val path = "classrooms/$roomCode"
        return try {
            requireUserId()
            db.collection("classrooms").document(roomCode).update(
                mapOf(
                    "status" to "ENDED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
