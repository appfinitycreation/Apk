package com.example.ui.screens.liveclass

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.FrontHand
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.remote.ClassroomDoc
import com.example.data.remote.ClassroomQaDoc
import com.example.data.remote.WebcamFeedDoc
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.LiveClassroomUiState
import com.example.ui.viewmodel.WebcamWindowMode
import kotlin.math.roundToInt

@Composable
fun LiveWebcamOverlay(
    myUid: String?,
    room: ClassroomDoc,
    state: LiveClassroomUiState,
    onSetMyCameraActive: (Boolean) -> Unit,
    onSetMyMicActive: (Boolean) -> Unit,
    onToggleRoomSpeakerMuted: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleHandRaised: () -> Unit,
    onToggleMinimizeMaximize: () -> Unit,
    onCloseWebcam: () -> Unit,
    onSelectSpeaker: (String) -> Unit,
    onFrameEncoded: (String) -> Unit,
    onAudioChunk: (chunkBase64: String, audioLevel: Int) -> Unit,
    onPostQa: (kind: String, text: String, replyToAuthor: String, onDone: () -> Unit) -> Unit
) {
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isDictating by remember { mutableStateOf(false) }

    // Keep live room audio playback & active local mic capture running even while bubble is minimized/closed
    LiveRoomAudioPlayer(
        feeds = state.webcamFeeds,
        myUid = myUid,
        speakerMuted = state.roomSpeakerMuted
    )
    LiveMicStreamer(
        active = state.myMicActive && !isDictating,
        hasAudioPermission = hasAudioPermission,
        onAudioChunk = onAudioChunk,
        onMicError = { err ->
            cameraError = err
            onSetMyMicActive(false)
        }
    )

    if (state.webcamMode == WebcamWindowMode.CLOSED) return

    val density = LocalDensity.current
    val isHost = myUid == room.hostId

    var qaDraft by remember { mutableStateOf("") }
    var qaKind by remember(isHost) { mutableStateOf(if (isHost) "ANSWER" else "QUESTION") }
    var replyTargetName by remember { mutableStateOf("") }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraError = null
            onSetMyCameraActive(true)
        } else {
            cameraError = "Camera permission needed for live webcam."
            onSetMyCameraActive(false)
        }
    }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        onDispose {
            runCatching { speechRecognizer?.destroy() }
        }
    }

    fun startVoiceDictation() {
        val recognizer = speechRecognizer ?: run {
            cameraError = "Voice input unavailable on this device."
            return
        }
        isDictating = true
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { isDictating = false }
            override fun onError(error: Int) { isDictating = false }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) qaDraft = partial.take(600)
            }
            override fun onResults(results: Bundle?) {
                isDictating = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) qaDraft = text.take(600)
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { recognizer.startListening(intent) }.onFailure { isDictating = false }
    }

    var pendingAudioAction by remember { mutableStateOf<String?>(null) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            cameraError = null
            when (pendingAudioAction) {
                "LIVE_MIC" -> onSetMyMicActive(true)
                "DICTATION" -> startVoiceDictation()
            }
        } else {
            cameraError = "Microphone permission needed for live voice."
        }
        pendingAudioAction = null
    }

    fun requestCameraToggle() {
        if (state.myCameraActive) {
            onSetMyCameraActive(false)
        } else if (hasCameraPermission) {
            onSetMyCameraActive(true)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestMicToggle() {
        if (state.myMicActive) {
            onSetMyMicActive(false)
        } else if (hasAudioPermission) {
            cameraError = null
            onSetMyMicActive(true)
        } else {
            pendingAudioAction = "LIVE_MIC"
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val feedsByUid = remember(state.webcamFeeds) {
        state.webcamFeeds.associateBy { it.uid }
    }
    val focusedUid = remember(state.selectedWebcamUid, myUid, state.myCameraActive, state.myMicActive, state.webcamFeeds, room.hostId) {
        when {
            state.selectedWebcamUid != null && (state.selectedWebcamUid == myUid || feedsByUid.containsKey(state.selectedWebcamUid) || state.selectedWebcamUid in room.memberUids) ->
                state.selectedWebcamUid
            (state.myCameraActive || state.myMicActive) && myUid != null -> myUid
            else -> state.webcamFeeds.firstOrNull { it.cameraActive || it.micActive }?.uid ?: room.hostId
        }
    }
    val focusedFeed = feedsByUid[focusedUid]
    val focusedName = focusedFeed?.displayName
        ?: room.participantNames[focusedUid]
        ?: if (focusedUid == room.hostId) room.hostName else "Participant"
    val focusedIsMe = focusedUid != null && focusedUid == myUid
    val focusedCameraLive = if (focusedIsMe) state.myCameraActive else (focusedFeed?.cameraActive == true)
    val focusedMicLive = if (focusedIsMe) state.myMicActive else (focusedFeed?.micActive == true)
    val focusedAudioLevel = if (focusedIsMe) state.myAudioLevel else (focusedFeed?.audioLevel?.toInt() ?: 0)
    val focusedHandRaised = if (focusedIsMe) state.myHandRaised else (focusedFeed?.handRaised == true)

    val remoteBitmap = remember(focusedFeed?.frameBase64, focusedIsMe, focusedCameraLive) {
        if (!focusedIsMe && focusedCameraLive) decodeWebcamFrame(focusedFeed?.frameBase64.orEmpty()) else null
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val densityPx = density.density
        val maxW = maxWidth
        val maxH = maxHeight
        val isMaximized = state.webcamMode == WebcamWindowMode.MAXIMIZED
        val isWideLayout = maxW > 560.dp

        val circleSize by animateDpAsState(
            targetValue = when {
                !isMaximized -> 96.dp
                maxH < 430.dp -> 120.dp
                else -> 152.dp
            },
            label = "webcam_circle_size"
        )

        val panelWidth = if (isMaximized) {
            if (isWideLayout) minOf(520.dp, maxW - 24.dp) else minOf(336.dp, maxW - 24.dp)
        } else {
            168.dp
        }
        val approxPanelHeight = if (isMaximized) {
            if (isWideLayout) 290.dp else 448.dp
        } else {
            138.dp
        }

        var offsetX by remember { mutableFloatStateOf(-1f) }
        var offsetY by remember { mutableFloatStateOf(-1f) }

        val maxX = with(density) { (maxW - panelWidth).coerceAtLeast(0.dp).toPx() }
        val maxY = with(density) { (maxH - approxPanelHeight).coerceAtLeast(0.dp).toPx() }

        LaunchedEffect(isMaximized, maxW, maxH) {
            if (offsetX < 0f || offsetY < 0f || isMaximized) {
                offsetX = if (isMaximized) {
                    maxX / 2f
                } else {
                    (maxX - with(density) { 10.dp.toPx() }).coerceAtLeast(0f)
                }
                offsetY = if (isMaximized) {
                    with(density) { 58.dp.toPx() }.coerceAtMost(maxY)
                } else {
                    with(density) { 106.dp.toPx() }.coerceAtMost(maxY)
                }
            } else {
                offsetX = offsetX.coerceIn(0f, maxX)
                offsetY = offsetY.coerceIn(0f, maxY)
            }
        }

        val ringColor by animateColorAsState(
            targetValue = when {
                focusedMicLive && focusedAudioLevel > 12 -> EmeraldLive
                focusedHandRaised -> Color(0xFFF59E0B)
                focusedCameraLive || focusedMicLive -> EmeraldLive
                else -> ElectricBlue.copy(alpha = 0.7f)
            },
            label = "webcam_ring_color"
        )
        val ringWidth by animateDpAsState(
            targetValue = if (focusedMicLive && focusedAudioLevel > 14) 5.dp else 3.5.dp,
            label = "webcam_ring_width"
        )

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        offsetX.coerceIn(0f, maxX).roundToInt(),
                        offsetY.coerceIn(0f, maxY).roundToInt()
                    )
                }
                .pointerInput(isMaximized, maxX, maxY) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxY)
                    }
                }
        ) {
            @Composable
            fun RoundCameraViewport() {
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(DeepNavyCard)
                        .border(ringWidth, ringColor, CircleShape)
                        .clickable { onToggleMinimizeMaximize() }
                        .testTag("webcam_round_bubble"),
                    contentAlignment = Alignment.Center
                ) {
                    // Always keep local CameraX bound cleanly when myCameraActive is true
                    LiveCameraStreamer(
                        active = state.myCameraActive && hasCameraPermission,
                        facingFront = state.myFacingFront,
                        showLocalPreview = focusedIsMe,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        onFrameEncoded = onFrameEncoded,
                        onCameraError = { err -> cameraError = err }
                    )

                    if (!focusedIsMe && remoteBitmap != null) {
                        Image(
                            bitmap = remoteBitmap.asImageBitmap(),
                            contentDescription = "$focusedName Webcam",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else if (!focusedCameraLive) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = focusedName,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(if (isMaximized) 42.dp else 28.dp)
                            )
                            Text(
                                focusedName.substringBefore(" "),
                                color = Color.White,
                                fontSize = if (isMaximized) 12.sp else 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                if (focusedIsMe) {
                                    if (focusedMicLive) "Mic Live" else "Cam / Mic Off"
                                } else {
                                    if (focusedMicLive) "Speaking" else "Cam Off"
                                },
                                color = if (focusedMicLive) EmeraldLive else TextSecondaryDark,
                                fontSize = 9.sp
                            )
                        }
                    }

                    // Active speaker & mic badge pill at bottom inside circle
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                if (focusedMicLive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = if (focusedMicLive) "Mic On" else "Mic Muted",
                                tint = if (focusedMicLive) EmeraldLive else Color(0xFF94A3B8),
                                modifier = Modifier.size(10.dp)
                            )
                            if (focusedHandRaised) {
                                Icon(
                                    Icons.Rounded.FrontHand,
                                    contentDescription = "Question Hand Raised",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            Text(
                                if (focusedUid == room.hostId) "Host" else focusedName.substringBefore(" "),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (!isMaximized) {
                // Minimized floating round webcam + crisp Cam / Mic / Maximize / Close controls
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoundCameraViewport()

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DeepNavySurface.copy(alpha = 0.94f),
                        shadowElevation = 6.dp,
                        modifier = Modifier.border(1.dp, DeepNavyBorder, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { requestCameraToggle() },
                                modifier = Modifier.size(32.dp).testTag("webcam_toggle_cam_btn")
                            ) {
                                Icon(
                                    if (state.myCameraActive) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = "Toggle My Camera",
                                    tint = if (state.myCameraActive) EmeraldLive else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { requestMicToggle() },
                                modifier = Modifier.size(32.dp).testTag("webcam_toggle_mic_btn")
                            ) {
                                Icon(
                                    if (state.myMicActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                    contentDescription = if (state.myMicActive) "Mute Mic" else "Unmute Mic",
                                    tint = if (state.myMicActive) EmeraldLive else LiveRed,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleMinimizeMaximize,
                                modifier = Modifier.size(32.dp).testTag("webcam_minimize_maximize_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.OpenInFull,
                                    contentDescription = "Maximize Webcam & Q&A",
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onCloseWebcam,
                                modifier = Modifier.size(32.dp).testTag("webcam_close_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close Webcam",
                                    tint = LiveRed,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // Maximized: Prominent Round Webcam + Live Q&A Card
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = DeepNavySurface.copy(alpha = 0.96f),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .width(panelWidth)
                        .border(1.dp, DeepNavyBorder, RoundedCornerShape(24.dp))
                ) {
                    val containerContent: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Top header: Speaker title + Minimize & Close controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Live Webcam Q&A",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        "${room.participantNames[room.hostId] ?: room.hostName} • ${room.memberUids.size} in room",
                                        color = TextSecondaryDark,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = onToggleMinimizeMaximize,
                                        modifier = Modifier.size(36.dp).testTag("webcam_minimize_maximize_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.CloseFullscreen,
                                            contentDescription = "Minimize Webcam",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onCloseWebcam,
                                        modifier = Modifier.size(36.dp).testTag("webcam_close_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Close Webcam",
                                            tint = LiveRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (isWideLayout) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RoundCameraViewport()
                                        WebcamControlStrip(
                                            myCameraActive = state.myCameraActive,
                                            myMicActive = state.myMicActive,
                                            speakerMuted = state.roomSpeakerMuted,
                                            myHandRaised = state.myHandRaised,
                                            onToggleCam = ::requestCameraToggle,
                                            onToggleMic = ::requestMicToggle,
                                            onToggleSpeakerMute = onToggleRoomSpeakerMuted,
                                            onFlip = onFlipCamera,
                                            onHand = onToggleHandRaised
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        SpeakerSwitcherRow(
                                            room = room,
                                            feedsByUid = feedsByUid,
                                            focusedUid = focusedUid,
                                            myUid = myUid,
                                            myCameraActive = state.myCameraActive,
                                            myMicActive = state.myMicActive,
                                            myHandRaised = state.myHandRaised,
                                            onSelectSpeaker = onSelectSpeaker
                                        )
                                        QaSection(
                                            messages = state.qaMessages,
                                            qaDraft = qaDraft,
                                            onDraftChange = { qaDraft = it },
                                            qaKind = qaKind,
                                            onKindChange = { qaKind = it },
                                            replyTargetName = replyTargetName,
                                            onClearReply = { replyTargetName = "" },
                                            onReplyClick = { author ->
                                                replyTargetName = author
                                                qaKind = "ANSWER"
                                            },
                                            isDictating = isDictating,
                                            onMicClick = {
                                                if (isDictating) {
                                                    speechRecognizer?.stopListening()
                                                    isDictating = false
                                                } else if (hasAudioPermission) {
                                                    startVoiceDictation()
                                                } else {
                                                    pendingAudioAction = "DICTATION"
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            qaPosting = state.qaPosting,
                                            onSend = {
                                                onPostQa(qaKind, qaDraft, replyTargetName) {
                                                    qaDraft = ""
                                                    replyTargetName = ""
                                                }
                                            },
                                            listMaxHeight = 112.dp
                                        )
                                    }
                                }
                            } else {
                                RoundCameraViewport()

                                WebcamControlStrip(
                                    myCameraActive = state.myCameraActive,
                                    myMicActive = state.myMicActive,
                                    speakerMuted = state.roomSpeakerMuted,
                                    myHandRaised = state.myHandRaised,
                                    onToggleCam = ::requestCameraToggle,
                                    onToggleMic = ::requestMicToggle,
                                    onToggleSpeakerMute = onToggleRoomSpeakerMuted,
                                    onFlip = onFlipCamera,
                                    onHand = onToggleHandRaised
                                )

                                SpeakerSwitcherRow(
                                    room = room,
                                    feedsByUid = feedsByUid,
                                    focusedUid = focusedUid,
                                    myUid = myUid,
                                    myCameraActive = state.myCameraActive,
                                    myMicActive = state.myMicActive,
                                    myHandRaised = state.myHandRaised,
                                    onSelectSpeaker = onSelectSpeaker
                                )

                                QaSection(
                                    messages = state.qaMessages,
                                    qaDraft = qaDraft,
                                    onDraftChange = { qaDraft = it },
                                    qaKind = qaKind,
                                    onKindChange = { qaKind = it },
                                    replyTargetName = replyTargetName,
                                    onClearReply = { replyTargetName = "" },
                                    onReplyClick = { author ->
                                        replyTargetName = author
                                        qaKind = "ANSWER"
                                    },
                                    isDictating = isDictating,
                                    onMicClick = {
                                        if (isDictating) {
                                            speechRecognizer?.stopListening()
                                            isDictating = false
                                        } else if (hasAudioPermission) {
                                            startVoiceDictation()
                                        } else {
                                            pendingAudioAction = "DICTATION"
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    qaPosting = state.qaPosting,
                                    onSend = {
                                        onPostQa(qaKind, qaDraft, replyTargetName) {
                                            qaDraft = ""
                                            replyTargetName = ""
                                        }
                                    },
                                    listMaxHeight = 128.dp
                                )
                            }

                            cameraError?.let { err ->
                                Text(err, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                            }
                        }
                    }
                    containerContent()
                }
            }
        }
    }
}

@Composable
private fun WebcamControlStrip(
    myCameraActive: Boolean,
    myMicActive: Boolean,
    speakerMuted: Boolean,
    myHandRaised: Boolean,
    onToggleCam: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onFlip: () -> Unit,
    onHand: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onToggleCam,
            shape = CircleShape,
            color = if (myCameraActive) EmeraldLive else DeepNavyCard,
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, DeepNavyBorder, CircleShape)
                .testTag("webcam_toggle_cam_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (myCameraActive) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    contentDescription = if (myCameraActive) "Turn Camera Off" else "Turn Camera On",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Surface(
            onClick = onToggleMic,
            shape = CircleShape,
            color = if (myMicActive) EmeraldLive else Color(0xFF7F1D1D),
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, DeepNavyBorder, CircleShape)
                .testTag("webcam_toggle_mic_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (myMicActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = if (myMicActive) "Mute Microphone" else "Unmute Microphone",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Surface(
            onClick = onFlip,
            enabled = myCameraActive,
            shape = CircleShape,
            color = DeepNavyCard,
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, DeepNavyBorder, CircleShape)
                .testTag("webcam_flip_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Cameraswitch,
                    contentDescription = "Switch Front/Back Camera",
                    tint = if (myCameraActive) Color.White else TextSecondaryDark,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Surface(
            onClick = onToggleSpeakerMute,
            shape = CircleShape,
            color = if (speakerMuted) Color(0xFF7F1D1D) else DeepNavyCard,
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, DeepNavyBorder, CircleShape)
                .testTag("webcam_speaker_mute_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (speakerMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (speakerMuted) "Unmute Classroom Audio" else "Mute Classroom Audio",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Surface(
            onClick = onHand,
            shape = CircleShape,
            color = if (myHandRaised) Color(0xFFD97706) else DeepNavyCard,
            modifier = Modifier
                .size(40.dp)
                .border(1.dp, DeepNavyBorder, CircleShape)
                .testTag("webcam_hand_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.FrontHand,
                    contentDescription = "Raise Hand for Q&A",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeakerSwitcherRow(
    room: ClassroomDoc,
    feedsByUid: Map<String, WebcamFeedDoc>,
    focusedUid: String?,
    myUid: String?,
    myCameraActive: Boolean,
    myMicActive: Boolean,
    myHandRaised: Boolean,
    onSelectSpeaker: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        room.memberUids.forEach { uid ->
            val feed = feedsByUid[uid]
            val name = feed?.displayName
                ?: room.participantNames[uid]
                ?: if (uid == room.hostId) room.hostName else "User"
            val isMe = uid == myUid
            val camLive = if (isMe) myCameraActive else (feed?.cameraActive == true)
            val micLive = if (isMe) myMicActive else (feed?.micActive == true)
            val hand = if (isMe) myHandRaised else (feed?.handRaised == true)
            val selected = uid == focusedUid
            val thumbBitmap = remember(feed?.frameBase64, isMe, camLive) {
                if (!isMe && camLive) decodeWebcamFrame(feed?.frameBase64.orEmpty()) else null
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectSpeaker(uid) }
                    .padding(2.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (uid == room.hostId) EmeraldLive.copy(alpha = 0.25f) else DeepNavyCard)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = when {
                                    selected -> ElectricBlue
                                    camLive || micLive -> EmeraldLive
                                    else -> DeepNavyBorder
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap.asImageBitmap(),
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Text(
                                name.take(1).uppercase(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (hand) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B))
                        )
                    }
                    if (micLive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(EmeraldLive),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Mic,
                                contentDescription = "Mic Live",
                                tint = Color.White,
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }
                Text(
                    if (uid == room.hostId) "Host" else name.substringBefore(" "),
                    color = if (selected) ElectricBlue else TextSecondaryDark,
                    fontSize = 9.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun QaSection(
    messages: List<ClassroomQaDoc>,
    qaDraft: String,
    onDraftChange: (String) -> Unit,
    qaKind: String,
    onKindChange: (String) -> Unit,
    replyTargetName: String,
    onClearReply: () -> Unit,
    onReplyClick: (String) -> Unit,
    isDictating: Boolean,
    onMicClick: () -> Unit,
    qaPosting: Boolean,
    onSend: () -> Unit,
    listMaxHeight: androidx.compose.ui.unit.Dp
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (messages.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DeepNavyCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Ask questions or answer live using webcam Q&A.",
                    color = TextSecondaryDark,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isAnswer = msg.kind == "ANSWER"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DeepNavyCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isAnswer) EmeraldLive.copy(alpha = 0.45f) else ElectricBlue.copy(alpha = 0.4f),
                                RoundedCornerShape(10.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${if (isAnswer) "A" else "Q"} • ${msg.authorName}" +
                                        if (msg.replyToAuthor.isNotBlank()) " → ${msg.replyToAuthor}" else "",
                                    color = if (isAnswer) EmeraldLive else ElectricBlue,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!isAnswer) {
                                    Text(
                                        "Answer",
                                        color = EmeraldLive,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clickable { onReplyClick(msg.authorName) }
                                            .padding(horizontal = 4.dp)
                                    )
                                }
                            }
                            Text(msg.text, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = qaKind == "QUESTION",
                onClick = { onKindChange("QUESTION") },
                label = { Text("Question", fontSize = 10.sp) }
            )
            FilterChip(
                selected = qaKind == "ANSWER",
                onClick = { onKindChange("ANSWER") },
                label = { Text("Answer", fontSize = 10.sp) }
            )
            if (replyTargetName.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ElectricBlue.copy(alpha = 0.2f),
                    modifier = Modifier.clickable { onClearReply() }
                ) {
                    Text(
                        "→ $replyTargetName ✕",
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OutlinedTextField(
                value = qaDraft,
                onValueChange = onDraftChange,
                placeholder = {
                    Text(
                        if (qaKind == "ANSWER") "Type answer…" else "Ask a question…",
                        fontSize = 12.sp,
                        color = TextSecondaryDark
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = ElectricBlue,
                    unfocusedBorderColor = DeepNavyBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 120.dp)
                    .testTag("webcam_qa_input")
            )
            IconButton(
                onClick = onMicClick,
                modifier = Modifier.size(40.dp).testTag("webcam_qa_mic_btn")
            ) {
                Icon(
                    if (isDictating) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = "Voice Q&A",
                    tint = if (isDictating) LiveRed else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onSend,
                enabled = qaDraft.isNotBlank() && !qaPosting,
                modifier = Modifier.size(40.dp).testTag("webcam_qa_send_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send Q&A",
                    tint = if (qaDraft.isNotBlank()) EmeraldLive else TextSecondaryDark,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
