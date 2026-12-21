package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.FirestoreRepository
import com.example.data.LocalStorage
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.AppLang
import com.example.model.ChatMessage
import com.example.model.LobbyModal
import com.example.model.MeetingNote
import com.example.model.MeetingRecord
import com.example.model.MeetingStatus
import com.example.model.NetworkQuality
import com.example.model.Participant
import com.example.model.PresentationLayoutMode
import com.example.model.RecordedClip
import com.example.model.SharedMediaItem
import com.example.model.SidePanelTab
import com.example.model.VirtualBgMode
import com.example.model.VirtualBgPreset
import com.example.util.AudioCuePlayer
import com.example.util.GoogleSignInOutcome
import com.example.util.attemptSilentGoogleSignIn
import com.example.util.combineRoomWithPrefix
import com.example.util.formatInviteMessage
import com.example.util.generateRoomCode
import com.example.util.generateRoomSuffix
import com.example.util.signInWithGoogleCredential
import com.example.util.signOutGoogleAndFirebase
import com.example.util.tr
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ZiiYouUiState(
    val darkTheme: Boolean = false,
    val lang: AppLang = AppLang.ID,
    val displayName: String = "",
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
) {
    val activeRoomNotes: List<MeetingNote>
        get() = notes.filter { it.roomCode == roomCode }

    val participants: List<Participant>
        get() = listOf(
            Participant(
                id = localPeerId,
                name = displayName.trim().ifEmpty { tr(lang, "Anda", "You") },
                camOn = camOn,
                micOn = micOn,
                screenSharing = sharedMedia != null,
                handRaised = handRaised,
                networkQuality = localNetworkQuality,
                isLocal = true,
            ),
        )
}

class MeetingViewModel @JvmOverloads constructor(
    application: Application,
) : AndroidViewModel(application) {

    private val storage = LocalStorage(application)
    private val firestore = FirestoreRepository(application)
    private val firebaseAuth = Firebase.auth
    private val _uiState = MutableStateFlow(ZiiYouUiState())
    val uiState: StateFlow<ZiiYouUiState> = _uiState.asStateFlow()

    private var recordTimerJob: Job? = null
    private var toastJob: Job? = null
    private var meetingsSyncJob: Job? = null
    private var notesSyncJob: Job? = null
    private var observedUid: String? = null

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
                    currentUser = authUser,
                    mirrorSelfView = prefs.mirrorSelfView,
                    bgMirror = prefs.bgMirror,
                    meetings = if (state.meetings.isEmpty()) prefs.savedMeetings else state.meetings,
                    notes = if (state.notes.isEmpty()) prefs.savedNotes else state.notes,
                    recordings = prefs.recordings,
                )
            }
            if (authUser != null && observedUid != authUser.uid) {
                onUserAuthenticated(authUser)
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
        viewModelScope.launch {
            storage.setDisplayName(clean)
            if (firebaseAuth.currentUser?.isEmailVerified == true && clean.trim().isNotEmpty()) {
                firestore.updateProfileDisplayName(clean)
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
    }

    fun closeModal() {
        _uiState.update { it.copy(activeModal = LobbyModal.NONE) }
    }

    fun toggleCam() {
        _uiState.update { it.copy(camOn = !it.camOn) }
    }

    fun toggleMic() {
        _uiState.update { it.copy(micOn = !it.micOn) }
    }

    fun switchCamera() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    fun toggleHandRaised() {
        _uiState.update { it.copy(handRaised = !it.handRaised) }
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
                shareDialogOpen = false,
                strokes = emptyList(),
            )
        }
        showToast(tr(state.lang, "Gambar dibagikan ke ruang rapat", "Image shared to meeting room"))
    }

    fun shareDocument(uri: Uri, displayName: String, fileType: String) {
        val state = _uiState.value
        val item = SharedMediaItem(
            senderId = state.localPeerId,
            senderName = state.displayName.ifBlank { tr(state.lang, "Anda", "You") },
            title = displayName,
            documentUri = uri.toString(),
            fileTypeLabel = fileType,
        )
        _uiState.update {
            it.copy(
                sharedMedia = item,
                shareDialogOpen = false,
                strokes = emptyList(),
            )
        }
        showToast(tr(state.lang, "Dokumen dibagikan: $displayName", "Document shared: $displayName"))
    }

    fun stopSharing() {
        _uiState.update { it.copy(sharedMedia = null, annotateOpen = false, strokes = emptyList()) }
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
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
                meetings = nextMeetings,
            )
        }
        viewModelScope.launch {
            storage.saveMeetings(nextMeetings)
            if (user?.isEmailVerified == true) {
                firestore.upsertMeeting(record)
                startNotesListener(record.id, cleanCode)
            }
        }
    }

    fun joinMeetingBySuffix(suffix: String) {
        val state = _uiState.value
        val cleanCode = combineRoomWithPrefix(suffix)
        if (cleanCode.length < 10) return
        val existing = state.meetings.firstOrNull { it.roomCode == cleanCode }
        val title = existing?.title ?: "${tr(state.lang, "Rapat", "Meeting")} $cleanCode"
        _uiState.update {
            it.copy(
                activeMeetingId = existing?.id,
                roomCode = cleanCode,
                meetingTitle = title,
                scheduledAt = existing?.scheduledAt,
                scheduledEndAt = existing?.scheduledEndAt,
                joined = true,
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
            )
        }
        if (existing != null && existing.ownerId == firebaseAuth.currentUser?.uid) {
            startNotesListener(existing.id, cleanCode)
        }
    }

    fun joinSavedMeeting(meeting: MeetingRecord) {
        val state = _uiState.value
        val user = firebaseAuth.currentUser
        // firestore.rules disallows mutating meetings whose status is already 'ended',
        // so reopen ended meetings as a fresh active record.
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
                activeModal = LobbyModal.NONE,
                sideTab = SidePanelTab.NONE,
                messages = emptyList(),
                meetings = updated,
            )
        }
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

    fun togglePresentationLayout() = _uiState.update {
        it.copy(
            presentationLayout = if (it.presentationLayout == PresentationLayoutMode.TOP_BOTTOM) {
                PresentationLayoutMode.SIDE_BY_SIDE
            } else {
                PresentationLayoutMode.TOP_BOTTOM
            },
        )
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
        _uiState.update { it.copy(strokes = it.strokes + stroke) }
    }

    fun removeStrokeById(id: String) {
        _uiState.update { it.copy(strokes = it.strokes.filterNot { s -> s.id == id }) }
    }

    fun undoLastStroke() {
        _uiState.update { state ->
            if (state.strokes.isEmpty()) state else state.copy(strokes = state.strokes.dropLast(1))
        }
    }

    fun clearStrokes() {
        _uiState.update { it.copy(strokes = emptyList()) }
    }

    fun sendChatMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val msg = ChatMessage(
            senderId = state.localPeerId,
            senderName = state.displayName.ifBlank { tr(state.lang, "Anda", "You") },
            text = clean,
        )
        _uiState.update { it.copy(messages = it.messages + msg) }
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
        _uiState.update { it.copy(isRecording = true, recordingElapsedSec = 0) }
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
        val state = _uiState.value
        val elapsed = state.recordingElapsedSec.coerceAtLeast(1)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val clip = RecordedClip(
            roomCode = state.roomCode,
            filename = "${state.roomCode}-$stamp.mp4",
            durationSec = elapsed,
            sizeBytes = elapsed * 185_000L,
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
                "Rekaman tersimpan sementara selama 24 jam",
                "Recording saved temporarily for 24 hours",
            ),
        )
    }

    fun deleteRecording(id: String) {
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
            delay(2400L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun clearToast() = _uiState.update { it.copy(toastMessage = null) }

    fun tryAutoSignIn(context: Context) {
        if (firebaseAuth.currentUser != null) return
        viewModelScope.launch {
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
                    GoogleSignInOutcome.Cancelled -> {
                        _uiState.update { it.copy(isSigningIn = false) }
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
            // Stop active Firestore listeners BEFORE signing out to avoid PERMISSION_DENIED errors.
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
        recordTimerJob?.cancel()
        toastJob?.cancel()
    }
}
