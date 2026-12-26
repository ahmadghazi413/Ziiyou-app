package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.DEFAULT_SERVER_URL
import com.example.data.FirestoreRepository
import com.example.data.LocalStorage
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.AppLang
import com.example.model.AppUpdateInfo
import com.example.model.ChatMessage
import com.example.model.CloudflareSfuAdminConfig
import com.example.model.LiveKitTurnSyncState
import com.example.model.LobbyModal
import com.example.model.MeetingNote
import com.example.model.MeetingRecord
import com.example.model.MeetingStatus
import com.example.model.NetworkQuality
import com.example.model.Participant
import android.speech.tts.TextToSpeech
import com.example.model.PresentationLayoutMode
import com.example.model.RecordedClip
import com.example.model.RemoteDocumentState
import com.example.model.RemoteSnapshotState
import com.example.model.ScreenRelayFrame
import com.example.model.ServerConnectionMode
import com.example.model.SharedMediaItem
import com.example.model.SidePanelTab
import com.example.model.SiteAnnouncementInfo
import com.example.model.TtsNotice
import com.example.model.VirtualBgMode
import com.example.model.VirtualBgPreset
import com.example.network.CfRemoteVideoSlot
import com.example.network.MeetingNetworkClient
import com.example.network.RemoteVideoSlot
import com.example.network.RoomNetworkEvent
import com.example.service.MeetingAudioService
import com.example.service.UpdateCheckJobService
import com.example.util.AppAlertNotifier
import com.example.util.AudioCuePlayer
import com.example.util.DeepLinkInviteData
import com.example.util.DocumentRenderer
import com.example.util.GoogleSignInOutcome
import com.example.util.MeetingRecorder
import com.example.util.RenderedSlide
import com.example.util.UpdateChecker
import com.example.util.attemptSilentGoogleSignIn
import com.example.util.await
import com.example.util.combineRoomWithPrefix
import com.example.util.extractRoomSuffix
import com.example.util.formatInviteMessage
import com.example.util.generateRoomCode
import com.example.util.generateRoomSuffix
import com.example.util.parseIncomingInviteUri
import com.example.util.signInWithGoogleBrowser
import com.example.util.signInWithGoogleCredential
import com.example.util.signOutGoogleAndFirebase
import com.example.util.tr
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import io.livekit.android.room.Room
import io.livekit.android.room.track.TrackPublication
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

const val ADMIN_EMAIL = "ahmadghazi413@gmail.com"
const val AUTO_MEDIA_REFRESH_INTERVAL_MS = 2L * 60L * 60L * 1000L // 2 hours (matches ziiyou.web.id)
const val MAX_OPEN_SHARED_DOCS = 3

data class OpenSharedDocument(
    val media: SharedMediaItem,
    val slides: List<RenderedSlide>,
    val currentSlideIndex: Int = 0,
    val serverDoc: RemoteDocumentState? = null,
)

data class ZiiYouUiState(
    val darkTheme: Boolean = false,
    val lang: AppLang = AppLang.ID,
    val displayName: String = "",
    val serverUrl: String = DEFAULT_SERVER_URL,
    val currentUser: FirebaseUser? = null,
    val isSigningIn: Boolean = false,
    val authError: String? = null,
    val cloudSyncError: String? = null,
    val activeMeetingId: String? = null,
    val roomCode: String = generateRoomCode(),
    val meetingTitle: String = "",
    val roomPassword: String = "",
    val scheduledAt: Long? = null,
    val scheduledEndAt: Long? = null,
    val joined: Boolean = false,
    val activeModal: LobbyModal = LobbyModal.NONE,
    val camOn: Boolean = false,
    val micOn: Boolean = false,
    val useFrontCamera: Boolean = true,
    val mirrorSelfView: Boolean = true,
    val handRaised: Boolean = false,
    val bgMode: VirtualBgMode = VirtualBgMode.NONE,
    val blurAmount: Float = 14f,
    val selectedBgPreset: VirtualBgPreset = VirtualBgPreset.OFFICE_MINIMAL,
    val customBgUri: String? = null,
    val customBgUris: List<String> = emptyList(),
    val bgMirror: Boolean = false,
    val bgDialogOpen: Boolean = false,
    val shareDialogOpen: Boolean = false,
    val endDialogOpen: Boolean = false,
    val infoPopoverOpen: Boolean = false,
    val sideTab: SidePanelTab = SidePanelTab.NONE,
    val speakerMode: Boolean = false,
    val pinnedPeerId: String? = null,
    val presentationLayout: PresentationLayoutMode = PresentationLayoutMode.TOP_BOTTOM,
    val annotateOpen: Boolean = false,
    val annotateTool: AnnotationTool = AnnotationTool.PEN,
    val annotateColorHex: Long = 0xFFEF4444L,
    val strokes: List<AnnotationStroke> = emptyList(),
    val sharedMedia: SharedMediaItem? = null,
    val openLocalDocuments: List<OpenSharedDocument> = emptyList(),
    val meetingSlides: List<RenderedSlide> = emptyList(),
    val currentSlideIndex: Int = 0,
    val isLoadingDocument: Boolean = false,
    val isUploadingDocument: Boolean = false,
    val remoteDocument: RemoteDocumentState? = null,
    val remoteDocuments: List<RemoteDocumentState> = emptyList(),
    val activeRemoteDocId: String? = null,
    val remoteSnapshot: RemoteSnapshotState? = null,
    val remoteScreenRelay: ScreenRelayFrame? = null,
    val hostPeerId: String? = null,
    val hasRemotePassword: Boolean = false,
    val ttsEnabled: Boolean = false,
    val ttsBanner: TtsNotice? = null,
    val isRecording: Boolean = false,
    val recordingElapsedSec: Int = 0,
    val autoStoppedNotice: String? = null,
    val toastMessage: String? = null,
    val newRoomSuffix: String = generateRoomSuffix(),
    val joinSuffix: String = "",
    val meetings: List<MeetingRecord> = emptyList(),
    val notes: List<MeetingNote> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val recordings: List<RecordedClip> = emptyList(),
    val localPeerId: String = UUID.randomUUID().toString(),
    val localNetworkQuality: NetworkQuality = NetworkQuality.GOOD,
    val connectionMode: ServerConnectionMode = ServerConnectionMode.OFFLINE,
    val connectionDetail: String = "",
    val activeServerHost: String = "",
    val remotePeers: List<Participant> = emptyList(),
    val remoteVideoSlots: List<RemoteVideoSlot> = emptyList(),
    val cfRemoteVideoSlots: List<CfRemoteVideoSlot> = emptyList(),
    val cfLocalVideoTrack: livekit.org.webrtc.VideoTrack? = null,
    val liveKitRoom: Room? = null,
    val localVideoPublication: TrackPublication? = null,
    val liveKitTurnSync: LiveKitTurnSyncState = LiveKitTurnSyncState(serverUrl = DEFAULT_SERVER_URL),
    val cfAdminConfig: CloudflareSfuAdminConfig = CloudflareSfuAdminConfig(),
    val updateInfo: AppUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val updatePopupDismissed: Boolean = false,
    val isSavingUpdateConfig: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val announcement: SiteAnnouncementInfo? = null,
    val announcementDismissed: Boolean = false,
    val isSavingAnnouncement: Boolean = false,
    val pendingInviteRoomCode: String? = null,
    val shouldFocusJoinName: Boolean = false,
) {
    val activeRoomNotes: List<MeetingNote>
        get() = notes.filter { it.roomCode == roomCode }

    val isLocalHost: Boolean
        get() = hostPeerId.isNullOrBlank() || hostPeerId == localPeerId

    val isCreatorOfCurrentRoom: Boolean
        get() {
            val uid = currentUser?.uid.orEmpty()
            return uid.isNotBlank() && meetings.any { it.roomCode == roomCode && it.ownerId == uid }
        }

    val canStopCurrentShare: Boolean
        get() = sharedMedia != null || isLocalHost || isCreatorOfCurrentRoom

    val isAdmin: Boolean
        get() = currentUser?.email?.equals(ADMIN_EMAIL, ignoreCase = true) == true

    val activeAnnotationScopeKey: String
        get() = when {
            sharedMedia?.serverDocId != null -> "doc:${sharedMedia.serverDocId}:$currentSlideIndex"
            remoteDocument != null -> "doc:${remoteDocument.id}:${remoteDocument.currentPage}"
            remoteScreenRelay != null -> "screen"
            remoteSnapshot != null -> "snapshot:${remoteSnapshot.id}"
            sharedMedia != null -> "shared"
            else -> "shared"
        }

    val participants: List<Participant>
        get() {
            val local = Participant(
                id = localPeerId,
                name = displayName.trim().ifEmpty { tr(lang, "Anda", "You") },
                camOn = camOn,
                micOn = micOn,
                screenSharing = sharedMedia != null,
                handRaised = handRaised,
                networkQuality = localNetworkQuality,
                isLocal = true,
            )
            return listOf(local) + remotePeers.filterNot { it.id == localPeerId }
        }
}

class MeetingViewModel @JvmOverloads constructor(
    application: Application,
) : AndroidViewModel(application) {

    private val storage = LocalStorage(application)
    private val firestore = FirestoreRepository(application)
    private val firebaseAuth = Firebase.auth
    private val networkClient = MeetingNetworkClient(application)
    private val recorder = MeetingRecorder(application)

    private val _uiState = MutableStateFlow(ZiiYouUiState())
    val uiState: StateFlow<ZiiYouUiState> = _uiState.asStateFlow()

    val cfEglBaseContext: livekit.org.webrtc.EglBase.Context
        get() = networkClient.cfEglBaseContext

    private var recordTimerJob: Job? = null
    private var toastJob: Job? = null
    private var ttsBannerJob: Job? = null
    private var meetingsSyncJob: Job? = null
    private var notesSyncJob: Job? = null
    private var serverConnectJob: Job? = null
    private var autoMediaRefreshJob: Job? = null
    private var observedUid: String? = null
    private var domainTransitionCache: String? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var lastAlertCheckAtMs: Long = 0L
    private val initialPrefsReady = CompletableDeferred<Unit>()
    private var silentSignInJob: Job? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        _uiState.update { state ->
            val resolvedName = if (user != null && state.displayName.isBlank()) {
                user.displayName?.takeIf { it.isNotBlank() } ?: state.displayName
            } else {
                state.displayName
            }
            state.copy(
                currentUser = user,
                displayName = resolvedName,
                cloudSyncError = if (user == null) null else state.cloudSyncError,
            )
        }
        if (user != null && user.uid != observedUid) {
            onUserAuthenticated(user)
        } else if (user == null && observedUid != null) {
            stopCloudListeners()
        }
    }

    init {
        firebaseAuth.addAuthStateListener(authStateListener)
        observeNetworkClient()

        viewModelScope.launch {
            val prefs = storage.prefsFlow.first()
            val authUser = firebaseAuth.currentUser
            _uiState.update { state ->
                val resolvedName = state.displayName.ifBlank {
                    authUser?.displayName?.takeIf { it.isNotBlank() } ?: prefs.displayName
                }
                state.copy(
                    darkTheme = prefs.darkTheme,
                    lang = prefs.lang,
                    displayName = resolvedName,
                    serverUrl = prefs.serverUrl,
                    currentUser = authUser,
                    mirrorSelfView = prefs.mirrorSelfView,
                    bgMirror = prefs.bgMirror,
                    notificationsEnabled = prefs.notificationsEnabled,
                    meetings = if (state.meetings.isEmpty()) prefs.savedMeetings else state.meetings,
                    notes = if (state.notes.isEmpty()) prefs.savedNotes else state.notes,
                    recordings = prefs.recordings,
                )
            }
            initialPrefsReady.complete(Unit)
            if (prefs.notificationsEnabled) {
                UpdateCheckJobService.schedule(getApplication())
            } else {
                UpdateCheckJobService.cancel(getApplication())
            }
            if (authUser != null && observedUid != authUser.uid) {
                onUserAuthenticated(authUser)
            }
            domainTransitionCache = runCatching { firestore.getDomainTransitionHost() }.getOrNull()
            refreshLiveKitAndTurn(manual = false)
            startAutoMediaRefreshLoop()
            observeLiveUpdateAndAnnouncement()
            checkForUpdates(silent = true)
        }
    }

    private fun observeLiveUpdateAndAnnouncement() {
        viewModelScope.launch {
            firestore.observeAppDownloadsConfig()
                .catch { /* logged inside repository */ }
                .collect { rawInfo ->
                    val resolved = UpdateChecker.resolve(rawInfo)
                    val prev = _uiState.value.updateInfo
                    val hasNewUpdate = resolved.hasUpdate &&
                        (prev?.hasUpdate != true || prev.latestVersion != resolved.latestVersion)
                    _uiState.update { state ->
                        state.copy(
                            updateInfo = resolved,
                            updatePopupDismissed = if (hasNewUpdate) false else state.updatePopupDismissed,
                        )
                    }
                    maybeDispatchAlertNotifications(updateInfo = resolved, announcement = null)
                }
        }
        viewModelScope.launch {
            firestore.observeSiteAnnouncement()
                .catch { /* logged inside repository */ }
                .collect { nextAnnouncement ->
                    applyAnnouncementState(nextAnnouncement)
                    maybeDispatchAlertNotifications(updateInfo = null, announcement = nextAnnouncement)
                }
        }
    }

    private fun startAutoMediaRefreshLoop() {
        autoMediaRefreshJob?.cancel()
        autoMediaRefreshJob = viewModelScope.launch {
            while (true) {
                delay(AUTO_MEDIA_REFRESH_INTERVAL_MS)
                refreshLiveKitAndTurn(manual = false)
            }
        }
    }

    private fun observeNetworkClient() {
        viewModelScope.launch {
            networkClient.connectionMode.collect { mode ->
                _uiState.update { it.copy(connectionMode = mode) }
            }
        }
        viewModelScope.launch {
            networkClient.connectionDetail.collect { detail ->
                _uiState.update { it.copy(connectionDetail = detail) }
            }
        }
        viewModelScope.launch {
            networkClient.activeServerHost.collect { host ->
                _uiState.update { it.copy(activeServerHost = host) }
            }
        }
        viewModelScope.launch {
            networkClient.remoteParticipants.collect { peers ->
                _uiState.update { it.copy(remotePeers = peers) }
            }
        }
        viewModelScope.launch {
            networkClient.remoteVideoSlots.collect { slots ->
                _uiState.update { it.copy(remoteVideoSlots = slots) }
            }
        }
        viewModelScope.launch {
            networkClient.cfRemoteVideoSlots.collect { slots ->
                _uiState.update { it.copy(cfRemoteVideoSlots = slots) }
            }
        }
        viewModelScope.launch {
            networkClient.cfLocalVideoTrack.collect { track ->
                _uiState.update { it.copy(cfLocalVideoTrack = track) }
            }
        }
        viewModelScope.launch {
            networkClient.liveKitRoom.collect { room ->
                _uiState.update { it.copy(liveKitRoom = room) }
            }
        }
        viewModelScope.launch {
            networkClient.localVideoPublication.collect { pub ->
                _uiState.update { it.copy(localVideoPublication = pub) }
            }
        }
        viewModelScope.launch {
            networkClient.syncState.collect { sync ->
                _uiState.update { it.copy(liveKitTurnSync = sync) }
            }
        }
        viewModelScope.launch {
            networkClient.incomingEvents.collect { event ->
                when (event) {
                    is RoomNetworkEvent.Chat -> {
                        _uiState.update { state ->
                            if (state.messages.any { it.id == event.message.id }) {
                                state
                            } else {
                                state.copy(messages = state.messages + event.message)
                            }
                        }
                        if (event.message.hasTts && _uiState.value.ttsEnabled) {
                            speakWithLocalTts(event.message.senderName, event.message.text)
                        }
                    }
                    is RoomNetworkEvent.ChatHistory -> {
                        _uiState.update { state ->
                            val merged = (state.messages + event.messages)
                                .distinctBy { it.id }
                                .sortedBy { it.timestamp }
                            state.copy(messages = merged)
                        }
                    }
                    is RoomNetworkEvent.Stroke -> {
                        _uiState.update { state ->
                            if (state.strokes.any { it.id == event.stroke.id }) {
                                state
                            } else {
                                state.copy(strokes = state.strokes + event.stroke)
                            }
                        }
                    }
                    is RoomNetworkEvent.StrokeHistory -> {
                        _uiState.update { state ->
                            val merged = (state.strokes + event.strokes).distinctBy { it.id }
                            state.copy(strokes = merged)
                        }
                    }
                    is RoomNetworkEvent.RemoveStroke -> {
                        _uiState.update { state ->
                            state.copy(strokes = state.strokes.filterNot { it.id == event.strokeId })
                        }
                    }
                    is RoomNetworkEvent.ClearStrokes -> {
                        _uiState.update { state ->
                            val next = if (event.scopeKey.isNullOrBlank()) {
                                emptyList()
                            } else {
                                state.strokes.filterNot { it.scopeKey == event.scopeKey }
                            }
                            state.copy(strokes = next)
                        }
                    }
                    is RoomNetworkEvent.HostChanged -> {
                        _uiState.update { it.copy(hostPeerId = event.hostPeerId) }
                    }
                    is RoomNetworkEvent.PasswordStatus -> {
                        _uiState.update { it.copy(hasRemotePassword = event.hasPassword) }
                    }
                    is RoomNetworkEvent.DocumentsUpdated -> {
                        _uiState.update { state ->
                            val docs = event.documents.take(MAX_OPEN_SHARED_DOCS)
                            val desiredActiveId = event.activeDocId
                                ?: state.activeRemoteDocId?.takeIf { prevId -> docs.any { it.id == prevId } }
                                ?: docs.maxByOrNull { it.updatedAt }?.id
                                ?: docs.firstOrNull()?.id
                            val activeDoc = docs.firstOrNull { it.id == desiredActiveId } ?: docs.firstOrNull()
                            val nextLocalDocs = state.openLocalDocuments.map { open ->
                                val match = docs.firstOrNull { it.id == open.media.serverDocId }
                                if (match != null) open.copy(serverDoc = match) else open
                            }
                            val nextStrokes = if (docs.isEmpty()) {
                                state.strokes.filterNot { it.scopeKey.startsWith("doc:") }
                            } else {
                                state.strokes
                            }
                            state.copy(
                                remoteDocuments = docs,
                                activeRemoteDocId = activeDoc?.id,
                                remoteDocument = activeDoc,
                                openLocalDocuments = nextLocalDocs,
                                strokes = nextStrokes,
                            )
                        }
                    }
                    is RoomNetworkEvent.DocumentUpdated -> {
                        _uiState.update { state ->
                            val doc = event.document
                            if (doc != null && doc.senderId == state.localPeerId) {
                                val nextRemoteDocs = (state.remoteDocuments.filterNot { it.id == doc.id } + doc)
                                    .takeLast(MAX_OPEN_SHARED_DOCS)
                                val nextLocalDocs = state.openLocalDocuments.map { open ->
                                    if (open.media.id == state.sharedMedia?.id || open.media.serverDocId == doc.id) {
                                        open.copy(
                                            media = open.media.copy(serverDocId = doc.id),
                                            serverDoc = doc,
                                        )
                                    } else {
                                        open
                                    }
                                }
                                state.copy(
                                    remoteDocument = doc,
                                    remoteDocuments = nextRemoteDocs,
                                    activeRemoteDocId = doc.id,
                                    sharedMedia = state.sharedMedia?.copy(serverDocId = doc.id),
                                    openLocalDocuments = nextLocalDocs,
                                )
                            } else {
                                val nextRemoteDocs = if (doc == null) {
                                    emptyList()
                                } else {
                                    (state.remoteDocuments.filterNot { it.id == doc.id } + doc)
                                        .takeLast(MAX_OPEN_SHARED_DOCS)
                                }
                                val nextStrokes = if (doc == null) {
                                    state.strokes.filterNot { it.scopeKey.startsWith("doc:") }
                                } else {
                                    state.strokes
                                }
                                state.copy(
                                    remoteDocument = doc,
                                    remoteDocuments = nextRemoteDocs,
                                    activeRemoteDocId = doc?.id,
                                    strokes = nextStrokes,
                                )
                            }
                        }
                    }
                    is RoomNetworkEvent.DocumentPageChanged -> {
                        _uiState.update { state ->
                            val updatedList = state.remoteDocuments.map { d ->
                                if (d.id == event.docId) {
                                    d.copy(currentPage = event.pageIndex.coerceIn(0, (d.pageCount - 1).coerceAtLeast(0)))
                                } else {
                                    d
                                }
                            }
                            val doc = state.remoteDocument
                            val nextDoc = if (doc != null && doc.id == event.docId) {
                                doc.copy(currentPage = event.pageIndex.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0)))
                            } else {
                                doc
                            }
                            state.copy(
                                remoteDocument = nextDoc,
                                remoteDocuments = updatedList,
                            )
                        }
                    }
                    is RoomNetworkEvent.SnapshotUpdated -> {
                        _uiState.update { state ->
                            val snap = event.snapshot
                            if (snap != null && snap.senderId == state.localPeerId && state.sharedMedia?.imageUri != null) {
                                state
                            } else {
                                state.copy(remoteSnapshot = snap)
                            }
                        }
                    }
                    is RoomNetworkEvent.ScreenRelayUpdated -> {
                        _uiState.update { it.copy(remoteScreenRelay = event.frame) }
                    }
                    is RoomNetworkEvent.ScreenRelayStopped -> {
                        _uiState.update { state ->
                            if (event.senderId.isBlank() || state.remoteScreenRelay?.senderId == event.senderId) {
                                state.copy(remoteScreenRelay = null)
                            } else {
                                state
                            }
                        }
                    }
                    is RoomNetworkEvent.PresentationLayoutChanged -> {
                        _uiState.update { it.copy(presentationLayout = event.layout) }
                    }
                    is RoomNetworkEvent.LocalQualityChanged -> {
                        _uiState.update { it.copy(localNetworkQuality = event.quality) }
                    }
                    is RoomNetworkEvent.LocalMediaStateChanged -> {
                        val lang = _uiState.value.lang
                        if (event.micOn != null) {
                            _uiState.update { it.copy(micOn = event.micOn) }
                            recorder.setLocalMuted(!event.micOn)
                            if (!event.micOn) {
                                showToast(tr(lang, "Mikrofon terputus.", "Microphone disconnected."))
                            }
                        }
                        if (event.camOn != null) {
                            _uiState.update { it.copy(camOn = event.camOn) }
                            if (!event.camOn) {
                                showToast(tr(lang, "Kamera terputus.", "Camera disconnected."))
                            }
                        }
                    }
                    is RoomNetworkEvent.ModerationAction -> {
                        val lang = _uiState.value.lang
                        val byLabel = event.byName?.takeIf { it.isNotBlank() } ?: "Host"
                        when (event.action) {
                            "mute" -> {
                                if (_uiState.value.micOn) {
                                    _uiState.update { it.copy(micOn = false) }
                                    recorder.setLocalMuted(true)
                                    viewModelScope.launch { networkClient.setMicrophoneEnabled(false) }
                                }
                                showToast(tr(lang, "$byLabel membisukan mikrofon Anda.", "$byLabel muted your microphone."))
                            }
                            "disable_cam" -> {
                                if (_uiState.value.camOn) {
                                    _uiState.update { it.copy(camOn = false) }
                                    viewModelScope.launch { networkClient.setCameraEnabled(false) }
                                }
                                showToast(tr(lang, "$byLabel mematikan kamera Anda.", "$byLabel turned off your camera."))
                            }
                        }
                    }
                    is RoomNetworkEvent.TtsAudioReceived -> {
                        AudioCuePlayer.playBase64Audio(getApplication(), event.audioBase64)
                        showTtsBanner(event.senderName, event.text)
                    }
                    is RoomNetworkEvent.RecordingNotice -> {
                        AudioCuePlayer.playCue(
                            getApplication(),
                            if (event.started) R.raw.start_recording_ziiyou else R.raw.stop_recording_ziiyou,
                        )
                        val lang = _uiState.value.lang
                        showToast(
                            if (event.started) {
                                tr(lang, "Perekaman dimulai di ruang rapat.", "Recording started in meeting room.")
                            } else {
                                tr(lang, "Perekaman dihentikan.", "Recording stopped.")
                            },
                        )
                    }
                    is RoomNetworkEvent.RoomEnded -> {
                        val lang = _uiState.value.lang
                        val by = event.byName?.let { " ($it)" }.orEmpty()
                        showToast(tr(lang, "Rapat telah diakhiri oleh host$by.", "Meeting was ended by host$by."))
                        leaveRoom(endForAll = false)
                    }
                    is RoomNetworkEvent.ErrorNotice -> showToast(event.message)
                }
            }
        }
    }

    private fun onUserAuthenticated(user: FirebaseUser) {
        observedUid = user.uid
        if (!user.isEmailVerified) return
        viewModelScope.launch {
            val overrideName = _uiState.value.displayName.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
            firestore.ensureUserProfile(user, overrideName)
        }
        startMeetingsListener(user.uid)
        refreshLiveKitAndTurn(manual = false)
        if (user.email?.equals(ADMIN_EMAIL, ignoreCase = true) == true) {
            loadCloudflareSfuAdminConfig()
        }
    }

    private fun startMeetingsListener(uid: String) {
        meetingsSyncJob?.cancel()
        meetingsSyncJob = viewModelScope.launch {
            firestore.observeMyMeetings(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firebaseAuth.currentUser?.uid == uid) {
                        _uiState.update {
                            it.copy(cloudSyncError = firestoreError?.localizedMessage ?: error.localizedMessage)
                        }
                    }
                }
                .collect { remoteMeetings ->
                    _uiState.update { state ->
                        state.copy(
                            meetings = remoteMeetings,
                            cloudSyncError = null,
                        )
                    }
                    storage.saveMeetings(remoteMeetings)
                }
        }
    }

    private fun startNotesListener(meetingId: String, roomCode: String) {
        notesSyncJob?.cancel()
        val user = firebaseAuth.currentUser ?: return
        if (!user.isEmailVerified) return
        notesSyncJob = viewModelScope.launch {
            firestore.observeNotesForMeeting(meetingId, roomCode, user.uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { remoteNotes ->
                    _uiState.update { state ->
                        val others = state.notes.filterNot { it.roomCode == roomCode }
                        state.copy(notes = others + remoteNotes)
                    }
                }
        }
    }

    private fun stopCloudListeners() {
        observedUid = null
        meetingsSyncJob?.cancel()
        meetingsSyncJob = null
        notesSyncJob?.cancel()
        notesSyncJob = null
    }

    fun toggleTheme() {
        val next = !_uiState.value.darkTheme
        _uiState.update { it.copy(darkTheme = next) }
        viewModelScope.launch { storage.setDarkTheme(next) }
    }

    fun toggleLang() {
        val next = if (_uiState.value.lang == AppLang.ID) AppLang.EN else AppLang.ID
        _uiState.update { it.copy(lang = next) }
        viewModelScope.launch { storage.setLang(next) }
    }

    fun updateDisplayName(name: String) {
        val clean = name.take(40)
        _uiState.update { it.copy(displayName = clean) }
        if (_uiState.value.joined) {
            networkClient.updateLocalState(name = clean.trim())
        }
        viewModelScope.launch {
            storage.setDisplayName(clean)
            if (firebaseAuth.currentUser?.isEmailVerified == true && clean.trim().isNotEmpty()) {
                firestore.updateProfileDisplayName(clean)
            }
        }
    }

    fun updateServerUrl(@Suppress("UNUSED_PARAMETER") rawUrl: String) {
        _uiState.update { it.copy(serverUrl = DEFAULT_SERVER_URL) }
        viewModelScope.launch { storage.setServerUrl(DEFAULT_SERVER_URL) }
        showToast(
            tr(
                _uiState.value.lang,
                "Server rapat dikunci & disinkronkan ke $DEFAULT_SERVER_URL",
                "Meeting server is locked & synced to $DEFAULT_SERVER_URL",
            ),
        )
    }

    fun refreshLiveKitAndTurn(manual: Boolean = true) {
        if (_uiState.value.liveKitTurnSync.isRefreshing) return
        val lang = _uiState.value.lang
        viewModelScope.launch {
            val idToken = runCatching {
                firebaseAuth.currentUser?.getIdToken(false)?.await()?.token
            }.getOrNull()
            if (domainTransitionCache == null) {
                domainTransitionCache = runCatching { firestore.getDomainTransitionHost() }.getOrNull()
            }
            val synced = networkClient.refreshLiveKitAndTurn(
                firestore = firestore,
                firebaseIdToken = idToken,
                domainTransitionHost = domainTransitionCache,
            )
            val currentState = _uiState.value
            val needsReconnect = manual ||
                currentState.connectionMode == ServerConnectionMode.OFFLINE ||
                currentState.connectionMode == ServerConnectionMode.ERROR
            if (currentState.joined && needsReconnect) {
                connectCurrentRoomToServer()
            }
            if (manual) {
                val summary = if (synced.liveKitReady || synced.turnReady) {
                    tr(
                        lang,
                        "Koneksi media disinkronkan ke ziiyou.web.id",
                        "Media connection synced to ziiyou.web.id",
                    )
                } else {
                    tr(
                        lang,
                        "Refresh selesai: ${synced.liveKitStatus.ifBlank { synced.turnStatus }}",
                        "Refresh complete: ${synced.liveKitStatus.ifBlank { synced.turnStatus }}",
                    )
                }
                showToast(summary)
            }
        }
    }

    fun loadCloudflareSfuAdminConfig() {
        val current = _uiState.value
        if (!current.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(cfAdminConfig = it.cfAdminConfig.copy(isLoading = true, statusMessage = null)) }
            val token = runCatching { firebaseAuth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
            if (token.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isLoading = false,
                            statusMessage = "Token login admin belum tersedia. Masuk ulang terlebih dahulu.",
                            statusIsError = true,
                        ),
                    )
                }
                return@launch
            }
            val res = networkClient.fetchCloudflareSfuAdminConfig(token)
            res.onSuccess { cfg ->
                _uiState.update {
                    it.copy(cfAdminConfig = cfg.copy(isLoading = false, statusMessage = null, statusIsError = false))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isLoading = false,
                            statusMessage = "Gagal memuat konfigurasi Dual SFU: ${err.localizedMessage ?: "error"}",
                            statusIsError = true,
                        ),
                    )
                }
            }
        }
    }

    fun saveCloudflareSfuAdminConfig(
        enabled: Boolean,
        appId: String,
        appSecret: String?,
        clearSecret: Boolean,
        routingMode: String,
        maxLiveKitParticipants: Int,
        autoSwitchThreshold: Int,
    ) {
        val current = _uiState.value
        if (!current.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(cfAdminConfig = it.cfAdminConfig.copy(isSaving = true, statusMessage = null)) }
            val token = runCatching { firebaseAuth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
            if (token.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isSaving = false,
                            statusMessage = "Token login admin tidak tersedia.",
                            statusIsError = true,
                        ),
                    )
                }
                return@launch
            }
            val res = networkClient.saveCloudflareSfuAdminConfig(
                firebaseIdToken = token,
                enabled = enabled,
                appId = appId,
                appSecret = appSecret,
                clearSecret = clearSecret,
                routingMode = routingMode,
                maxLiveKitParticipants = maxLiveKitParticipants,
                autoSwitchThreshold = autoSwitchThreshold,
            )
            res.onSuccess { cfg ->
                _uiState.update {
                    it.copy(
                        cfAdminConfig = cfg.copy(
                            isSaving = false,
                            statusMessage = "Konfigurasi Dual SFU berhasil disimpan di server.",
                            statusIsError = false,
                        ),
                    )
                }
                refreshLiveKitAndTurn(manual = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isSaving = false,
                            statusMessage = "Gagal menyimpan Dual SFU: ${err.localizedMessage ?: "error"}",
                            statusIsError = true,
                        ),
                    )
                }
            }
        }
    }

    fun testCloudflareSfuAdminConfig(appId: String, appSecret: String?) {
        val current = _uiState.value
        if (!current.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(cfAdminConfig = it.cfAdminConfig.copy(isTesting = true, statusMessage = null)) }
            val token = runCatching { firebaseAuth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
            if (token.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isTesting = false,
                            statusMessage = "Token login admin tidak tersedia.",
                            statusIsError = true,
                        ),
                    )
                }
                return@launch
            }
            val res = networkClient.testCloudflareSfuAdminConfig(
                firebaseIdToken = token,
                appId = appId,
                appSecret = appSecret,
            )
            res.onSuccess { msg ->
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isTesting = false,
                            statusMessage = msg,
                            statusIsError = false,
                        ),
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        cfAdminConfig = it.cfAdminConfig.copy(
                            isTesting = false,
                            statusMessage = "Uji Cloudflare gagal: ${err.localizedMessage ?: "periksa App ID & Secret"}",
                            statusIsError = true,
                        ),
                    )
                }
            }
        }
    }

    fun updateRoomPassword(password: String) {
        _uiState.update { it.copy(roomPassword = password.take(64)) }
    }

    fun updateMeetingTitle(title: String) {
        _uiState.update { it.copy(meetingTitle = title.take(80)) }
    }

    fun updateNewRoomSuffix(suffix: String) {
        _uiState.update { it.copy(newRoomSuffix = suffix) }
    }

    fun regenerateNewRoomSuffix() {
        _uiState.update { it.copy(newRoomSuffix = generateRoomSuffix()) }
    }

    fun updateJoinSuffix(suffix: String) {
        _uiState.update { it.copy(joinSuffix = suffix) }
    }

    fun openModal(modal: LobbyModal) {
        _uiState.update { state ->
            state.copy(
                activeModal = modal,
                newRoomSuffix = if (modal == LobbyModal.NEW) generateRoomSuffix() else state.newRoomSuffix,
            )
        }
        if (modal == LobbyModal.LOGIN && _uiState.value.isAdmin) {
            loadCloudflareSfuAdminConfig()
        }
    }

    fun closeModal() {
        _uiState.update {
            it.copy(
                activeModal = LobbyModal.NONE,
                shouldFocusJoinName = false,
            )
        }
    }

    fun toggleCam() {
        val next = !_uiState.value.camOn
        _uiState.update { it.copy(camOn = next) }
        if (_uiState.value.joined) {
            viewModelScope.launch { networkClient.setCameraEnabled(next) }
        }
    }

    fun toggleMic() {
        val next = !_uiState.value.micOn
        _uiState.update { it.copy(micOn = next) }
        recorder.setLocalMuted(!next)
        if (_uiState.value.joined) {
            viewModelScope.launch { networkClient.setMicrophoneEnabled(next) }
        }
    }

    fun renameSelf(newName: String) {
        val clean = newName.trim().take(40)
        if (clean.isEmpty()) return
        updateDisplayName(clean)
        showToast(tr(_uiState.value.lang, "Nama diubah menjadi $clean", "Name updated to $clean"))
    }

    fun hostMutePeer(peerId: String) {
        val state = _uiState.value
        if (!state.joined || !(state.isLocalHost || state.isCreatorOfCurrentRoom)) return
        networkClient.sendHostMutePeer(peerId)
        val peerName = state.participants.firstOrNull { it.id == peerId }?.name ?: tr(state.lang, "peserta", "participant")
        showToast(tr(state.lang, "Meminta $peerName membisukan mikrofon.", "Requested $peerName to mute mic."))
    }

    fun hostDisableCamPeer(peerId: String) {
        val state = _uiState.value
        if (!state.joined || !(state.isLocalHost || state.isCreatorOfCurrentRoom)) return
        networkClient.sendHostDisableCamPeer(peerId)
        val peerName = state.participants.firstOrNull { it.id == peerId }?.name ?: tr(state.lang, "peserta", "participant")
        showToast(tr(state.lang, "Meminta $peerName mematikan kamera.", "Requested $peerName to turn off camera."))
    }

    fun onAppResumed() {
        if (_uiState.value.joined) {
            networkClient.ensureConnectedAndAudioHealthy()
        } else if (System.currentTimeMillis() - lastAlertCheckAtMs > 60_000L) {
            checkForUpdates(silent = true)
        }
    }

    fun switchCamera() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
        networkClient.switchCamera()
    }

    fun toggleHandRaised() {
        val next = !_uiState.value.handRaised
        _uiState.update { it.copy(handRaised = next) }
        if (_uiState.value.joined) {
            networkClient.sendHandRaised(next)
        }
    }

    fun toggleMirrorSelfView() {
        val next = !_uiState.value.mirrorSelfView
        _uiState.update { it.copy(mirrorSelfView = next) }
        viewModelScope.launch { storage.setMirrorSelfView(next) }
    }

    fun toggleBgMirror() {
        val next = !_uiState.value.bgMirror
        _uiState.update { it.copy(bgMirror = next) }
        viewModelScope.launch { storage.setBgMirror(next) }
    }

    fun openBgDialog() = _uiState.update { it.copy(bgDialogOpen = true) }
    fun closeBgDialog() = _uiState.update { it.copy(bgDialogOpen = false) }
    fun selectBgNone() = _uiState.update { it.copy(bgMode = VirtualBgMode.NONE, customBgUri = null) }
    fun selectBgBlur() = _uiState.update { it.copy(bgMode = VirtualBgMode.BLUR) }
    fun updateBlurAmount(value: Float) = _uiState.update { it.copy(blurAmount = value.coerceIn(4f, 28f)) }
    fun selectBgPreset(preset: VirtualBgPreset) = _uiState.update {
        it.copy(bgMode = VirtualBgMode.IMAGE, selectedBgPreset = preset, customBgUri = null)
    }

    fun addCustomBgUri(uri: Uri) {
        val str = uri.toString()
        _uiState.update { state ->
            state.copy(
                bgMode = VirtualBgMode.IMAGE,
                customBgUri = str,
                customBgUris = (listOf(str) + state.customBgUris).distinct().take(6),
            )
        }
    }

    fun openShareDialog() = _uiState.update { it.copy(shareDialogOpen = true) }
    fun closeShareDialog() = _uiState.update { it.copy(shareDialogOpen = false) }

    fun shareImage(uri: Uri, label: String) {
        val state = _uiState.value
        val hadDoc = state.sharedMedia?.serverDocId != null || state.sharedMedia?.documentUri != null
        val item = SharedMediaItem(
            senderId = state.localPeerId,
            senderName = state.displayName.ifBlank { tr(state.lang, "Anda", "You") },
            title = label,
            imageUri = uri.toString(),
            fileTypeLabel = "IMG",
        )
        _uiState.update {
            it.copy(
                sharedMedia = item,
                meetingSlides = emptyList(),
                currentSlideIndex = 0,
                isLoadingDocument = false,
                isUploadingDocument = false,
                shareDialogOpen = false,
                strokes = emptyList(),
                remoteDocument = if (it.remoteDocument?.senderId == it.localPeerId) null else it.remoteDocument,
                remoteSnapshot = if (it.remoteSnapshot?.senderId == it.localPeerId) null else it.remoteSnapshot,
            )
        }
        if (state.joined) {
            if (hadDoc) networkClient.sendDocumentClear()
            networkClient.updateLocalState(screenSharing = true)
            viewModelScope.launch {
                val dataUrl = DocumentRenderer.encodeImageUriToDataUrl(getApplication(), uri)
                if (dataUrl != null) {
                    networkClient.sendSnapshotShare(
                        id = item.id,
                        dataUrl = dataUrl,
                        title = label,
                    )
                    showToast(tr(state.lang, "Gambar dibagikan ke ruang rapat", "Image shared to meeting room"))
                } else {
                    showToast(
                        tr(
                            state.lang,
                            "Gambar dibuka lokal, namun gagal dikirim ke peserta lain.",
                            "Image opened locally, but failed to send to other participants.",
                        ),
                    )
                }
            }
        } else {
            showToast(tr(state.lang, "Gambar siap ditampilkan & dicoret-coret", "Image ready to display & annotate"))
        }
    }

    fun shareDocument(uri: Uri, displayName: String, fileType: String) {
        val app = getApplication<Application>()
        val state = _uiState.value
        val lang = state.lang
        if (state.openLocalDocuments.size >= MAX_OPEN_SHARED_DOCS) {
            _uiState.update { it.copy(shareDialogOpen = false) }
            showToast(
                tr(
                    lang,
                    "Maksimal $MAX_OPEN_SHARED_DOCS file terbuka bersamaan. Tutup salah satu file dari menu File.",
                    "Maximum $MAX_OPEN_SHARED_DOCS files open simultaneously. Close one from the File menu.",
                ),
            )
            return
        }
        val hadImage = state.sharedMedia?.imageUri != null
        _uiState.update {
            it.copy(
                shareDialogOpen = false,
                isLoadingDocument = true,
                isUploadingDocument = false,
                remoteSnapshot = if (it.remoteSnapshot?.senderId == it.localPeerId) null else it.remoteSnapshot,
            )
        }
        viewModelScope.launch {
            if (state.joined && hadImage) {
                networkClient.sendSnapshotClear()
            }
            val cached = DocumentRenderer.copyDocumentToCache(app, uri, displayName)
            if (cached == null) {
                _uiState.update { it.copy(isLoadingDocument = false) }
                showToast(
                    tr(
                        lang,
                        "Gagal membaca file \"$displayName\". Pastikan file tersedia offline di perangkat.",
                        "Unable to read \"$displayName\". Make sure the file is stored locally.",
                    ),
                )
                return@launch
            }
            if (cached.length() > 25L * 1024L * 1024L) {
                runCatching { cached.delete() }
                _uiState.update { it.copy(isLoadingDocument = false) }
                showToast(
                    tr(
                        lang,
                        "Ukuran file \"$displayName\" melebihi batas 25 MB.",
                        "File \"$displayName\" exceeds the 25 MB limit.",
                    ),
                )
                return@launch
            }

            val rawExt = displayName.substringAfterLast('.', fileType)
                .lowercase(Locale.ROOT)
                .ifBlank { fileType.lowercase(Locale.ROOT) }
            val normalizedFileType = if (rawExt == "htm" || rawExt == "xhtml") "html" else rawExt
            val extLabel = normalizedFileType.uppercase(Locale.ROOT).take(4).ifBlank { "DOC" }

            val item = SharedMediaItem(
                senderId = state.localPeerId,
                senderName = state.displayName.ifBlank { tr(lang, "Anda", "You") },
                title = displayName,
                documentUri = cached.absolutePath,
                fileTypeLabel = extLabel,
            )

            val slides = DocumentRenderer.loadPresentationSlides(
                context = app,
                documentPathOrUri = cached.absolutePath,
                title = displayName,
                fileTypeLabel = extLabel,
                lang = lang,
            )

            val openEntry = OpenSharedDocument(
                media = item,
                slides = slides,
                currentSlideIndex = 0,
            )

            _uiState.update { current ->
                val nextOpen = (current.openLocalDocuments + openEntry).takeLast(MAX_OPEN_SHARED_DOCS)
                current.copy(
                    sharedMedia = item,
                    openLocalDocuments = nextOpen,
                    meetingSlides = slides,
                    currentSlideIndex = 0,
                    isLoadingDocument = false,
                )
            }

            if (_uiState.value.joined) {
                networkClient.updateLocalState(screenSharing = true)
                _uiState.update { it.copy(isUploadingDocument = true) }
                val (aspectRatio, dataUrls) = DocumentRenderer.encodeSlidesToJpegDataUrls(slides)
                val uploadRes = networkClient.uploadDocumentToServer(
                    roomCode = _uiState.value.roomCode,
                    peerId = _uiState.value.localPeerId,
                    title = displayName,
                    fileType = normalizedFileType,
                    aspectRatio = aspectRatio,
                    pagesDataUrls = dataUrls,
                )
                uploadRes.onSuccess { doc ->
                    _uiState.update { current ->
                        val nextOpen = current.openLocalDocuments.map { entry ->
                            if (entry.media.id == item.id) {
                                entry.copy(
                                    media = entry.media.copy(serverDocId = doc.id),
                                    serverDoc = doc,
                                )
                            } else {
                                entry
                            }
                        }
                        val nextRemoteDocs = (current.remoteDocuments.filterNot { it.id == doc.id } + doc)
                            .takeLast(MAX_OPEN_SHARED_DOCS)
                        current.copy(
                            isUploadingDocument = false,
                            remoteDocument = doc,
                            remoteDocuments = nextRemoteDocs,
                            activeRemoteDocId = doc.id,
                            openLocalDocuments = nextOpen,
                            sharedMedia = if (current.sharedMedia?.id == item.id) {
                                current.sharedMedia.copy(serverDocId = doc.id)
                            } else {
                                current.sharedMedia
                            },
                        )
                    }
                    networkClient.sendDocumentSelect(doc.id)
                    showToast(
                        tr(
                            lang,
                            "Materi disinkronkan (${doc.pageCount} hal): $displayName",
                            "Presentation synced (${doc.pageCount} pages): $displayName",
                        ),
                    )
                }.onFailure { err ->
                    _uiState.update { it.copy(isUploadingDocument = false) }
                    showToast(
                        tr(
                            lang,
                            "Dibuka lokal (${slides.size} hal), gagal unggah: ${err.localizedMessage}",
                            "Opened locally (${slides.size} pages), upload failed: ${err.localizedMessage}",
                        ),
                    )
                }
            } else {
                showToast(
                    tr(
                        lang,
                        "Materi dibuka (${slides.size} halaman): $displayName",
                        "Document loaded (${slides.size} pages): $displayName",
                    ),
                )
            }
        }
    }

    fun selectSharedDocument(id: String) {
        val state = _uiState.value
        val localMatch = state.openLocalDocuments.firstOrNull { it.media.id == id || it.media.serverDocId == id }
        if (localMatch != null) {
            _uiState.update {
                it.copy(
                    sharedMedia = localMatch.media,
                    meetingSlides = localMatch.slides,
                    currentSlideIndex = localMatch.currentSlideIndex,
                    activeRemoteDocId = localMatch.media.serverDocId ?: it.activeRemoteDocId,
                    remoteDocument = localMatch.serverDoc ?: it.remoteDocument,
                )
            }
            val serverDocId = localMatch.media.serverDocId
            if (state.joined && !serverDocId.isNullOrBlank()) {
                networkClient.sendDocumentSelect(serverDocId)
                networkClient.sendDocumentPage(serverDocId, localMatch.currentSlideIndex)
            }
            return
        }
        val remoteMatch = state.remoteDocuments.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                activeRemoteDocId = remoteMatch.id,
                remoteDocument = remoteMatch,
            )
        }
        if (state.joined && state.canStopCurrentShare) {
            networkClient.sendDocumentSelect(remoteMatch.id)
        }
    }

    fun closeSharedDocument(id: String) {
        val state = _uiState.value
        val localMatch = state.openLocalDocuments.firstOrNull { it.media.id == id || it.media.serverDocId == id }
        if (localMatch != null) {
            val remaining = state.openLocalDocuments.filterNot { it.media.id == localMatch.media.id }
            val closingServerDocId = localMatch.media.serverDocId
            val nextActive = if (state.sharedMedia?.id == localMatch.media.id) remaining.lastOrNull() else {
                remaining.firstOrNull { it.media.id == state.sharedMedia?.id } ?: remaining.lastOrNull()
            }
            val nextRemoteDocs = if (!closingServerDocId.isNullOrBlank()) {
                state.remoteDocuments.filterNot { it.id == closingServerDocId }
            } else {
                state.remoteDocuments
            }
            _uiState.update { current ->
                current.copy(
                    openLocalDocuments = remaining,
                    sharedMedia = nextActive?.media,
                    meetingSlides = nextActive?.slides.orEmpty(),
                    currentSlideIndex = nextActive?.currentSlideIndex ?: 0,
                    remoteDocuments = nextRemoteDocs,
                    activeRemoteDocId = nextActive?.media?.serverDocId ?: nextRemoteDocs.lastOrNull()?.id,
                    remoteDocument = nextActive?.serverDoc ?: nextRemoteDocs.lastOrNull(),
                    annotateOpen = if (nextActive == null && nextRemoteDocs.isEmpty()) false else current.annotateOpen,
                )
            }
            if (state.joined) {
                if (!closingServerDocId.isNullOrBlank()) {
                    networkClient.sendDocumentClear(closingServerDocId)
                }
                val nextServerDocId = nextActive?.media?.serverDocId
                if (!nextServerDocId.isNullOrBlank()) {
                    networkClient.sendDocumentSelect(nextServerDocId)
                } else if (remaining.isEmpty()) {
                    networkClient.updateLocalState(screenSharing = false)
                }
            }
            return
        }

        if (!state.canStopCurrentShare) return
        val remoteMatch = state.remoteDocuments.firstOrNull { it.id == id } ?: return
        val remainingRemote = state.remoteDocuments.filterNot { it.id == id }
        val nextRemote = if (state.activeRemoteDocId == id) remainingRemote.lastOrNull() else state.remoteDocument
        _uiState.update {
            it.copy(
                remoteDocuments = remainingRemote,
                activeRemoteDocId = nextRemote?.id,
                remoteDocument = nextRemote,
            )
        }
        if (state.joined) {
            networkClient.sendDocumentClear(remoteMatch.id)
            if (nextRemote != null) {
                networkClient.sendDocumentSelect(nextRemote.id)
            }
        }
    }

    fun nextSlide() {
        val state = _uiState.value
        if (state.meetingSlides.isNotEmpty()) {
            val next = (state.currentSlideIndex + 1).coerceAtMost(state.meetingSlides.lastIndex)
            val activeMediaId = state.sharedMedia?.id
            _uiState.update { current ->
                current.copy(
                    currentSlideIndex = next,
                    openLocalDocuments = current.openLocalDocuments.map { entry ->
                        if (entry.media.id == activeMediaId) entry.copy(currentSlideIndex = next) else entry
                    },
                )
            }
            val serverDocId = state.sharedMedia?.serverDocId
            if (state.joined && !serverDocId.isNullOrBlank()) {
                networkClient.sendDocumentPage(serverDocId, next)
            }
            return
        }
        val remoteDoc = state.remoteDocument
        if (remoteDoc != null && state.canStopCurrentShare) {
            val next = (remoteDoc.currentPage + 1).coerceAtMost((remoteDoc.pageCount - 1).coerceAtLeast(0))
            if (next != remoteDoc.currentPage) {
                _uiState.update { current ->
                    current.copy(
                        remoteDocument = remoteDoc.copy(currentPage = next),
                        remoteDocuments = current.remoteDocuments.map { if (it.id == remoteDoc.id) it.copy(currentPage = next) else it },
                    )
                }
                if (state.joined) networkClient.sendDocumentPage(remoteDoc.id, next)
            }
        }
    }

    fun prevSlide() {
        val state = _uiState.value
        if (state.meetingSlides.isNotEmpty()) {
            val prev = (state.currentSlideIndex - 1).coerceAtLeast(0)
            val activeMediaId = state.sharedMedia?.id
            _uiState.update { current ->
                current.copy(
                    currentSlideIndex = prev,
                    openLocalDocuments = current.openLocalDocuments.map { entry ->
                        if (entry.media.id == activeMediaId) entry.copy(currentSlideIndex = prev) else entry
                    },
                )
            }
            val serverDocId = state.sharedMedia?.serverDocId
            if (state.joined && !serverDocId.isNullOrBlank()) {
                networkClient.sendDocumentPage(serverDocId, prev)
            }
            return
        }
        val remoteDoc = state.remoteDocument
        if (remoteDoc != null && state.canStopCurrentShare) {
            val prev = (remoteDoc.currentPage - 1).coerceAtLeast(0)
            if (prev != remoteDoc.currentPage) {
                _uiState.update { current ->
                    current.copy(
                        remoteDocument = remoteDoc.copy(currentPage = prev),
                        remoteDocuments = current.remoteDocuments.map { if (it.id == remoteDoc.id) it.copy(currentPage = prev) else it },
                    )
                }
                if (state.joined) networkClient.sendDocumentPage(remoteDoc.id, prev)
            }
        }
    }

    fun buildRemoteDocumentPageUrl(doc: RemoteDocumentState): String =
        networkClient.buildDocumentPageUrl(
            roomCode = _uiState.value.roomCode,
            docId = doc.id,
            pageIndex = doc.currentPage,
            peerId = _uiState.value.localPeerId,
        )

    fun stopSharing() {
        val state = _uiState.value
        if (!state.canStopCurrentShare) return
        val hadImage = state.sharedMedia?.imageUri != null || state.remoteSnapshot != null
        val hadDoc = state.sharedMedia?.serverDocId != null ||
            state.sharedMedia?.documentUri != null ||
            state.openLocalDocuments.isNotEmpty() ||
            state.remoteDocument != null ||
            state.remoteDocuments.isNotEmpty()
        val clearAllRemote = state.isLocalHost || state.isCreatorOfCurrentRoom
        _uiState.update {
            it.copy(
                sharedMedia = null,
                openLocalDocuments = emptyList(),
                meetingSlides = emptyList(),
                currentSlideIndex = 0,
                isLoadingDocument = false,
                isUploadingDocument = false,
                annotateOpen = false,
                strokes = emptyList(),
                remoteDocument = if (clearAllRemote || it.remoteDocument?.senderId == it.localPeerId) null else it.remoteDocument,
                remoteDocuments = if (clearAllRemote) emptyList() else it.remoteDocuments.filterNot { d -> d.senderId == it.localPeerId },
                activeRemoteDocId = if (clearAllRemote) null else it.activeRemoteDocId,
                remoteSnapshot = if (clearAllRemote || it.remoteSnapshot?.senderId == it.localPeerId) null else it.remoteSnapshot,
            )
        }
        if (state.joined) {
            if (hadImage) networkClient.sendSnapshotClear()
            if (hadDoc) networkClient.sendDocumentClear()
            networkClient.updateLocalState(screenSharing = false)
        }
    }

    fun reconnectToServer() {
        _uiState.update {
            it.copy(
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ulang ke server...", "Reconnecting to server..."),
            )
        }
        connectCurrentRoomToServer()
    }

    private fun connectCurrentRoomToServer() {
        serverConnectJob?.cancel()
        _uiState.update {
            if (!it.joined) it
            else it.copy(
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ke server...", "Connecting to server..."),
            )
        }
        serverConnectJob = viewModelScope.launch {
            val state = _uiState.value
            if (!state.joined) return@launch
            val idToken = runCatching {
                withTimeoutOrNull(2_500L) {
                    firebaseAuth.currentUser?.getIdToken(false)?.await()?.token
                }
            }.getOrNull()
            if (domainTransitionCache == null) {
                domainTransitionCache = runCatching {
                    withTimeoutOrNull(2_000L) { firestore.getDomainTransitionHost() }
                }.getOrNull()
            }
            val latest = _uiState.value
            if (!latest.joined) return@launch
            networkClient.connectToRoom(
                serverUrl = DEFAULT_SERVER_URL,
                domainTransitionHost = domainTransitionCache,
                roomCode = latest.roomCode,
                displayName = latest.displayName.trim().ifEmpty { tr(latest.lang, "Peserta", "Participant") },
                localPeerId = latest.localPeerId,
                password = latest.roomPassword,
                firebaseIdToken = idToken,
                firestore = firestore,
                camOn = latest.camOn,
                micOn = latest.micOn,
                screenSharing = latest.sharedMedia != null,
                handRaised = latest.handRaised,
                isCreator = latest.meetings.any {
                    it.roomCode == latest.roomCode &&
                        (firebaseAuth.currentUser?.uid?.isNotBlank() == true) &&
                        it.ownerId == firebaseAuth.currentUser?.uid
                },
                userUid = firebaseAuth.currentUser?.uid.orEmpty(),
            )
        }
    }

    fun startNewMeeting(suffixOverride: String? = null) {
        val state = _uiState.value
        val cleanCode = combineRoomWithPrefix(suffixOverride ?: state.newRoomSuffix)
            .ifEmpty { generateRoomCode() }
        val cleanName = state.displayName.trim()
        if (cleanName.isEmpty()) return
        val title = state.meetingTitle.trim().ifEmpty { "${tr(state.lang, "Rapat", "Meeting")} $cleanCode" }
        val user = firebaseAuth.currentUser
        val record = MeetingRecord(
            ownerId = user?.uid.orEmpty(),
            roomCode = cleanCode,
            title = title,
            status = MeetingStatus.ACTIVE,
            participantCount = 1,
            hasPassword = state.roomPassword.isNotBlank(),
            passcode = state.roomPassword.trim(),
        )
        val nextMeetings = (listOf(record) + state.meetings.filterNot { it.roomCode == cleanCode }).take(30)
        _uiState.update {
            it.copy(
                activeMeetingId = record.id,
                roomCode = cleanCode,
                meetingTitle = title,
                scheduledAt = null,
                scheduledEndAt = null,
                joined = true,
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ke server...", "Connecting to server..."),
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
                meetings = nextMeetings,
            )
        }
        MeetingAudioService.start(getApplication(), cleanCode)
        connectCurrentRoomToServer()
        viewModelScope.launch {
            storage.saveMeetings(nextMeetings)
            if (user?.isEmailVerified == true) {
                firestore.upsertMeeting(record)
                startNotesListener(record.id, cleanCode)
            }
        }
    }

    fun handleIncomingInviteUri(uri: Uri?) {
        val parsed = parseIncomingInviteUri(uri) ?: return
        viewModelScope.launch {
            initialPrefsReady.await()
            if (_uiState.value.displayName.isBlank() && firebaseAuth.currentUser == null) {
                silentSignInJob?.let { job ->
                    withTimeoutOrNull(1200L) { job.join() }
                }
            }
            val currentState = _uiState.value
            if (currentState.joined) {
                if (currentState.roomCode == parsed.roomCode) {
                    showToast(
                        tr(
                            currentState.lang,
                            "Anda sudah berada di ruang ${parsed.roomCode}.",
                            "You are already in room ${parsed.roomCode}.",
                        ),
                    )
                    return@launch
                }
                leaveRoom(endForAll = false)
            }
            val refreshed = _uiState.value
            val resolvedName = refreshed.displayName.trim()
                .ifBlank { firebaseAuth.currentUser?.displayName?.trim().orEmpty() }
                .ifBlank { refreshed.currentUser?.displayName?.trim().orEmpty() }
            if (resolvedName.isNotBlank() && refreshed.displayName != resolvedName) {
                _uiState.update { it.copy(displayName = resolvedName) }
            }
            if (resolvedName.isNotBlank()) {
                joinMeetingFromInvite(parsed)
            } else {
                _uiState.update { state ->
                    state.copy(
                        roomCode = parsed.roomCode,
                        joinSuffix = extractRoomSuffix(parsed.roomCode),
                        pendingInviteRoomCode = parsed.roomCode,
                        roomPassword = parsed.password,
                        meetingTitle = parsed.title ?: "",
                        scheduledAt = parsed.scheduledAt,
                        scheduledEndAt = parsed.scheduledEndAt,
                        activeModal = LobbyModal.JOIN,
                        shouldFocusJoinName = true,
                    )
                }
            }
        }
    }

    private fun joinMeetingFromInvite(invite: DeepLinkInviteData) {
        val state = _uiState.value
        val existing = state.meetings.firstOrNull { it.roomCode == invite.roomCode }
        val resolvedTitle = invite.title
            ?: existing?.title?.takeIf { it.isNotBlank() }
            ?: "${tr(state.lang, "Rapat", "Meeting")} ${invite.roomCode}"
        val resolvedSched = invite.scheduledAt ?: existing?.scheduledAt
        val resolvedSchedEnd = invite.scheduledEndAt ?: existing?.scheduledEndAt
        _uiState.update {
            it.copy(
                activeMeetingId = existing?.id,
                roomCode = invite.roomCode,
                joinSuffix = extractRoomSuffix(invite.roomCode),
                pendingInviteRoomCode = null,
                shouldFocusJoinName = false,
                meetingTitle = resolvedTitle,
                roomPassword = invite.password,
                scheduledAt = resolvedSched,
                scheduledEndAt = resolvedSchedEnd,
                joined = true,
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ke server...", "Connecting to server..."),
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
            )
        }
        MeetingAudioService.start(getApplication(), invite.roomCode)
        connectCurrentRoomToServer()
        viewModelScope.launch {
            val remoteRecord = if (firebaseAuth.currentUser?.isEmailVerified == true) {
                firestore.findMeetingByRoomCode(invite.roomCode)
            } else {
                null
            }
            val resolvedRecord = remoteRecord ?: existing
            if (resolvedRecord != null) {
                _uiState.update { current ->
                    if (current.roomCode != invite.roomCode) current
                    else current.copy(
                        activeMeetingId = resolvedRecord.id,
                        meetingTitle = invite.title ?: resolvedRecord.title.ifBlank { current.meetingTitle },
                        scheduledAt = invite.scheduledAt ?: resolvedRecord.scheduledAt,
                        scheduledEndAt = invite.scheduledEndAt ?: resolvedRecord.scheduledEndAt,
                    )
                }
                startNotesListener(resolvedRecord.id, invite.roomCode)
            }
        }
    }

    fun joinMeetingBySuffix(suffix: String) {
        val state = _uiState.value
        val cleanSuffix = extractRoomSuffix(suffix)
        val pendingInviteCode = state.pendingInviteRoomCode
        val cleanCode = if (!pendingInviteCode.isNullOrBlank() &&
            extractRoomSuffix(pendingInviteCode) == cleanSuffix
        ) {
            pendingInviteCode
        } else {
            combineRoomWithPrefix(cleanSuffix)
        }
        if (cleanCode.length < 3) return
        val existing = state.meetings.firstOrNull { it.roomCode == cleanCode }
        val title = state.meetingTitle.trim().ifBlank {
            existing?.title ?: "${tr(state.lang, "Rapat", "Meeting")} $cleanCode"
        }
        val scheduledAt = state.scheduledAt ?: existing?.scheduledAt
        val scheduledEndAt = state.scheduledEndAt ?: existing?.scheduledEndAt
        _uiState.update {
            it.copy(
                activeMeetingId = existing?.id,
                roomCode = cleanCode,
                pendingInviteRoomCode = null,
                shouldFocusJoinName = false,
                meetingTitle = title,
                scheduledAt = scheduledAt,
                scheduledEndAt = scheduledEndAt,
                joined = true,
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ke server...", "Connecting to server..."),
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
            )
        }
        MeetingAudioService.start(getApplication(), cleanCode)
        connectCurrentRoomToServer()
        viewModelScope.launch {
            val remoteRecord = if (firebaseAuth.currentUser?.isEmailVerified == true) {
                firestore.findMeetingByRoomCode(cleanCode)
            } else {
                null
            }
            val resolvedRecord = remoteRecord ?: existing
            if (resolvedRecord != null) {
                _uiState.update { current ->
                    if (current.roomCode != cleanCode) current
                    else current.copy(
                        activeMeetingId = resolvedRecord.id,
                        meetingTitle = current.meetingTitle.ifBlank { resolvedRecord.title },
                        scheduledAt = current.scheduledAt ?: resolvedRecord.scheduledAt,
                        scheduledEndAt = current.scheduledEndAt ?: resolvedRecord.scheduledEndAt,
                    )
                }
                startNotesListener(resolvedRecord.id, cleanCode)
            }
        }
    }

    fun joinSavedMeeting(meeting: MeetingRecord) {
        val state = _uiState.value
        val user = firebaseAuth.currentUser
        val activeRecord = if (meeting.status == MeetingStatus.ENDED) {
            MeetingRecord(
                ownerId = user?.uid.orEmpty(),
                roomCode = meeting.roomCode,
                title = meeting.title,
                status = MeetingStatus.ACTIVE,
                participantCount = 1,
                hasPassword = meeting.hasPassword,
                passcode = meeting.passcode,
            )
        } else {
            meeting.copy(status = MeetingStatus.ACTIVE, updatedAt = System.currentTimeMillis())
        }
        val updated = if (meeting.status == MeetingStatus.ENDED) {
            (listOf(activeRecord) + state.meetings).take(30)
        } else {
            state.meetings.map { if (it.id == meeting.id) activeRecord else it }
        }
        _uiState.update {
            it.copy(
                activeMeetingId = activeRecord.id,
                roomCode = activeRecord.roomCode,
                meetingTitle = activeRecord.title,
                roomPassword = activeRecord.passcode,
                scheduledAt = activeRecord.scheduledAt,
                scheduledEndAt = activeRecord.scheduledEndAt,
                joined = true,
                connectionMode = ServerConnectionMode.CONNECTING,
                connectionDetail = tr(it.lang, "Menghubungkan ke server...", "Connecting to server..."),
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
                meetings = updated,
            )
        }
        MeetingAudioService.start(getApplication(), activeRecord.roomCode)
        connectCurrentRoomToServer()
        viewModelScope.launch {
            storage.saveMeetings(updated)
            if (user?.isEmailVerified == true) {
                firestore.upsertMeeting(activeRecord)
                startNotesListener(activeRecord.id, activeRecord.roomCode)
            }
        }
    }

    fun scheduleMeeting(
        title: String,
        suffix: String,
        password: String,
        scheduledAt: Long,
        scheduledEndAt: Long?,
    ): MeetingRecord {
        val state = _uiState.value
        val user = firebaseAuth.currentUser
        val cleanCode = combineRoomWithPrefix(suffix).ifEmpty { generateRoomCode() }
        val cleanTitle = title.trim().ifEmpty { "${tr(state.lang, "Rapat", "Meeting")} $cleanCode" }.take(80)
        val cleanPassword = password.trim().take(64)
        val record = MeetingRecord(
            ownerId = user?.uid.orEmpty(),
            roomCode = cleanCode,
            title = cleanTitle,
            status = MeetingStatus.SCHEDULED,
            participantCount = 1,
            scheduledAt = scheduledAt,
            scheduledEndAt = scheduledEndAt,
            hasPassword = cleanPassword.isNotEmpty(),
            passcode = cleanPassword,
        )
        val nextMeetings = (listOf(record) + state.meetings).take(30)
        _uiState.update {
            it.copy(
                meetings = nextMeetings,
                roomCode = cleanCode,
                meetingTitle = cleanTitle,
                roomPassword = cleanPassword,
            )
        }
        viewModelScope.launch {
            storage.saveMeetings(nextMeetings)
            if (user?.isEmailVerified == true) {
                firestore.upsertMeeting(record)
            }
        }
        return record
    }

    fun deleteMeeting(meetingId: String) {
        val next = _uiState.value.meetings.filterNot { it.id == meetingId }
        _uiState.update { it.copy(meetings = next) }
        viewModelScope.launch {
            storage.saveMeetings(next)
            if (firebaseAuth.currentUser?.isEmailVerified == true) {
                firestore.deleteMeeting(meetingId)
            }
        }
    }

    fun leaveRoom(endForAll: Boolean = false) {
        val state = _uiState.value
        serverConnectJob?.cancel()
        serverConnectJob = null
        if (endForAll) {
            networkClient.sendEndRoomForAll()
        }
        MeetingAudioService.stop(getApplication())
        networkClient.disconnect()
        notesSyncJob?.cancel()
        notesSyncJob = null
        if (state.isRecording) {
            stopRecordingInternal(autoStopped = false)
        }
        val activeId = state.activeMeetingId
        val nextMeetings = if (endForAll) {
            state.meetings.map {
                if ((activeId != null && it.id == activeId) || it.roomCode == state.roomCode) {
                    it.copy(status = MeetingStatus.ENDED, updatedAt = System.currentTimeMillis())
                } else {
                    it
                }
            }
        } else {
            state.meetings
        }
        _uiState.update {
            it.copy(
                joined = false,
                activeMeetingId = null,
                endDialogOpen = false,
                infoPopoverOpen = false,
                sideTab = SidePanelTab.NONE,
                annotateOpen = false,
                sharedMedia = null,
                openLocalDocuments = emptyList(),
                meetingSlides = emptyList(),
                currentSlideIndex = 0,
                isLoadingDocument = false,
                isUploadingDocument = false,
                remoteDocument = null,
                remoteDocuments = emptyList(),
                activeRemoteDocId = null,
                remoteSnapshot = null,
                remoteScreenRelay = null,
                hostPeerId = null,
                hasRemotePassword = false,
                ttsBanner = null,
                strokes = emptyList(),
                handRaised = false,
                pinnedPeerId = null,
                meetings = nextMeetings,
            )
        }
        if (endForAll) {
            viewModelScope.launch {
                storage.saveMeetings(nextMeetings)
                if (activeId != null && firebaseAuth.currentUser?.isEmailVerified == true) {
                    firestore.endMeeting(activeId)
                }
            }
        }
    }

    fun openEndDialog() = _uiState.update { it.copy(endDialogOpen = true) }
    fun closeEndDialog() = _uiState.update { it.copy(endDialogOpen = false) }
    fun toggleInfoPopover() = _uiState.update { it.copy(infoPopoverOpen = !it.infoPopoverOpen) }
    fun closeInfoPopover() = _uiState.update { it.copy(infoPopoverOpen = false) }

    fun toggleSideTab(tab: SidePanelTab) {
        _uiState.update { it.copy(sideTab = if (it.sideTab == tab) SidePanelTab.NONE else tab) }
    }

    fun selectSideTab(tab: SidePanelTab) {
        _uiState.update { it.copy(sideTab = tab) }
    }

    fun toggleSpeakerMode() = _uiState.update { it.copy(speakerMode = !it.speakerMode) }
    fun togglePin(peerId: String) = _uiState.update {
        it.copy(pinnedPeerId = if (it.pinnedPeerId == peerId) null else peerId)
    }

    fun togglePresentationLayout() {
        val next = if (_uiState.value.presentationLayout == PresentationLayoutMode.TOP_BOTTOM) {
            PresentationLayoutMode.SIDE_BY_SIDE
        } else {
            PresentationLayoutMode.TOP_BOTTOM
        }
        _uiState.update { it.copy(presentationLayout = next) }
        if (_uiState.value.joined) {
            networkClient.sendPresentationLayout(next)
        }
    }

    fun toggleTtsEnabled() {
        val next = !_uiState.value.ttsEnabled
        _uiState.update { it.copy(ttsEnabled = next) }
        if (next && textToSpeech == null) {
            textToSpeech = TextToSpeech(getApplication()) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    val loc = if (_uiState.value.lang == AppLang.EN) Locale.US else Locale.forLanguageTag("id-ID")
                    runCatching { textToSpeech?.language = loc }
                }
            }
        }
        showToast(
            if (next) {
                tr(_uiState.value.lang, "Suara TTS obrolan aktif", "Chat TTS voice enabled")
            } else {
                tr(_uiState.value.lang, "Suara TTS obrolan nonaktif", "Chat TTS voice disabled")
            },
        )
    }

    private fun speakWithLocalTts(senderName: String, text: String) {
        if (!ttsReady) return
        val clean = text.trim().take(240)
        if (clean.isEmpty()) return
        runCatching {
            textToSpeech?.speak(clean, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
        }
        showTtsBanner(senderName, clean)
    }

    private fun showTtsBanner(senderName: String, text: String) {
        ttsBannerJob?.cancel()
        _uiState.update { it.copy(ttsBanner = TtsNotice(senderName = senderName, text = text)) }
        ttsBannerJob = viewModelScope.launch {
            delay(4000L)
            _uiState.update { it.copy(ttsBanner = null) }
        }
    }

    fun toggleAnnotateOpen() = _uiState.update { it.copy(annotateOpen = !it.annotateOpen) }
    fun selectAnnotateTool(tool: AnnotationTool) = _uiState.update { it.copy(annotateTool = tool) }
    fun selectAnnotateColor(colorHex: Long) = _uiState.update {
        it.copy(
            annotateColorHex = colorHex,
            annotateTool = if (it.annotateTool == AnnotationTool.ERASER) AnnotationTool.PEN else it.annotateTool,
        )
    }

    fun addStroke(stroke: AnnotationStroke) {
        val scoped = stroke.copy(scopeKey = _uiState.value.activeAnnotationScopeKey)
        _uiState.update { it.copy(strokes = it.strokes + scoped) }
        if (_uiState.value.joined) {
            networkClient.sendAnnotationStroke(scoped)
        }
    }

    fun removeStrokeById(id: String) {
        _uiState.update { it.copy(strokes = it.strokes.filterNot { s -> s.id == id }) }
        if (_uiState.value.joined) {
            networkClient.sendRemoveStroke(id)
        }
    }

    fun undoLastStroke() {
        val state = _uiState.value
        val activeScope = state.activeAnnotationScopeKey
        val target = state.strokes.lastOrNull { it.scopeKey == activeScope || it.scopeKey == "shared" }
            ?: return
        _uiState.update { current ->
            current.copy(strokes = current.strokes.filterNot { it.id == target.id })
        }
        if (state.joined) {
            networkClient.sendRemoveStroke(target.id)
        }
    }

    fun clearStrokes() {
        val scope = _uiState.value.activeAnnotationScopeKey
        _uiState.update { it.copy(strokes = it.strokes.filterNot { s -> s.scopeKey == scope }) }
        if (_uiState.value.joined) {
            networkClient.sendClearStrokes(scope)
        }
    }

    fun sendChatMessage(text: String, hasTts: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val msg = ChatMessage(
            senderId = state.localPeerId,
            senderName = state.displayName.ifBlank { tr(state.lang, "Anda", "You") },
            text = clean,
            hasTts = hasTts,
        )
        _uiState.update { it.copy(messages = it.messages + msg) }
        if (state.joined) {
            networkClient.sendChat(msg)
        }
        if (hasTts && state.ttsEnabled) {
            speakWithLocalTts(msg.senderName, msg.text)
        }
    }

    fun addNote(content: String) {
        val clean = content.trim().take(1000)
        if (clean.isEmpty()) return
        val state = _uiState.value
        val user = firebaseAuth.currentUser
        val note = MeetingNote(
            roomCode = state.roomCode,
            authorId = user?.uid ?: state.localPeerId,
            authorName = state.displayName.ifBlank { tr(state.lang, "Anda", "You") },
            content = clean,
        )
        val next = state.notes + note
        _uiState.update { it.copy(notes = next) }
        viewModelScope.launch {
            storage.saveNotes(next)
            val meetingId = state.activeMeetingId
            if (meetingId != null && user?.isEmailVerified == true) {
                firestore.addNote(meetingId, note)
            }
        }
    }

    fun deleteNote(noteId: String) {
        val state = _uiState.value
        val next = state.notes.filterNot { it.id == noteId }
        _uiState.update { it.copy(notes = next) }
        viewModelScope.launch {
            storage.saveNotes(next)
            val meetingId = state.activeMeetingId
            if (meetingId != null && firebaseAuth.currentUser?.isEmailVerified == true) {
                firestore.deleteNote(meetingId, noteId)
            }
        }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            stopRecordingInternal(autoStopped = false)
        } else {
            startRecordingInternal()
        }
    }

    private fun startRecordingInternal() {
        AudioCuePlayer.playCue(getApplication(), R.raw.start_recording_ziiyou)
        if (_uiState.value.joined) networkClient.sendRecordingNotice(started = true)
        val audioCaptured = recorder.startRecording(
            roomCode = _uiState.value.roomCode,
            startMuted = !_uiState.value.micOn,
        )
        _uiState.update { it.copy(isRecording = true, recordingElapsedSec = 0) }
        if (!audioCaptured) {
            showToast(
                tr(
                    _uiState.value.lang,
                    "Merekam sesi (aktifkan izin Mikrofon agar audio ikut tersimpan).",
                    "Recording session (grant Mic permission to capture audio).",
                ),
            )
        }
        recordTimerJob?.cancel()
        recordTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val next = _uiState.value.recordingElapsedSec + 1
                if (next >= 30 * 60) {
                    stopRecordingInternal(autoStopped = true)
                    break
                } else {
                    _uiState.update { it.copy(recordingElapsedSec = next) }
                }
            }
        }
    }

    private fun stopRecordingInternal(autoStopped: Boolean) {
        recordTimerJob?.cancel()
        recordTimerJob = null
        AudioCuePlayer.playCue(getApplication(), R.raw.stop_recording_ziiyou)
        if (_uiState.value.joined) networkClient.sendRecordingNotice(started = false)
        val state = _uiState.value
        val elapsed = state.recordingElapsedSec.coerceAtLeast(1)
        val savedFile = recorder.stopRecording(
            roomCode = state.roomCode,
            meetingTitle = state.meetingTitle,
            durationSec = elapsed,
            notes = state.activeRoomNotes,
        )
        val clip = RecordedClip(
            roomCode = state.roomCode,
            filename = savedFile.name,
            localFilePath = savedFile.absolutePath,
            durationSec = elapsed,
            sizeBytes = savedFile.length().coerceAtLeast(128L),
            autoStopped = autoStopped,
        )
        val nextRecordings = (listOf(clip) + state.recordings).take(25)
        val notice = if (autoStopped) {
            tr(
                state.lang,
                "Rekaman dihentikan otomatis setelah 30 menit. Tersimpan 24 jam.",
                "Recording stopped automatically after 30 minutes. Kept for 24 hours.",
            )
        } else {
            null
        }
        _uiState.update {
            it.copy(
                isRecording = false,
                recordingElapsedSec = 0,
                recordings = nextRecordings,
                autoStoppedNotice = notice ?: it.autoStoppedNotice,
            )
        }
        viewModelScope.launch { storage.saveRecordings(nextRecordings) }
        showToast(
            tr(
                state.lang,
                "Rekaman tersimpan! Buka menu Rekaman untuk mengunduh.",
                "Recording saved! Open Recordings to download.",
            ),
        )
    }

    fun downloadRecording(context: Context, clip: RecordedClip) {
        val state = _uiState.value
        viewModelScope.launch {
            val result = MeetingRecorder.saveRecordingToDownloads(
                context = context,
                clip = clip,
                notes = state.notes.filter { it.roomCode == clip.roomCode },
                lang = state.lang,
            )
            result.onSuccess { destPath ->
                showToast(
                    tr(
                        state.lang,
                        "Berhasil diunduh ke $destPath",
                        "Downloaded to $destPath",
                    ),
                )
            }.onFailure { err ->
                showToast(
                    tr(
                        state.lang,
                        "Gagal mengunduh: ${err.localizedMessage ?: "Coba Bagikan file"}",
                        "Download failed: ${err.localizedMessage ?: "Try Share instead"}",
                    ),
                )
            }
        }
    }

    fun shareRecording(context: Context, clip: RecordedClip) {
        val state = _uiState.value
        MeetingRecorder.shareRecordingFile(
            context = context,
            clip = clip,
            notes = state.notes.filter { it.roomCode == clip.roomCode },
            lang = state.lang,
        ).onFailure {
            showToast(tr(state.lang, "Tidak dapat membagikan file rekaman.", "Unable to share recording file."))
        }
    }

    fun openRecording(context: Context, clip: RecordedClip) {
        val state = _uiState.value
        MeetingRecorder.openRecordingFile(
            context = context,
            clip = clip,
            notes = state.notes.filter { it.roomCode == clip.roomCode },
            lang = state.lang,
        ).onFailure {
            showToast(
                tr(
                    state.lang,
                    "Tidak ada aplikasi pemutar; gunakan tombol Unduh atau Bagikan.",
                    "No player app found; use Download or Share.",
                ),
            )
        }
    }

    fun deleteRecording(id: String) {
        val removed = _uiState.value.recordings.firstOrNull { it.id == id }
        if (removed?.localFilePath?.isNotBlank() == true) {
            runCatching { java.io.File(removed.localFilePath).delete() }
        }
        val next = _uiState.value.recordings.filterNot { it.id == id }
        _uiState.update { it.copy(recordings = next) }
        viewModelScope.launch { storage.saveRecordings(next) }
    }

    fun toggleRecordingWatermark(id: String) {
        val next = _uiState.value.recordings.map {
            if (it.id == id) it.copy(includeWatermark = !it.includeWatermark) else it
        }
        _uiState.update { it.copy(recordings = next) }
        viewModelScope.launch { storage.saveRecordings(next) }
    }

    fun clearAutoStoppedNotice() = _uiState.update { it.copy(autoStoppedNotice = null) }

    fun dismissUpdatePopup() = _uiState.update { it.copy(updatePopupDismissed = true) }

    fun dismissAnnouncement() = _uiState.update { it.copy(announcementDismissed = true) }

    fun setNotificationsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(notificationsEnabled = enabled) }
        val appContext = getApplication<Application>()
        if (enabled) {
            UpdateCheckJobService.schedule(appContext)
        } else {
            UpdateCheckJobService.cancel(appContext)
        }
        viewModelScope.launch {
            storage.setNotificationsEnabled(enabled)
            if (enabled) {
                maybeDispatchAlertNotifications(
                    updateInfo = _uiState.value.updateInfo,
                    announcement = _uiState.value.announcement,
                )
            }
        }
        val lang = _uiState.value.lang
        showToast(
            if (enabled) {
                tr(lang, "Notifikasi update & pengumuman diaktifkan.", "Update & announcement notifications enabled.")
            } else {
                tr(lang, "Notifikasi update & pengumuman dimatikan.", "Update & announcement notifications turned off.")
            },
        )
    }

    fun onNotificationPermissionGranted() {
        val appContext = getApplication<Application>()
        AppAlertNotifier.ensureChannel(appContext, _uiState.value.lang)
        if (_uiState.value.notificationsEnabled) {
            UpdateCheckJobService.schedule(appContext)
        }
        viewModelScope.launch {
            maybeDispatchAlertNotifications(
                updateInfo = _uiState.value.updateInfo,
                announcement = _uiState.value.announcement,
            )
        }
        showToast(
            tr(
                _uiState.value.lang,
                "Izin notifikasi aktif — info update & pengumuman akan diberitahukan.",
                "Notification permission granted — updates & announcements will be notified.",
            ),
        )
    }

    fun openAnnouncementLink(context: Context) {
        val url = _uiState.value.announcement?.buttonUrl.orEmpty().trim()
        val lang = _uiState.value.lang
        if (url.isBlank()) return
        if (!UpdateChecker.openUpdateUrl(context, url)) {
            showToast(
                tr(
                    lang,
                    "Tautan pengumuman tidak valid.",
                    "Announcement link is invalid.",
                ),
            )
        }
    }

    fun saveAnnouncementConfig(
        enabled: Boolean,
        title: String,
        message: String,
        buttonUrl: String,
        buttonText: String,
    ) {
        val current = _uiState.value
        if (!current.isAdmin || current.isSavingAnnouncement) return
        val lang = current.lang
        val cleanUrl = buttonUrl.trim()
        if (cleanUrl.isNotEmpty() &&
            !cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            showToast(
                tr(
                    lang,
                    "Link tombol pengumuman harus diawali https:// atau http://",
                    "Announcement button link must start with https:// or http://",
                ),
            )
            return
        }
        if (enabled && title.isBlank() && message.isBlank()) {
            showToast(
                tr(
                    lang,
                    "Isi judul atau pesan pengumuman terlebih dahulu.",
                    "Please enter an announcement title or message first.",
                ),
            )
            return
        }
        _uiState.update { it.copy(isSavingAnnouncement = true) }
        viewModelScope.launch {
            val result = firestore.saveSiteAnnouncement(
                enabled = enabled,
                title = title,
                message = message,
                buttonUrl = cleanUrl,
                buttonText = buttonText,
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isSavingAnnouncement = false,
                        announcementDismissed = false,
                    )
                }
                checkForUpdates(silent = true)
                showToast(
                    if (enabled) {
                        tr(lang, "Pengumuman resmi dipublikasikan!", "Official announcement published!")
                    } else {
                        tr(lang, "Pengumuman dinonaktifkan.", "Announcement disabled.")
                    },
                )
            }.onFailure { err ->
                _uiState.update { it.copy(isSavingAnnouncement = false) }
                showToast(
                    err.localizedMessage ?: tr(
                        lang,
                        "Gagal menyimpan pengumuman.",
                        "Failed to save announcement.",
                    ),
                )
            }
        }
    }

    fun saveCustomUpdateConfig(url: String, version: String, fileSize: String) {
        val current = _uiState.value
        if (!current.isAdmin || current.isSavingUpdateConfig) return
        val lang = current.lang
        val cleanUrl = url.trim()
        if (cleanUrl.isNotEmpty() &&
            !cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            showToast(
                tr(
                    lang,
                    "Link unduhan harus diawali https:// atau http://",
                    "Download link must start with https:// or http://",
                ),
            )
            return
        }
        val cleanVersion = version.trim().removePrefix("v").removePrefix("V")
        if (cleanUrl.isNotEmpty() && cleanVersion.isBlank()) {
            showToast(
                tr(
                    lang,
                    "Isi versi terbaru terlebih dahulu (contoh: 1.0.8).",
                    "Please enter the latest version (example: 1.0.8).",
                ),
            )
            return
        }
        val cleanSize = fileSize.trim()
        _uiState.update { it.copy(isSavingUpdateConfig = true) }
        viewModelScope.launch {
            val result = firestore.saveAppDownloadsAndroidUpdate(
                androidUrl = cleanUrl,
                androidVersion = cleanVersion,
                androidFileSize = cleanSize,
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isSavingUpdateConfig = false,
                        updatePopupDismissed = false,
                    )
                }
                checkForUpdates(silent = true)
                showToast(
                    tr(
                        lang,
                        "Link update berhasil disimpan!",
                        "Update link saved!",
                    ),
                )
            }.onFailure { err ->
                _uiState.update { it.copy(isSavingUpdateConfig = false) }
                showToast(
                    err.localizedMessage ?: tr(
                        lang,
                        "Gagal menyimpan link update.",
                        "Failed to save update link.",
                    ),
                )
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_uiState.value.isCheckingUpdate) return
        val lang = _uiState.value.lang
        val hadUpdateBefore = _uiState.value.updateInfo?.hasUpdate == true
        lastAlertCheckAtMs = System.currentTimeMillis()
        _uiState.update { it.copy(isCheckingUpdate = true) }
        viewModelScope.launch {
            val info = UpdateChecker.checkForUpdates(
                httpClient = networkClient.getOkHttpClient(),
                firestore = firestore,
            )
            val announcement = runCatching { firestore.getSiteAnnouncement() }.getOrNull()
            _uiState.update {
                it.copy(
                    updateInfo = info,
                    isCheckingUpdate = false,
                    updatePopupDismissed = if (!hadUpdateBefore && info.hasUpdate) false else it.updatePopupDismissed,
                )
            }
            applyAnnouncementState(announcement)
            maybeDispatchAlertNotifications(updateInfo = info, announcement = announcement)
            if (!silent) {
                val hasActiveAnnouncement = announcement?.isVisibleOnZiiYou == true
                val announcementLabel = announcement?.let {
                    it.title.ifBlank { it.message.take(40) }
                }.orEmpty()
                val msg = when {
                    info.hasUpdate -> tr(
                        lang,
                        "Update v${info.latestVersion} tersedia — unduh di menu Profil.",
                        "Update v${info.latestVersion} available — download in Profile menu.",
                    )
                    hasActiveAnnouncement -> tr(
                        lang,
                        "Ada pengumuman baru: $announcementLabel",
                        "New announcement: $announcementLabel",
                    )
                    info.error != null -> info.error
                    else -> tr(
                        lang,
                        "Belum ada update atau pengumuman baru (v${BuildConfig.VERSION_NAME}).",
                        "No new updates or announcements yet (v${BuildConfig.VERSION_NAME}).",
                    )
                }
                showToast(msg)
            }
        }
    }

    private fun applyAnnouncementState(next: SiteAnnouncementInfo?) {
        _uiState.update { state ->
            val prevKey = state.announcement?.notificationKey
            val nextKey = next?.notificationKey
            val changedAndActive = next?.isVisibleOnZiiYou == true && nextKey != prevKey
            state.copy(
                announcement = next,
                announcementDismissed = if (changedAndActive) false else state.announcementDismissed,
            )
        }
    }

    private suspend fun maybeDispatchAlertNotifications(
        updateInfo: AppUpdateInfo?,
        announcement: SiteAnnouncementInfo?,
    ) {
        val state = _uiState.value
        val appContext = getApplication<Application>()
        if (!state.notificationsEnabled || !AppAlertNotifier.hasNotificationPermission(appContext)) {
            return
        }
        val prefs = storage.prefsFlow.first()
        if (updateInfo != null &&
            updateInfo.hasUpdate &&
            updateInfo.latestVersion.isNotBlank() &&
            updateInfo.latestVersion != prefs.lastNotifiedUpdateVersion
        ) {
            val sent = AppAlertNotifier.notifyUpdateAvailable(
                context = appContext,
                info = updateInfo,
                lang = state.lang,
            )
            if (sent) {
                storage.setLastNotifiedUpdateVersion(updateInfo.latestVersion)
            }
        }
        if (announcement != null && announcement.isVisibleOnZiiYou) {
            val key = announcement.notificationKey
            if (key.isNotBlank() && key != prefs.lastNotifiedAnnouncementKey) {
                val sent = AppAlertNotifier.notifyAnnouncement(
                    context = appContext,
                    announcement = announcement,
                    lang = state.lang,
                )
                if (sent) {
                    storage.setLastNotifiedAnnouncementKey(key)
                }
            }
        }
    }

    fun openUpdateDownload(context: Context) {
        val url = _uiState.value.updateInfo?.downloadUrl.orEmpty().trim()
        val lang = _uiState.value.lang
        if (url.isBlank()) {
            showToast(
                tr(
                    lang,
                    "Link unduhan belum diatur oleh admin.",
                    "Download link has not been set by admin yet.",
                ),
            )
            return
        }
        val opened = UpdateChecker.openUpdateUrl(context, url)
        if (!opened) {
            showToast(
                tr(
                    lang,
                    "Link unduhan belum diatur oleh admin.",
                    "Download link has not been set by admin yet.",
                ),
            )
        }
    }

    fun copyMeetingInvite(context: Context, meeting: MeetingRecord) {
        val text = formatInviteMessage(
            title = meeting.title,
            roomCode = meeting.roomCode,
            scheduledAt = meeting.scheduledAt,
            scheduledEndAt = meeting.scheduledEndAt,
            password = meeting.passcode,
            lang = _uiState.value.lang,
        )
        copyToClipboard(context, text)
        showToast(tr(_uiState.value.lang, "Undangan disalin!", "Invite copied!"))
    }

    fun copyCurrentInvite(context: Context) {
        val s = _uiState.value
        val text = formatInviteMessage(
            title = s.meetingTitle,
            roomCode = s.roomCode,
            scheduledAt = s.scheduledAt,
            scheduledEndAt = s.scheduledEndAt,
            password = s.roomPassword,
            lang = s.lang,
        )
        copyToClipboard(context, text)
        showToast(tr(s.lang, "Link undangan disalin!", "Invite link copied!"))
    }

    fun shareInviteIntent(context: Context, meeting: MeetingRecord? = null) {
        val s = _uiState.value
        val text = if (meeting != null) {
            formatInviteMessage(
                title = meeting.title,
                roomCode = meeting.roomCode,
                scheduledAt = meeting.scheduledAt,
                scheduledEndAt = meeting.scheduledEndAt,
                password = meeting.passcode,
                lang = s.lang,
            )
        } else {
            formatInviteMessage(
                title = s.meetingTitle,
                roomCode = s.roomCode,
                scheduledAt = s.scheduledAt,
                scheduledEndAt = s.scheduledEndAt,
                password = s.roomPassword,
                lang = s.lang,
            )
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, tr(s.lang, "Bagikan Undangan", "Share Invite")))
        }
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Zii You! Invite", text))
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2600L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun clearToast() = _uiState.update { it.copy(toastMessage = null) }

    fun tryAutoSignIn(context: Context) {
        if (firebaseAuth.currentUser != null) return
        if (silentSignInJob?.isActive == true) return
        silentSignInJob = viewModelScope.launch {
            try {
                attemptSilentGoogleSignIn(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent auto sign-in failure is expected on fresh devices.
            }
        }
    }

    fun signInWithGoogle(context: Context) {
        if (_uiState.value.isSigningIn) return
        viewModelScope.launch {
            val lang = _uiState.value.lang
            _uiState.update { it.copy(isSigningIn = true, authError = null) }
            try {
                when (val outcome = signInWithGoogleCredential(context, lang)) {
                    is GoogleSignInOutcome.Success -> {
                        val user = outcome.result.user
                        val name = user?.displayName?.takeIf { it.isNotBlank() } ?: _uiState.value.displayName
                        _uiState.update {
                            it.copy(
                                currentUser = user,
                                displayName = name,
                                isSigningIn = false,
                                authError = null,
                            )
                        }
                        if (name.isNotBlank()) {
                            storage.setDisplayName(name)
                        }
                        showToast(
                            tr(
                                lang,
                                "Berhasil masuk dengan Google!",
                                "Signed in with Google successfully!",
                            ),
                        )
                    }
                    is GoogleSignInOutcome.Cancelled -> {
                        _uiState.update {
                            it.copy(
                                isSigningIn = false,
                                authError = outcome.detail,
                            )
                        }
                        if (!outcome.detail.isNullOrBlank()) {
                            showToast(tr(lang, "Login Google tidak selesai — cek pesan di profil.", "Google sign-in didn't finish — see Profile."))
                        }
                    }
                    is GoogleSignInOutcome.Error -> {
                        _uiState.update {
                            it.copy(
                                isSigningIn = false,
                                authError = outcome.message,
                            )
                        }
                        showToast(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isSigningIn = false) }
                throw e
            }
        }
    }

    fun signInWithGoogleBrowser(context: Context) {
        if (_uiState.value.isSigningIn) return
        viewModelScope.launch {
            val lang = _uiState.value.lang
            _uiState.update { it.copy(isSigningIn = true, authError = null) }
            try {
                when (val outcome = signInWithGoogleBrowser(context, lang)) {
                    is GoogleSignInOutcome.Success -> {
                        val user = outcome.result.user
                        val name = user?.displayName?.takeIf { it.isNotBlank() } ?: _uiState.value.displayName
                        _uiState.update {
                            it.copy(
                                currentUser = user,
                                displayName = name,
                                isSigningIn = false,
                                authError = null,
                            )
                        }
                        if (name.isNotBlank()) {
                            storage.setDisplayName(name)
                        }
                        showToast(tr(lang, "Berhasil masuk dengan Google!", "Signed in with Google successfully!"))
                    }
                    is GoogleSignInOutcome.Cancelled -> {
                        _uiState.update {
                            it.copy(
                                isSigningIn = false,
                                authError = outcome.detail,
                            )
                        }
                    }
                    is GoogleSignInOutcome.Error -> {
                        _uiState.update {
                            it.copy(
                                isSigningIn = false,
                                authError = outcome.message,
                            )
                        }
                        showToast(outcome.message)
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isSigningIn = false) }
                throw e
            }
        }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            stopCloudListeners()
            signOutGoogleAndFirebase(context)
            _uiState.update {
                it.copy(
                    currentUser = null,
                    authError = null,
                    cloudSyncError = null,
                )
            }
            showToast(tr(_uiState.value.lang, "Keluar dari akun berhasil", "Signed out successfully"))
        }
    }

    fun clearAuthError() = _uiState.update { it.copy(authError = null) }

    override fun onCleared() {
        super.onCleared()
        firebaseAuth.removeAuthStateListener(authStateListener)
        stopCloudListeners()
        autoMediaRefreshJob?.cancel()
        autoMediaRefreshJob = null
        serverConnectJob?.cancel()
        MeetingAudioService.stop(getApplication())
        networkClient.disconnect()
        networkClient.cloudflareSfuClient.release()
        recorder.release()
        recordTimerJob?.cancel()
        toastJob?.cancel()
        ttsBannerJob?.cancel()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
    }
}
