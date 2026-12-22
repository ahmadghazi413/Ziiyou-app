package com.example.network

import android.content.Context
import android.util.Log
import com.example.data.DEFAULT_SERVER_URL
import com.example.data.FALLBACK_CLOUD_RUN_SERVER_URL
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.ChatMessage
import com.example.model.NetworkQuality
import com.example.model.NormalizedPoint
import com.example.model.Participant
import com.example.model.ServerConnectionMode
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.ConnectionQuality
import io.livekit.android.room.participant.RemoteParticipant
import io.livekit.android.room.track.DataPublishReliability
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.TrackPublication
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

data class RemoteVideoSlot(
    val participantIdentity: String,
    val displayName: String,
    val participant: io.livekit.android.room.participant.Participant,
    val videoPublication: TrackPublication?,
    val isScreenShare: Boolean,
    val micOn: Boolean,
    val handRaised: Boolean,
    val isSpeaking: Boolean,
)

sealed interface RoomNetworkEvent {
    data class Chat(val message: ChatMessage) : RoomNetworkEvent
    data class Stroke(val stroke: AnnotationStroke) : RoomNetworkEvent
    data class ClearStrokes(val senderId: String) : RoomNetworkEvent
    data class ErrorNotice(val message: String) : RoomNetworkEvent
}

class MeetingNetworkClient(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _connectionMode = MutableStateFlow(ServerConnectionMode.OFFLINE)
    val connectionMode: StateFlow<ServerConnectionMode> = _connectionMode.asStateFlow()

    private val _connectionDetail = MutableStateFlow("")
    val connectionDetail: StateFlow<String> = _connectionDetail.asStateFlow()

    private val _activeServerHost = MutableStateFlow("")
    val activeServerHost: StateFlow<String> = _activeServerHost.asStateFlow()

    private val _remoteParticipants = MutableStateFlow<List<Participant>>(emptyList())
    val remoteParticipants: StateFlow<List<Participant>> = _remoteParticipants.asStateFlow()

    private val _liveKitRoom = MutableStateFlow<Room?>(null)
    val liveKitRoom: StateFlow<Room?> = _liveKitRoom.asStateFlow()

    private val _remoteVideoSlots = MutableStateFlow<List<RemoteVideoSlot>>(emptyList())
    val remoteVideoSlots: StateFlow<List<RemoteVideoSlot>> = _remoteVideoSlots.asStateFlow()

    private val _localVideoPublication = MutableStateFlow<TrackPublication?>(null)
    val localVideoPublication: StateFlow<TrackPublication?> = _localVideoPublication.asStateFlow()

    private val _incomingEvents = MutableSharedFlow<RoomNetworkEvent>(extraBufferCapacity = 32)
    val incomingEvents: SharedFlow<RoomNetworkEvent> = _incomingEvents.asSharedFlow()

    private var roomEventJob: Job? = null
    private var activeWebSocket: WebSocket? = null
    private var currentRoomCode: String = ""
    private var currentPeerId: String = ""
    private var currentDisplayName: String = ""
    private val wsPeerMap = LinkedHashMap<String, Participant>()

    fun getOkHttpClient(): OkHttpClient = httpClient

    suspend fun connectToRoom(
        serverUrl: String,
        domainTransitionHost: String?,
        roomCode: String,
        displayName: String,
        localPeerId: String,
        password: String,
        firebaseIdToken: String?,
        camOn: Boolean,
        micOn: Boolean,
    ) {
        disconnect()
        currentRoomCode = roomCode
        currentPeerId = localPeerId
        currentDisplayName = displayName

        val candidates = buildCandidateBaseUrls(serverUrl, domainTransitionHost)
        _connectionMode.value = ServerConnectionMode.CONNECTING
        _connectionDetail.value = candidates.firstOrNull().orEmpty()

        var lastError: String? = null

        for (baseUrl in candidates) {
            _activeServerHost.value = baseUrl

            // 1. Try LiveKit token endpoint (standard Zii You! SFU route)
            val lkResult = tryFetchLiveKitToken(
                baseUrl = baseUrl,
                roomCode = roomCode,
                displayName = displayName,
                peerId = localPeerId,
                password = password,
                firebaseIdToken = firebaseIdToken,
            )
            if (lkResult.isSuccess) {
                val (wsUrl, token) = lkResult.getOrThrow()
                val connected = connectLiveKitRoom(
                    wsUrl = wsUrl,
                    token = token,
                    baseUrl = baseUrl,
                    camOn = camOn,
                    micOn = micOn,
                )
                if (connected) return
            } else {
                lastError = lkResult.exceptionOrNull()?.message
            }

            // 2. Try direct WebSocket signaling (/ws then root)
            val wsConnected = tryConnectWebSocket(
                baseUrl = baseUrl,
                roomCode = roomCode,
                displayName = displayName,
                peerId = localPeerId,
                password = password,
            )
            if (wsConnected) return
        }

        _connectionMode.value = ServerConnectionMode.ERROR
        _connectionDetail.value = lastError ?: "Server tidak merespons di ${candidates.firstOrNull().orEmpty()}"
    }

    private fun buildCandidateBaseUrls(
        preferredUrl: String,
        domainTransitionHost: String?,
    ): List<String> {
        val normalizedPreferred = normalizeServerUrl(preferredUrl)
        return buildList {
            if (normalizedPreferred.isNotBlank()) add(normalizedPreferred)
            domainTransitionHost?.let { host ->
                val normalized = normalizeServerUrl(host)
                if (normalized.isNotBlank() && normalized !in this) add(normalized)
            }
            if (normalizedPreferred == DEFAULT_SERVER_URL || normalizedPreferred.isBlank()) {
                if (FALLBACK_CLOUD_RUN_SERVER_URL !in this) add(FALLBACK_CLOUD_RUN_SERVER_URL)
            }
        }
    }

    private suspend fun tryFetchLiveKitToken(
        baseUrl: String,
        roomCode: String,
        displayName: String,
        peerId: String,
        password: String,
        firebaseIdToken: String?,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "$baseUrl/api/livekit/token",
            "$baseUrl/api/token",
        )
        val jsonBody = JSONObject().apply {
            put("room", roomCode)
            put("roomName", roomCode)
            put("roomCode", roomCode)
            put("name", displayName)
            put("participantName", displayName)
            put("identity", peerId)
            put("peerId", peerId)
            if (password.isNotBlank()) {
                put("password", password)
                put("passcode", password)
            }
        }.toString()

        var lastMessage = "Token endpoint unreachable"
        for (url in endpoints) {
            try {
                val postReq = Request.Builder()
                    .url(url)
                    .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .apply {
                        if (!firebaseIdToken.isNullOrBlank()) {
                            addHeader("Authorization", "Bearer $firebaseIdToken")
                        }
                    }
                    .build()
                httpClient.newCall(postReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = parseTokenResponse(raw, baseUrl)
                        if (parsed != null) return@withContext Result.success(parsed)
                    } else if (resp.code == 401 || resp.code == 403) {
                        val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                        lastMessage = msg?.takeIf { it.isNotBlank() } ?: "Akses ruangan ditolak (${resp.code})"
                        return@withContext Result.failure(IllegalStateException(lastMessage))
                    } else {
                        lastMessage = "HTTP ${resp.code} ($url)"
                    }
                }

                // GET fallback if server only handles GET /api/livekit/token?room=...&name=...
                val encodedRoom = URLEncoder.encode(roomCode, "UTF-8")
                val encodedName = URLEncoder.encode(displayName, "UTF-8")
                val encodedId = URLEncoder.encode(peerId, "UTF-8")
                val getUrl = "$url?room=$encodedRoom&roomName=$encodedRoom&name=$encodedName&identity=$encodedId"
                val getReq = Request.Builder()
                    .url(getUrl)
                    .get()
                    .apply {
                        if (!firebaseIdToken.isNullOrBlank()) {
                            addHeader("Authorization", "Bearer $firebaseIdToken")
                        }
                    }
                    .build()
                httpClient.newCall(getReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = parseTokenResponse(raw, baseUrl)
                        if (parsed != null) return@withContext Result.success(parsed)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastMessage = e.localizedMessage ?: "Network error"
            }
        }
        Result.failure(IllegalStateException(lastMessage))
    }

    private fun parseTokenResponse(raw: String, baseUrl: String): Pair<String, String>? {
        return runCatching {
            val obj = JSONObject(raw)
            val token = obj.optString("token")
                .ifBlank { obj.optString("accessToken") }
                .ifBlank { obj.optString("jwt") }
            if (token.isBlank()) return null
            val wsUrl = obj.optString("url")
                .ifBlank { obj.optString("wsUrl") }
                .ifBlank { obj.optString("livekitUrl") }
                .ifBlank { obj.optString("serverUrl") }
                .ifBlank { baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") }
            wsUrl to token
        }.getOrNull()
    }

    private suspend fun connectLiveKitRoom(
        wsUrl: String,
        token: String,
        baseUrl: String,
        camOn: Boolean,
        micOn: Boolean,
    ): Boolean {
        return try {
            val room = withContext(Dispatchers.Main) {
                LiveKit.create(appContext)
            }
            _liveKitRoom.value = room
            roomEventJob?.cancel()
            roomEventJob = scope.launch {
                room.events.collect { event ->
                    when (event) {
                        is RoomEvent.Connected -> {
                            _connectionMode.value = ServerConnectionMode.LIVEKIT
                            _connectionDetail.value = baseUrl
                            syncLiveKitState(room)
                        }
                        is RoomEvent.Disconnected -> {
                            _connectionMode.value = ServerConnectionMode.OFFLINE
                            _connectionDetail.value = event.reason?.name ?: "Terputus"
                            _remoteParticipants.value = emptyList()
                            _remoteVideoSlots.value = emptyList()
                            _localVideoPublication.value = null
                        }
                        is RoomEvent.ParticipantConnected,
                        is RoomEvent.ParticipantDisconnected,
                        is RoomEvent.TrackSubscribed,
                        is RoomEvent.TrackUnsubscribed,
                        is RoomEvent.TrackPublished,
                        is RoomEvent.TrackUnpublished,
                        is RoomEvent.TrackMuted,
                        is RoomEvent.TrackUnmuted,
                        is RoomEvent.ActiveSpeakersChanged,
                        is RoomEvent.ConnectionQualityChanged,
                        -> syncLiveKitState(room)
                        is RoomEvent.DataReceived -> handleLiveKitData(event.data, event.participant)
                        else -> Unit
                    }
                }
            }

            room.connect(
                url = wsUrl,
                token = token,
                options = ConnectOptions(audio = micOn, video = camOn),
            )
            runCatching { room.localParticipant.setMicrophoneEnabled(micOn) }
            runCatching { room.localParticipant.setCameraEnabled(camOn) }

            _connectionMode.value = ServerConnectionMode.LIVEKIT
            _connectionDetail.value = baseUrl
            syncLiveKitState(room)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "LiveKit connect failed for $wsUrl: ${e.message}")
            runCatching { _liveKitRoom.value?.disconnect() }
            _liveKitRoom.value = null
            roomEventJob?.cancel()
            roomEventJob = null
            false
        }
    }

    private fun syncLiveKitState(room: Room) {
        val localCamPub = room.localParticipant.getTrackPublication(Track.Source.CAMERA)
        _localVideoPublication.value = localCamPub

        val activeIds = room.activeSpeakers.map { it.identity?.value }.toSet()
        val remotes = room.remoteParticipants.values.toList()

        _remoteParticipants.value = remotes.map { remote ->
            val id = remote.identity?.value ?: remote.sid?.value ?: UUID.randomUUID().toString()
            val name = remote.name?.takeIf { it.isNotBlank() } ?: id
            val handRaised = runCatching {
                val meta = remote.metadata
                if (!meta.isNullOrBlank()) JSONObject(meta).optBoolean("handRaised", false) else false
            }.getOrDefault(false)
            Participant(
                id = id,
                name = name,
                camOn = remote.isCameraEnabled,
                micOn = remote.isMicrophoneEnabled,
                screenSharing = remote.isScreenShareEnabled,
                handRaised = handRaised,
                networkQuality = mapConnectionQuality(remote.connectionQuality),
                isLocal = false,
            )
        }

        val videoSlots = mutableListOf<RemoteVideoSlot>()
        remotes.forEach { remote ->
            val id = remote.identity?.value ?: remote.sid?.value ?: return@forEach
            val name = remote.name?.takeIf { it.isNotBlank() } ?: id
            val screenPub = remote.getTrackPublication(Track.Source.SCREEN_SHARE)
            val camPub = remote.getTrackPublication(Track.Source.CAMERA)
            val handRaised = runCatching {
                val meta = remote.metadata
                if (!meta.isNullOrBlank()) JSONObject(meta).optBoolean("handRaised", false) else false
            }.getOrDefault(false)

            if (screenPub?.track != null && !screenPub.muted) {
                videoSlots.add(
                    RemoteVideoSlot(
                        participantIdentity = "$id-screen",
                        displayName = "$name (Layar)",
                        participant = remote,
                        videoPublication = screenPub,
                        isScreenShare = true,
                        micOn = remote.isMicrophoneEnabled,
                        handRaised = handRaised,
                        isSpeaking = id in activeIds,
                    ),
                )
            }
            videoSlots.add(
                RemoteVideoSlot(
                    participantIdentity = id,
                    displayName = name,
                    participant = remote,
                    videoPublication = camPub,
                    isScreenShare = false,
                    micOn = remote.isMicrophoneEnabled,
                    handRaised = handRaised,
                    isSpeaking = id in activeIds,
                ),
            )
        }
        _remoteVideoSlots.value = videoSlots
    }

    private fun mapConnectionQuality(q: ConnectionQuality): NetworkQuality = when (q) {
        ConnectionQuality.EXCELLENT, ConnectionQuality.GOOD -> NetworkQuality.GOOD
        ConnectionQuality.POOR -> NetworkQuality.LOW
        else -> NetworkQuality.VERY_LOW
    }

    private suspend fun tryConnectWebSocket(
        baseUrl: String,
        roomCode: String,
        displayName: String,
        peerId: String,
        password: String,
    ): Boolean {
        val wsBase = baseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val wsUrls = listOf("$wsBase/ws", wsBase)

        for (wsUrl in wsUrls) {
            val result = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                var settled = false
                val req = Request.Builder().url(wsUrl).build()
                val ws = httpClient.newWebSocket(
                    req,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            activeWebSocket = webSocket
                            _connectionMode.value = ServerConnectionMode.WEBSOCKET
                            _connectionDetail.value = baseUrl
                            val joinPayload = JSONObject().apply {
                                put("type", "join")
                                put("roomCode", roomCode)
                                put("roomId", roomCode)
                                put("room", roomCode)
                                put("peerId", peerId)
                                put("name", displayName)
                                put("displayName", displayName)
                                if (password.isNotBlank()) put("password", password)
                            }
                            webSocket.send(joinPayload.toString())
                            if (!settled && cont.isActive) {
                                settled = true
                                cont.resumeWith(Result.success(true))
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            handleWebSocketMessage(text)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            Log.w(TAG, "WebSocket failed ($wsUrl): ${t.message}")
                            if (!settled && cont.isActive) {
                                settled = true
                                cont.resumeWith(Result.success(false))
                            } else if (activeWebSocket === webSocket) {
                                _connectionMode.value = ServerConnectionMode.ERROR
                                _connectionDetail.value = t.localizedMessage ?: "Koneksi WebSocket terputus"
                            }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (activeWebSocket === webSocket) {
                                activeWebSocket = null
                                _connectionMode.value = ServerConnectionMode.OFFLINE
                            }
                        }
                    },
                )
                cont.invokeOnCancellation {
                    ws.cancel()
                }
            }
            if (result) return true
        }
        return false
    }

    private fun handleLiveKitData(data: ByteArray, sender: RemoteParticipant?) {
        val text = runCatching { data.toString(Charsets.UTF_8) }.getOrNull() ?: return
        handleSignalingJson(
            raw = text,
            fallbackSenderId = sender?.identity?.value ?: "remote",
            fallbackSenderName = sender?.name?.takeIf { it.isNotBlank() } ?: "Peserta",
        )
    }

    private fun handleWebSocketMessage(raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val type = obj.optString("type")
        when (type) {
            "peers", "room-state", "room_state" -> {
                wsPeerMap.clear()
                val arr = obj.optJSONArray("peers") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val id = p.optString("peerId").ifBlank { p.optString("id") }
                    if (id.isBlank() || id == currentPeerId) continue
                    wsPeerMap[id] = Participant(
                        id = id,
                        name = p.optString("name").ifBlank { p.optString("displayName", "Peserta") },
                        camOn = p.optBoolean("camOn", false),
                        micOn = p.optBoolean("micOn", true),
                        handRaised = p.optBoolean("handRaised", false),
                        isLocal = false,
                    )
                }
                _remoteParticipants.value = wsPeerMap.values.toList()
            }
            "peer-joined", "peer_joined", "user-joined" -> {
                val id = obj.optString("peerId").ifBlank { obj.optString("id") }
                if (id.isNotBlank() && id != currentPeerId) {
                    wsPeerMap[id] = Participant(
                        id = id,
                        name = obj.optString("name").ifBlank { obj.optString("displayName", "Peserta") },
                        camOn = obj.optBoolean("camOn", false),
                        micOn = obj.optBoolean("micOn", true),
                        handRaised = obj.optBoolean("handRaised", false),
                        isLocal = false,
                    )
                    _remoteParticipants.value = wsPeerMap.values.toList()
                }
            }
            "peer-left", "peer_left", "user-left" -> {
                val id = obj.optString("peerId").ifBlank { obj.optString("id") }
                if (wsPeerMap.remove(id) != null) {
                    _remoteParticipants.value = wsPeerMap.values.toList()
                }
            }
            "peer-updated", "media-state", "hand" -> {
                val id = obj.optString("peerId").ifBlank { obj.optString("id") }
                val existing = wsPeerMap[id]
                if (existing != null) {
                    wsPeerMap[id] = existing.copy(
                        camOn = if (obj.has("camOn")) obj.optBoolean("camOn") else existing.camOn,
                        micOn = if (obj.has("micOn")) obj.optBoolean("micOn") else existing.micOn,
                        handRaised = if (obj.has("handRaised")) obj.optBoolean("handRaised") else existing.handRaised,
                    )
                    _remoteParticipants.value = wsPeerMap.values.toList()
                }
            }
            "error" -> {
                val msg = obj.optString("message").ifBlank { obj.optString("error", "Server error") }
                _incomingEvents.tryEmit(RoomNetworkEvent.ErrorNotice(msg))
            }
            else -> handleSignalingJson(raw, "remote", "Peserta")
        }
    }

    private fun handleSignalingJson(raw: String, fallbackSenderId: String, fallbackSenderName: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val type = obj.optString("type")
        when (type) {
            "chat", "chat-message" -> {
                val senderId = obj.optString("senderId").ifBlank { fallbackSenderId }
                if (senderId == currentPeerId) return
                val senderName = obj.optString("senderName")
                    .ifBlank { obj.optString("name", fallbackSenderName) }
                val text = obj.optString("text").ifBlank { obj.optString("message") }
                if (text.isNotBlank()) {
                    _incomingEvents.tryEmit(
                        RoomNetworkEvent.Chat(
                            ChatMessage(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                senderId = senderId,
                                senderName = senderName,
                                text = text,
                                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            ),
                        ),
                    )
                }
            }
            "annotation-stroke", "stroke" -> {
                val senderId = obj.optString("senderId").ifBlank { fallbackSenderId }
                if (senderId == currentPeerId) return
                val ptsArr = obj.optJSONArray("points") ?: return
                val points = buildList {
                    for (i in 0 until ptsArr.length()) {
                        val pt = ptsArr.optJSONObject(i) ?: continue
                        add(NormalizedPoint(pt.optDouble("x").toFloat(), pt.optDouble("y").toFloat()))
                    }
                }
                if (points.isEmpty()) return
                val toolName = obj.optString("tool", AnnotationTool.PEN.name)
                val tool = enumValues<AnnotationTool>().firstOrNull { it.name == toolName } ?: AnnotationTool.PEN
                _incomingEvents.tryEmit(
                    RoomNetworkEvent.Stroke(
                        AnnotationStroke(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            senderId = senderId,
                            senderName = obj.optString("senderName", fallbackSenderName),
                            tool = tool,
                            colorHex = obj.optLong("colorHex", 0xFFEF4444L),
                            widthDp = obj.optDouble("widthDp", 3.5).toFloat(),
                            points = points,
                        ),
                    ),
                )
            }
            "annotation-clear" -> {
                _incomingEvents.tryEmit(RoomNetworkEvent.ClearStrokes(fallbackSenderId))
            }
        }
    }

    suspend fun setMicrophoneEnabled(enabled: Boolean) {
        val room = _liveKitRoom.value
        if (room != null) {
            runCatching {
                room.localParticipant.setMicrophoneEnabled(enabled)
                syncLiveKitState(room)
            }
        }
        sendWsPayload(
            JSONObject().apply {
                put("type", "media-state")
                put("roomCode", currentRoomCode)
                put("peerId", currentPeerId)
                put("micOn", enabled)
            },
        )
    }

    suspend fun setCameraEnabled(enabled: Boolean) {
        val room = _liveKitRoom.value
        if (room != null) {
            runCatching {
                room.localParticipant.setCameraEnabled(enabled)
                syncLiveKitState(room)
            }
        }
        sendWsPayload(
            JSONObject().apply {
                put("type", "media-state")
                put("roomCode", currentRoomCode)
                put("peerId", currentPeerId)
                put("camOn", enabled)
            },
        )
    }

    fun switchCamera() {
        val room = _liveKitRoom.value ?: return
        val localTrack = room.localParticipant.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack
        runCatching { localTrack?.switchCamera() }
    }

    fun sendChat(message: ChatMessage) {
        val payload = JSONObject().apply {
            put("type", "chat")
            put("id", message.id)
            put("roomCode", currentRoomCode)
            put("senderId", message.senderId)
            put("senderName", message.senderName)
            put("text", message.text)
            put("timestamp", message.timestamp)
        }
        publishData(payload)
    }

    fun sendHandRaised(raised: Boolean) {
        val payload = JSONObject().apply {
            put("type", "hand")
            put("roomCode", currentRoomCode)
            put("peerId", currentPeerId)
            put("handRaised", raised)
        }
        publishData(payload)
    }

    fun sendAnnotationStroke(stroke: AnnotationStroke) {
        val pts = JSONArray().apply {
            stroke.points.forEach { p ->
                put(JSONObject().apply {
                    put("x", p.x.toDouble())
                    put("y", p.y.toDouble())
                })
            }
        }
        val payload = JSONObject().apply {
            put("type", "annotation-stroke")
            put("id", stroke.id)
            put("roomCode", currentRoomCode)
            put("senderId", stroke.senderId)
            put("senderName", stroke.senderName)
            put("tool", stroke.tool.name)
            put("colorHex", stroke.colorHex)
            put("widthDp", stroke.widthDp.toDouble())
            put("points", pts)
        }
        publishData(payload)
    }

    fun sendClearStrokes() {
        val payload = JSONObject().apply {
            put("type", "annotation-clear")
            put("roomCode", currentRoomCode)
            put("senderId", currentPeerId)
        }
        publishData(payload)
    }

    private fun publishData(payload: JSONObject) {
        sendWsPayload(payload)
        val room = _liveKitRoom.value ?: return
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        scope.launch {
            runCatching {
                room.localParticipant.publishData(
                    data = bytes,
                    reliability = DataPublishReliability.RELIABLE,
                )
            }
        }
    }

    private fun sendWsPayload(payload: JSONObject) {
        runCatching { activeWebSocket?.send(payload.toString()) }
    }

    fun disconnect() {
        roomEventJob?.cancel()
        roomEventJob = null
        runCatching { _liveKitRoom.value?.disconnect() }
        _liveKitRoom.value = null
        runCatching { activeWebSocket?.close(1000, "Leave") }
        activeWebSocket = null
        wsPeerMap.clear()
        _remoteParticipants.value = emptyList()
        _remoteVideoSlots.value = emptyList()
        _localVideoPublication.value = null
        _connectionMode.value = ServerConnectionMode.OFFLINE
        _connectionDetail.value = ""
    }

    companion object {
        private const val TAG = "MeetingNetworkClient"

        fun normalizeServerUrl(raw: String): String {
            var trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed = "https://$trimmed"
            }
            return trimmed
        }
    }
}
