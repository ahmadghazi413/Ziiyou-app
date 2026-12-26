package com.example.model

import androidx.compose.ui.graphics.Color
import java.util.UUID

enum class AppLang(val code: String) {
    ID("id"),
    EN("en"),
}

enum class MeetingStatus {
    SCHEDULED,
    ACTIVE,
    ENDED,
}

enum class VirtualBgMode {
    NONE,
    BLUR,
    IMAGE,
}

enum class VirtualBgPreset(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentColor: Color,
) {
    OFFICE_MINIMAL(
        id = "office-minimal",
        labelId = "Kantor Minimalis",
        labelEn = "Minimal Office",
        primaryColor = Color(0xFFE5E9F0),
        secondaryColor = Color(0xFFCBD5E1),
        accentColor = Color(0xFF93C5FD),
    ),
    STUDIO_BLUE(
        id = "studio-blue",
        labelId = "Studio Biru",
        labelEn = "Blue Studio",
        primaryColor = Color(0xFF1D4ED8),
        secondaryColor = Color(0xFF0F172A),
        accentColor = Color(0xFF10B981),
    ),
    WARM_LOUNGE(
        id = "warm-lounge",
        labelId = "Ruang Hangat",
        labelEn = "Warm Lounge",
        primaryColor = Color(0xFF292524),
        secondaryColor = Color(0xFF0C0A09),
        accentColor = Color(0xFFF59E0B),
    ),
}

enum class NetworkQuality {
    GOOD,
    LOW,
    VERY_LOW,
}

enum class LobbyModal {
    NONE,
    NEW,
    JOIN,
    SCHEDULE,
    LOGIN,
    RECORDINGS,
}

enum class SidePanelTab {
    NONE,
    PARTICIPANTS,
    CHAT,
    NOTES,
    RECORDINGS,
}

enum class AnnotationTool {
    PEN,
    HIGHLIGHTER,
    ARROW,
    RECT,
    ERASER,
}

enum class PresentationLayoutMode {
    SIDE_BY_SIDE,
    TOP_BOTTOM,
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class AnnotationStroke(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val senderName: String,
    val scopeKey: String = "shared",
    val tool: AnnotationTool,
    val colorHex: Long,
    val widthDp: Float,
    val points: List<NormalizedPoint>,
    val createdAt: Long = System.currentTimeMillis(),
)

data class Participant(
    val id: String,
    val name: String,
    val camOn: Boolean,
    val micOn: Boolean,
    val screenSharing: Boolean = false,
    val handRaised: Boolean = false,
    val networkQuality: NetworkQuality = NetworkQuality.GOOD,
    val isLocal: Boolean = false,
    val joinedAt: Long = System.currentTimeMillis(),
)

data class MeetingRecord(
    val id: String = UUID.randomUUID().toString(),
    val ownerId: String = "",
    val roomCode: String,
    val title: String,
    val status: MeetingStatus = MeetingStatus.SCHEDULED,
    val participantCount: Int = 1,
    val scheduledAt: Long? = null,
    val scheduledEndAt: Long? = null,
    val hasPassword: Boolean = false,
    val passcode: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class MeetingNote(
    val id: String = UUID.randomUUID().toString(),
    val roomCode: String,
    val authorId: String,
    val authorName: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val senderName: String,
    val text: String,
    val hasTts: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

data class RecordedClip(
    val id: String = UUID.randomUUID().toString(),
    val roomCode: String,
    val filename: String,
    val localFilePath: String = "",
    val durationSec: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 24L * 60L * 60L * 1000L,
    val sizeBytes: Long = 0L,
    val autoStopped: Boolean = false,
    val includeWatermark: Boolean = true,
)

data class SharedMediaItem(
    val id: String = UUID.randomUUID().toString(),
    val senderId: String,
    val senderName: String,
    val title: String,
    val imageUri: String? = null,
    val documentUri: String? = null,
    val fileTypeLabel: String = "IMG",
    val serverDocId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class RemoteDocumentState(
    val id: String,
    val senderId: String,
    val senderName: String,
    val title: String,
    val fileType: String,
    val pageCount: Int,
    val currentPage: Int,
    val aspectRatio: Float = 16f / 9f,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val totalPages: Int
        get() = pageCount
}

data class RemoteSnapshotState(
    val id: String,
    val senderId: String,
    val senderName: String,
    val title: String,
    val dataUrl: String,
)

data class ScreenRelayFrame(
    val senderId: String,
    val senderName: String,
    val dataUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class TtsNotice(
    val senderName: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
)

enum class ServerConnectionMode {
    OFFLINE,
    CONNECTING,
    LIVEKIT,
    CLOUDFLARE,
    WEBSOCKET,
    ERROR,
}

enum class SfuProvider(val wire: String) {
    LIVEKIT("livekit"),
    CLOUDFLARE("cloudflare"),
    P2P("p2p");

    companion object {
        fun fromWire(raw: String?): SfuProvider = when (raw?.trim()?.lowercase()) {
            "cloudflare" -> CLOUDFLARE
            "livekit" -> LIVEKIT
            "p2p", "mesh" -> P2P
            else -> LIVEKIT
        }
    }
}

enum class DualSfuRoutingMode(val wire: String) {
    AUTO("auto"),
    LIVEKIT("livekit"),
    CLOUDFLARE("cloudflare");

    companion object {
        fun fromWire(raw: String?): DualSfuRoutingMode = when (raw?.trim()?.lowercase()) {
            "livekit" -> LIVEKIT
            "cloudflare" -> CLOUDFLARE
            else -> AUTO
        }
    }
}

data class DualSfuCapacityStatus(
    val routingMode: String = "auto",
    val maxLiveKitParticipants: Int = 100,
    val autoSwitchThreshold: Int = 90,
    val livekitActiveParticipants: Int = 0,
    val livekitRemaining: Int = 100,
    val cloudflareActiveParticipants: Int = 0,
    val p2pActiveParticipants: Int = 0,
    val livekitRoomsCount: Int = 0,
    val cloudflareRoomsCount: Int = 0,
    val p2pRoomsCount: Int = 0,
    val nextRoomProvider: String = "livekit",
)

data class CloudflareSfuAdminConfig(
    val enabled: Boolean = false,
    val appId: String = "",
    val hasSecret: Boolean = false,
    val routingMode: String = "auto",
    val maxLiveKitParticipants: Int = 100,
    val autoSwitchThreshold: Int = 90,
    val capacity: DualSfuCapacityStatus = DualSfuCapacityStatus(),
    val source: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
)

data class CloudflareTrackMeta(
    val peerId: String,
    val sessionId: String,
    val trackName: String,
    val kind: String,
    val source: String,
)

data class AppUpdateInfo(
    val currentVersion: String = "1.0.0",
    val latestVersion: String = "1.0.0",
    val downloadUrl: String = "",
    val fileSize: String = "",
    val releaseNotes: String = "",
    val sourceLabel: String = "",
    val hasUpdate: Boolean = false,
    val checkedAt: Long = 0L,
    val error: String? = null,
)

data class SiteAnnouncementInfo(
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
    val buttonUrl: String = "",
    val buttonText: String = "",
    val targetSite: String = "ziiyou",
    val displayMode: String = "popup",
    val showTransitionLogo: Boolean = false,
    val transitionBadgeText: String = "",
    val updatedAtMs: Long = 0L,
) {
    val isVisibleOnZiiYou: Boolean
        get() = enabled &&
            (targetSite == "both" || targetSite == "ziiyou") &&
            (title.isNotBlank() || message.isNotBlank())

    val notificationKey: String
        get() = "$updatedAtMs|${title.trim()}|${message.trim().take(60)}"
}

data class TurnServerConfig(
    val urls: List<String> = emptyList(),
    val username: String = "",
    val credential: String = "",
    val updatedAt: Long = 0L,
    val source: String = "",
)

data class LiveKitTurnSyncState(
    val serverUrl: String = "https://ziiyou.web.id",
    val liveKitReady: Boolean = false,
    val liveKitAuthValid: Boolean = true,
    val liveKitUrl: String = "",
    val liveKitStatus: String = "",
    val turnReady: Boolean = false,
    val turnUrl: String = "",
    val turnStatus: String = "",
    val serverHasIssue: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val activeProvider: String = "",
    val routingMode: String = "auto",
    val cloudflareEnabled: Boolean = false,
    val cloudflareConfigured: Boolean = false,
    val cloudflareAppId: String = "",
    val capacity: DualSfuCapacityStatus? = null,
)

data class LocalAccount(
    val displayName: String,
    val email: String,
)
