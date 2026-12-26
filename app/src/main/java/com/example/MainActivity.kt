package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.LobbyModal
import com.example.ui.components.BackgroundDialog
import com.example.ui.components.LobbyModalHost
import com.example.ui.components.MeetingSideSheet
import com.example.ui.components.ShareDialog
import com.example.ui.screens.MeetingRoomScreen
import com.example.ui.screens.PreJoinLobbyScreen
import com.example.ui.theme.ZiiYouTheme
import com.example.util.AppAlertNotifier
import com.example.util.observeMicLevel
import com.example.viewmodel.MeetingViewModel

class MainActivity : ComponentActivity() {
    private val mainViewModel: MeetingViewModel by viewModels()
    private var intentModalTarget by mutableStateOf<String?>(null)
    private var intentEventNonce by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intentModalTarget = intent?.getStringExtra(AppAlertNotifier.EXTRA_OPEN_MODAL)
        if (savedInstanceState == null && intent?.data != null) {
            mainViewModel.handleIncomingInviteUri(intent?.data)
            intent?.data = null
        }
        setContent {
            ZiiYouApp(
                viewModel = mainViewModel,
                pendingModalExtra = intentModalTarget,
                pendingModalNonce = intentEventNonce,
                onConsumePendingModal = { intentModalTarget = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extra = intent.getStringExtra(AppAlertNotifier.EXTRA_OPEN_MODAL)
        if (!extra.isNullOrBlank()) {
            intentModalTarget = extra
            intentEventNonce += 1
        }
        if (intent.data != null) {
            mainViewModel.handleIncomingInviteUri(intent.data)
            intent.data = null
        }
    }
}

@Composable
private fun ZiiYouApp(
    viewModel: MeetingViewModel,
    pendingModalExtra: String? = null,
    pendingModalNonce: Int = 0,
    onConsumePendingModal: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.tryAutoSignIn(context)
    }

    LaunchedEffect(pendingModalExtra, pendingModalNonce, state.joined) {
        if (pendingModalExtra == AppAlertNotifier.MODAL_PROFILE && !state.joined) {
            viewModel.openModal(LobbyModal.LOGIN)
            onConsumePendingModal()
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasNotificationPermission by remember {
        mutableStateOf(AppAlertNotifier.hasNotificationPermission(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                hasNotificationPermission = AppAlertNotifier.hasNotificationPermission(context)
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasCameraPermission = results[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = AppAlertNotifier.hasNotificationPermission(context)
        if (granted && hasNotificationPermission) {
            viewModel.onNotificationPermissionGranted()
        } else {
            AppAlertNotifier.openAppNotificationSettings(context)
        }
    }

    val requestMediaPermissions = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
            ),
        )
    }

    val requestNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !AppAlertNotifier.hasRuntimePostNotificationsPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            AppAlertNotifier.openAppNotificationSettings(context)
        }
    }

    val micLevel by remember(state.micOn, hasMicPermission) {
        observeMicLevel(enabled = state.micOn, hasPermission = hasMicPermission)
    }.collectAsStateWithLifecycle(initialValue = 0f)

    ZiiYouTheme(darkTheme = state.darkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!state.joined) {
                PreJoinLobbyScreen(
                    state = state,
                    onOpenModal = viewModel::openModal,
                    onToggleTheme = viewModel::toggleTheme,
                    onToggleLang = viewModel::toggleLang,
                    onJoinSavedMeeting = viewModel::joinSavedMeeting,
                    onDeleteSavedMeeting = viewModel::deleteMeeting,
                    onShareSavedMeeting = { meeting ->
                        viewModel.copyMeetingInvite(context, meeting)
                        viewModel.shareInviteIntent(context, meeting)
                    },
                    onClearAutoStoppedNotice = viewModel::clearAutoStoppedNotice,
                    onDismissUpdatePopup = viewModel::dismissUpdatePopup,
                    onDismissAnnouncement = viewModel::dismissAnnouncement,
                    onOpenAnnouncementLink = { viewModel.openAnnouncementLink(context) },
                )

                LobbyModalHost(
                    state = state,
                    hasCameraPermission = hasCameraPermission,
                    hasMicPermission = hasMicPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    micLevel = micLevel,
                    onRequestMediaPermissions = requestMediaPermissions,
                    onRequestNotificationPermission = requestNotificationPermission,
                    onOpenNotificationSettings = { AppAlertNotifier.openAppNotificationSettings(context) },
                    onToggleNotificationsEnabled = viewModel::setNotificationsEnabled,
                    onDismiss = viewModel::closeModal,
                    onOpenModal = viewModel::openModal,
                    onNameChange = viewModel::updateDisplayName,
                    onNewSuffixChange = viewModel::updateNewRoomSuffix,
                    onRandomizeNewSuffix = viewModel::regenerateNewRoomSuffix,
                    onJoinSuffixChange = viewModel::updateJoinSuffix,
                    onPasswordChange = viewModel::updateRoomPassword,
                    onMeetingTitleChange = viewModel::updateMeetingTitle,
                    onToggleCam = viewModel::toggleCam,
                    onToggleMic = viewModel::toggleMic,
                    onSwitchCamera = viewModel::switchCamera,
                    onOpenBgDialog = viewModel::openBgDialog,
                    onStartNewMeeting = { viewModel.startNewMeeting() },
                    onJoinMeeting = viewModel::joinMeetingBySuffix,
                    onScheduleMeeting = viewModel::scheduleMeeting,
                    onShareMeeting = { meeting ->
                        viewModel.copyMeetingInvite(context, meeting)
                        viewModel.shareInviteIntent(context, meeting)
                    },
                    onDeleteRecording = viewModel::deleteRecording,
                    onDownloadRecording = { clip -> viewModel.downloadRecording(context, clip) },
                    onShareRecording = { clip -> viewModel.shareRecording(context, clip) },
                    onOpenRecording = { clip -> viewModel.openRecording(context, clip) },
                    onToggleRecordingWatermark = viewModel::toggleRecordingWatermark,
                    onRefreshLiveKitTurn = { viewModel.refreshLiveKitAndTurn(manual = true) },
                    onRefreshDualSfu = viewModel::loadCloudflareSfuAdminConfig,
                    onTestCloudflareSfu = viewModel::testCloudflareSfuAdminConfig,
                    onSaveDualSfu = viewModel::saveCloudflareSfuAdminConfig,
                    onCheckUpdate = { viewModel.checkForUpdates(silent = false) },
                    onOpenUpdateUrl = { viewModel.openUpdateDownload(context) },
                    onSaveCustomUpdateConfig = viewModel::saveCustomUpdateConfig,
                    onOpenAnnouncementLink = { viewModel.openAnnouncementLink(context) },
                    onSaveAnnouncementConfig = viewModel::saveAnnouncementConfig,
                    onSignInWithGoogle = viewModel::signInWithGoogle,
                    onSignInWithGoogleBrowser = viewModel::signInWithGoogleBrowser,
                    onSignOut = { viewModel.signOut(context) },
                )
            } else {
                MeetingRoomScreen(
                    state = state,
                    cfEglBaseContext = viewModel.cfEglBaseContext,
                    hasCameraPermission = hasCameraPermission,
                    hasMicPermission = hasMicPermission,
                    micLevel = micLevel,
                    onRequestPermissions = requestMediaPermissions,
                    onToggleMic = viewModel::toggleMic,
                    onToggleCam = viewModel::toggleCam,
                    onSwitchCamera = viewModel::switchCamera,
                    onToggleHandRaised = viewModel::toggleHandRaised,
                    onOpenBgDialog = viewModel::openBgDialog,
                    onOpenShareDialog = viewModel::openShareDialog,
                    onStopSharing = viewModel::stopSharing,
                    onPrevSlide = viewModel::prevSlide,
                    onNextSlide = viewModel::nextSlide,
                    onSelectSharedDocument = viewModel::selectSharedDocument,
                    onCloseSharedDocument = viewModel::closeSharedDocument,
                    onBuildRemoteDocPageUrl = viewModel::buildRemoteDocumentPageUrl,
                    onTogglePresentationLayout = viewModel::togglePresentationLayout,
                    onTogglePinPeer = viewModel::togglePin,
                    onReconnectServer = viewModel::reconnectToServer,
                    onToggleRecording = viewModel::toggleRecording,
                    onToggleSideTab = viewModel::toggleSideTab,
                    onToggleInfoPopover = viewModel::toggleInfoPopover,
                    onCopyInvite = {
                        viewModel.copyCurrentInvite(context)
                        viewModel.shareInviteIntent(context)
                    },
                    onToggleAnnotate = viewModel::toggleAnnotateOpen,
                    onSelectAnnotateTool = viewModel::selectAnnotateTool,
                    onSelectAnnotateColor = viewModel::selectAnnotateColor,
                    onAddStroke = viewModel::addStroke,
                    onEraseStroke = viewModel::removeStrokeById,
                    onUndoStroke = viewModel::undoLastStroke,
                    onClearStrokes = viewModel::clearStrokes,
                    onOpenEndDialog = viewModel::openEndDialog,
                    onCloseEndDialog = viewModel::closeEndDialog,
                    onLeaveRoom = viewModel::leaveRoom,
                )

                MeetingSideSheet(
                    state = state,
                    onSelectTab = viewModel::selectSideTab,
                    onDismiss = { viewModel.selectSideTab(com.example.model.SidePanelTab.NONE) },
                    onShareInvite = { viewModel.shareInviteIntent(context) },
                    onSendMessage = { text, hasTts -> viewModel.sendChatMessage(text, hasTts) },
                    onToggleTts = viewModel::toggleTtsEnabled,
                    onAddNote = viewModel::addNote,
                    onDeleteNote = viewModel::deleteNote,
                    onDownloadRecording = { clip -> viewModel.downloadRecording(context, clip) },
                    onShareRecording = { clip -> viewModel.shareRecording(context, clip) },
                    onOpenRecording = { clip -> viewModel.openRecording(context, clip) },
                    onDeleteRecording = viewModel::deleteRecording,
                    onRenameSelf = viewModel::renameSelf,
                    onHostMutePeer = viewModel::hostMutePeer,
                    onHostDisableCamPeer = viewModel::hostDisableCamPeer,
                )
            }

            if (state.bgDialogOpen) {
                BackgroundDialog(
                    lang = state.lang,
                    bgMode = state.bgMode,
                    blurAmount = state.blurAmount,
                    selectedPreset = state.selectedBgPreset,
                    customBgUri = state.customBgUri,
                    customBgUris = state.customBgUris,
                    mirrorSelfView = state.mirrorSelfView,
                    bgMirror = state.bgMirror,
                    onSelectNone = viewModel::selectBgNone,
                    onSelectBlur = viewModel::selectBgBlur,
                    onBlurAmountChange = viewModel::updateBlurAmount,
                    onSelectPreset = viewModel::selectBgPreset,
                    onAddCustomBgUri = viewModel::addCustomBgUri,
                    onToggleMirrorSelfView = viewModel::toggleMirrorSelfView,
                    onToggleBgMirror = viewModel::toggleBgMirror,
                    onDismiss = viewModel::closeBgDialog,
                )
            }

            if (state.shareDialogOpen) {
                ShareDialog(
                    lang = state.lang,
                    onShareImage = viewModel::shareImage,
                    onShareDocument = viewModel::shareDocument,
                    onDismiss = viewModel::closeShareDialog,
                )
            }

            // Floating Toast pill
            AnimatedVisibility(
                visible = state.toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            ) {
                state.toastMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xE60F172A),
                        shadowElevation = 6.dp,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
