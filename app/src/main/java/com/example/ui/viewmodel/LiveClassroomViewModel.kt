package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalBoardRepository
import com.example.data.remote.ClassroomDoc
import com.example.data.remote.ClassroomEventDoc
import com.example.data.remote.ClassroomQaDoc
import com.example.data.remote.LiveClassroomRepository
import com.example.data.remote.WebcamFeedDoc
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.BoardDocument
import com.example.domain.model.BoardPage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class WebcamWindowMode {
    CLOSED,
    MINIMIZED,
    MAXIMIZED
}

data class LiveClassroomUiState(
    val activeRoom: ClassroomDoc? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val lastAppliedClearSeq: Long = 0L,
    val webcamFeeds: List<WebcamFeedDoc> = emptyList(),
    val qaMessages: List<ClassroomQaDoc> = emptyList(),
    val webcamMode: WebcamWindowMode = WebcamWindowMode.CLOSED,
    val selectedWebcamUid: String? = null,
    val myCameraActive: Boolean = false,
    val myMicActive: Boolean = false,
    val myFacingFront: Boolean = true,
    val myHandRaised: Boolean = false,
    val myAudioLevel: Int = 0,
    val roomSpeakerMuted: Boolean = false,
    val qaPosting: Boolean = false
)

class LiveClassroomViewModel(
    private val repo: LiveClassroomRepository,
    private val localRepo: LocalBoardRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LiveClassroomUiState())
    val uiState: StateFlow<LiveClassroomUiState> = _uiState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var eventsObserverJob: Job? = null
    private var webcamObserverJob: Job? = null
    private var qaObserverJob: Job? = null
    private var lastEncodedFrame: String = ""
    private var myAudioSeq: Long = 0L
    private val appliedEventIds = mutableSetOf<String>()

    fun createClassroom(
        title: String,
        allowParticipantEdit: Boolean,
        initialBoard: BoardDocument?,
        onRoomReady: (BoardDocument, isHost: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val pages = initialBoard?.pages ?: listOf(BoardPage())
            val firstPage = pages.first()
            val snapshotJson = localRepo.encodePages(pages)
            val result = repo.createClassroom(
                title = title,
                allowParticipantEdit = allowParticipantEdit,
                backgroundType = firstPage.backgroundType.name,
                backgroundColorHex = firstPage.backgroundColorHex,
                boardSnapshotJson = snapshotJson
            )
            result.fold(
                onSuccess = { room ->
                    _uiState.value = LiveClassroomUiState(
                        activeRoom = room,
                        isLoading = false,
                        statusBanner = "Live Class ${room.roomCode} started!"
                    )
                    val doc = BoardDocument(
                        id = "live_${room.roomCode}",
                        title = room.title,
                        pages = pages
                    )
                    onRoomReady(doc, true)
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to create Live Class."
                    )
                }
            )
        }
    }

    fun joinClassroom(
        roomCode: String,
        onRoomReady: (BoardDocument, isHost: Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = repo.joinClassroom(roomCode)
            result.fold(
                onSuccess = { room ->
                    _uiState.value = LiveClassroomUiState(
                        activeRoom = room,
                        isLoading = false,
                        lastAppliedClearSeq = room.boardClearSeq,
                        statusBanner = "Joined ${room.title}"
                    )
                    val pages = localRepo.decodePages(room.boardSnapshotJson)
                    val isHost = Firebase.auth.currentUser?.uid == room.hostId
                    val doc = BoardDocument(
                        id = "live_${room.roomCode}",
                        title = room.title,
                        pages = pages,
                        currentPageIndex = room.currentPageIndex.toInt().coerceIn(0, pages.lastIndex)
                    )
                    onRoomReady(doc, isHost)
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Could not join classroom."
                    )
                }
            )
        }
    }

    fun startObservingRoom(
        roomCode: String,
        whiteboardVm: WhiteboardViewModel
    ) {
        stopObserving()
        appliedEventIds.clear()
        val myUid = Firebase.auth.currentUser?.uid

        roomObserverJob = viewModelScope.launch {
            repo.observeClassroom(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w("LiveClassroomVM", "Room stream error", root)
                    _uiState.value = _uiState.value.copy(
                        errorMessage = root.localizedMessage ?: "Connection to Live Class lost."
                    )
                }
                .collect { room ->
                    if (room == null) {
                        _uiState.value = _uiState.value.copy(
                            errorMessage = "This classroom is no longer available."
                        )
                        return@collect
                    }
                    val prev = _uiState.value
                    val isHost = myUid == room.hostId
                    val wasRemoved = myUid != null && myUid in room.bannedUids
                    if (wasRemoved) {
                        whiteboardVm.setReadOnlyMode(true)
                        _uiState.value = prev.copy(
                            activeRoom = room,
                            errorMessage = "You were removed from this Live Class by the host."
                        )
                        return@collect
                    }
                    if (room.status == "ENDED") {
                        whiteboardVm.setReadOnlyMode(true)
                        _uiState.value = prev.copy(
                            activeRoom = room,
                            statusBanner = "Host ended the Live Class."
                        )
                    } else {
                        val canEdit = isHost || room.allowParticipantEdit
                        whiteboardVm.setReadOnlyMode(!canEdit)
                        if (room.boardClearSeq > prev.lastAppliedClearSeq) {
                            val emptyPages = localRepo.decodePages(room.boardSnapshotJson)
                            whiteboardVm.loadCollaborativeBoard(
                                BoardDocument(
                                    id = "live_${room.roomCode}",
                                    title = room.title,
                                    pages = emptyPages
                                ),
                                readOnly = !canEdit
                            )
                        }
                        val memberListChanged = prev.activeRoom?.memberUids != room.memberUids
                        _uiState.value = _uiState.value.copy(
                            activeRoom = room,
                            lastAppliedClearSeq = room.boardClearSeq
                        )
                        val st = _uiState.value
                        if (memberListChanged && (st.myCameraActive || st.myMicActive || st.myHandRaised)) {
                            viewModelScope.launch {
                                repo.publishWebcamFeed(
                                    room = room,
                                    cameraActive = st.myCameraActive,
                                    micActive = st.myMicActive,
                                    facingFront = st.myFacingFront,
                                    handRaised = st.myHandRaised,
                                    audioLevel = st.myAudioLevel,
                                    audioSeq = myAudioSeq,
                                    frameBase64 = if (st.myCameraActive) lastEncodedFrame else "",
                                    audioChunkBase64 = ""
                                )
                            }
                        }
                    }
                }
        }

        eventsObserverJob = viewModelScope.launch {
            repo.observeClassroomEvents(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w("LiveClassroomVM", "Events stream error", root)
                }
                .collect { events ->
                    applyIncomingEvents(events, myUid, whiteboardVm)
                }
        }

        webcamObserverJob = viewModelScope.launch {
            repo.observeWebcamFeeds(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("LiveClassroomVM", "Webcam stream error", firestoreError ?: error)
                }
                .collect { feeds ->
                    val prev = _uiState.value
                    val currentSelectionStillValid = prev.selectedWebcamUid != null &&
                        (prev.selectedWebcamUid == myUid || feeds.any { it.uid == prev.selectedWebcamUid })
                    val autoSelectedUid = when {
                        currentSelectionStillValid -> prev.selectedWebcamUid
                        else -> feeds.firstOrNull { (it.cameraActive || it.micActive) && it.uid != myUid }?.uid
                            ?: feeds.firstOrNull { it.cameraActive || it.micActive }?.uid
                            ?: prev.activeRoom?.hostId
                    }
                    _uiState.value = prev.copy(
                        webcamFeeds = feeds,
                        selectedWebcamUid = autoSelectedUid
                    )
                }
        }

        qaObserverJob = viewModelScope.launch {
            repo.observeQaMessages(roomCode)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w("LiveClassroomVM", "Q&A stream error", firestoreError ?: error)
                }
                .collect { messages ->
                    _uiState.value = _uiState.value.copy(qaMessages = messages)
                }
        }
    }

    private fun applyIncomingEvents(
        events: List<ClassroomEventDoc>,
        myUid: String?,
        whiteboardVm: WhiteboardViewModel
    ) {
        for (evt in events) {
            if (!appliedEventIds.add(evt.id)) continue
            if (evt.authorId == myUid) continue
            val pageIdx = evt.pageIndex.toInt().coerceAtLeast(0)
            when (evt.eventType) {
                "STROKE_BATCH" -> whiteboardVm.applyRemoteStroke(pageIdx, evt.payloadJson)
                "OBJECT_UPSERT" -> whiteboardVm.applyRemoteObjectUpsert(pageIdx, evt.payloadJson)
                "OBJECT_DELETE" -> whiteboardVm.applyRemoteObjectDelete(pageIdx, evt.payloadJson)
                "BOARD_CLEAR" -> whiteboardVm.applyRemoteClear(pageIdx)
                "PAGE_SYNC" -> whiteboardVm.applyRemotePageSwitch(pageIdx)
            }
        }
    }

    fun sendCollaborativeEvent(eventType: String, pageIndex: Int, payloadJson: String, board: BoardDocument) {
        val room = _uiState.value.activeRoom ?: return
        if (room.status != "ACTIVE") return
        val uid = Firebase.auth.currentUser?.uid ?: return
        val isHost = uid == room.hostId
        if (!isHost && !room.allowParticipantEdit) return

        viewModelScope.launch {
            repo.emitEvent(room, eventType, pageIndex, payloadJson)
            if (isHost) {
                repo.updateHostSnapshot(
                    roomCode = room.roomCode,
                    currentPageIndex = board.currentPageIndex,
                    boardSnapshotJson = localRepo.encodePages(board.pages)
                )
            }
        }
    }

    fun toggleParticipantEdit(allow: Boolean) {
        val room = _uiState.value.activeRoom ?: return
        viewModelScope.launch {
            repo.setAllowParticipantEdit(room.roomCode, allow)
        }
    }

    fun clearBoardAsHost(whiteboardVm: WhiteboardViewModel) {
        val room = _uiState.value.activeRoom ?: return
        viewModelScope.launch {
            whiteboardVm.clearCurrentPage()
            val emptyJson = localRepo.encodePages(
                listOf(
                    BoardPage(
                        backgroundType = runCatching { BoardBackgroundType.valueOf(room.backgroundType) }
                            .getOrDefault(BoardBackgroundType.WHITE),
                        backgroundColorHex = room.backgroundColorHex
                    )
                )
            )
            repo.clearBoardAsHost(room, emptyJson)
        }
    }

    fun removeParticipant(targetUid: String) {
        val room = _uiState.value.activeRoom ?: return
        viewModelScope.launch {
            repo.removeParticipant(room, targetUid)
        }
    }

    fun openWebcam(maximize: Boolean = false) {
        val current = _uiState.value
        val nextMode = if (maximize) WebcamWindowMode.MAXIMIZED else {
            if (current.webcamMode == WebcamWindowMode.MAXIMIZED) WebcamWindowMode.MAXIMIZED else WebcamWindowMode.MINIMIZED
        }
        _uiState.value = current.copy(webcamMode = nextMode)
    }

    fun toggleWebcamOpenClose() {
        val current = _uiState.value
        if (current.webcamMode == WebcamWindowMode.CLOSED) {
            _uiState.value = current.copy(webcamMode = WebcamWindowMode.MINIMIZED)
        } else {
            closeWebcam()
        }
    }

    fun closeWebcam() {
        val room = _uiState.value.activeRoom
        lastEncodedFrame = ""
        val current = _uiState.value
        _uiState.value = current.copy(
            webcamMode = WebcamWindowMode.CLOSED,
            myCameraActive = false,
            myMicActive = false,
            myAudioLevel = 0
        )
        if (room != null && room.status == "ACTIVE") {
            viewModelScope.launch {
                repo.publishWebcamFeed(
                    room = room,
                    cameraActive = false,
                    micActive = false,
                    facingFront = current.myFacingFront,
                    handRaised = current.myHandRaised,
                    audioLevel = 0,
                    audioSeq = myAudioSeq,
                    frameBase64 = "",
                    audioChunkBase64 = ""
                )
            }
        }
    }

    fun toggleWebcamMinimizeMaximize() {
        val current = _uiState.value
        val nextMode = when (current.webcamMode) {
            WebcamWindowMode.CLOSED -> WebcamWindowMode.MINIMIZED
            WebcamWindowMode.MINIMIZED -> WebcamWindowMode.MAXIMIZED
            WebcamWindowMode.MAXIMIZED -> WebcamWindowMode.MINIMIZED
        }
        _uiState.value = current.copy(webcamMode = nextMode)
    }

    fun setMyCameraActive(active: Boolean) {
        val current = _uiState.value
        val myUid = Firebase.auth.currentUser?.uid
        val nextMode = if (active && current.webcamMode == WebcamWindowMode.CLOSED) {
            WebcamWindowMode.MINIMIZED
        } else {
            current.webcamMode
        }
        if (!active) lastEncodedFrame = ""
        _uiState.value = current.copy(
            myCameraActive = active,
            webcamMode = nextMode,
            selectedWebcamUid = if (active && myUid != null) myUid else current.selectedWebcamUid
        )
        val room = current.activeRoom ?: return
        if (room.status != "ACTIVE") return
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = active,
                micActive = current.myMicActive,
                facingFront = current.myFacingFront,
                handRaised = current.myHandRaised,
                audioLevel = current.myAudioLevel,
                audioSeq = myAudioSeq,
                frameBase64 = if (active) lastEncodedFrame else "",
                audioChunkBase64 = ""
            )
        }
    }

    fun toggleMyCamera() {
        setMyCameraActive(!_uiState.value.myCameraActive)
    }

    fun setMyMicActive(active: Boolean) {
        val current = _uiState.value
        val nextMode = if (active && current.webcamMode == WebcamWindowMode.CLOSED) {
            WebcamWindowMode.MINIMIZED
        } else {
            current.webcamMode
        }
        _uiState.value = current.copy(
            myMicActive = active,
            myAudioLevel = if (active) current.myAudioLevel else 0,
            webcamMode = nextMode
        )
        val room = current.activeRoom ?: return
        if (room.status != "ACTIVE") return
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = current.myCameraActive,
                micActive = active,
                facingFront = current.myFacingFront,
                handRaised = current.myHandRaised,
                audioLevel = if (active) current.myAudioLevel else 0,
                audioSeq = myAudioSeq,
                frameBase64 = if (current.myCameraActive) lastEncodedFrame else "",
                audioChunkBase64 = ""
            )
        }
    }

    fun toggleRoomSpeakerMuted() {
        _uiState.value = _uiState.value.copy(roomSpeakerMuted = !_uiState.value.roomSpeakerMuted)
    }

    fun flipMyCamera() {
        val nextFront = !_uiState.value.myFacingFront
        val current = _uiState.value
        _uiState.value = current.copy(myFacingFront = nextFront)
        val room = current.activeRoom ?: return
        if (room.status != "ACTIVE") return
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = current.myCameraActive,
                micActive = current.myMicActive,
                facingFront = nextFront,
                handRaised = current.myHandRaised,
                audioLevel = current.myAudioLevel,
                audioSeq = myAudioSeq,
                frameBase64 = if (current.myCameraActive) lastEncodedFrame else "",
                audioChunkBase64 = ""
            )
        }
    }

    fun toggleHandRaised() {
        val nextHand = !_uiState.value.myHandRaised
        val current = _uiState.value
        _uiState.value = current.copy(
            myHandRaised = nextHand,
            webcamMode = if (nextHand && current.webcamMode == WebcamWindowMode.CLOSED) WebcamWindowMode.MINIMIZED else current.webcamMode
        )
        val room = current.activeRoom ?: return
        if (room.status != "ACTIVE") return
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = current.myCameraActive,
                micActive = current.myMicActive,
                facingFront = current.myFacingFront,
                handRaised = nextHand,
                audioLevel = current.myAudioLevel,
                audioSeq = myAudioSeq,
                frameBase64 = if (current.myCameraActive) lastEncodedFrame else "",
                audioChunkBase64 = ""
            )
        }
    }

    fun selectWebcamSpeaker(uid: String) {
        _uiState.value = _uiState.value.copy(selectedWebcamUid = uid)
    }

    fun publishLocalWebcamFrame(frameBase64: String) {
        val current = _uiState.value
        val room = current.activeRoom ?: return
        if (!current.myCameraActive || room.status != "ACTIVE") return
        lastEncodedFrame = frameBase64
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = true,
                micActive = current.myMicActive,
                facingFront = current.myFacingFront,
                handRaised = current.myHandRaised,
                audioLevel = current.myAudioLevel,
                audioSeq = myAudioSeq,
                frameBase64 = frameBase64,
                audioChunkBase64 = ""
            )
        }
    }

    fun publishLocalMicChunk(chunkBase64: String, audioLevel: Int) {
        val current = _uiState.value
        val room = current.activeRoom ?: return
        if (!current.myMicActive || room.status != "ACTIVE") return
        myAudioSeq += 1L
        _uiState.value = current.copy(myAudioLevel = audioLevel)
        viewModelScope.launch {
            repo.publishWebcamFeed(
                room = room,
                cameraActive = current.myCameraActive,
                micActive = true,
                facingFront = current.myFacingFront,
                handRaised = current.myHandRaised,
                audioLevel = audioLevel,
                audioSeq = myAudioSeq,
                frameBase64 = if (current.myCameraActive) lastEncodedFrame else "",
                audioChunkBase64 = chunkBase64
            )
        }
    }

    fun postQaMessage(kind: String, text: String, replyToAuthor: String = "", onPosted: () -> Unit = {}) {
        val room = _uiState.value.activeRoom ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || room.status != "ACTIVE") return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(qaPosting = true)
            repo.postQaMessage(room, kind, trimmed, replyToAuthor).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(qaPosting = false)
                    onPosted()
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(
                        qaPosting = false,
                        errorMessage = e.localizedMessage ?: "Failed to post Q&A message."
                    )
                }
            )
        }
    }

    fun leaveOrEndClassroom(onDone: () -> Unit) {
        val room = _uiState.value.activeRoom
        val uid = Firebase.auth.currentUser?.uid
        viewModelScope.launch {
            if (room != null && uid != null) {
                repo.deleteMyWebcamFeed(room.roomCode)
                if (uid == room.hostId) {
                    repo.endClassroom(room.roomCode)
                } else {
                    repo.leaveClassroom(room)
                }
            }
            stopObserving()
            _uiState.value = LiveClassroomUiState()
            onDone()
        }
    }

    fun stopObserving() {
        roomObserverJob?.cancel()
        eventsObserverJob?.cancel()
        webcamObserverJob?.cancel()
        qaObserverJob?.cancel()
        roomObserverJob = null
        eventsObserverJob = null
        webcamObserverJob = null
        qaObserverJob = null
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    override fun onCleared() {
        super.onCleared()
        stopObserving()
    }
}
