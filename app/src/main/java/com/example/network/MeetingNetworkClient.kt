package com.example.network

import android.content.Context
import android.util.Log
import com.example.data.DEFAULT_SERVER_URL
import com.example.data.FirestoreRepository
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.ChatMessage
import com.example.model.CloudflareSfuAdminConfig
import com.example.model.CloudflareTrackMeta
import com.example.model.DualSfuCapacityStatus
import com.example.model.LiveKitTurnSyncState
import com.example.model.NetworkQuality
import com.example.model.NormalizedPoint
import com.example.model.Participant
import com.example.model.PresentationLayoutMode
import com.example.model.RemoteDocumentState
import com.example.model.RemoteSnapshotState
import com.example.model.ScreenRelayFrame
import com.example.model.ServerConnectionMode
import com.example.model.SfuProvider
import com.example.model.TurnServerConfig
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.ConnectionQuality
import com.example.service.MeetingAudioService
import io.livekit.android.room.track.LocalAudioTrack
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.RemoteTrackPublication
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import livekit.org.webrtc.PeerConnection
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
    val camOn: Boolean,
    val micOn: Boolean,
    val handRaised: Boolean,
    val isSpeaking: Boolean,
)

sealed interface RoomNetworkEvent {
    data class Chat(val message: ChatMessage) : RoomNetworkEvent
    data class ChatHistory(val messages: List<ChatMessage>) : RoomNetworkEvent
    data class Stroke(val stroke: AnnotationStroke) : RoomNetworkEvent
    data class StrokeHistory(val strokes: List<AnnotationStroke>) : RoomNetworkEvent
    data class RemoveStroke(val strokeId: String) : RoomNetworkEvent
    data class ClearStrokes(val scopeKey: String?) : RoomNetworkEvent
    data class HostChanged(val hostPeerId: String?) : RoomNetworkEvent
    data class PasswordStatus(val hasPassword: Boolean) : RoomNetworkEvent
    data class DocumentUpdated(val document: RemoteDocumentState?) : RoomNetworkEvent
    data class DocumentsUpdated(
        val documents: List<RemoteDocumentState>,
        val activeDocId: String? = null,
    ) : RoomNetworkEvent
    data class DocumentPageChanged(val docId: String, val pageIndex: Int) : RoomNetworkEvent
    data class SnapshotUpdated(val snapshot: RemoteSnapshotState?) : RoomNetworkEvent
    data class ScreenRelayUpdated(val frame: ScreenRelayFrame?) : RoomNetworkEvent
    data class ScreenRelayStopped(val senderId: String) : RoomNetworkEvent
    data class PresentationLayoutChanged(val layout: PresentationLayoutMode) : RoomNetworkEvent
    data class LocalQualityChanged(val quality: NetworkQuality) : RoomNetworkEvent
    data class LocalMediaStateChanged(val micOn: Boolean? = null, val camOn: Boolean? = null) : RoomNetworkEvent
    data class ModerationAction(val action: String, val byName: String? = null) : RoomNetworkEvent
    data class TtsAudioReceived(val senderName: String, val text: String, val audioBase64: String) : RoomNetworkEvent
    data class RecordingNotice(val started: Boolean) : RoomNetworkEvent
    data class RoomEnded(val byName: String?) : RoomNetworkEvent
    data class ErrorNotice(val message: String) : RoomNetworkEvent
}

private data class LiveKitTokenPayload(
    val wsUrl: String,
    val token: String,
    val fallbackToMesh: Boolean,
    val conflictCloudflare: Boolean = false,
)

/**
 * Real-time client implementing the exact Zii You! production protocol on `https://ziiyou.web.id`:
 *
 * 1. Connect WebSocket `wss://ziiyou.web.id/ws` FIRST and send `room:join`.
 * 2. On `room:state` (or `rtc:sfu-status`), when `sfuStatus.enabled == true`, call
 *    `POST https://ziiyou.web.id/api/livekit/token` with `{"roomId", "peerId"}` to obtain the
 *    live server-configured LiveKit URL & token (automatically follows any updated LiveKit server).
 * 3. For `*.livekit.cloud`, let LiveKit Cloud manage its own built-in TURN/ICE relays (matching web),
 *    while still syncing `/api/turn-config` + `/api/server/media-health` + Firestore `turnSettings/default`
 *    for self-hosted LiveKit servers and diagnostics.
 * 4. Full room event parity: `room:host-changed`, `rtc:visible-peers`, `network:quality`,
 *    `document:updated/page/clear`, `snapshot:updated/share/clear`, `screen:relay-frame/stop`,
 *    `presentation:layout`, `annotation:add/remove/clear` (with `scopeKey`), `chat:send/message`,
 *    `recording:notice`, `tts:audio`, and `room:end-all`.
 */
class MeetingNetworkClient(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _connectionMode = MutableStateFlow(ServerConnectionMode.OFFLINE)
    val connectionMode: StateFlow<ServerConnectionMode> = _connectionMode.asStateFlow()

    private val _connectionDetail = MutableStateFlow("")
    val connectionDetail: StateFlow<String> = _connectionDetail.asStateFlow()

    private val _activeServerHost = MutableStateFlow(DEFAULT_SERVER_URL)
    val activeServerHost: StateFlow<String> = _activeServerHost.asStateFlow()

    private val _syncState = MutableStateFlow(LiveKitTurnSyncState(serverUrl = DEFAULT_SERVER_URL))
    val syncState: StateFlow<LiveKitTurnSyncState> = _syncState.asStateFlow()

    private val _remoteParticipants = MutableStateFlow<List<Participant>>(emptyList())
    val remoteParticipants: StateFlow<List<Participant>> = _remoteParticipants.asStateFlow()

    private val _liveKitRoom = MutableStateFlow<Room?>(null)
    val liveKitRoom: StateFlow<Room?> = _liveKitRoom.asStateFlow()

    private val _remoteVideoSlots = MutableStateFlow<List<RemoteVideoSlot>>(emptyList())
    val remoteVideoSlots: StateFlow<List<RemoteVideoSlot>> = _remoteVideoSlots.asStateFlow()

    private val _localVideoPublication = MutableStateFlow<TrackPublication?>(null)
    val localVideoPublication: StateFlow<TrackPublication?> = _localVideoPublication.asStateFlow()

    private val _incomingEvents = MutableSharedFlow<RoomNetworkEvent>(extraBufferCapacity = 96)
    val incomingEvents: SharedFlow<RoomNetworkEvent> = _incomingEvents.asSharedFlow()

    val cloudflareSfuClient = CloudflareSfuClient(
        appContext = appContext,
        httpClient = httpClient,
        onLocalTracksUpdated = { tracks -> sendCfTracksUpdated(tracks) },
        onConnectionStateChanged = { stateLabel ->
            if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                when (stateLabel) {
                    "CONNECTED", "COMPLETED" -> {
                        _connectionMode.value = ServerConnectionMode.CLOUDFLARE
                        _connectionDetail.value = "Server (ziiyou.web.id)"
                    }
                    "CHECKING", "CONNECTING" -> {
                        if (_connectionMode.value != ServerConnectionMode.CLOUDFLARE) {
                            _connectionMode.value = ServerConnectionMode.CONNECTING
                        }
                        _connectionDetail.value = "Menghubungkan ke server..."
                    }
                    "FAILED" -> {
                        _connectionDetail.value = "Koneksi server terganggu, mencoba ulang..."
                    }
                }
            }
        },
    )
    val cfRemoteVideoSlots: StateFlow<List<CfRemoteVideoSlot>> = cloudflareSfuClient.remoteVideoSlots
    val cfLocalVideoTrack: StateFlow<livekit.org.webrtc.VideoTrack?> = cloudflareSfuClient.localVideoTrack
    val cfEglBaseContext: livekit.org.webrtc.EglBase.Context
        get() = cloudflareSfuClient.eglBaseContext

    private var roomEventJob: Job? = null
    private var heartbeatJob: Job? = null
    private var audioWatchdogJob: Job? = null
    private var roomStateTimeoutJob: Job? = null
    private var liveKitConnectJob: Job? = null
    private var cloudflareConnectJob: Job? = null
    private var activeWebSocket: WebSocket? = null
    private var sessionNonce: Long = 0L
    private val mediaMutex = Mutex()

    private var currentRoomCode: String = ""
    private var currentPeerId: String = ""
    private var currentDisplayName: String = ""
    private var currentCamOn: Boolean = false
    private var currentMicOn: Boolean = false
    private var currentScreenSharing: Boolean = false
    private var currentHandRaised: Boolean = false
    private var currentIsCreator: Boolean = false
    private var currentUserUid: String = ""
    private var currentQuality: NetworkQuality = NetworkQuality.GOOD
    private var lastVisiblePeersKey: String = ""
    private var sfuEnabledInRoom: Boolean = false

    @Volatile
    private var assignedRoomProvider: SfuProvider? = null
    @Volatile
    private var roomStateReceived: Boolean = false
    private val cfTrackDirectory = LinkedHashMap<String, CloudflareTrackMeta>()
    private var liveKitRetryAttempt: Int = 0
    private var cloudflareRetryAttempt: Int = 0
    private val wsPeerMap = LinkedHashMap<String, Participant>()
    private var lastReportedLocalMicDead: Boolean = false
    private var lastReportedLocalCamDead: Boolean = false

    @Volatile
    private var cachedTurnConfigs: List<TurnServerConfig> = emptyList()

    @Volatile
    private var cachedLiveKitUrl: String = ""

    fun getOkHttpClient(): OkHttpClient = httpClient

    /**
     * Imports live SFU (LiveKit) & TURN configuration directly from `https://ziiyou.web.id`
     * (`/api/livekit/status`, `/api/server/media-health`, `/api/turn-config`) and Firestore
     * `turnSettings/default`.
     */
    suspend fun refreshLiveKitAndTurn(
        firestore: FirestoreRepository,
        @Suppress("UNUSED_PARAMETER") firebaseIdToken: String?,
        @Suppress("UNUSED_PARAMETER") domainTransitionHost: String? = null,
    ): LiveKitTurnSyncState = withContext(Dispatchers.IO) {
        val prev = _syncState.value
        _syncState.value = prev.copy(
            serverUrl = DEFAULT_SERVER_URL,
            isRefreshing = true,
        )

        val collectedTurn = mutableListOf<TurnServerConfig>()
        var detectedLkUrl = ""
        var lkReady = false
        var lkAuthValid = true
        var lkStatus = ""
        var turnHealthNote = ""
        var serverHasIssue = false

        var detectedProvider = ""
        var detectedRoutingMode = "auto"
        var detectedCfEnabled = false
        var detectedCfConfigured = false
        var detectedCfAppId = ""
        var detectedCapacity: DualSfuCapacityStatus? = null

        // 1. Dual SFU status straight from https://ziiyou.web.id/api/livekit/status
        runCatching {
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/livekit/status")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val enabled = obj.optBoolean("enabled", false)
                    val configured = obj.optBoolean("configured", false)
                    val authValid = obj.optBoolean("authValid", configured)
                    lkAuthValid = authValid
                    val url = obj.optString("url").trim()
                    if (url.isNotBlank()) detectedLkUrl = url
                    detectedProvider = obj.optString("provider").trim()
                    detectedRoutingMode = obj.optString("routingMode").ifBlank { "auto" }
                    detectedCfEnabled = obj.optBoolean("cloudflareEnabled", false)
                    detectedCfConfigured = obj.optBoolean("cloudflareConfigured", false)
                    detectedCfAppId = obj.optString("cloudflareAppId").trim()
                    detectedCapacity = parseCapacityJson(obj.optJSONObject("capacity"))
                    if (enabled && configured && authValid && url.isNotBlank()) {
                        lkReady = true
                        lkStatus = "SFU aktif: ${url.removePrefix("wss://").removePrefix("https://")}"
                    } else if (!enabled) {
                        lkStatus = "LiveKit SFU nonaktif di server (mode Mesh/WS)"
                    } else if (!authValid) {
                        serverHasIssue = true
                        lkStatus = "Kredensial LiveKit tidak valid di server"
                    }
                } else {
                    serverHasIssue = true
                    lkStatus = "Status LiveKit HTTP ${resp.code}"
                }
            }
        }.onFailure { err ->
            serverHasIssue = true
            lkStatus = err.localizedMessage ?: "Gagal cek status LiveKit"
        }

        // 2. Combined server media health straight from https://ziiyou.web.id/api/server/media-health
        runCatching {
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/server/media-health")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val health = root.optJSONObject("health")
                    if (health?.optBoolean("hasIssue", false) == true) {
                        serverHasIssue = true
                    }
                    val sfu = health?.optJSONObject("sfu")
                    if (sfu != null) {
                        val sfuUrl = sfu.optString("url").trim()
                        val sfuHealthy = sfu.optBoolean("healthy", false)
                        val sfuEnabled = sfu.optBoolean("enabled", false)
                        if (sfuUrl.isNotBlank()) detectedLkUrl = sfuUrl
                        if (sfuEnabled && sfuHealthy && lkAuthValid) {
                            lkReady = true
                            lkStatus = "SFU sehat (${sfuUrl.removePrefix("wss://")})"
                        } else if (!sfuHealthy && sfu.optString("error").isNotBlank()) {
                            serverHasIssue = true
                            lkStatus = "SFU gangguan: ${sfu.optString("error")}"
                        }
                    }
                    val turn = health?.optJSONObject("turn")
                    if (turn != null) {
                        val healthy = turn.optBoolean("healthy", false)
                        val udpOk = turn.optBoolean("udpOk", false)
                        val tcpOk = turn.optBoolean("tcpOk", false)
                        if (healthy) {
                            val proto = buildList {
                                if (udpOk) add("UDP")
                                if (tcpOk) add("TCP")
                            }.joinToString("/")
                            turnHealthNote = if (proto.isNotBlank()) "sehat ($proto)" else "sehat"
                        } else if (turn.optString("error").isNotBlank()) {
                            turnHealthNote = "gangguan"
                            serverHasIssue = true
                        }
                    }
                }
            }
        }

        // 3. TURN config from https://ziiyou.web.id/api/turn-config
        runCatching {
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/turn-config")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val turnObj = obj.optJSONObject("turnConfig") ?: obj
                    parseTurnObject(turnObj, "ziiyou.web.id")?.let { collectedTurn.add(it) }
                }
            }
        }

        // 4. TURN config from Firestore turnSettings/default (participant-readable per firestore.rules)
        runCatching { firestore.getTurnSettings() }.getOrNull()?.let { fsTurn ->
            val formatted = expandTurnUrls(fsTurn.urls)
            if (formatted.isNotEmpty()) {
                collectedTurn.add(fsTurn.copy(urls = formatted))
            }
        }

        cachedTurnConfigs = collectedTurn.toList()
        cachedLiveKitUrl = detectedLkUrl

        val primaryTurn = collectedTurn.firstOrNull { it.urls.isNotEmpty() }
        val turnReady = primaryTurn != null
        val turnStatusText = when {
            primaryTurn != null && turnHealthNote.isNotBlank() -> "TURN $turnHealthNote (${primaryTurn.source})"
            primaryTurn != null -> "TURN aktif (${primaryTurn.source})"
            else -> "STUN publik (TURN belum tersedia)"
        }

        val next = LiveKitTurnSyncState(
            serverUrl = DEFAULT_SERVER_URL,
            liveKitReady = lkReady,
            liveKitAuthValid = lkAuthValid,
            liveKitUrl = detectedLkUrl.ifBlank { DEFAULT_SERVER_URL },
            liveKitStatus = lkStatus.ifBlank {
                if (lkReady) "LiveKit tersinkron dari ziiyou.web.id"
                else "Menunggu status dari ziiyou.web.id"
            },
            turnReady = turnReady,
            turnUrl = primaryTurn?.urls?.firstOrNull().orEmpty().ifBlank { "stun:stun.l.google.com:19302" },
            turnStatus = turnStatusText,
            serverHasIssue = serverHasIssue,
            isRefreshing = false,
            lastSyncedAt = System.currentTimeMillis(),
            activeProvider = detectedProvider,
            routingMode = detectedRoutingMode,
            cloudflareEnabled = detectedCfEnabled,
            cloudflareConfigured = detectedCfConfigured,
            cloudflareAppId = detectedCfAppId,
            capacity = detectedCapacity,
        )
        _syncState.value = next
        next
    }

    suspend fun fetchCloudflareSfuAdminConfig(
        firebaseIdToken: String,
    ): Result<CloudflareSfuAdminConfig> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/admin/cloudflare-sfu-config")
                .header("Authorization", "Bearer $firebaseIdToken")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (resp.isSuccessful) {
                    Result.success(parseAdminDualSfuConfig(obj))
                } else {
                    val err = obj.optString("error").ifBlank { "HTTP ${resp.code}" }
                    Result.failure(IllegalStateException(err))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveCloudflareSfuAdminConfig(
        firebaseIdToken: String,
        enabled: Boolean,
        appId: String,
        appSecret: String?,
        clearSecret: Boolean,
        routingMode: String,
        maxLiveKitParticipants: Int,
        autoSwitchThreshold: Int,
        resetToEnv: Boolean = false,
    ): Result<CloudflareSfuAdminConfig> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                if (resetToEnv) {
                    put("resetToEnv", true)
                } else {
                    put("enabled", enabled)
                    put("appId", appId.trim())
                    if (!appSecret.isNullOrBlank()) {
                        put("appSecret", appSecret.trim())
                    }
                    if (clearSecret) {
                        put("clearSecret", true)
                    }
                    put("routingMode", routingMode)
                    put("maxLiveKitParticipants", maxLiveKitParticipants.coerceIn(1, 10000))
                    put("autoSwitchThreshold", autoSwitchThreshold.coerceIn(1, maxLiveKitParticipants.coerceAtLeast(1)))
                }
            }
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/admin/cloudflare-sfu-config")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (resp.isSuccessful) {
                    Result.success(parseAdminDualSfuConfig(obj))
                } else {
                    val err = obj.optString("error").ifBlank { "HTTP ${resp.code}" }
                    Result.failure(IllegalStateException(err))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testCloudflareSfuAdminConfig(
        firebaseIdToken: String,
        appId: String,
        appSecret: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                if (appId.isNotBlank()) put("appId", appId.trim())
                if (!appSecret.isNullOrBlank()) put("appSecret", appSecret.trim())
            }
            val req = Request.Builder()
                .url("$DEFAULT_SERVER_URL/api/admin/cloudflare-sfu-test")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (resp.isSuccessful && obj.optBoolean("ok", true)) {
                    val msg = obj.optString("message").ifBlank { "Koneksi Cloudflare Realtime SFU berhasil!" }
                    Result.success(msg)
                } else {
                    val err = obj.optString("error").ifBlank { "Gagal menguji Cloudflare (HTTP ${resp.code})" }
                    Result.failure(IllegalStateException(err))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseCapacityJson(obj: JSONObject?): DualSfuCapacityStatus? {
        if (obj == null) return null
        val maxLk = obj.optInt("maxLiveKitParticipants", 100).coerceAtLeast(1)
        val activeLk = obj.optInt("livekitActiveParticipants", 0).coerceAtLeast(0)
        return DualSfuCapacityStatus(
            routingMode = obj.optString("routingMode").ifBlank { "auto" },
            maxLiveKitParticipants = maxLk,
            autoSwitchThreshold = obj.optInt("autoSwitchThreshold", 90).coerceIn(1, maxLk),
            livekitActiveParticipants = activeLk,
            livekitRemaining = obj.optInt("livekitRemaining", (maxLk - activeLk).coerceAtLeast(0)).coerceAtLeast(0),
            cloudflareActiveParticipants = obj.optInt("cloudflareActiveParticipants", 0).coerceAtLeast(0),
            p2pActiveParticipants = obj.optInt("p2pActiveParticipants", 0).coerceAtLeast(0),
            livekitRoomsCount = obj.optInt("livekitRoomsCount", 0).coerceAtLeast(0),
            cloudflareRoomsCount = obj.optInt("cloudflareRoomsCount", 0).coerceAtLeast(0),
            p2pRoomsCount = obj.optInt("p2pRoomsCount", 0).coerceAtLeast(0),
            nextRoomProvider = obj.optString("nextRoomProvider").ifBlank { "livekit" },
        )
    }

    private fun parseAdminDualSfuConfig(root: JSONObject): CloudflareSfuAdminConfig {
        val cfg = root.optJSONObject("config") ?: root
        val cap = parseCapacityJson(root.optJSONObject("capacity") ?: cfg.optJSONObject("capacity"))
            ?: DualSfuCapacityStatus()
        val maxLk = cfg.optInt("maxLiveKitParticipants", cap.maxLiveKitParticipants).coerceAtLeast(1)
        return CloudflareSfuAdminConfig(
            enabled = cfg.optBoolean("enabled", false),
            appId = cfg.optString("appId").trim(),
            hasSecret = cfg.optBoolean("hasSecret", false),
            routingMode = cfg.optString("routingMode").ifBlank { cap.routingMode },
            maxLiveKitParticipants = maxLk,
            autoSwitchThreshold = cfg.optInt("autoSwitchThreshold", cap.autoSwitchThreshold).coerceIn(1, maxLk),
            capacity = cap,
            source = cfg.optString("source").ifBlank { root.optString("source") },
        )
    }

    private fun parseCfTracksArray(arr: JSONArray?): List<CloudflareTrackMeta> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val peerId = item.optString("peerId").trim()
                val sid = item.optString("sessionId").trim()
                val trackName = item.optString("trackName").trim()
                val kind = item.optString("kind").trim().lowercase()
                val source = item.optString("source").trim().lowercase()
                if (peerId.isNotBlank() && sid.isNotBlank() && trackName.isNotBlank()) {
                    add(CloudflareTrackMeta(peerId, sid, trackName, kind, source))
                }
            }
        }
    }

    suspend fun connectToRoom(
        @Suppress("UNUSED_PARAMETER") serverUrl: String,
        @Suppress("UNUSED_PARAMETER") domainTransitionHost: String?,
        roomCode: String,
        displayName: String,
        localPeerId: String,
        password: String,
        firebaseIdToken: String?,
        firestore: FirestoreRepository,
        camOn: Boolean,
        micOn: Boolean,
        screenSharing: Boolean = false,
        handRaised: Boolean = false,
        isCreator: Boolean = false,
        userUid: String = "",
    ) {
        disconnect()
        val mySession = ++sessionNonce
        currentRoomCode = roomCode
        currentPeerId = localPeerId
        currentDisplayName = displayName
        currentCamOn = camOn
        currentMicOn = micOn
        currentScreenSharing = screenSharing
        currentHandRaised = handRaised
        currentIsCreator = isCreator
        currentUserUid = userUid
        currentQuality = NetworkQuality.GOOD
        lastVisiblePeersKey = ""
        sfuEnabledInRoom = false
        liveKitRetryAttempt = 0
        cloudflareRetryAttempt = 0
        roomStateReceived = false

        _connectionMode.value = ServerConnectionMode.CONNECTING
        _activeServerHost.value = DEFAULT_SERVER_URL
        _connectionDetail.value = "Menghubungkan ke server..."

        // Refresh live server/TURN config quickly if cache is empty without blocking join on slow networks.
        if (cachedTurnConfigs.isEmpty() || cachedLiveKitUrl.isBlank()) {
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(3_500L) {
                    refreshLiveKitAndTurn(firestore, firebaseIdToken)
                }
            }
        }
        if (mySession != sessionNonce) return

        val wsUrl = DEFAULT_SERVER_URL.replaceFirst("https://", "wss://") + "/ws"
        val joinPayload = JSONObject().apply {
            put("type", "room:join")
            put("roomId", roomCode)
            put("password", password)
            put("peerId", localPeerId)
            put("name", displayName)
            put("camOn", camOn)
            put("micOn", micOn)
            put("screenSharing", screenSharing)
            put("handRaised", handRaised)
            put("networkQuality", networkQualityToWire(currentQuality))
            put("isCreator", isCreator)
            put("userUid", userUid)
        }

        var opened = false
        val maxWsAttempts = 3
        for (attempt in 1..maxWsAttempts) {
            if (mySession != sessionNonce) return
            if (attempt > 1) {
                _connectionMode.value = ServerConnectionMode.CONNECTING
                _connectionDetail.value = "Menghubungkan ulang ke server ($attempt/$maxWsAttempts)..."
                delay(900L * (attempt - 1))
                if (mySession != sessionNonce) return
            }
            opened = openWebSocketOnce(mySession, wsUrl, joinPayload)
            if (opened) break
        }

        if (!opened && mySession == sessionNonce && _connectionMode.value != ServerConnectionMode.ERROR) {
            _connectionMode.value = ServerConnectionMode.ERROR
            _connectionDetail.value = "Tidak dapat terhubung ke server ziiyou.web.id"
        }
    }

    private suspend fun openWebSocketOnce(
        mySession: Long,
        wsUrl: String,
        joinPayload: JSONObject,
    ): Boolean = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val req = Request.Builder().url(wsUrl).build()
        var settled = false
        val ws = httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (mySession != sessionNonce) {
                        webSocket.close(1000, "Stale session")
                        if (!settled && cont.isActive) {
                            settled = true
                            cont.resumeWith(Result.success(false))
                        }
                        return
                    }
                    activeWebSocket = webSocket
                    // Stay in CONNECTING until room:state arrives and media server connects.
                    _connectionMode.value = ServerConnectionMode.CONNECTING
                    _connectionDetail.value = "Menyiapkan koneksi ruangan..."

                    webSocket.send(joinPayload.toString())
                    startHeartbeat(mySession, webSocket)
                    startAudioWatchdog(mySession)
                    startRoomStateWatchdog(mySession, webSocket, joinPayload)

                    if (!settled && cont.isActive) {
                        settled = true
                        cont.resumeWith(Result.success(true))
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (mySession != sessionNonce || activeWebSocket !== webSocket) return
                    handleWebSocketMessage(mySession, text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.w(TAG, "WebSocket failed ($wsUrl): ${t.message}")
                    if (mySession != sessionNonce) {
                        if (!settled && cont.isActive) {
                            settled = true
                            cont.resumeWith(Result.success(false))
                        }
                        return
                    }
                    val hadOpenedBeforeFailure = settled
                    if (!settled && cont.isActive) {
                        settled = true
                        cont.resumeWith(Result.success(false))
                    }
                    if (hadOpenedBeforeFailure && (activeWebSocket === webSocket || activeWebSocket == null)) {
                        heartbeatJob?.cancel()
                        heartbeatJob = null
                        roomStateTimeoutJob?.cancel()
                        roomStateTimeoutJob = null
                        activeWebSocket = null
                        _connectionMode.value = ServerConnectionMode.ERROR
                        _connectionDetail.value = t.localizedMessage
                            ?: "Gagal terhubung ke server ziiyou.web.id"
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (mySession == sessionNonce && activeWebSocket === webSocket) {
                        heartbeatJob?.cancel()
                        heartbeatJob = null
                        roomStateTimeoutJob?.cancel()
                        roomStateTimeoutJob = null
                        activeWebSocket = null
                        if (_liveKitRoom.value == null &&
                            !cloudflareSfuClient.isActive() &&
                            _connectionMode.value != ServerConnectionMode.ERROR
                        ) {
                            _connectionMode.value = ServerConnectionMode.OFFLINE
                            _connectionDetail.value = reason.ifBlank { "Koneksi ke server ditutup" }
                        }
                    }
                }
            },
        )
        cont.invokeOnCancellation {
            if (!settled) ws.cancel()
        }
    }

    private fun startRoomStateWatchdog(
        mySession: Long,
        webSocket: WebSocket,
        joinPayload: JSONObject,
    ) {
        roomStateTimeoutJob?.cancel()
        roomStateTimeoutJob = scope.launch {
            delay(4_500L)
            if (mySession != sessionNonce || activeWebSocket !== webSocket || roomStateReceived) return@launch
            _connectionDetail.value = "Menunggu konfirmasi server..."
            runCatching { webSocket.send(joinPayload.toString()) }

            delay(5_500L)
            if (mySession != sessionNonce || activeWebSocket !== webSocket || roomStateReceived) return@launch
            if (_connectionMode.value == ServerConnectionMode.CONNECTING) {
                _connectionMode.value = ServerConnectionMode.ERROR
                _connectionDetail.value = "Server tidak merespons. Silakan hubungkan ulang."
            }
        }
    }

    private fun startHeartbeat(mySession: Long, webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && mySession == sessionNonce && activeWebSocket === webSocket) {
                delay(15_000L)
                runCatching {
                    val ping = JSONObject().apply {
                        put("type", "ping")
                        put("ts", System.currentTimeMillis())
                    }
                    webSocket.send(ping.toString())
                }
            }
        }
    }

    private fun handleWebSocketMessage(mySession: Long, raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "pong" -> Unit
            "room:error" -> {
                val code = obj.optString("code")
                if (code == "NOT_HOST") return
                val msg = obj.optString("message").ifBlank {
                    "Tidak dapat masuk ke ruangan. Periksa kode ruangan dan password."
                }
                _connectionMode.value = ServerConnectionMode.ERROR
                _connectionDetail.value = msg
                _incomingEvents.tryEmit(RoomNetworkEvent.ErrorNotice(msg))
                runCatching { activeWebSocket?.close(1000, "room:error") }
                activeWebSocket = null
            }
            "room:state" -> {
                roomStateReceived = true
                roomStateTimeoutJob?.cancel()
                roomStateTimeoutJob = null
                // Participants
                wsPeerMap.clear()
                obj.optJSONArray("participants")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val p = parseParticipantJson(arr.optJSONObject(i) ?: continue) ?: continue
                        if (p.id != currentPeerId) wsPeerMap[p.id] = p
                    }
                }
                _remoteParticipants.value = wsPeerMap.values.toList()
                emitVisiblePeersIfChanged()

                // Host & password status
                val hostPeerId = obj.optString("hostPeerId").takeIf { it.isNotBlank() }
                _incomingEvents.tryEmit(RoomNetworkEvent.HostChanged(hostPeerId))
                _incomingEvents.tryEmit(RoomNetworkEvent.PasswordStatus(obj.optBoolean("hasPassword", false)))

                // Inline TURN config pushed by ziiyou.web.id
                obj.optJSONObject("turnConfig")?.let { turnObj ->
                    parseTurnObject(turnObj, "ziiyou.web.id (room)")?.let { cfg ->
                        cachedTurnConfigs = (listOf(cfg) + cachedTurnConfigs)
                            .distinctBy { "${it.urls.joinToString(",")}|${it.username}" }
                        _syncState.value = _syncState.value.copy(
                            turnReady = true,
                            turnUrl = cfg.urls.firstOrNull().orEmpty(),
                            turnStatus = "TURN aktif (ziiyou.web.id)",
                            lastSyncedAt = System.currentTimeMillis(),
                        )
                    }
                }

                // Presentation layout
                parsePresentationLayout(obj.optString("presentationLayout"))?.let { layout ->
                    _incomingEvents.tryEmit(RoomNetworkEvent.PresentationLayoutChanged(layout))
                }

                // Shared screen relay / snapshot / document
                val relay = parseScreenRelay(obj.optJSONObject("screenRelay"))
                _incomingEvents.tryEmit(RoomNetworkEvent.ScreenRelayUpdated(relay))

                val snap = parseSnapshot(obj.optJSONObject("sharedSnapshot"))
                _incomingEvents.tryEmit(RoomNetworkEvent.SnapshotUpdated(snap))

                val docsFromArray = parseDocumentsArray(obj.optJSONArray("sharedDocuments"))
                val activeDoc = parseDocument(obj.optJSONObject("sharedDocument"))
                val resolvedDocs = when {
                    docsFromArray.isNotEmpty() -> docsFromArray
                    activeDoc != null -> listOf(activeDoc)
                    else -> emptyList()
                }
                val activeDocId = obj.optString("activeDocId").takeIf { it.isNotBlank() }
                    ?: obj.optString("activeDocumentId").takeIf { it.isNotBlank() }
                    ?: activeDoc?.id
                _incomingEvents.tryEmit(RoomNetworkEvent.DocumentsUpdated(resolvedDocs, activeDocId))
                _incomingEvents.tryEmit(
                    RoomNetworkEvent.DocumentUpdated(
                        activeDoc ?: resolvedDocs.firstOrNull { it.id == activeDocId } ?: resolvedDocs.firstOrNull(),
                    ),
                )

                // Chat history
                obj.optJSONArray("messages")?.let { arr ->
                    val history = buildList {
                        for (i in 0 until arr.length()) {
                            parseChatMessage(arr.optJSONObject(i) ?: continue)?.let(::add)
                        }
                    }
                    if (history.isNotEmpty()) {
                        _incomingEvents.tryEmit(RoomNetworkEvent.ChatHistory(history))
                    }
                }

                // Annotations history
                obj.optJSONArray("annotations")?.let { arr ->
                    val history = buildList {
                        for (i in 0 until arr.length()) {
                            parseAnnotationStroke(arr.optJSONObject(i) ?: continue)?.let(::add)
                        }
                    }
                    if (history.isNotEmpty()) {
                        _incomingEvents.tryEmit(RoomNetworkEvent.StrokeHistory(history))
                    }
                }

                // Dual SFU routing on room:state (locks provider per room session).
                val sfuStatus = obj.optJSONObject("sfuStatus")
                val enabled = sfuStatus?.optBoolean("enabled", false) ?: false
                val rawProvider = sfuStatus?.optString("provider")?.trim()?.lowercase().orEmpty()
                val resolvedProvider = when (rawProvider) {
                    "cloudflare" -> SfuProvider.CLOUDFLARE
                    "livekit" -> if (enabled) SfuProvider.LIVEKIT else SfuProvider.P2P
                    "p2p", "mesh" -> SfuProvider.P2P
                    else -> if (enabled) SfuProvider.LIVEKIT else SfuProvider.P2P
                }
                assignedRoomProvider = resolvedProvider
                sfuEnabledInRoom = resolvedProvider == SfuProvider.LIVEKIT

                // Populate Cloudflare remote track directory from room:state
                cfTrackDirectory.clear()
                parseCfTracksArray(obj.optJSONArray("cfTracks")).forEach { meta ->
                    if (meta.peerId != currentPeerId) {
                        cfTrackDirectory["${meta.peerId}|${meta.source}|${meta.trackName}"] = meta
                    }
                }

                when (resolvedProvider) {
                    SfuProvider.CLOUDFLARE -> {
                        liveKitConnectJob?.cancel()
                        liveKitConnectJob = null
                        disconnectLiveKitOnly()
                        cloudflareRetryAttempt = 0
                        _connectionMode.value = ServerConnectionMode.CONNECTING
                        _connectionDetail.value = "Menyiapkan saluran media..."
                        scheduleCloudflareConnect(mySession)
                    }
                    SfuProvider.LIVEKIT -> {
                        disconnectCloudflareOnly()
                        liveKitRetryAttempt = 0
                        _connectionMode.value = ServerConnectionMode.CONNECTING
                        _connectionDetail.value = "Menyiapkan saluran media..."
                        scheduleLiveKitConnect(mySession)
                    }
                    SfuProvider.P2P -> {
                        disconnectLiveKitOnly()
                        disconnectCloudflareOnly()
                        _connectionMode.value = ServerConnectionMode.WEBSOCKET
                        _connectionDetail.value = "Terhubung via Mesh (ziiyou.web.id)"
                    }
                }
            }
            "rtc:sfu-status" -> {
                val sfuStatus = obj.optJSONObject("sfuStatus")
                val enabled = sfuStatus?.optBoolean("enabled", false) ?: false
                val incomingProvider = sfuStatus?.optString("provider")?.trim()?.lowercase().orEmpty()
                // Never move an active room already locked on Cloudflare, and never force-switch mid-call to Cloudflare.
                if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                    return
                }
                if (incomingProvider == "cloudflare") {
                    return
                }
                sfuEnabledInRoom = enabled
                if (enabled) {
                    assignedRoomProvider = SfuProvider.LIVEKIT
                    liveKitRetryAttempt = 0
                    scheduleLiveKitConnect(mySession)
                } else {
                    assignedRoomProvider = SfuProvider.P2P
                    disconnectLiveKitOnly()
                    _connectionMode.value = ServerConnectionMode.WEBSOCKET
                    _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
                }
            }
            "cf:tracks-updated" -> {
                val peerId = obj.optString("peerId").trim()
                val incoming = parseCfTracksArray(obj.optJSONArray("tracks"))
                if (peerId.isNotBlank() && peerId != currentPeerId) {
                    val keysToDrop = cfTrackDirectory.keys.filter { it.startsWith("$peerId|") }
                    keysToDrop.forEach { cfTrackDirectory.remove(it) }
                    incoming.take(16).forEach { meta ->
                        cfTrackDirectory["${meta.peerId}|${meta.source}|${meta.trackName}"] = meta
                    }
                } else {
                    incoming.filter { it.peerId != currentPeerId }.take(16).forEach { meta ->
                        cfTrackDirectory["${meta.peerId}|${meta.source}|${meta.trackName}"] = meta
                    }
                }
                if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                    val snapshot = cfTrackDirectory.values.toList()
                    scope.launch { cloudflareSfuClient.syncRemoteTracks(snapshot) }
                }
            }
            "cf:tracks-removed" -> {
                val peerId = obj.optString("peerId").trim()
                if (peerId.isNotBlank()) {
                    val keysToDrop = cfTrackDirectory.keys.filter { it.startsWith("$peerId|") }
                    keysToDrop.forEach { cfTrackDirectory.remove(it) }
                    if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                        scope.launch { cloudflareSfuClient.removePeerTracks(peerId) }
                    }
                }
            }
            "rtc:turn-config" -> {
                obj.optJSONObject("turnConfig")?.let { turnObj ->
                    parseTurnObject(turnObj, "ziiyou.web.id (live)")?.let { cfg ->
                        cachedTurnConfigs = (listOf(cfg) + cachedTurnConfigs)
                            .distinctBy { "${it.urls.joinToString(",")}|${it.username}" }
                        _syncState.value = _syncState.value.copy(
                            turnReady = true,
                            turnUrl = cfg.urls.firstOrNull().orEmpty(),
                            turnStatus = "TURN diperbarui (ziiyou.web.id)",
                            lastSyncedAt = System.currentTimeMillis(),
                        )
                    }
                }
            }
            "room:host-changed" -> {
                val hostPeerId = obj.optString("hostPeerId").takeIf { it.isNotBlank() }
                _incomingEvents.tryEmit(RoomNetworkEvent.HostChanged(hostPeerId))
            }
            "participant:joined", "participant:updated" -> {
                val p = parseParticipantJson(obj.optJSONObject("participant") ?: return) ?: return
                if (p.id != currentPeerId) {
                    wsPeerMap[p.id] = p
                    _remoteParticipants.value = wsPeerMap.values.toList()
                    if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                        cloudflareSfuClient.updatePeerDirectory(wsPeerMap.toMap())
                    }
                    emitVisiblePeersIfChanged()
                }
            }
            "participant:left" -> {
                val id = obj.optString("peerId")
                if (wsPeerMap.remove(id) != null) {
                    _remoteParticipants.value = wsPeerMap.values.toList()
                    emitVisiblePeersIfChanged()
                }
                if (id.isNotBlank()) {
                    val keysToDrop = cfTrackDirectory.keys.filter { it.startsWith("$id|") }
                    keysToDrop.forEach { cfTrackDirectory.remove(it) }
                    if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                        cloudflareSfuClient.updatePeerDirectory(wsPeerMap.toMap())
                        scope.launch { cloudflareSfuClient.removePeerTracks(id) }
                    }
                }
            }
            "participant:quality" -> {
                val id = obj.optString("peerId")
                val q = parseNetworkQuality(obj.optString("quality"))
                wsPeerMap[id]?.let { existing ->
                    wsPeerMap[id] = existing.copy(networkQuality = q)
                    _remoteParticipants.value = wsPeerMap.values.toList()
                }
            }
            "screen:relay-frame" -> {
                val frame = parseScreenRelay(obj.optJSONObject("frame"))
                if (frame != null) {
                    _incomingEvents.tryEmit(RoomNetworkEvent.ScreenRelayUpdated(frame))
                }
            }
            "screen:relay-stop" -> {
                val senderId = obj.optString("senderId")
                wsPeerMap[senderId]?.let { existing ->
                    wsPeerMap[senderId] = existing.copy(screenSharing = false)
                    _remoteParticipants.value = wsPeerMap.values.toList()
                }
                _incomingEvents.tryEmit(RoomNetworkEvent.ScreenRelayStopped(senderId))
            }
            "snapshot:updated" -> {
                val snap = parseSnapshot(obj.optJSONObject("snapshot"))
                _incomingEvents.tryEmit(RoomNetworkEvent.SnapshotUpdated(snap))
            }
            "documents:updated" -> {
                val arr = obj.optJSONArray("sharedDocuments") ?: obj.optJSONArray("documents")
                val docs = parseDocumentsArray(arr)
                val activeDocId = obj.optString("activeDocId").takeIf { it.isNotBlank() }
                    ?: obj.optString("activeDocumentId").takeIf { it.isNotBlank() }
                    ?: obj.optString("docId").takeIf { it.isNotBlank() }
                _incomingEvents.tryEmit(RoomNetworkEvent.DocumentsUpdated(docs, activeDocId))
            }
            "document:updated" -> {
                val doc = parseDocument(obj.optJSONObject("document"))
                _incomingEvents.tryEmit(RoomNetworkEvent.DocumentUpdated(doc))
            }
            "document:page" -> {
                val docId = obj.optString("docId")
                val pageIndex = obj.optInt("currentPage", obj.optInt("pageIndex", 0))
                if (docId.isNotBlank()) {
                    _incomingEvents.tryEmit(RoomNetworkEvent.DocumentPageChanged(docId, pageIndex))
                }
            }
            "presentation:layout" -> {
                parsePresentationLayout(obj.optString("layout"))?.let { layout ->
                    _incomingEvents.tryEmit(RoomNetworkEvent.PresentationLayoutChanged(layout))
                }
            }
            "host:mute", "host:mute-audio", "participant:force-mute" -> {
                val targetId = obj.optString("targetPeerId").ifBlank { obj.optString("peerId") }
                if (targetId.isBlank() || targetId == currentPeerId) {
                    val byName = obj.optString("byName").ifBlank { obj.optString("hostName") }.takeIf { it.isNotBlank() }
                    _incomingEvents.tryEmit(RoomNetworkEvent.ModerationAction("mute", byName))
                }
            }
            "host:disable-video", "host:stop-video", "participant:force-cam-off" -> {
                val targetId = obj.optString("targetPeerId").ifBlank { obj.optString("peerId") }
                if (targetId.isBlank() || targetId == currentPeerId) {
                    val byName = obj.optString("byName").ifBlank { obj.optString("hostName") }.takeIf { it.isNotBlank() }
                    _incomingEvents.tryEmit(RoomNetworkEvent.ModerationAction("disable_cam", byName))
                }
            }
            "moderation:action" -> {
                val targetId = obj.optString("targetPeerId").ifBlank { obj.optString("peerId") }
                if (targetId.isBlank() || targetId == currentPeerId) {
                    val rawAction = obj.optString("action").lowercase()
                    val normalized = when {
                        rawAction.contains("mute") || rawAction.contains("mic") || rawAction.contains("audio") -> "mute"
                        rawAction.contains("cam") || rawAction.contains("video") -> "disable_cam"
                        else -> ""
                    }
                    if (normalized.isNotBlank()) {
                        val byName = obj.optString("byName").ifBlank { obj.optString("hostName") }.takeIf { it.isNotBlank() }
                        _incomingEvents.tryEmit(RoomNetworkEvent.ModerationAction(normalized, byName))
                    }
                }
            }
            "room:ended" -> {
                val byName = obj.optString("byName").takeIf { it.isNotBlank() }
                _incomingEvents.tryEmit(RoomNetworkEvent.RoomEnded(byName))
            }
            "chat:message" -> {
                val msg = parseChatMessage(obj.optJSONObject("message") ?: return) ?: return
                if (msg.senderId != currentPeerId) {
                    _incomingEvents.tryEmit(RoomNetworkEvent.Chat(msg))
                }
            }
            "tts:audio" -> {
                val b64 = obj.optString("audioBase64")
                if (b64.isNotBlank()) {
                    val senderName = obj.optString("senderName").ifBlank { "Peserta" }
                    val text = obj.optString("text")
                    _incomingEvents.tryEmit(RoomNetworkEvent.TtsAudioReceived(senderName, text, b64))
                }
            }
            "recording:notice" -> {
                when (obj.optString("event")) {
                    "start" -> _incomingEvents.tryEmit(RoomNetworkEvent.RecordingNotice(started = true))
                    "stop" -> _incomingEvents.tryEmit(RoomNetworkEvent.RecordingNotice(started = false))
                }
            }
            "annotation:added" -> {
                val stroke = parseAnnotationStroke(obj.optJSONObject("stroke") ?: return) ?: return
                if (stroke.senderId != currentPeerId) {
                    _incomingEvents.tryEmit(RoomNetworkEvent.Stroke(stroke))
                }
            }
            "annotation:removed" -> {
                val strokeId = obj.optString("strokeId")
                if (strokeId.isNotBlank()) {
                    _incomingEvents.tryEmit(RoomNetworkEvent.RemoveStroke(strokeId))
                }
            }
            "annotation:cleared" -> {
                val scopeKey = if (obj.isNull("scopeKey")) null else obj.optString("scopeKey").takeIf { it.isNotBlank() }
                _incomingEvents.tryEmit(RoomNetworkEvent.ClearStrokes(scopeKey))
            }
        }
    }

    private fun emitVisiblePeersIfChanged() {
        val ids = wsPeerMap.keys.filter { it.isNotBlank() && it != currentPeerId }.sorted()
        val key = ids.joinToString(",")
        if (key != lastVisiblePeersKey) {
            lastVisiblePeersKey = key
            sendWsPayload(
                JSONObject().apply {
                    put("type", "rtc:visible-peers")
                    put("visibleIds", JSONArray(ids))
                },
            )
        }
    }

    private fun scheduleCloudflareConnect(mySession: Long, delayMs: Long = 0L) {
        cloudflareConnectJob?.cancel()
        cloudflareConnectJob = scope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (mySession != sessionNonce || assignedRoomProvider != SfuProvider.CLOUDFLARE) return@launch
            if (_connectionMode.value != ServerConnectionMode.CLOUDFLARE) {
                _connectionMode.value = ServerConnectionMode.CONNECTING
            }
            _connectionDetail.value = "Menghubungkan ke server..."
            val res = cloudflareSfuClient.connectSession(
                roomCode = currentRoomCode,
                selfPeerId = currentPeerId,
                iceServers = buildWebRtcIceServers(),
                micOn = currentMicOn,
                camOn = currentCamOn,
                initialRemoteTracks = cfTrackDirectory.values.toList(),
                peerDirectory = wsPeerMap.toMap(),
            )
            if (mySession != sessionNonce) return@launch
            res.onSuccess {
                cloudflareRetryAttempt = 0
                _connectionMode.value = ServerConnectionMode.CLOUDFLARE
                _connectionDetail.value = "Server (ziiyou.web.id)"
            }.onFailure { err ->
                Log.w(TAG, "Cloudflare SFU connect failed (attempt $cloudflareRetryAttempt): ${err.message}")
                if (cloudflareRetryAttempt < 4 && activeWebSocket != null && assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                    cloudflareRetryAttempt++
                    _connectionMode.value = ServerConnectionMode.CONNECTING
                    _connectionDetail.value = "Menyambung ulang ke server..."
                    val backoff = (900L + cloudflareRetryAttempt * 700L).coerceAtMost(3_000L)
                    scheduleCloudflareConnect(mySession, delayMs = backoff)
                } else {
                    _connectionMode.value = ServerConnectionMode.WEBSOCKET
                    _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
                }
            }
        }
    }

    private fun scheduleLiveKitConnect(mySession: Long, delayMs: Long = 0L) {
        liveKitConnectJob?.cancel()
        liveKitConnectJob = scope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (mySession != sessionNonce || !sfuEnabledInRoom || assignedRoomProvider == SfuProvider.CLOUDFLARE) return@launch

            val tokenResult = fetchLiveKitToken(currentRoomCode, currentPeerId)
            if (mySession != sessionNonce) return@launch

            tokenResult.onSuccess { payload ->
                if (payload.conflictCloudflare) {
                    assignedRoomProvider = SfuProvider.CLOUDFLARE
                    sfuEnabledInRoom = false
                    disconnectLiveKitOnly()
                    scheduleCloudflareConnect(mySession)
                    return@onSuccess
                }
                if (payload.fallbackToMesh) {
                    sfuEnabledInRoom = false
                    disconnectLiveKitOnly()
                    _connectionMode.value = ServerConnectionMode.WEBSOCKET
                    _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
                    return@onSuccess
                }
                cachedLiveKitUrl = payload.wsUrl
                // Match ziiyou.web.id: LiveKit Cloud manages its own built-in ICE/TURN relays.
                // Only pass external TURN servers if connecting to a non-cloud self-hosted LiveKit URL.
                val isLiveKitCloud = payload.wsUrl.contains(".livekit.cloud", ignoreCase = true)
                val iceServers = if (isLiveKitCloud) emptyList() else buildWebRtcIceServers()

                val ok = connectLiveKitRoom(
                    mySession = mySession,
                    wsUrl = payload.wsUrl,
                    token = payload.token,
                    iceServers = iceServers,
                    camOn = currentCamOn,
                    micOn = currentMicOn,
                )
                if (ok) {
                    liveKitRetryAttempt = 0
                    _syncState.value = _syncState.value.copy(
                        liveKitReady = true,
                        liveKitAuthValid = true,
                        liveKitUrl = payload.wsUrl,
                        liveKitStatus = "LiveKit terhubung (${payload.wsUrl.removePrefix("wss://")})",
                        serverHasIssue = false,
                        lastSyncedAt = System.currentTimeMillis(),
                    )
                } else {
                    retryLiveKitIfNeeded(mySession, "Koneksi server gagal, mencoba ulang...")
                }
            }.onFailure { err ->
                Log.w(TAG, "fetchLiveKitToken failed: ${err.message}")
                val msg = err.localizedMessage ?: "Gagal mengambil token LiveKit"
                val isAuthErr = msg.contains("401") || msg.contains("403") ||
                    msg.contains("invalid", ignoreCase = true) ||
                    msg.contains("unauthorized", ignoreCase = true)
                if (isAuthErr) {
                    _syncState.value = _syncState.value.copy(
                        liveKitReady = false,
                        liveKitAuthValid = false,
                        liveKitStatus = msg,
                        serverHasIssue = true,
                    )
                    _connectionMode.value = ServerConnectionMode.WEBSOCKET
                    _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
                } else {
                    retryLiveKitIfNeeded(mySession, "Menyambung ulang ke server...")
                }
            }
        }
    }

    private fun retryLiveKitIfNeeded(mySession: Long, reason: String) {
        if (mySession != sessionNonce || !sfuEnabledInRoom) return
        if (liveKitRetryAttempt < 5 && activeWebSocket != null) {
            liveKitRetryAttempt++
            _connectionMode.value = ServerConnectionMode.CONNECTING
            _connectionDetail.value = reason
            val backoff = (1000L + liveKitRetryAttempt * 800L).coerceAtMost(4_500L)
            scheduleLiveKitConnect(mySession, delayMs = backoff)
        } else {
            _connectionMode.value = ServerConnectionMode.WEBSOCKET
            _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
        }
    }

    private suspend fun fetchLiveKitToken(
        roomId: String,
        peerId: String,
    ): Result<LiveKitTokenPayload> = withContext(Dispatchers.IO) {
        val url = "$DEFAULT_SERVER_URL/api/livekit/token"
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("peerId", peerId)
        }.toString()
        try {
            val req = Request.Builder()
                .url(url)
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                if (resp.code == 409) {
                    return@withContext Result.success(
                        LiveKitTokenPayload(wsUrl = "", token = "", fallbackToMesh = false, conflictCloudflare = true),
                    )
                }
                if (obj?.optBoolean("fallbackToMesh", false) == true) {
                    return@withContext Result.success(
                        LiveKitTokenPayload(wsUrl = "", token = "", fallbackToMesh = true),
                    )
                }
                if (resp.isSuccessful && obj?.optBoolean("ok", false) == true) {
                    val token = obj.optString("token")
                    val wsUrl = obj.optString("url").ifBlank { cachedLiveKitUrl }
                    if (token.isNotBlank() && wsUrl.isNotBlank()) {
                        return@withContext Result.success(
                            LiveKitTokenPayload(wsUrl = wsUrl, token = token, fallbackToMesh = false),
                        )
                    }
                }
                val errMsg = obj?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "HTTP ${resp.code} dari /api/livekit/token"
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun connectLiveKitRoom(
        mySession: Long,
        wsUrl: String,
        token: String,
        iceServers: List<PeerConnection.IceServer>,
        camOn: Boolean,
        micOn: Boolean,
    ): Boolean {
        return try {
            disconnectLiveKitOnly()
            val room = withContext(Dispatchers.Main) {
                LiveKit.create(
                    appContext = appContext,
                    options = RoomOptions(
                        adaptiveStream = true,
                        dynacast = true,
                    ),
                )
            }
            if (mySession != sessionNonce) {
                runCatching { room.disconnect(); room.release() }
                return false
            }
            _liveKitRoom.value = room
            roomEventJob?.cancel()
            roomEventJob = scope.launch {
                room.events.collect { event ->
                    if (mySession != sessionNonce) return@collect
                    when (event) {
                        is RoomEvent.Connected -> {
                            _connectionMode.value = ServerConnectionMode.LIVEKIT
                            _connectionDetail.value = "Server (ziiyou.web.id)"
                            syncLiveKitState(room)
                        }
                        is RoomEvent.Reconnecting -> {
                            _connectionDetail.value = "Menyambung ulang ke server..."
                        }
                        is RoomEvent.Reconnected -> {
                            _connectionMode.value = ServerConnectionMode.LIVEKIT
                            _connectionDetail.value = "Server (ziiyou.web.id)"
                            syncLiveKitState(room)
                        }
                        is RoomEvent.Disconnected -> {
                            _remoteVideoSlots.value = emptyList()
                            _localVideoPublication.value = null
                            if (sfuEnabledInRoom &&
                                activeWebSocket != null &&
                                assignedRoomProvider == SfuProvider.LIVEKIT &&
                                liveKitConnectJob?.isActive != true
                            ) {
                                _connectionMode.value = ServerConnectionMode.CONNECTING
                                _connectionDetail.value = "Menyambung ulang ke server..."
                                liveKitRetryAttempt = 0
                                scheduleLiveKitConnect(mySession, delayMs = 800L)
                            } else if (activeWebSocket != null) {
                                _connectionMode.value = ServerConnectionMode.WEBSOCKET
                                _connectionDetail.value = "Mode Mesh aktif (ziiyou.web.id)"
                            } else {
                                _connectionMode.value = ServerConnectionMode.OFFLINE
                                _connectionDetail.value = event.reason?.name ?: "Terputus"
                            }
                        }
                        is RoomEvent.ConnectionQualityChanged -> {
                            if (event.participant == room.localParticipant) {
                                val q = mapConnectionQuality(event.quality)
                                if (q != currentQuality) {
                                    currentQuality = q
                                    sendNetworkQuality(q)
                                    _incomingEvents.tryEmit(RoomNetworkEvent.LocalQualityChanged(q))
                                }
                            }
                            syncLiveKitState(room)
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
                        -> syncLiveKitState(room)
                        is RoomEvent.TrackSubscriptionFailed -> {
                            Log.w(TAG, "TrackSubscriptionFailed: ${event.exception.message}")
                            val failedPub = event.participant.getTrackPublication(Track.Source.MICROPHONE)
                            if (failedPub is RemoteTrackPublication && failedPub.sid == event.sid) {
                                runCatching { failedPub.setSubscribed(true) }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            val connectOptions = if (iceServers.isNotEmpty()) {
                ConnectOptions(
                    audio = micOn,
                    video = camOn,
                    iceServers = iceServers,
                )
            } else {
                ConnectOptions(
                    audio = micOn,
                    video = camOn,
                )
            }
            room.connect(url = wsUrl, token = token, options = connectOptions)
            mediaMutex.withLock {
                // Keep audio pipeline initialized even when joining muted so unmuting later never needs rejoin.
                runCatching { room.localParticipant.setMicrophoneEnabled(currentMicOn) }
                val localAudioTrack = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
                if (!currentMicOn && localAudioTrack != null) {
                    runCatching { localAudioTrack.rtcTrack.setEnabled(false) }
                }
                runCatching { room.localParticipant.setCameraEnabled(currentCamOn) }
            }
            MeetingAudioService.ensureAudioHealthy(appContext)

            _connectionMode.value = ServerConnectionMode.LIVEKIT
            _connectionDetail.value = "Server (ziiyou.web.id)"
            syncLiveKitState(room)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "LiveKit connect failed for $wsUrl: ${e.message}")
            disconnectLiveKitOnly()
            false
        }
    }

    private fun syncLiveKitState(room: Room) {
        val localCamPub = room.localParticipant.getTrackPublication(Track.Source.CAMERA)
        val localMicPub = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)
        _localVideoPublication.value = localCamPub

        // Detect unexpectedly ended/removed local hardware tracks and update UI accurately.
        val micTrackDead = currentMicOn && localMicPub != null && localMicPub.track == null && !localMicPub.muted
        if (micTrackDead && !lastReportedLocalMicDead) {
            lastReportedLocalMicDead = true
            currentMicOn = false
            sendParticipantUpdate()
            _incomingEvents.tryEmit(RoomNetworkEvent.LocalMediaStateChanged(micOn = false))
        } else if (!micTrackDead && lastReportedLocalMicDead) {
            lastReportedLocalMicDead = false
        }
        val camTrackDead = currentCamOn && localCamPub != null && localCamPub.track == null && !localCamPub.muted
        if (camTrackDead && !lastReportedLocalCamDead) {
            lastReportedLocalCamDead = true
            currentCamOn = false
            sendParticipantUpdate()
            _incomingEvents.tryEmit(RoomNetworkEvent.LocalMediaStateChanged(camOn = false))
        } else if (!camTrackDead && lastReportedLocalCamDead) {
            lastReportedLocalCamDead = false
        }

        val activeIds = room.activeSpeakers.map { it.identity?.value }.toSet()
        val remotes = room.remoteParticipants.values.toList()

        // Merge LiveKit track states with WS participant directory using strict AND for camera visibility.
        val merged = LinkedHashMap<String, Participant>(wsPeerMap)
        remotes.forEach { remote ->
            val id = remote.identity?.value ?: return@forEach
            val existing = merged[id]
            val name = existing?.name?.takeIf { it.isNotBlank() }
                ?: remote.name?.takeIf { it.isNotBlank() }
                ?: id
            val camPub = remote.getTrackPublication(Track.Source.CAMERA)
            val lkCamActive = remote.isCameraEnabled && camPub?.track != null && !camPub.muted
            val effectiveCamOn = lkCamActive && (existing?.camOn ?: true)
            val micPub = remote.getTrackPublication(Track.Source.MICROPHONE)
            val lkMicActive = remote.isMicrophoneEnabled && (micPub == null || !micPub.muted)
            val effectiveMicOn = lkMicActive && (existing?.micOn ?: true)
            merged[id] = Participant(
                id = id,
                name = name,
                camOn = effectiveCamOn,
                micOn = effectiveMicOn,
                screenSharing = remote.isScreenShareEnabled || (existing?.screenSharing == true),
                handRaised = existing?.handRaised ?: false,
                networkQuality = mapConnectionQuality(remote.connectionQuality),
                isLocal = false,
            )
        }
        _remoteParticipants.value = merged.values.toList()

        val videoSlots = mutableListOf<RemoteVideoSlot>()
        remotes.forEach { remote ->
            val id = remote.identity?.value ?: remote.sid?.value ?: return@forEach
            val wsPeer = wsPeerMap[id]
            val name = wsPeer?.name?.takeIf { it.isNotBlank() }
                ?: remote.name?.takeIf { it.isNotBlank() }
                ?: id
            val screenPub = remote.getTrackPublication(Track.Source.SCREEN_SHARE)
            val camPub = remote.getTrackPublication(Track.Source.CAMERA)
            val micPub = remote.getTrackPublication(Track.Source.MICROPHONE)
            val handRaised = wsPeer?.handRaised ?: false
            val lkCamActive = remote.isCameraEnabled && camPub?.track != null && !camPub.muted
            val effectiveCamOn = lkCamActive && (wsPeer?.camOn ?: true)
            val effectiveMicOn = remote.isMicrophoneEnabled && (micPub == null || !micPub.muted) && (wsPeer?.micOn ?: true)

            if (screenPub?.track != null && !screenPub.muted) {
                videoSlots.add(
                    RemoteVideoSlot(
                        participantIdentity = "$id-screen",
                        displayName = "$name (Layar)",
                        participant = remote,
                        videoPublication = screenPub,
                        isScreenShare = true,
                        camOn = true,
                        micOn = effectiveMicOn,
                        handRaised = handRaised,
                        isSpeaking = id in activeIds && effectiveMicOn,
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
                    camOn = effectiveCamOn,
                    micOn = effectiveMicOn,
                    handRaised = handRaised,
                    isSpeaking = id in activeIds && effectiveMicOn,
                ),
            )
        }
        _remoteVideoSlots.value = videoSlots
    }

    private fun startAudioWatchdog(mySession: Long) {
        audioWatchdogJob?.cancel()
        audioWatchdogJob = scope.launch {
            while (isActive && mySession == sessionNonce) {
                delay(5_000L)
                if (mySession != sessionNonce) break
                // 1. Keep audio focus, MODE_IN_COMMUNICATION, and speaker/BT routing healthy.
                MeetingAudioService.ensureAudioHealthy(appContext)
                // 2. Ensure remote audio publications are not stuck unsubscribed/paused.
                val room = _liveKitRoom.value
                if (room != null) {
                    room.remoteParticipants.values.forEach { remote ->
                        val micPub = remote.getTrackPublication(Track.Source.MICROPHONE)
                        if (micPub is RemoteTrackPublication && !micPub.subscribed) {
                            runCatching { micPub.setSubscribed(true) }
                        }
                    }
                    // Verify local audio track respects mute flag without tearing down remote tracks.
                    val localMicTrack = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
                    if (localMicTrack != null && !currentMicOn) {
                        runCatching { localMicTrack.rtcTrack.setEnabled(false) }
                    }
                } else if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                    if (cloudflareSfuClient.isActive()) {
                        cloudflareSfuClient.ensureRemoteAudioActive()
                    } else if (activeWebSocket != null && cloudflareConnectJob?.isActive != true) {
                        cloudflareRetryAttempt = 0
                        scheduleCloudflareConnect(mySession, delayMs = 500L)
                    }
                } else if (sfuEnabledInRoom && activeWebSocket != null && liveKitConnectJob?.isActive != true) {
                    // 3. Auto-recover transient WebRTC disconnects while still in the room.
                    liveKitRetryAttempt = 0
                    scheduleLiveKitConnect(mySession, delayMs = 600L)
                }
            }
        }
    }

    fun ensureConnectedAndAudioHealthy() {
        MeetingAudioService.ensureAudioHealthy(appContext)
        val mySession = sessionNonce
        val room = _liveKitRoom.value
        if (room != null) {
            room.remoteParticipants.values.forEach { remote ->
                val micPub = remote.getTrackPublication(Track.Source.MICROPHONE)
                if (micPub is RemoteTrackPublication && !micPub.subscribed) {
                    runCatching { micPub.setSubscribed(true) }
                }
            }
            syncLiveKitState(room)
        } else if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
            if (cloudflareSfuClient.isActive()) {
                cloudflareSfuClient.ensureRemoteAudioActive()
            } else if (activeWebSocket != null && cloudflareConnectJob?.isActive != true) {
                scheduleCloudflareConnect(mySession)
            }
        } else if (sfuEnabledInRoom && activeWebSocket != null && liveKitConnectJob?.isActive != true) {
            liveKitRetryAttempt = 0
            scheduleLiveKitConnect(mySession, delayMs = 300L)
        }
    }

    /**
     * Uploads rendered presentation pages (JPEG data URLs) to `https://ziiyou.web.id/api/rooms/{roomCode}/document`
     * matching web's exact upload API so web participants immediately see Android-shared PDF/PPTX/DOCX/XLSX slides.
     */
    suspend fun uploadDocumentToServer(
        roomCode: String,
        peerId: String,
        title: String,
        fileType: String,
        aspectRatio: Float,
        pagesDataUrls: List<String>,
    ): Result<RemoteDocumentState> = withContext(Dispatchers.IO) {
        if (pagesDataUrls.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tidak ada halaman untuk diunggah."))
        }
        val encodedRoom = URLEncoder.encode(roomCode, "UTF-8")
        val url = "$DEFAULT_SERVER_URL/api/rooms/$encodedRoom/document"
        val bodyJson = JSONObject().apply {
            put("peerId", peerId)
            put("title", title.take(80))
            put("fileType", fileType.lowercase())
            put("aspectRatio", aspectRatio.toDouble())
            put("pages", JSONArray(pagesDataUrls))
        }.toString()

        var lastError: String = "Gagal mengunggah dokumen ke ziiyou.web.id"
        for (attempt in 1..2) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val obj = runCatching { JSONObject(raw) }.getOrNull()
                    val doc = parseDocument(obj?.optJSONObject("document"))
                    if (resp.isSuccessful && doc != null) {
                        return@withContext Result.success(doc)
                    }
                    lastError = when (resp.code) {
                        413 -> "Ukuran materi terlalu besar untuk dikirim sekaligus."
                        else -> obj?.optString("error")?.takeIf { it.isNotBlank() }
                            ?: "HTTP ${resp.code} saat mengunggah materi"
                    }
                    if ((resp.code == 403 || resp.code == 404) && attempt == 1) {
                        delay(2200L)
                    } else {
                        return@withContext Result.failure(IllegalStateException(lastError))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: lastError
                if (attempt == 1) delay(1800L)
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    private fun parseTurnObject(obj: JSONObject, source: String): TurnServerConfig? {
        val rawUrl = obj.optString("url").trim()
        if (rawUrl.isBlank()) return null
        val rawList = rawUrl.split(',', ';', '\n').map { it.trim() }.filter { it.isNotBlank() }
        val urls = expandTurnUrls(rawList)
        if (urls.isEmpty()) return null
        return TurnServerConfig(
            urls = urls,
            username = obj.optString("username").trim(),
            credential = obj.optString("credential").trim(),
            updatedAt = System.currentTimeMillis(),
            source = source,
        )
    }

    private fun expandTurnUrls(rawUrls: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (item in rawUrls) {
            var u = item.trim()
            if (u.isEmpty()) continue
            if (!u.startsWith("turn:", true) &&
                !u.startsWith("turns:", true) &&
                !u.startsWith("stun:", true)
            ) {
                u = "turn:$u"
            }
            out.add(u)
            if (u.startsWith("turn:", true) && !u.contains("transport=", true)) {
                out.add("$u?transport=tcp")
                if (u.contains(":443")) {
                    out.add("${u.replaceFirst("turn:", "turns:", ignoreCase = true)}?transport=tcp")
                }
            }
        }
        return out.toList()
    }

    private fun buildWebRtcIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf<PeerConnection.IceServer>()
        val seenKeys = HashSet<String>()

        for (cfg in cachedTurnConfigs) {
            if (cfg.urls.isEmpty()) continue
            val key = "${cfg.urls.joinToString(",")}|${cfg.username}"
            if (!seenKeys.add(key)) continue
            runCatching {
                val builder = PeerConnection.IceServer.builder(cfg.urls)
                if (cfg.username.isNotBlank()) builder.setUsername(cfg.username)
                if (cfg.credential.isNotBlank()) builder.setPassword(cfg.credential)
                servers.add(builder.createIceServer())
            }
        }
        listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
        ).forEach { stun ->
            if (servers.none { s -> s.urls.contains(stun) }) {
                servers.add(PeerConnection.IceServer.builder(stun).createIceServer())
            }
        }
        return servers
    }

    private fun parseParticipantJson(p: JSONObject): Participant? {
        val id = p.optString("id").ifBlank { p.optString("peerId") }
        if (id.isBlank()) return null
        return Participant(
            id = id,
            name = p.optString("name").ifBlank { "Peserta" },
            camOn = p.optBoolean("camOn", false),
            micOn = p.optBoolean("micOn", false),
            screenSharing = p.optBoolean("screenSharing", false),
            handRaised = p.optBoolean("handRaised", false),
            networkQuality = parseNetworkQuality(p.optString("networkQuality")),
            isLocal = id == currentPeerId,
        )
    }

    private fun parseDocument(o: JSONObject?): RemoteDocumentState? {
        if (o == null) return null
        val id = o.optString("id")
        if (id.isBlank()) return null
        val pages = o.optInt("totalPages", o.optInt("pageCount", 1)).coerceAtLeast(1)
        val rawType = o.optString("fileType").ifBlank { "doc" }.lowercase()
        val normalizedType = if (rawType == "htm" || rawType == "xhtml") "HTML" else rawType.uppercase()
        return RemoteDocumentState(
            id = id,
            senderId = o.optString("senderId"),
            senderName = o.optString("senderName").ifBlank { "Peserta" },
            title = o.optString("title").ifBlank { "Dokumen Rapat" },
            fileType = normalizedType,
            pageCount = pages,
            currentPage = o.optInt("currentPage", 0).coerceIn(0, (pages - 1).coerceAtLeast(0)),
            aspectRatio = o.optDouble("aspectRatio", 16.0 / 9.0).toFloat().coerceIn(0.4f, 3.0f),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun parseDocumentsArray(arr: JSONArray?): List<RemoteDocumentState> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                parseDocument(arr.optJSONObject(i) ?: continue)?.let(::add)
            }
        }
    }

    private fun parseSnapshot(o: JSONObject?): RemoteSnapshotState? {
        if (o == null) return null
        val dataUrl = o.optString("dataUrl")
        if (dataUrl.isBlank()) return null
        return RemoteSnapshotState(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            senderId = o.optString("senderId"),
            senderName = o.optString("senderName").ifBlank { "Peserta" },
            title = o.optString("title").ifBlank { "Tangkapan Layar" },
            dataUrl = dataUrl,
        )
    }

    private fun parseScreenRelay(o: JSONObject?): ScreenRelayFrame? {
        if (o == null) return null
        val dataUrl = o.optString("dataUrl")
        if (dataUrl.isBlank()) return null
        return ScreenRelayFrame(
            senderId = o.optString("senderId"),
            senderName = o.optString("senderName").ifBlank { "Peserta" },
            dataUrl = dataUrl,
            width = o.optInt("width", 0),
            height = o.optInt("height", 0),
            updatedAt = o.optLong("timestamp", System.currentTimeMillis()),
        )
    }

    private fun parsePresentationLayout(raw: String): PresentationLayoutMode? = when (raw) {
        "side-by-side" -> PresentationLayoutMode.SIDE_BY_SIDE
        "top-bottom" -> PresentationLayoutMode.TOP_BOTTOM
        else -> null
    }

    private fun parseChatMessage(o: JSONObject): ChatMessage? {
        val text = o.optString("text").ifBlank { o.optString("message") }
        if (text.isBlank()) return null
        return ChatMessage(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            senderId = o.optString("senderId").ifBlank { "remote" },
            senderName = o.optString("senderName").ifBlank { "Peserta" },
            text = text,
            hasTts = o.optBoolean("hasTts", false),
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
        )
    }

    private fun parseAnnotationStroke(o: JSONObject): AnnotationStroke? {
        val ptsArr = o.optJSONArray("points") ?: return null
        val points = buildList {
            for (i in 0 until ptsArr.length()) {
                val pt = ptsArr.optJSONObject(i) ?: continue
                add(NormalizedPoint(pt.optDouble("x").toFloat(), pt.optDouble("y").toFloat()))
            }
        }
        if (points.isEmpty()) return null
        val toolName = o.optString("tool", AnnotationTool.PEN.name).uppercase()
        val tool = enumValues<AnnotationTool>().firstOrNull { it.name == toolName } ?: AnnotationTool.PEN
        val rawColor = o.optString("color")
        val colorHex = when {
            o.has("colorHex") -> o.optLong("colorHex", 0xFFEF4444L)
            rawColor.startsWith("#") && rawColor.length == 7 ->
                runCatching { ("FF" + rawColor.drop(1)).toLong(16) }.getOrDefault(0xFFEF4444L)
            else -> 0xFFEF4444L
        }
        return AnnotationStroke(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            senderId = o.optString("senderId").ifBlank { "remote" },
            senderName = o.optString("senderName").ifBlank { "Peserta" },
            scopeKey = o.optString("scopeKey").ifBlank { "shared" },
            tool = tool,
            colorHex = colorHex,
            widthDp = o.optDouble("widthDp", o.optDouble("size", 3.5)).toFloat(),
            points = points,
        )
    }

    private fun parseNetworkQuality(raw: String): NetworkQuality = when (raw) {
        "low" -> NetworkQuality.LOW
        "very-low" -> NetworkQuality.VERY_LOW
        else -> NetworkQuality.GOOD
    }

    private fun networkQualityToWire(q: NetworkQuality): String = when (q) {
        NetworkQuality.GOOD -> "good"
        NetworkQuality.LOW -> "low"
        NetworkQuality.VERY_LOW -> "very-low"
    }

    private fun mapConnectionQuality(q: ConnectionQuality): NetworkQuality = when (q) {
        ConnectionQuality.EXCELLENT, ConnectionQuality.GOOD -> NetworkQuality.GOOD
        ConnectionQuality.POOR -> NetworkQuality.LOW
        else -> NetworkQuality.VERY_LOW
    }

    suspend fun setMicrophoneEnabled(enabled: Boolean) {
        mediaMutex.withLock {
            currentMicOn = enabled
            lastReportedLocalMicDead = false
            if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                runCatching { cloudflareSfuClient.setMicrophoneEnabled(enabled) }
                sendParticipantUpdate()
                return
            }
            val room = _liveKitRoom.value
            if (room != null) {
                runCatching {
                    val existingAudioTrack = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
                    if (!enabled && existingAudioTrack != null) {
                        runCatching { existingAudioTrack.rtcTrack.setEnabled(false) }
                    }
                    room.localParticipant.setMicrophoneEnabled(enabled)
                    if (enabled) {
                        val nextAudioTrack = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
                        runCatching { nextAudioTrack?.rtcTrack?.setEnabled(true) }
                    }
                    syncLiveKitState(room)
                }.onFailure { err ->
                    Log.w(TAG, "setMicrophoneEnabled($enabled) failed: ${err.message}")
                    if (enabled) {
                        currentMicOn = false
                        _incomingEvents.tryEmit(RoomNetworkEvent.LocalMediaStateChanged(micOn = false))
                    }
                }
            }
            sendParticipantUpdate()
        }
    }

    suspend fun setCameraEnabled(enabled: Boolean) {
        mediaMutex.withLock {
            currentCamOn = enabled
            lastReportedLocalCamDead = false
            if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                runCatching { cloudflareSfuClient.setCameraEnabled(enabled) }
                sendParticipantUpdate()
                return
            }
            val room = _liveKitRoom.value
            if (room != null) {
                runCatching {
                    room.localParticipant.setCameraEnabled(enabled)
                    syncLiveKitState(room)
                }.onFailure { err ->
                    Log.w(TAG, "setCameraEnabled($enabled) failed: ${err.message}")
                    if (enabled) {
                        currentCamOn = false
                        _incomingEvents.tryEmit(RoomNetworkEvent.LocalMediaStateChanged(camOn = false))
                    }
                }
            }
            sendParticipantUpdate()
        }
    }

    fun updateLocalState(
        name: String? = null,
        screenSharing: Boolean? = null,
        handRaised: Boolean? = null,
    ) {
        if (name != null) currentDisplayName = name
        if (screenSharing != null) currentScreenSharing = screenSharing
        if (handRaised != null) currentHandRaised = handRaised
        sendParticipantUpdate()
    }

    private fun sendParticipantUpdate() {
        sendWsPayload(
            JSONObject().apply {
                put("type", "participant:update")
                put("camOn", currentCamOn)
                put("micOn", currentMicOn)
                put("screenSharing", currentScreenSharing)
                put("handRaised", currentHandRaised)
                put("name", currentDisplayName)
            },
        )
    }

    private fun sendNetworkQuality(q: NetworkQuality) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "network:quality")
                put("quality", networkQualityToWire(q))
            },
        )
    }

    fun switchCamera() {
        scope.launch {
            mediaMutex.withLock {
                if (assignedRoomProvider == SfuProvider.CLOUDFLARE) {
                    runCatching { cloudflareSfuClient.switchCamera() }
                    return@withLock
                }
                val room = _liveKitRoom.value ?: return@withLock
                val localTrack = room.localParticipant.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack
                if (localTrack != null) {
                    runCatching { localTrack.switchCamera() }
                        .onFailure { err -> Log.w(TAG, "switchCamera failed: ${err.message}") }
                    // Preserve microphone state after camera switch.
                    val localMicTrack = room.localParticipant.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
                    if (localMicTrack != null) {
                        runCatching { localMicTrack.rtcTrack.setEnabled(currentMicOn) }
                    }
                }
            }
        }
    }

    fun sendChat(message: ChatMessage) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "chat:send")
                put("id", message.id)
                put("text", message.text)
                put("hasTts", message.hasTts)
            },
        )
    }

    fun sendHandRaised(raised: Boolean) {
        currentHandRaised = raised
        sendParticipantUpdate()
    }

    fun sendSnapshotShare(id: String, dataUrl: String, title: String) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "snapshot:share")
                put("id", id)
                put("dataUrl", dataUrl)
                put("title", title)
            },
        )
    }

    fun sendSnapshotClear() {
        sendWsPayload(JSONObject().put("type", "snapshot:clear"))
    }

    fun sendDocumentPage(docId: String, pageIndex: Int) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "document:page")
                put("docId", docId)
                put("pageIndex", pageIndex)
            },
        )
    }

    fun sendDocumentSelect(docId: String) {
        if (docId.isBlank()) return
        sendWsPayload(
            JSONObject().apply {
                put("type", "document:select")
                put("docId", docId)
            },
        )
    }

    fun sendDocumentClear(docId: String? = null) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "document:clear")
                if (!docId.isNullOrBlank()) {
                    put("docId", docId)
                }
            },
        )
    }

    fun sendHostMutePeer(targetPeerId: String) {
        if (targetPeerId.isBlank() || targetPeerId == currentPeerId) return
        sendWsPayload(
            JSONObject().apply {
                put("type", "host:mute")
                put("targetPeerId", targetPeerId)
                put("isCreator", currentIsCreator)
            },
        )
    }

    fun sendHostDisableCamPeer(targetPeerId: String) {
        if (targetPeerId.isBlank() || targetPeerId == currentPeerId) return
        sendWsPayload(
            JSONObject().apply {
                put("type", "host:disable-video")
                put("targetPeerId", targetPeerId)
                put("isCreator", currentIsCreator)
            },
        )
    }

    fun sendPresentationLayout(layout: PresentationLayoutMode) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "presentation:layout")
                put(
                    "layout",
                    when (layout) {
                        PresentationLayoutMode.SIDE_BY_SIDE -> "side-by-side"
                        PresentationLayoutMode.TOP_BOTTOM -> "top-bottom"
                    },
                )
            },
        )
    }

    fun sendRecordingNotice(started: Boolean) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "recording:notice")
                put("event", if (started) "start" else "stop")
            },
        )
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
        val colorCss = String.format("#%06X", stroke.colorHex and 0xFFFFFFL)
        sendWsPayload(
            JSONObject().apply {
                put("type", "annotation:add")
                put(
                    "stroke",
                    JSONObject().apply {
                        put("id", stroke.id)
                        put("senderId", stroke.senderId)
                        put("senderName", stroke.senderName)
                        put("scopeKey", stroke.scopeKey.ifBlank { "shared" })
                        put("tool", stroke.tool.name.lowercase())
                        put("color", colorCss)
                        put("colorHex", stroke.colorHex)
                        put("size", stroke.widthDp.toDouble())
                        put("points", pts)
                    },
                )
            },
        )
    }

    fun sendRemoveStroke(strokeId: String) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "annotation:remove")
                put("strokeId", strokeId)
            },
        )
    }

    fun sendClearStrokes(scopeKey: String? = null) {
        sendWsPayload(
            JSONObject().apply {
                put("type", "annotation:clear")
                if (scopeKey.isNullOrBlank()) {
                    put("scopeKey", JSONObject.NULL)
                } else {
                    put("scopeKey", scopeKey)
                }
            },
        )
    }

    fun sendEndRoomForAll() {
        sendWsPayload(
            JSONObject().apply {
                put("type", "room:end-all")
                put("isCreator", currentIsCreator)
            },
        )
    }

    private fun sendCfTracksUpdated(tracks: List<CloudflareTrackMeta>) {
        val arr = JSONArray().apply {
            tracks.take(16).forEach { meta ->
                put(
                    JSONObject().apply {
                        put("peerId", meta.peerId)
                        put("sessionId", meta.sessionId)
                        put("trackName", meta.trackName)
                        put("kind", meta.kind)
                        put("source", meta.source)
                    },
                )
            }
        }
        sendWsPayload(
            JSONObject().apply {
                put("type", "cf:tracks-updated")
                put("tracks", arr)
            },
        )
    }

    private fun sendWsPayload(payload: JSONObject) {
        runCatching { activeWebSocket?.send(payload.toString()) }
    }

    private fun disconnectLiveKitOnly() {
        roomEventJob?.cancel()
        roomEventJob = null
        val oldRoom = _liveKitRoom.value
        _liveKitRoom.value = null
        _remoteVideoSlots.value = emptyList()
        _localVideoPublication.value = null
        if (oldRoom != null) {
            runCatching { oldRoom.disconnect() }
            runCatching { oldRoom.release() }
        }
    }

    private fun disconnectCloudflareOnly() {
        cloudflareConnectJob?.cancel()
        cloudflareConnectJob = null
        scope.launch { cloudflareSfuClient.disconnect() }
    }

    fun disconnect() {
        sessionNonce++
        liveKitConnectJob?.cancel()
        liveKitConnectJob = null
        cloudflareConnectJob?.cancel()
        cloudflareConnectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        audioWatchdogJob?.cancel()
        audioWatchdogJob = null
        roomStateTimeoutJob?.cancel()
        roomStateTimeoutJob = null
        roomStateReceived = false
        cloudflareRetryAttempt = 0
        lastReportedLocalMicDead = false
        lastReportedLocalCamDead = false
        assignedRoomProvider = null
        cfTrackDirectory.clear()
        disconnectLiveKitOnly()
        scope.launch { cloudflareSfuClient.disconnect() }
        activeWebSocket?.let { ws ->
            runCatching {
                ws.send(JSONObject().put("type", "room:leave").toString())
                ws.close(1000, "Leave")
            }
        }
        activeWebSocket = null
        sfuEnabledInRoom = false
        lastVisiblePeersKey = ""
        wsPeerMap.clear()
        _remoteParticipants.value = emptyList()
        _connectionMode.value = ServerConnectionMode.OFFLINE
        _connectionDetail.value = ""
    }

    fun buildDocumentPageUrl(roomCode: String, docId: String, pageIndex: Int, peerId: String): String {
        val encRoom = URLEncoder.encode(roomCode, "UTF-8")
        val encDoc = URLEncoder.encode(docId, "UTF-8")
        val encPeer = URLEncoder.encode(peerId, "UTF-8")
        return "$DEFAULT_SERVER_URL/api/rooms/$encRoom/document/$encDoc/page/$pageIndex?peerId=$encPeer"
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
