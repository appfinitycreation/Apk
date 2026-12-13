package com.example.ui.screens.liveclass

import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.billing.BillingManager
import com.example.data.export.BoardShareHelper
import com.example.data.local.LocalBoardRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.EditorTool
import com.example.ui.screens.editor.DockExtraAction
import com.example.ui.screens.editor.FullScreenWhiteboardWorkspace
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.DeepNavyBorder
import com.example.ui.theme.DeepNavyCard
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.LiveRed
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.viewmodel.LiveClassroomViewModel
import com.example.ui.viewmodel.WebcamWindowMode
import com.example.ui.viewmodel.WhiteboardViewModel
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveClassroomScreen(
    authUser: FirebaseUser?,
    liveVm: LiveClassroomViewModel,
    whiteboardVm: WhiteboardViewModel,
    localRepo: LocalBoardRepository,
    prefsRepo: UserPreferencesRepository,
    billingManager: BillingManager? = null,
    onRequestGoogleSignIn: () -> Unit,
    onOpenSubscriptions: () -> Unit = {},
    onOpenOcrScanner: () -> Unit,
    onOpenAiSolver: () -> Unit,
    onOpenPdfExport: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val liveState by liveVm.uiState.collectAsStateWithLifecycle()
    val wbState by whiteboardVm.uiState.collectAsStateWithLifecycle()
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val billingState = billingManager?.state?.collectAsStateWithLifecycle()?.value

    val isLiveHostSubscribed = prefs.isLiveHostUnlocked || (billingState?.hasLiveHostAccess == true)
    val shouldEnforceHostPaywall = !isLiveHostSubscribed

    var classTitle by remember { mutableStateOf("Live Whiteboard Class") }
    var allowStudentEdit by remember { mutableStateOf(true) }
    var joinCodeInput by remember { mutableStateOf("") }
    var showParticipantsSheet by remember { mutableStateOf(false) }

    val activeRoom = liveState.activeRoom
    val isHost = activeRoom != null && authUser?.uid == activeRoom.hostId

    DisposableEffect(activeRoom?.roomCode) {
        if (activeRoom != null) {
            whiteboardVm.onCollaborationEvent = { eventType, pageIndex, payloadJson ->
                liveVm.sendCollaborativeEvent(eventType, pageIndex, payloadJson, whiteboardVm.uiState.value.board)
            }
        }
        onDispose {
            whiteboardVm.onCollaborationEvent = null
        }
    }

    LaunchedEffect(activeRoom?.roomCode) {
        if (activeRoom != null) {
            whiteboardVm.selectTool(EditorTool.PEN)
        }
    }

    if (activeRoom == null || authUser == null) {
        Scaffold(
            containerColor = DeepNavyBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepNavySurface, titleContentColor = Color.White),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("live_back_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    },
                    title = { Text("Live Classroom", fontWeight = FontWeight.Bold) }
                )
            }
        ) { padding ->
            if (authUser == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = DeepNavyCard,
                        modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(48.dp))
                            Text("Sign In for Live Classroom", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Real-time multi-user classrooms require Google Sign-In so hosts and participants are verified cleanly.",
                                color = TextSecondaryDark,
                                fontSize = 13.sp
                            )
                            Button(
                                onClick = onRequestGoogleSignIn,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.fillMaxWidth().testTag("live_google_signin_btn")
                            ) {
                                Text("Sign in with Google")
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    liveState.errorMessage?.let { err ->
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF450A0A), modifier = Modifier.fillMaxWidth()) {
                            Text(err, color = Color(0xFFFCA5A5), modifier = Modifier.padding(14.dp), fontSize = 13.sp)
                        }
                    }

                    // Host Create Classroom Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DeepNavyCard,
                        modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Start a Live Classroom (Host)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    onClick = onOpenSubscriptions,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isLiveHostSubscribed) EmeraldLive.copy(alpha = 0.2f) else GoldPremium.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .border(
                                            1.dp,
                                            if (isLiveHostSubscribed) EmeraldLive else GoldPremium.copy(alpha = 0.7f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .testTag("live_host_plan_badge")
                                ) {
                                    Text(
                                        if (isLiveHostSubscribed) "Host Plan Active" else "₹499/mo • ₹4999/yr",
                                        color = if (isLiveHostSubscribed) EmeraldLive else GoldPremium,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = classTitle,
                                onValueChange = { classTitle = it },
                                label = { Text("Classroom Title") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("live_create_title_input")
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Allow Participants to Draw", color = Color.White, fontSize = 14.sp)
                                    Text("Toggle on/off anytime during class", color = TextSecondaryDark, fontSize = 11.sp)
                                }
                                Switch(checked = allowStudentEdit, onCheckedChange = { allowStudentEdit = it })
                            }
                            if (shouldEnforceHostPaywall) {
                                Text(
                                    "Live Class Host subscription (₹499/mo or ₹4999/yr) is required to host a live classroom.",
                                    color = GoldPremium,
                                    fontSize = 12.sp
                                )
                                Button(
                                    onClick = onOpenSubscriptions,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPremium, contentColor = Color.Black),
                                    modifier = Modifier.fillMaxWidth().testTag("live_unlock_host_plan_btn")
                                ) {
                                    Text("Subscribe to Host Live Class (₹499/mo)", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        liveVm.createClassroom(classTitle, allowStudentEdit, null) { doc, _ ->
                                            whiteboardVm.loadCollaborativeBoard(doc, readOnly = false)
                                            liveVm.startObservingRoom(doc.id.removePrefix("live_"), whiteboardVm)
                                        }
                                    },
                                    enabled = !liveState.isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                    modifier = Modifier.fillMaxWidth().testTag("live_start_class_btn")
                                ) {
                                    if (liveState.isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                                    else Text("Start Live Class", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Join Classroom Card (Always Free for Participants)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DeepNavyCard,
                        modifier = Modifier.fillMaxWidth().border(1.dp, DeepNavyBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Join an Existing Classroom", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldLive.copy(alpha = 0.2f),
                                    modifier = Modifier.border(1.dp, EmeraldLive.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                ) {
                                    Text(
                                        "FREE",
                                        color = EmeraldLive,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { joinCodeInput = it.uppercase().take(12) },
                                label = { Text("Enter 6-character Room Code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("live_join_code_input")
                            )
                            Button(
                                onClick = {
                                    liveVm.joinClassroom(joinCodeInput) { doc, hostFlag ->
                                        whiteboardVm.loadCollaborativeBoard(doc, readOnly = !hostFlag && !allowStudentEdit)
                                        liveVm.startObservingRoom(doc.id.removePrefix("live_"), whiteboardVm)
                                    }
                                },
                                enabled = joinCodeInput.length >= 4 && !liveState.isLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.fillMaxWidth().testTag("live_join_class_btn")
                            ) {
                                Text("Join Classroom", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // Active Live Class View: Full-Screen White Board + ALL Whiteboard Tools + Zero Live Count Overlay
    val alertBannerText = liveState.errorMessage ?: if (wbState.readOnlyMode) {
        "View-Only Mode (Host disabled student drawing or session ended)"
    } else null

    FullScreenWhiteboardWorkspace(
        viewModel = whiteboardVm,
        localRepo = localRepo,
        prefsRepo = prefsRepo,
        onBackClick = { liveVm.leaveOrEndClassroom { onNavigateBack() } },
        onOpenOcrScanner = onOpenOcrScanner,
        onOpenAiSolver = onOpenAiSolver,
        onOpenPdfExport = onOpenPdfExport,
        backButtonTag = "live_leave_end_btn",
        topMiddleIcon = Icons.Rounded.Group,
        topMiddleContentDescription = "Participants & Room Details",
        topMiddleTag = "live_participants_btn",
        onTopMiddleClick = { showParticipantsSheet = true },
        canClearBoard = isHost,
        clearButtonTag = "live_host_clear_btn",
        onConfirmClearBoard = { liveVm.clearBoardAsHost(whiteboardVm) },
        alertBannerText = alertBannerText,
        isErrorAlert = liveState.errorMessage != null,
        extraDockAction = DockExtraAction(
            icon = Icons.Rounded.Videocam,
            label = "Webcam",
            tag = "live_webcam_dock_btn",
            selected = liveState.webcamMode != WebcamWindowMode.CLOSED,
            dotColor = when {
                liveState.myCameraActive || liveState.myMicActive -> EmeraldLive
                liveState.webcamFeeds.any { it.cameraActive || it.micActive } -> EmeraldLive
                liveState.qaMessages.isNotEmpty() -> ElectricBlue
                else -> null
            },
            onClick = { liveVm.toggleWebcamOpenClose() }
        ),
        extraShareSheetActions = { dismiss ->
            Button(
                onClick = {
                    dismiss()
                    BoardShareHelper.shareText(
                        context,
                        "Join Smart Whiteboard Live Class",
                        "Join my Live Whiteboard Class '${activeRoom.title}' using room code: ${activeRoom.roomCode}"
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                modifier = Modifier.fillMaxWidth().testTag("live_share_invite_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Room Code (${activeRoom.roomCode})")
            }
        },
        extraOverflowMenuItems = { dismiss ->
            DropdownMenuItem(
                text = {
                    Text(
                        if (liveState.webcamMode == WebcamWindowMode.CLOSED) {
                            "Open Round Webcam & Mic"
                        } else {
                            "Close Round Webcam"
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        if (liveState.webcamMode == WebcamWindowMode.CLOSED) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDescription = null
                    )
                },
                onClick = {
                    dismiss()
                    liveVm.toggleWebcamOpenClose()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(if (liveState.myHandRaised) "Lower Question Hand" else "Raise Hand (Ask Question)")
                },
                onClick = {
                    dismiss()
                    liveVm.toggleHandRaised()
                }
            )
            DropdownMenuItem(
                text = { Text("Room ${activeRoom.roomCode} • Participants (${activeRoom.memberUids.size})") },
                onClick = {
                    dismiss()
                    showParticipantsSheet = true
                }
            )
            DropdownMenuItem(
                text = { Text("Share Room Invite") },
                onClick = {
                    dismiss()
                    BoardShareHelper.shareText(
                        context,
                        "Join Smart Whiteboard Live Class",
                        "Join my Live Whiteboard Class '${activeRoom.title}' using room code: ${activeRoom.roomCode}"
                    )
                }
            )
            if (isHost) {
                DropdownMenuItem(
                    text = {
                        Text(if (activeRoom.allowParticipantEdit) "Lock Student Drawing" else "Allow Student Drawing")
                    },
                    onClick = {
                        dismiss()
                        liveVm.toggleParticipantEdit(!activeRoom.allowParticipantEdit)
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(if (isHost) "End Live Class" else "Leave Live Class", color = LiveRed) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = LiveRed) },
                onClick = {
                    dismiss()
                    liveVm.leaveOrEndClassroom { onNavigateBack() }
                }
            )
        },
        overlayContent = {
            LiveWebcamOverlay(
                myUid = authUser.uid,
                room = activeRoom,
                state = liveState,
                onSetMyCameraActive = liveVm::setMyCameraActive,
                onSetMyMicActive = liveVm::setMyMicActive,
                onToggleRoomSpeakerMuted = liveVm::toggleRoomSpeakerMuted,
                onFlipCamera = liveVm::flipMyCamera,
                onToggleHandRaised = liveVm::toggleHandRaised,
                onToggleMinimizeMaximize = liveVm::toggleWebcamMinimizeMaximize,
                onCloseWebcam = liveVm::closeWebcam,
                onSelectSpeaker = liveVm::selectWebcamSpeaker,
                onFrameEncoded = liveVm::publishLocalWebcamFrame,
                onAudioChunk = liveVm::publishLocalMicChunk,
                onPostQa = liveVm::postQaMessage
            )
        }
    )

    if (showParticipantsSheet) {
        ModalBottomSheet(onDismissRequest = { showParticipantsSheet = false }, containerColor = DeepNavySurface, contentColor = Color.White) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Participants (${activeRoom.memberUids.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Room Code: ${activeRoom.roomCode}", fontSize = 12.sp, color = EmeraldLive, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { showParticipantsSheet = false }) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White) }
                }

                OutlinedButton(
                    onClick = {
                        BoardShareHelper.shareText(
                            context,
                            "Join Smart Whiteboard Live Class",
                            "Join my Live Whiteboard Class '${activeRoom.title}' using room code: ${activeRoom.roomCode}"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Room Invite (${activeRoom.roomCode})")
                }

                if (isHost) {
                    Surface(shape = RoundedCornerShape(12.dp), color = DeepNavyCard, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow Participants to Draw", fontSize = 14.sp)
                            Switch(
                                checked = activeRoom.allowParticipantEdit,
                                onCheckedChange = { liveVm.toggleParticipantEdit(it) },
                                modifier = Modifier.testTag("live_host_allow_edit_switch")
                            )
                        }
                    }
                }

                activeRoom.memberUids.forEach { uid ->
                    val name = activeRoom.participantNames[uid] ?: if (uid == activeRoom.hostId) activeRoom.hostName else "Participant"
                    val isRoomHost = uid == activeRoom.hostId
                    Surface(shape = RoundedCornerShape(12.dp), color = DeepNavyCard, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.SemiBold, color = Color.White)
                                Text(if (isRoomHost) "Host (Teacher)" else "Participant", fontSize = 11.sp, color = if (isRoomHost) EmeraldLive else TextSecondaryDark)
                            }
                            if (isHost && !isRoomHost) {
                                IconButton(
                                    onClick = { liveVm.removeParticipant(uid) },
                                    modifier = Modifier.testTag("remove_participant_$uid")
                                ) {
                                    Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove Participant", tint = LiveRed)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
