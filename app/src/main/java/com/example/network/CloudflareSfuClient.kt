package com.example.network

import android.content.Context
import android.util.Log
import com.example.data.DEFAULT_SERVER_URL
import com.example.model.CloudflareTrackMeta
import com.example.model.Participant
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.Camera2Enumerator
import livekit.org.webrtc.CameraVideoCapturer
import livekit.org.webrtc.DataChannel
import livekit.org.webrtc.DefaultVideoDecoderFactory
import livekit.org.webrtc.DefaultVideoEncoderFactory
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.MediaStream
import livekit.org.webrtc.MediaStreamTrack
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpReceiver
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.SdpObserver
import livekit.org.webrtc.SessionDescription
import livekit.org.webrtc.SurfaceTextureHelper
import livekit.org.webrtc.VideoSource
import livekit.org.webrtc.VideoTrack
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class CfRemoteVideoSlot(
    val slotId: String,
    val peerId: String,
    val displayName: String,
    val videoTrack: VideoTrack?,
    val isScreenShare: Boolean,
    val camOn: Boolean,
    val micOn: Boolean,
    val handRaised: Boolean,
)

private data class CfRemoteSubscription(
    val key: String, // "$peerId|$source|$trackName"
    val meta: CloudflareTrackMeta,
    var mid: String? = null,
    var videoTrack: VideoTrack? = null,
    var audioTrack: AudioTrack? = null,
)

/**
 * Native Android Cloudflare Realtime SFU client using the bundled `livekit.org.webrtc` stack.
 *
 * Security:
 * - Zero Cloudflare App Secrets exist anywhere on Android.
 * - All session/track/renegotiate/close operations proxy strictly through
 *   `https://ziiyou.web.id/api/cloudflare-sfu/...`.
 *
 * Resilience:
 * - Single [signalingMutex] serializes every WebRTC signaling & track operation.
 * - Automatic SDP ROLLBACK when `tracks/new` or `renegotiate` fails so PeerConnection never sticks.
 * - Reuses existing local transceivers via `sender.setTrack(...)` without unnecessary renegotiation.
 * - Keeps camera/mic (`cam`, `mic`) strictly separated from screen share (`screen`, `screen-audio`).
 */
class CloudflareSfuClient(
    private val appContext: Context,
    private val httpClient: OkHttpClient,
    private val onLocalTracksUpdated: (List<CloudflareTrackMeta>) -> Unit,
    private val onConnectionStateChanged: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val signalingMutex = Mutex()

    private val eglBase: EglBase by lazy { EglBase.create() }
    val eglBaseContext: EglBase.Context
        get() = eglBase.eglBaseContext

    @Volatile
    private var factory: PeerConnectionFactory? = null

    @Volatile
    private var peerConnection: PeerConnection? = null

    @Volatile
    private var sessionId: String? = null
    private var roomCode: String = ""
    private var selfPeerId: String = ""

    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localAudioTransceiver: RtpTransceiver? = null
    private var localAudioTrackName: String = "mic-audio"
    private var localAudioPublished: Boolean = false

    private var cameraCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrackObj: VideoTrack? = null
    private var localVideoTransceiver: RtpTransceiver? = null
    private var localVideoTrackName: String = "cam-video"
    private var localVideoPublished: Boolean = false
    private var currentMicOn: Boolean = false
    private var currentCamOn: Boolean = false

    private val midToRemoteKey = LinkedHashMap<String, String>()
    private val remoteSubscriptions = LinkedHashMap<String, CfRemoteSubscription>()
    private var knownPeers: Map<String, Participant> = emptyMap()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoSlots = MutableStateFlow<List<CfRemoteVideoSlot>>(emptyList())
    val remoteVideoSlots: StateFlow<List<CfRemoteVideoSlot>> = _remoteVideoSlots.asStateFlow()

    private val _connectionState = MutableStateFlow("IDLE")
    val connectionState: StateFlow<String> = _connectionState.asStateFlow()

    fun isActive(): Boolean = !sessionId.isNullOrBlank() && peerConnection != null

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions(),
        )
        val created = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    suspend fun connectSession(
        roomCode: String,
        selfPeerId: String,
        iceServers: List<PeerConnection.IceServer>,
        micOn: Boolean,
        camOn: Boolean,
        initialRemoteTracks: List<CloudflareTrackMeta>,
        peerDirectory: Map<String, Participant>,
    ): Result<String> = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                // Close any previous Cloudflare session first to avoid HTTP 403 on reconnect.
                closeInternal()

                this@CloudflareSfuClient.roomCode = roomCode
                this@CloudflareSfuClient.selfPeerId = selfPeerId
                this@CloudflareSfuClient.knownPeers = peerDirectory
                this@CloudflareSfuClient.currentMicOn = micOn
                this@CloudflareSfuClient.currentCamOn = camOn
                localAudioTrackName = "mic-${selfPeerId.take(8)}-${UUID.randomUUID().toString().take(4)}"
                localVideoTrackName = "cam-${selfPeerId.take(8)}-${UUID.randomUUID().toString().take(4)}"

                val newSessionRes = postJson(
                    url = "$DEFAULT_SERVER_URL/api/cloudflare-sfu/sessions/new",
                    body = JSONObject().apply {
                        put("roomId", roomCode)
                        put("peerId", selfPeerId)
                    },
                )
                val newSessionObj = newSessionRes.getOrElse {
                    _connectionState.value = "ERROR"
                    onConnectionStateChanged("ERROR")
                    return@withContext Result.failure(it)
                }
                val newSessionId = newSessionObj.optString("sessionId").trim()
                if (newSessionId.isBlank()) {
                    val err = IllegalStateException(
                        newSessionObj.optString("error").ifBlank { "Session ID kosong dari server" },
                    )
                    _connectionState.value = "ERROR"
                    onConnectionStateChanged("ERROR")
                    return@withContext Result.failure(err)
                }
                sessionId = newSessionId

                val combinedIce = buildIceServersWithFallbacks(iceServers)
                val rtcConfig = PeerConnection.RTCConfiguration(combinedIce).apply {
                    sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                    bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                    rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
                    continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                }
                val pc = ensureFactory().createPeerConnection(
                    rtcConfig,
                    object : PeerConnection.Observer {
                        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                            val label = state?.name ?: "UNKNOWN"
                            _connectionState.value = label
                            onConnectionStateChanged(label)
                        }
                        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                        override fun onIceCandidate(candidate: IceCandidate?) = Unit
                        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                        override fun onAddStream(stream: MediaStream?) = Unit
                        override fun onRemoveStream(stream: MediaStream?) = Unit
                        override fun onDataChannel(dc: DataChannel?) = Unit
                        override fun onRenegotiationNeeded() = Unit
                        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
                        override fun onTrack(transceiver: RtpTransceiver?) {
                            val mid = transceiver?.mid ?: return
                            val track = transceiver.receiver?.track() ?: return
                            handleIncomingRemoteTrack(mid, track)
                        }
                    },
                ) ?: run {
                    closeInternal()
                    return@withContext Result.failure(IllegalStateException("Gagal membuat PeerConnection"))
                }
                peerConnection = pc
                _connectionState.value = "CONNECTING"
                onConnectionStateChanged("CONNECTING")

                // Initialize local audio pipeline (even when joining muted so unmute works instantly).
                ensureLocalMicTrackLocked(enabled = micOn)
                if (camOn) {
                    ensureLocalCamTrackLocked(enabled = true)
                }
                broadcastLocalTracksLocked()

                if (initialRemoteTracks.isNotEmpty()) {
                    syncRemoteTracksLocked(initialRemoteTracks)
                } else {
                    rebuildRemoteSlotsLocked()
                }
                Result.success(newSessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "connectSession failed: ${e.message}")
                closeInternal()
                _connectionState.value = "ERROR"
                onConnectionStateChanged("ERROR")
                Result.failure(e)
            }
        }
    }

    fun updatePeerDirectory(peers: Map<String, Participant>) {
        scope.launch {
            signalingMutex.withLock {
                knownPeers = peers
                rebuildRemoteSlotsLocked()
            }
        }
    }

    suspend fun setMicrophoneEnabled(enabled: Boolean) = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            currentMicOn = enabled
            if (!isActive()) return@withContext
            val existing = localAudioTrack
            if (existing != null) {
                runCatching { existing.setEnabled(enabled) }
                // Reuse existing transceiver without renegotiating.
                localAudioTransceiver?.sender?.let { sender ->
                    if (sender.track() !== existing) {
                        runCatching { sender.setTrack(existing, false) }
                    }
                }
                if (!localAudioPublished && enabled) {
                    publishLocalTrackLocked(
                        kind = MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                        track = existing,
                        trackName = localAudioTrackName,
                        isAudio = true,
                    )
                }
                broadcastLocalTracksLocked()
            } else {
                ensureLocalMicTrackLocked(enabled = enabled)
                broadcastLocalTracksLocked()
            }
        }
    }

    suspend fun setCameraEnabled(enabled: Boolean) = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            currentCamOn = enabled
            if (!isActive()) return@withContext
            if (enabled) {
                ensureLocalCamTrackLocked(enabled = true)
            } else {
                runCatching { localVideoTrackObj?.setEnabled(false) }
                runCatching { cameraCapturer?.stopCapture() }
            }
            broadcastLocalTracksLocked()
        }
    }

    suspend fun switchCamera() = signalingMutex.withLock {
        cameraCapturer?.let { capturer ->
            runCatching { capturer.switchCamera(null) }
                .onFailure { Log.w(TAG, "CF switchCamera failed: ${it.message}") }
        }
        // Explicitly preserve local mic mute state after switching cameras.
        localAudioTrack?.let { runCatching { it.setEnabled(currentMicOn) } }
    }

    suspend fun syncRemoteTracks(tracks: List<CloudflareTrackMeta>) = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!isActive()) return@withContext
            syncRemoteTracksLocked(tracks)
        }
    }

    suspend fun removePeerTracks(peerId: String) = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            if (peerId.isBlank()) return@withContext
            val toRemove = remoteSubscriptions.values.filter { it.meta.peerId == peerId }
            if (toRemove.isEmpty()) return@withContext
            val mids = toRemove.mapNotNull { it.mid }.distinct()
            toRemove.forEach { sub ->
                sub.mid?.let { midToRemoteKey.remove(it) }
                remoteSubscriptions.remove(sub.key)
            }
            rebuildRemoteSlotsLocked()
            if (mids.isNotEmpty()) {
                closeRemoteMidsLocked(mids)
            }
        }
    }

    fun ensureRemoteAudioActive() {
        scope.launch {
            signalingMutex.withLock {
                remoteSubscriptions.values.forEach { sub ->
                    val audio = sub.audioTrack
                    if (audio != null && audio.state() == MediaStreamTrack.State.LIVE && !audio.enabled()) {
                        runCatching { audio.setEnabled(true) }
                    }
                }
                val localMic = localAudioTrack
                if (localMic != null && !currentMicOn && localMic.enabled()) {
                    runCatching { localMic.setEnabled(false) }
                }
            }
        }
    }

    suspend fun disconnect() = signalingMutex.withLock {
        withContext(Dispatchers.IO) {
            closeInternal()
            _connectionState.value = "IDLE"
        }
    }

    fun release() {
        scope.launch {
            disconnect()
            runCatching { factory?.dispose() }
            factory = null
            runCatching { eglBase.release() }
        }
    }

    private suspend fun ensureLocalMicTrackLocked(enabled: Boolean) {
        val pc = peerConnection ?: return
        val existing = localAudioTrack
        if (existing != null) {
            runCatching { existing.setEnabled(enabled) }
            if (!localAudioPublished) {
                publishLocalTrackLocked(
                    kind = MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    track = existing,
                    trackName = localAudioTrackName,
                    isAudio = true,
                )
            }
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val source = ensureFactory().createAudioSource(constraints)
        val track = ensureFactory().createAudioTrack(localAudioTrackName, source)
        track.setEnabled(enabled)
        localAudioSource = source
        localAudioTrack = track

        val transceiver = localAudioTransceiver
        if (transceiver != null) {
            runCatching { transceiver.sender?.setTrack(track, false) }
            if (!localAudioPublished) {
                publishLocalTrackLocked(
                    kind = MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    track = track,
                    trackName = localAudioTrackName,
                    isAudio = true,
                    existingTransceiver = transceiver,
                )
            }
        } else {
            publishLocalTrackLocked(
                kind = MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                track = track,
                trackName = localAudioTrackName,
                isAudio = true,
                existingTransceiver = null,
            )
        }
    }

    private suspend fun ensureLocalCamTrackLocked(enabled: Boolean) {
        val existingTrack = localVideoTrackObj
        val existingCapturer = cameraCapturer
        if (existingTrack != null && existingCapturer != null) {
            runCatching { existingCapturer.startCapture(640, 480, 24) }
            runCatching { existingTrack.setEnabled(enabled) }
            _localVideoTrack.value = if (enabled) existingTrack else null
            localVideoTransceiver?.sender?.let { sender ->
                if (sender.track() !== existingTrack) {
                    runCatching { sender.setTrack(existingTrack, false) }
                }
            }
            if (!localVideoPublished) {
                publishLocalTrackLocked(
                    kind = MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    track = existingTrack,
                    trackName = localVideoTrackName,
                    isAudio = false,
                    existingTransceiver = localVideoTransceiver,
                )
            }
            return
        }

        val enumerator = Camera2Enumerator(appContext)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: run {
                Log.w(TAG, "No camera device found for Cloudflare SFU")
                return
            }
        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        val helper = SurfaceTextureHelper.create("CfCamCapture", eglBase.eglBaseContext)
        val source = ensureFactory().createVideoSource(false)
        capturer.initialize(helper, appContext, source.capturerObserver)
        runCatching { capturer.startCapture(640, 480, 24) }
            .onFailure { Log.w(TAG, "startCapture failed: ${it.message}") }
        val track = ensureFactory().createVideoTrack(localVideoTrackName, source)
        track.setEnabled(enabled)

        cameraCapturer = capturer
        surfaceTextureHelper = helper
        localVideoSource = source
        localVideoTrackObj = track
        _localVideoTrack.value = if (enabled) track else null

        publishLocalTrackLocked(
            kind = MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            track = track,
            trackName = localVideoTrackName,
            isAudio = false,
            existingTransceiver = localVideoTransceiver,
        )
    }

    private suspend fun publishLocalTrackLocked(
        kind: MediaStreamTrack.MediaType,
        track: MediaStreamTrack,
        trackName: String,
        isAudio: Boolean,
        existingTransceiver: RtpTransceiver? = null,
    ): Boolean {
        val pc = peerConnection ?: return false
        val sid = sessionId ?: return false
        val transceiver = existingTransceiver ?: pc.addTransceiver(
            track,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY),
        ) ?: return false

        if (isAudio) localAudioTransceiver = transceiver else localVideoTransceiver = transceiver

        val offer = createOffer(pc) ?: return false
        if (!setLocalDescription(pc, offer)) {
            rollbackIfNeeded(pc)
            return false
        }
        val mid = transceiver.mid
        if (mid.isNullOrBlank()) {
            rollbackIfNeeded(pc)
            return false
        }

        val tracksArr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("location", "local")
                    put("mid", mid)
                    put("trackName", trackName)
                },
            )
        }
        val respRes = postJson(
            url = "$DEFAULT_SERVER_URL/api/cloudflare-sfu/sessions/${encode(sid)}/tracks/new",
            body = JSONObject().apply {
                put("roomId", roomCode)
                put("peerId", selfPeerId)
                put(
                    "sessionDescription",
                    JSONObject().apply {
                        put("type", "offer")
                        put("sdp", offer.description)
                    },
                )
                put("tracks", tracksArr)
            },
        )
        val respObj = respRes.getOrElse { err ->
            Log.w(TAG, "CF local tracks/new failed ($trackName): ${err.message}")
            rollbackIfNeeded(pc)
            return false
        }
        val sdpObj = respObj.optJSONObject("sessionDescription")
        val answerSdp = sdpObj?.optString("sdp").orEmpty()
        if (answerSdp.isBlank()) {
            rollbackIfNeeded(pc)
            return false
        }
        val answerOk = setRemoteDescription(
            pc,
            SessionDescription(SessionDescription.Type.ANSWER, answerSdp),
        )
        if (!answerOk) {
            rollbackIfNeeded(pc)
            return false
        }
        if (isAudio) localAudioPublished = true else localVideoPublished = true
        return true
    }

    private suspend fun syncRemoteTracksLocked(incoming: List<CloudflareTrackMeta>) {
        val filtered = incoming
            .filter { it.peerId.isNotBlank() && it.peerId != selfPeerId && it.sessionId.isNotBlank() && it.trackName.isNotBlank() }
            .distinctBy { "${it.peerId}|${it.source}|${it.trackName}" }

        val desiredKeys = filtered.mapTo(HashSet()) { "${it.peerId}|${it.source}|${it.trackName}" }
        val removed = remoteSubscriptions.values.filter { it.key !in desiredKeys }
        if (removed.isNotEmpty()) {
            val midsToClose = removed.mapNotNull { it.mid }.distinct()
            removed.forEach { sub ->
                sub.mid?.let { midToRemoteKey.remove(it) }
                remoteSubscriptions.remove(sub.key)
            }
            if (midsToClose.isNotEmpty()) {
                closeRemoteMidsLocked(midsToClose)
            }
        }

        val toSubscribe = filtered.filter { meta ->
            val key = "${meta.peerId}|${meta.source}|${meta.trackName}"
            !remoteSubscriptions.containsKey(key)
        }
        if (toSubscribe.isEmpty()) {
            rebuildRemoteSlotsLocked()
            return
        }

        val pc = peerConnection ?: return
        val sid = sessionId ?: return

        val requestTracks = toSubscribe.take(32)
        val reqArr = JSONArray().apply {
            requestTracks.forEach { meta ->
                put(
                    JSONObject().apply {
                        put("location", "remote")
                        put("sessionId", meta.sessionId)
                        put("trackName", meta.trackName)
                    },
                )
            }
        }

        // Subscribe WITHOUT sessionDescription as required by Cloudflare Realtime SFU protocol.
        val respRes = postJson(
            url = "$DEFAULT_SERVER_URL/api/cloudflare-sfu/sessions/${encode(sid)}/tracks/new",
            body = JSONObject().apply {
                put("roomId", roomCode)
                put("peerId", selfPeerId)
                put("tracks", reqArr)
            },
        )
        val respObj = respRes.getOrElse { err ->
            Log.w(TAG, "CF remote tracks/new failed: ${err.message}")
            rollbackIfNeeded(pc)
            rebuildRemoteSlotsLocked()
            return
        }

        // Map mid -> (peerId, source) from response.tracks (fallback to request order) BEFORE setRemoteDescription().
        val respTracks = respObj.optJSONArray("tracks")
        val addedKeys = mutableListOf<String>()
        requestTracks.forEachIndexed { idx, meta ->
            val rTrack = respTracks?.optJSONObject(idx)
            val errCode = rTrack?.optString("errorCode").orEmpty()
            if (errCode.isNotBlank()) return@forEachIndexed
            val mid = rTrack?.optString("mid")?.takeIf { it.isNotBlank() }
            val key = "${meta.peerId}|${meta.source}|${meta.trackName}"
            val sub = CfRemoteSubscription(key = key, meta = meta, mid = mid)
            remoteSubscriptions[key] = sub
            if (mid != null) midToRemoteKey[mid] = key
            addedKeys.add(key)
        }

        val requiresReneg = respObj.optBoolean("requiresImmediateRenegotiation", false)
        val sdpObj = respObj.optJSONObject("sessionDescription")
        val offerSdp = sdpObj?.optString("sdp").orEmpty()
        if (requiresReneg && offerSdp.isNotBlank()) {
            val remoteOk = setRemoteDescription(
                pc,
                SessionDescription(SessionDescription.Type.OFFER, offerSdp),
            )
            if (!remoteOk) {
                rollbackIfNeeded(pc)
                dropSubscriptionsLocked(addedKeys)
                rebuildRemoteSlotsLocked()
                return
            }
            val answer = createAnswer(pc)
            if (answer == null || !setLocalDescription(pc, answer)) {
                rollbackIfNeeded(pc)
                dropSubscriptionsLocked(addedKeys)
                rebuildRemoteSlotsLocked()
                return
            }
            val renegRes = putJson(
                url = "$DEFAULT_SERVER_URL/api/cloudflare-sfu/sessions/${encode(sid)}/renegotiate",
                body = JSONObject().apply {
                    put("roomId", roomCode)
                    put("peerId", selfPeerId)
                    put(
                        "sessionDescription",
                        JSONObject().apply {
                            put("type", "answer")
                            put("sdp", answer.description)
                        },
                    )
                },
            )
            if (renegRes.isFailure) {
                Log.w(TAG, "CF renegotiate failed: ${renegRes.exceptionOrNull()?.message}")
                rollbackIfNeeded(pc)
                dropSubscriptionsLocked(addedKeys)
            }
        }
        rebuildRemoteSlotsLocked()
    }

    private fun dropSubscriptionsLocked(keys: List<String>) {
        keys.forEach { key ->
            val sub = remoteSubscriptions.remove(key)
            sub?.mid?.let { midToRemoteKey.remove(it) }
        }
    }

    private suspend fun closeRemoteMidsLocked(mids: List<String>) {
        val sid = sessionId ?: return
        if (mids.isEmpty()) return
        val arr = JSONArray().apply {
            mids.forEach { mid -> put(JSONObject().put("mid", mid)) }
        }
        putJson(
            url = "$DEFAULT_SERVER_URL/api/cloudflare-sfu/sessions/${encode(sid)}/tracks/close",
            body = JSONObject().apply {
                put("roomId", roomCode)
                put("peerId", selfPeerId)
                put("tracks", arr)
                put("force", true)
            },
        )
    }

    private fun handleIncomingRemoteTrack(mid: String, track: MediaStreamTrack) {
        scope.launch {
            signalingMutex.withLock {
                val key = midToRemoteKey[mid] ?: return@withLock
                val sub = remoteSubscriptions[key] ?: return@withLock
                if (track is VideoTrack) {
                    sub.videoTrack = track
                    track.setEnabled(true)
                } else if (track is AudioTrack) {
                    sub.audioTrack = track
                    track.setEnabled(true)
                }
                rebuildRemoteSlotsLocked()
            }
        }
    }

    private fun rebuildRemoteSlotsLocked() {
        val slots = mutableListOf<CfRemoteVideoSlot>()
        val peerIdsWithScreen = remoteSubscriptions.values
            .filter { it.meta.source == "screen" && it.videoTrack != null }
            .map { it.meta.peerId }
            .toSet()

        // Emit screen share tiles first, separated cleanly from camera/mic tiles.
        remoteSubscriptions.values
            .filter { it.meta.source == "screen" && it.videoTrack != null }
            .forEach { sub ->
                val p = knownPeers[sub.meta.peerId]
                val name = p?.name?.takeIf { it.isNotBlank() } ?: sub.meta.peerId
                slots.add(
                    CfRemoteVideoSlot(
                        slotId = "${sub.meta.peerId}-screen",
                        peerId = sub.meta.peerId,
                        displayName = "$name (Layar)",
                        videoTrack = sub.videoTrack,
                        isScreenShare = true,
                        camOn = true,
                        micOn = p?.micOn ?: false,
                        handRaised = p?.handRaised ?: false,
                    ),
                )
            }

        val allRemoteIds = (knownPeers.keys + remoteSubscriptions.values.map { it.meta.peerId })
            .filter { it.isNotBlank() && it != selfPeerId }
            .distinct()

        allRemoteIds.forEach { peerId ->
            val p = knownPeers[peerId]
            val camSub = remoteSubscriptions.values.firstOrNull {
                it.meta.peerId == peerId && it.meta.source == "cam"
            }
            val effectiveCamOn = (p?.camOn ?: false) && camSub?.videoTrack != null
            val name = p?.name?.takeIf { it.isNotBlank() } ?: peerId
            slots.add(
                CfRemoteVideoSlot(
                    slotId = peerId,
                    peerId = peerId,
                    displayName = name,
                    videoTrack = if (effectiveCamOn) camSub?.videoTrack else null,
                    isScreenShare = false,
                    camOn = effectiveCamOn,
                    micOn = p?.micOn ?: false,
                    handRaised = p?.handRaised ?: false,
                ),
            )
        }
        // Keep reference clean even if peerIdsWithScreen unused beyond ordering clarity.
        if (peerIdsWithScreen.isNotEmpty()) {
            Log.d(TAG, "CF active screen shares: ${peerIdsWithScreen.size}")
        }
        _remoteVideoSlots.value = slots
    }

    private fun broadcastLocalTracksLocked() {
        val sid = sessionId ?: return
        val list = buildList {
            if (localAudioPublished && currentMicOn) {
                add(
                    CloudflareTrackMeta(
                        peerId = selfPeerId,
                        sessionId = sid,
                        trackName = localAudioTrackName,
                        kind = "audio",
                        source = "mic",
                    ),
                )
            }
            if (localVideoPublished && currentCamOn) {
                add(
                    CloudflareTrackMeta(
                        peerId = selfPeerId,
                        sessionId = sid,
                        trackName = localVideoTrackName,
                        kind = "video",
                        source = "cam",
                    ),
                )
            }
        }
        onLocalTracksUpdated(list)
    }

    private fun closeInternal() {
        sessionId = null
        localAudioPublished = false
        localVideoPublished = false
        midToRemoteKey.clear()
        remoteSubscriptions.clear()
        _remoteVideoSlots.value = emptyList()
        _localVideoTrack.value = null

        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        cameraCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrackObj?.dispose() }
        localVideoTrackObj = null
        runCatching { localVideoSource?.dispose() }
        localVideoSource = null
        localVideoTransceiver = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { localAudioSource?.dispose() }
        localAudioSource = null
        localAudioTransceiver = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
    }

    private suspend fun rollbackIfNeeded(pc: PeerConnection) {
        val st = pc.signalingState()
        if (st == PeerConnection.SignalingState.HAVE_LOCAL_OFFER ||
            st == PeerConnection.SignalingState.HAVE_REMOTE_OFFER
        ) {
            setLocalDescription(pc, SessionDescription(SessionDescription.Type.ROLLBACK, ""))
        }
    }

    private suspend fun createOffer(pc: PeerConnection): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            pc.createOffer(
                object : SdpObserver {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (cont.isActive) cont.resumeWith(Result.success(desc))
                    }
                    override fun onCreateFailure(err: String?) {
                        Log.w(TAG, "CF createOffer failed: $err")
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                    override fun onSetSuccess() = Unit
                    override fun onSetFailure(err: String?) = Unit
                },
                MediaConstraints(),
            )
        }

    private suspend fun createAnswer(pc: PeerConnection): SessionDescription? =
        suspendCancellableCoroutine { cont ->
            pc.createAnswer(
                object : SdpObserver {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (cont.isActive) cont.resumeWith(Result.success(desc))
                    }
                    override fun onCreateFailure(err: String?) {
                        Log.w(TAG, "CF createAnswer failed: $err")
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                    override fun onSetSuccess() = Unit
                    override fun onSetFailure(err: String?) = Unit
                },
                MediaConstraints(),
            )
        }

    private suspend fun setLocalDescription(pc: PeerConnection, desc: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(
                object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onCreateFailure(p0: String?) = Unit
                    override fun onSetSuccess() {
                        if (cont.isActive) cont.resumeWith(Result.success(true))
                    }
                    override fun onSetFailure(err: String?) {
                        Log.w(TAG, "CF setLocalDescription(${desc.type}) failed: $err")
                        if (cont.isActive) cont.resumeWith(Result.success(false))
                    }
                },
                desc,
            )
        }

    private suspend fun setRemoteDescription(pc: PeerConnection, desc: SessionDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(
                object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onCreateFailure(p0: String?) = Unit
                    override fun onSetSuccess() {
                        if (cont.isActive) cont.resumeWith(Result.success(true))
                    }
                    override fun onSetFailure(err: String?) {
                        Log.w(TAG, "CF setRemoteDescription(${desc.type}) failed: $err")
                        if (cont.isActive) cont.resumeWith(Result.success(false))
                    }
                },
                desc,
            )
        }

    private fun buildIceServersWithFallbacks(
        base: List<PeerConnection.IceServer>,
    ): List<PeerConnection.IceServer> {
        val out = base.toMutableList()
        listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun.cloudflare.com:3478",
        ).forEach { stun ->
            if (out.none { it.urls.contains(stun) }) {
                out.add(PeerConnection.IceServer.builder(stun).createIceServer())
            }
        }
        return out
    }

    private fun postJson(url: String, body: JSONObject): Result<JSONObject> = executeJson("POST", url, body)
    private fun putJson(url: String, body: JSONObject): Result<JSONObject> = executeJson("PUT", url, body)

    private fun executeJson(method: String, url: String, body: JSONObject): Result<JSONObject> {
        return try {
            val reqBody = body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val reqBuilder = Request.Builder().url(url)
            if (method == "PUT") reqBuilder.put(reqBody) else reqBuilder.post(reqBody)
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (resp.isSuccessful) {
                    Result.success(obj)
                } else {
                    val msg = obj.optString("error").ifBlank { "HTTP ${resp.code}" }
                    Result.failure(IllegalStateException(msg))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun encode(raw: String): String = URLEncoder.encode(raw, "UTF-8")

    companion object {
        private const val TAG = "CloudflareSfuClient"
    }
}
