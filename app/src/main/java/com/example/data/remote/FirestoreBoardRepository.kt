package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class FirestoreBoardRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing boards.")
    }

    fun observeUserBoards(): Flow<List<UserBoardDoc>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/boards"
        emitAll(
            db.collection("users").document(uid).collection("boards")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserBoardDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun syncBoardToCloud(board: BoardDocument): Result<Unit> {
        val safeUid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "users/$safeUid/boards/${board.id}"
        return try {
            val uid = requireUserId()
            require(board.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid board ID" }
            val firstPage = board.pages.firstOrNull() ?: BoardPage()
            val encodedPages = json.encodeToString(board.pages).take(790_000)
            val safeTitle = board.title.trim().ifBlank { "Untitled Board" }.take(120)
            val docRef = db.collection("users").document(uid).collection("boards").document(board.id)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "backgroundType" to firstPage.backgroundType.name.take(32),
                        "backgroundColorHex" to firstPage.backgroundColorHex.take(16),
                        "pageCount" to board.pages.size.coerceIn(1, 200).toLong(),
                        "favorite" to board.favorite,
                        "snapshotJson" to encodedPages,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "backgroundType" to firstPage.backgroundType.name.take(32),
                        "backgroundColorHex" to firstPage.backgroundColorHex.take(16),
                        "pageCount" to board.pages.size.coerceIn(1, 200).toLong(),
                        "favorite" to board.favorite,
                        "snapshotJson" to encodedPages,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudBoard(boardId: String): Result<Unit> {
        val safeUid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "users/$safeUid/boards/$boardId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("boards").document(boardId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
