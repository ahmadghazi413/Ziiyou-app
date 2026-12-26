package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.DEFAULT_SERVER_URL
import com.example.model.AppLang
import com.example.model.LobbyModal
import com.example.model.MeetingRecord
import com.example.viewmodel.AUTO_MEDIA_REFRESH_INTERVAL_MS
import com.example.model.RecordedClip
import com.example.model.VirtualBgMode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiAmberSoftLight
import com.example.ui.theme.ZiiBlueStart
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiMint
import com.example.ui.theme.ZiiOrangeEnd
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiPurpleDark
import com.example.ui.theme.ZiiPurpleSoft
import com.example.ui.theme.ZiiRed
import com.example.ui.theme.ZiiTeal
import com.example.ui.theme.ZiiTealDark
import com.example.ui.theme.ZiiTealSoft
import com.example.util.ROOM_CODE_PREFIX
import com.example.util.extractRoomSuffix
import com.example.util.formatBytes
import com.example.util.formatDuration
import com.example.util.formatRemainingRetention
import com.example.util.formatScheduleRange
import com.example.util.generateRoomSuffix
import com.example.util.getAppSigningSha1
import com.example.util.getInitials
import com.example.util.tr
import com.example.viewmodel.ZiiYouUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LobbyModalHost(
    state: ZiiYouUiState,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    micLevel: Float,
    onRequestMediaPermissions: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleNotificationsEnabled: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpenModal: (LobbyModal) -> Unit,
    onNameChange: (String) -> Unit,
    onNewSuffixChange: (String) -> Unit,
    onRandomizeNewSuffix: () -> Unit,
    onJoinSuffixChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onMeetingTitleChange: (String) -> Unit,
    onToggleCam: () -> Unit,
    onToggleMic: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenBgDialog: () -> Unit,
    onStartNewMeeting: () -> Unit,
    onJoinMeeting: (String) -> Unit,
    onScheduleMeeting: (title: String, suffix: String, password: String, startAt: Long, endAt: Long?) -> MeetingRecord,
    onShareMeeting: (MeetingRecord) -> Unit,
    onDeleteRecording: (String) -> Unit,
    onDownloadRecording: (RecordedClip) -> Unit,
    onShareRecording: (RecordedClip) -> Unit,
    onOpenRecording: (RecordedClip) -> Unit,
    onToggleRecordingWatermark: (String) -> Unit,
    onRefreshLiveKitTurn: () -> Unit,
    onRefreshDualSfu: () -> Unit,
    onTestCloudflareSfu: (appId: String, appSecret: String?) -> Unit,
    onSaveDualSfu: (
        enabled: Boolean,
        appId: String,
        appSecret: String?,
        clearSecret: Boolean,
        routingMode: String,
        maxLiveKit: Int,
        autoSwitchThreshold: Int,
    ) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUpdateUrl: () -> Unit,
    onSaveCustomUpdateConfig: (url: String, version: String, fileSize: String) -> Unit,
    onOpenAnnouncementLink: () -> Unit,
    onSaveAnnouncementConfig: (enabled: Boolean, title: String, message: String, buttonUrl: String, buttonText: String) -> Unit,
    onSignInWithGoogle: (Context) -> Unit,
    onSignInWithGoogleBrowser: (Context) -> Unit,
    onSignOut: () -> Unit,
) {
    if (state.activeModal == LobbyModal.NONE) return
    val lang = state.lang

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 12.dp,
        ) {
            Column {
                // Sticky Modal Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.activeModal == LobbyModal.RECORDINGS) {
                            IconButton(
                                onClick = { onOpenModal(LobbyModal.LOGIN) },
                                modifier = Modifier.testTag("recordings_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        val title = when (state.activeModal) {
                            LobbyModal.NEW -> tr(lang, "Mulai Rapat Baru", "Start New Meeting")
                            LobbyModal.JOIN -> tr(lang, "Gabung ke Ruang Rapat", "Join a Meeting Room")
                            LobbyModal.SCHEDULE -> tr(lang, "Jadwalkan Rapat", "Schedule Meeting")
                            LobbyModal.LOGIN -> tr(lang, "Akun & Profil", "Account & Profile")
                            LobbyModal.RECORDINGS -> tr(lang, "Hasil Rekaman (24 Jam)", "Recordings (24h)")
                            LobbyModal.NONE -> ""
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("modal_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (state.activeModal) {
                        LobbyModal.NEW -> NewMeetingContent(
                            state = state,
                            hasCameraPermission = hasCameraPermission,
                            hasMicPermission = hasMicPermission,
                            micLevel = micLevel,
                            onRequestPermissions = onRequestMediaPermissions,
                            onNameChange = onNameChange,
                            onTitleChange = onMeetingTitleChange,
                            onSuffixChange = onNewSuffixChange,
                            onRandomizeSuffix = onRandomizeNewSuffix,
                            onPasswordChange = onPasswordChange,
                            onToggleCam = onToggleCam,
                            onToggleMic = onToggleMic,
                            onSwitchCamera = onSwitchCamera,
                            onOpenBgDialog = onOpenBgDialog,
                            onSubmit = onStartNewMeeting,
                        )
                        LobbyModal.JOIN -> JoinMeetingContent(
                            state = state,
                            hasCameraPermission = hasCameraPermission,
                            hasMicPermission = hasMicPermission,
                            micLevel = micLevel,
                            onRequestPermissions = onRequestMediaPermissions,
                            onNameChange = onNameChange,
                            onSuffixChange = onJoinSuffixChange,
                            onPasswordChange = onPasswordChange,
                            onToggleCam = onToggleCam,
                            onToggleMic = onToggleMic,
                            onSwitchCamera = onSwitchCamera,
                            onOpenBgDialog = onOpenBgDialog,
                            onSubmit = onJoinMeeting,
                        )
                        LobbyModal.SCHEDULE -> ScheduleMeetingContent(
                            lang = lang,
                            initialSuffix = state.newRoomSuffix,
                            onSchedule = onScheduleMeeting,
                            onShareMeeting = onShareMeeting,
                        )
                        LobbyModal.LOGIN -> AccountModalContent(
                            state = state,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onOpenNotificationSettings = onOpenNotificationSettings,
                            onToggleNotificationsEnabled = onToggleNotificationsEnabled,
                            onNameChange = onNameChange,
                            onRefreshLiveKitTurn = onRefreshLiveKitTurn,
                            onRefreshDualSfu = onRefreshDualSfu,
                            onTestCloudflareSfu = onTestCloudflareSfu,
                            onSaveDualSfu = onSaveDualSfu,
                            onCheckUpdate = onCheckUpdate,
                            onOpenUpdateUrl = onOpenUpdateUrl,
                            onSaveCustomUpdateConfig = onSaveCustomUpdateConfig,
                            onOpenAnnouncementLink = onOpenAnnouncementLink,
                            onSaveAnnouncementConfig = onSaveAnnouncementConfig,
                            onSignInWithGoogle = onSignInWithGoogle,
                            onSignInWithGoogleBrowser = onSignInWithGoogleBrowser,
                            onSignOut = onSignOut,
                            onOpenRecordings = { onOpenModal(LobbyModal.RECORDINGS) },
                            onDone = onDismiss,
                        )
                        LobbyModal.RECORDINGS -> RecordingsModalContent(
                            state = state,
                            onDownload = onDownloadRecording,
                            onShare = onShareRecording,
                            onOpen = onOpenRecording,
                            onDelete = onDeleteRecording,
                            onToggleWatermark = onToggleRecordingWatermark,
                        )
                        LobbyModal.NONE -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewCard(
    state: ZiiYouUiState,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    micLevel: Float,
    onRequestPermissions: () -> Unit,
    onToggleCam: () -> Unit,
    onToggleMic: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenBgDialog: () -> Unit,
) {
    val lang = state.lang
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
    ) {
        if (state.camOn && hasCameraPermission) {
            CameraPreviewSurface(
                camOn = true,
                hasPermission = true,
                useFrontCamera = state.useFrontCamera,
                mirrorSelfView = state.mirrorSelfView,
                bgMode = state.bgMode,
                blurAmount = state.blurAmount,
                bgPreset = state.selectedBgPreset,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                if (state.darkTheme) Color(0xFF18181B) else ZiiPurpleSoft,
                                if (state.darkTheme) Color(0xFF09090B) else Color.White,
                                if (state.darkTheme) Color(0xFF18181B) else ZiiTealSoft,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(ZiiPurple.copy(alpha = 0.16f), ZiiTeal.copy(alpha = 0.22f)),
                                ),
                            )
                            .border(1.dp, ZiiPurple.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = getInitials(state.displayName.ifBlank { tr(lang, "Anda", "You") }),
                            style = MaterialTheme.typography.titleLarge,
                            color = ZiiPurpleDark,
                        )
                    }
                    Text(
                        text = if (!hasCameraPermission && state.camOn) {
                            tr(lang, "Izin kamera diperlukan untuk pratinjau.", "Camera permission is needed for preview.")
                        } else {
                            tr(
                                lang,
                                "Kamera dimatikan. Nyalakan kapan saja.",
                                "Camera is off. You can turn it on anytime.",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!hasCameraPermission || !hasMicPermission) {
                        Button(
                            onClick = onRequestPermissions,
                            colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("grant_media_permission_button"),
                        ) {
                            Text(
                                text = tr(lang, "Aktifkan Kamera & Mikrofon", "Enable Camera & Mic"),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        // Top-right switch camera button when cam is active
        if (state.camOn && hasCameraPermission) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .minimumInteractiveSize(),
                shape = CircleShape,
                color = Color(0x990F172A),
                onClick = onSwitchCamera,
            ) {
                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_switch_camera),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Bottom overlay bar with name + mic meter + toggles
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xCC0F172A)),
                    ),
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB30F172A))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = state.displayName.trim().ifEmpty { tr(lang, "Isi nama", "Your name") },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.micOn && hasMicPermission) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(micLevel.coerceIn(0.08f, 1f))
                                .height(5.dp)
                                .background(ZiiMint),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayToggleChip(
                    active = state.micOn,
                    activeIcon = Icons.Outlined.Mic,
                    inactiveIcon = Icons.Outlined.MicOff,
                    activeTint = ZiiEmerald,
                    onClick = {
                        if (!hasMicPermission && !state.micOn) onRequestPermissions()
                        onToggleMic()
                    },
                    contentDescription = stringResource(R.string.cd_mic_toggle),
                    testTag = "preview_mic_toggle",
                )
                OverlayToggleChip(
                    active = state.camOn,
                    activeIcon = Icons.Outlined.Videocam,
                    inactiveIcon = Icons.Outlined.VideocamOff,
                    activeTint = ZiiPurple,
                    onClick = {
                        if (!hasCameraPermission && !state.camOn) onRequestPermissions()
                        onToggleCam()
                    },
                    contentDescription = stringResource(R.string.cd_cam_toggle),
                    testTag = "preview_cam_toggle",
                )
                OverlayToggleChip(
                    active = state.bgMode == VirtualBgMode.NONE,
                    activeIcon = Icons.Outlined.AutoAwesome,
                    inactiveIcon = Icons.Outlined.AutoAwesome,
                    activeTint = ZiiPurple,
                    forceActiveBg = state.bgMode != VirtualBgMode.NONE,
                    onClick = onOpenBgDialog,
                    contentDescription = stringResource(R.string.cd_virtual_bg),
                    testTag = "preview_bg_button",
                )
            }
        }
    }
}

@Composable
private fun OverlayToggleChip(
    active: Boolean,
    activeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    inactiveIcon: androidx.compose.ui.graphics.vector.ImageVector,
    activeTint: Color,
    forceActiveBg: Boolean = false,
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
) {
    val bgColor = when {
        forceActiveBg -> ZiiPurple
        active -> Color.White.copy(alpha = 0.94f)
        else -> ZiiRed
    }
    val tint = when {
        forceActiveBg -> Color.White
        active -> activeTint
        else -> Color.White
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        modifier = Modifier
            .minimumInteractiveSize()
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (active || forceActiveBg) activeIcon else inactiveIcon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RoomPrefixTextField(
    lang: AppLang,
    suffixValue: String,
    onSuffixChange: (String) -> Unit,
    focusColor: Color,
    onRandomize: (() -> Unit)? = null,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ROOM_CODE_PREFIX,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            OutlinedTextField(
                value = suffixValue,
                onValueChange = { onSuffixChange(extractRoomSuffix(it)) },
                placeholder = {
                    Text(
                        text = "xxxx",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = focusColor,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag(testTag),
            )
        }
        if (onRandomize != null) {
            Surface(
                onClick = onRandomize,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("randomize_room_button"),
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = tr(lang, "Acak kode ruang", "Randomize room code"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewMeetingContent(
    state: ZiiYouUiState,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    micLevel: Float,
    onRequestPermissions: () -> Unit,
    onNameChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onSuffixChange: (String) -> Unit,
    onRandomizeSuffix: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleCam: () -> Unit,
    onToggleMic: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenBgDialog: () -> Unit,
    onSubmit: () -> Unit,
) {
    val lang = state.lang
    var nameError by remember { mutableStateOf<String?>(null) }
    var roomError by remember { mutableStateOf<String?>(null) }
    var showPassword by remember { mutableStateOf(false) }

    CameraPreviewCard(
        state = state,
        hasCameraPermission = hasCameraPermission,
        hasMicPermission = hasMicPermission,
        micLevel = micLevel,
        onRequestPermissions = onRequestPermissions,
        onToggleCam = onToggleCam,
        onToggleMic = onToggleMic,
        onSwitchCamera = onSwitchCamera,
        onOpenBgDialog = onOpenBgDialog,
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Nama Anda *", "Your Name *"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = state.displayName,
            onValueChange = {
                onNameChange(it)
                nameError = null
            },
            placeholder = { Text(tr(lang, "Contoh: Budi Santoso", "e.g., Alex Morgan")) },
            singleLine = true,
            isError = nameError != null,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_meeting_name_input"),
        )
        nameError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ZiiRed)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Judul Rapat (opsional)", "Meeting Title (optional)"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = state.meetingTitle,
            onValueChange = onTitleChange,
            placeholder = { Text(tr(lang, "Contoh: Koordinasi Mingguan", "e.g., Weekly Sync")) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("new_meeting_title_input"),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Kode Ruangan", "Room Code"),
            style = MaterialTheme.typography.labelLarge,
        )
        RoomPrefixTextField(
            lang = lang,
            suffixValue = state.newRoomSuffix,
            onSuffixChange = {
                onSuffixChange(it)
                roomError = null
            },
            focusColor = ZiiOrangeEnd,
            onRandomize = onRandomizeSuffix,
            testTag = "new_meeting_room_input",
        )
        roomError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ZiiRed)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Password Ruangan (opsional)", "Room Password (optional)"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = state.roomPassword,
            onValueChange = onPasswordChange,
            placeholder = { Text(tr(lang, "Kosongkan jika publik", "Leave blank if public")) },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = tr(lang, "Tampilkan password", "Show password"),
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Button(
        onClick = {
            if (state.displayName.trim().isEmpty()) {
                nameError = tr(lang, "Wajib isi nama Anda terlebih dahulu.", "Please enter your name first.")
                return@Button
            }
            if (extractRoomSuffix(state.newRoomSuffix).length < 3) {
                roomError = tr(
                    lang,
                    "Isi minimal 3 karakter setelah ziiyou-.",
                    "Enter at least 3 characters after ziiyou-.",
                )
                return@Button
            }
            onSubmit()
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("start_new_meeting_submit_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ZiiOrangeEnd),
    ) {
        Icon(Icons.Outlined.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = tr(lang, "Mulai Rapat Sekarang", "Start Meeting Now"),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun JoinMeetingContent(
    state: ZiiYouUiState,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    micLevel: Float,
    onRequestPermissions: () -> Unit,
    onNameChange: (String) -> Unit,
    onSuffixChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleCam: () -> Unit,
    onToggleMic: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenBgDialog: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val lang = state.lang
    var nameError by remember { mutableStateOf<String?>(null) }
    var roomError by remember { mutableStateOf<String?>(null) }
    val nameFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.shouldFocusJoinName) {
        if (state.shouldFocusJoinName) {
            runCatching { nameFocusRequester.requestFocus() }
        }
    }

    if (state.pendingInviteRoomCode != null &&
        (state.meetingTitle.isNotBlank() || state.scheduledAt != null)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ZiiTealSoft,
            border = BorderStroke(1.dp, ZiiTeal.copy(alpha = 0.35f)),
            modifier = Modifier.testTag("join_invite_summary_card"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (state.meetingTitle.isNotBlank()) {
                    Text(
                        text = state.meetingTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = ZiiTealDark,
                    )
                }
                state.scheduledAt?.let { startMs ->
                    Text(
                        text = formatScheduleRange(startMs, state.scheduledEndAt, lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = ZiiTealDark.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }

    CameraPreviewCard(
        state = state,
        hasCameraPermission = hasCameraPermission,
        hasMicPermission = hasMicPermission,
        micLevel = micLevel,
        onRequestPermissions = onRequestPermissions,
        onToggleCam = onToggleCam,
        onToggleMic = onToggleMic,
        onSwitchCamera = onSwitchCamera,
        onOpenBgDialog = onOpenBgDialog,
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Nama Anda *", "Your Name *"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = state.displayName,
            onValueChange = {
                onNameChange(it)
                nameError = null
            },
            placeholder = { Text(tr(lang, "Masukkan nama tampilan Anda", "Enter your display name")) },
            singleLine = true,
            isError = nameError != null,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiTealDark),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(nameFocusRequester)
                .testTag("join_meeting_name_input"),
        )
        nameError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ZiiRed)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Kode Ruangan *", "Room Code *"),
            style = MaterialTheme.typography.labelLarge,
        )
        RoomPrefixTextField(
            lang = lang,
            suffixValue = state.joinSuffix,
            onSuffixChange = {
                onSuffixChange(it)
                roomError = null
            },
            focusColor = ZiiEmerald,
            testTag = "join_meeting_room_input",
        )
        roomError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ZiiRed)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Password (jika ada)", "Password (if required)"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = state.roomPassword,
            onValueChange = onPasswordChange,
            placeholder = { Text(tr(lang, "Opsional", "Optional")) },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiTealDark),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Button(
        onClick = {
            if (state.displayName.trim().isEmpty()) {
                nameError = tr(lang, "Wajib isi nama Anda terlebih dahulu.", "Please enter your name first.")
                return@Button
            }
            val cleanSuffix = extractRoomSuffix(state.joinSuffix)
            if (cleanSuffix.length < 3) {
                roomError = tr(
                    lang,
                    "Isi minimal 3 karakter setelah ziiyou-.",
                    "Enter at least 3 characters after ziiyou-.",
                )
                return@Button
            }
            onSubmit(cleanSuffix)
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("join_meeting_submit_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
    ) {
        Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = tr(lang, "Gabung Sekarang", "Join Now"),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun ScheduleMeetingContent(
    lang: AppLang,
    initialSuffix: String,
    onSchedule: (title: String, suffix: String, password: String, startAt: Long, endAt: Long?) -> MeetingRecord,
    onShareMeeting: (MeetingRecord) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf(initialSuffix.ifBlank { generateRoomSuffix() }) }
    var password by remember { mutableStateOf("") }
    var startMillis by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }.timeInMillis,
        )
    }
    var endMillis by remember { mutableLongStateOf(startMillis + 60 * 60 * 1000L) }
    var notice by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<MeetingRecord?>(null) }

    val fmt = remember(lang) {
        SimpleDateFormat("EEE, d MMM yyyy · HH:mm", if (lang == AppLang.EN) Locale.US else Locale.forLanguageTag("id-ID"))
    }

    fun pickDateTime(currentMs: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMs }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, month)
                cal.set(Calendar.DAY_OF_MONTH, day)
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hour)
                        cal.set(Calendar.MINUTE, minute)
                        onPicked(cal.timeInMillis)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = tr(lang, "Judul Rapat", "Meeting Title"), style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text(tr(lang, "Contoh: Presentasi Proyek", "e.g., Project Demo")) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("schedule_title_input"),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = tr(lang, "Kode Ruangan", "Room Code"), style = MaterialTheme.typography.labelLarge)
        RoomPrefixTextField(
            lang = lang,
            suffixValue = suffix,
            onSuffixChange = { suffix = it },
            focusColor = ZiiPurple,
            onRandomize = { suffix = generateRoomSuffix() },
            testTag = "schedule_room_input",
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = tr(lang, "Mulai", "Start"), style = MaterialTheme.typography.labelLarge)
            Surface(
                onClick = {
                    pickDateTime(startMillis) { picked ->
                        startMillis = picked
                        if (endMillis <= picked) endMillis = picked + 60 * 60 * 1000L
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = ZiiPurple,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = fmt.format(Date(startMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = tr(lang, "Selesai (est.)", "End (est.)"), style = MaterialTheme.typography.labelLarge)
            Surface(
                onClick = { pickDateTime(endMillis) { endMillis = it } },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = ZiiTealDark,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = fmt.format(Date(endMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = tr(lang, "Password Ruangan (opsional)", "Room Password (optional)"),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            placeholder = { Text(tr(lang, "Contoh: team2026", "e.g., team2026")) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    notice?.let { msg ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ZiiTealSoft,
            border = BorderStroke(1.dp, ZiiTeal.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, color = Color(0xFF0F172A))
                created?.let { rec ->
                    Button(
                        onClick = { onShareMeeting(rec) },
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Salin & Bagikan Undangan", "Copy & Share Invite"))
                    }
                }
            }
        }
    }

    Button(
        onClick = {
            if (extractRoomSuffix(suffix).length < 3) {
                notice = tr(lang, "Kode ruangan minimal 3 karakter setelah ziiyou-.", "Room code must be at least 3 characters.")
                return@Button
            }
            if (endMillis <= startMillis) {
                notice = tr(lang, "Jam selesai harus lebih lambat dari jam mulai.", "End time must be after start time.")
                return@Button
            }
            val saved = onSchedule(title, suffix, password, startMillis, endMillis)
            created = saved
            title = ""
            password = ""
            notice = tr(
                lang,
                "Jadwal tersimpan! ${formatScheduleRange(startMillis, endMillis, lang)}",
                "Schedule saved! ${formatScheduleRange(startMillis, endMillis, lang)}",
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("save_schedule_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
    ) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = tr(lang, "Simpan Jadwal Rapat", "Save Meeting Schedule"),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun AccountModalContent(
    state: ZiiYouUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleNotificationsEnabled: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onRefreshLiveKitTurn: () -> Unit,
    onRefreshDualSfu: () -> Unit,
    onTestCloudflareSfu: (appId: String, appSecret: String?) -> Unit,
    onSaveDualSfu: (
        enabled: Boolean,
        appId: String,
        appSecret: String?,
        clearSecret: Boolean,
        routingMode: String,
        maxLiveKit: Int,
        autoSwitchThreshold: Int,
    ) -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUpdateUrl: () -> Unit,
    onSaveCustomUpdateConfig: (url: String, version: String, fileSize: String) -> Unit,
    onOpenAnnouncementLink: () -> Unit,
    onSaveAnnouncementConfig: (enabled: Boolean, title: String, message: String, buttonUrl: String, buttonText: String) -> Unit,
    onSignInWithGoogle: (Context) -> Unit,
    onSignInWithGoogleBrowser: (Context) -> Unit,
    onSignOut: () -> Unit,
    onOpenRecordings: () -> Unit,
    onDone: () -> Unit,
) {
    val lang = state.lang
    val context = LocalContext.current
    val user = state.currentUser
    val sha1 = remember(context) { getAppSigningSha1(context) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(ZiiBlueStart, ZiiPurple, ZiiTeal))),
                    contentAlignment = Alignment.Center,
                ) {
                    val photoUrl = user?.photoUrl?.toString()
                    if (!photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = tr(lang, "Foto profil Google", "Google profile photo"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                        )
                    } else {
                        Text(
                            text = getInitials(user?.displayName?.takeIf { it.isNotBlank() } ?: state.displayName.ifBlank { "Z" }),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user?.displayName?.takeIf { it.isNotBlank() }
                            ?: state.displayName.ifBlank { tr(lang, "Pengguna Zii You!", "Zii You! User") },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = user?.email ?: tr(lang, "Belum masuk akun Google", "Not signed in to Google"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (user != null) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDone,
                                contentDescription = null,
                                tint = ZiiEmerald,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = tr(lang, "Tersinkron ke Cloud", "Synced to Cloud"),
                                style = MaterialTheme.typography.labelSmall,
                                color = ZiiTealDark,
                            )
                        }
                    }
                }
            }

            state.authError?.let { errorMsg ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ZiiRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, ZiiRed.copy(alpha = 0.35f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = ZiiRed,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = ZiiRed,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (!sha1.isNullOrBlank()) {
                            Text(
                                text = "APK SHA-1: $sha1",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (user == null) {
                Text(
                    text = tr(
                        lang,
                        "Masuk dengan Google untuk menyinkronkan jadwal rapat dan catatan dengan versi web.",
                        "Sign in with Google to sync meeting schedules and notes with the web app.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { onSignInWithGoogle(context) },
                    enabled = !state.isSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                ) {
                    if (state.isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Masuk...", "Signing in..."))
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Masuk dengan Google", "Sign in with Google"))
                    }
                }
                OutlinedButton(
                    onClick = { onSignInWithGoogleBrowser(context) },
                    enabled = !state.isSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sign_in_browser_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ZiiPurple.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tr(lang, "Login Google via Browser", "Sign in with Google (Browser)"),
                        color = ZiiPurple,
                    )
                }
                if (!sha1.isNullOrBlank()) {
                    var shaCopied by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.testTag("apk_sha1_diagnostic_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr(lang, "Diagnostik APK SHA-1", "APK SHA-1 Diagnostic"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = sha1,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("APK SHA-1", sha1))
                                    shaCopied = true
                                },
                                modifier = Modifier.testTag("copy_apk_sha1_button"),
                            ) {
                                Icon(
                                    imageVector = if (shaCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                    contentDescription = tr(lang, "Salin APK SHA-1", "Copy APK SHA-1"),
                                    tint = if (shaCopied) ZiiEmerald else ZiiPurple,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sign_out_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ZiiRed.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = ZiiRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr(lang, "Keluar dari Akun Google", "Sign out from Google"), color = ZiiRed)
                }
            }

            OutlinedTextField(
                value = state.displayName,
                onValueChange = onNameChange,
                label = { Text(tr(lang, "Nama Tampilan", "Display Name")) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_name_input"),
            )
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_account_name_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
            ) {
                Icon(Icons.Outlined.PersonOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr(lang, "Simpan Nama & Lanjut", "Save Name & Continue"))
            }
        }
    }

    // Locked Meeting Server Card (auto-synced to https://ziiyou.web.id)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Dns, contentDescription = null, tint = ZiiTealDark, modifier = Modifier.size(18.dp))
                    Text(
                        text = tr(lang, "Server Rapat", "Meeting Server"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ZiiEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ZiiEmerald.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = tr(lang, "Terkunci", "Locked"),
                            tint = ZiiEmerald,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = tr(lang, "Terkunci", "Locked"),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZiiEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("locked_server_url_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = DEFAULT_SERVER_URL,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ZiiTealDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = ZiiEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = tr(
                    lang,
                    "Otomatis tersinkron ke web ziiyou.web.id dan dikunci agar tidak dapat diubah sembarangan.",
                    "Automatically synced to web ziiyou.web.id and locked against unauthorized changes.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // Admin-Only Settings: Background LiveKit & TURN Sync (auto-refresh every 2 hours)
    if (state.isAdmin) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.testTag("admin_livekit_turn_card"),
        ) {
            val sync = state.liveKitTurnSync
            val timeText = remember(sync.lastSyncedAt) {
                if (sync.lastSyncedAt <= 0L) ""
                else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(sync.lastSyncedAt))
            }
            val nextRefreshText = remember(sync.lastSyncedAt) {
                if (sync.lastSyncedAt <= 0L) ""
                else SimpleDateFormat("HH:mm", Locale.getDefault()).format(
                    Date(sync.lastSyncedAt + AUTO_MEDIA_REFRESH_INTERVAL_MS),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(lang, "Pengaturan Admin — LiveKit & TURN", "Admin Settings — LiveKit & TURN"),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = tr(
                                lang,
                                "Otomatis diperbarui setiap 2 jam di latar belakang (disembunyikan dari peserta rapat).",
                                "Auto-refreshes silently every 2 hours in the background (hidden from meeting participants).",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "LiveKit SFU",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (sync.liveKitReady) tr(lang, "Siap", "Ready") else tr(lang, "Otomatis", "Auto"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (sync.liveKitReady) ZiiEmerald else ZiiAmber,
                            )
                        }
                        Text(
                            text = sync.liveKitStatus.ifBlank { tr(lang, "Menunggu sinkronisasi...", "Pending sync...") },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "TURN / ICE",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (sync.turnReady) tr(lang, "Aktif", "Active") else "STUN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (sync.turnReady) ZiiEmerald else ZiiTealDark,
                            )
                        }
                        Text(
                            text = buildString {
                                append(sync.turnStatus.ifBlank { "STUN/TURN" })
                                if (sync.turnUrl.isNotBlank()) {
                                    append(" · ")
                                    append(sync.turnUrl)
                                }
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (timeText.isNotBlank()) {
                            Text(
                                text = tr(
                                    lang,
                                    "Terakhir refresh: $timeText · Berikutnya otomatis: $nextRefreshText",
                                    "Last refreshed: $timeText · Next auto-refresh: $nextRefreshText",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Button(
                    onClick = onRefreshLiveKitTurn,
                    enabled = !sync.isRefreshing,
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiTealDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("refresh_livekit_turn_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (sync.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Menyegarkan LiveKit & TURN...", "Refreshing LiveKit & TURN..."))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Refresh Sekarang (Admin)", "Refresh Now (Admin)"))
                    }
                }
            }
        }

        DualSfuAdminCard(
            lang = lang,
            config = state.cfAdminConfig,
            onRefresh = onRefreshDualSfu,
            onTestCloudflare = onTestCloudflareSfu,
            onSave = onSaveDualSfu,
        )
    }

    // Notification Permission & Alerts Settings Card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.testTag("notification_settings_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (hasNotificationPermission && state.notificationsEnabled) {
                        Icons.Outlined.NotificationsActive
                    } else {
                        Icons.Outlined.NotificationsOff
                    },
                    contentDescription = null,
                    tint = if (hasNotificationPermission && state.notificationsEnabled) ZiiEmerald else ZiiAmber,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(lang, "Izin & Notifikasi Aplikasi", "App Notifications & Permission"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = tr(
                            lang,
                            "Terima pemberitahuan otomatis saat ada update APK atau pengumuman resmi.",
                            "Receive automatic alerts for APK updates or official announcements.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val badgeBg = when {
                    !hasNotificationPermission -> ZiiAmber.copy(alpha = 0.16f)
                    state.notificationsEnabled -> ZiiEmerald.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                }
                val badgeFg = when {
                    !hasNotificationPermission -> ZiiAmber
                    state.notificationsEnabled -> ZiiEmerald
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val badgeLabel = when {
                    !hasNotificationPermission -> tr(lang, "Perlu Izin", "Denied")
                    state.notificationsEnabled -> tr(lang, "Aktif", "Active")
                    else -> tr(lang, "Mati", "Off")
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (!hasNotificationPermission) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onRequestNotificationPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiTealDark),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("grant_notification_permission_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Izinkan Notifikasi", "Allow Notifications"))
                    }
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_notification_settings_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = tr(lang, "Pengaturan HP", "System Settings"), modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onOpenNotificationSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_notification_settings_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "Pengaturan Notifikasi Sistem", "System Notification Settings"))
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onToggleNotificationsEnabled(!state.notificationsEnabled) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(lang, "Notifikasi Update & Pengumuman", "Update & Announcement Alerts"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tr(
                                lang,
                                "Cek berkala di latar belakang setiap 2 jam & saat aplikasi dibuka.",
                                "Checks periodically every 2 hours in the background & on app launch.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.notificationsEnabled,
                        onCheckedChange = onToggleNotificationsEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ZiiEmerald,
                        ),
                        modifier = Modifier.testTag("toggle_update_announcement_notifications_switch"),
                    )
                }
            }
        }
    }

    // In-App Software Update & Announcement Card
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(lang, "Pembaruan & Pengumuman", "Software Update & Announcements"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "${tr(lang, "Versi terpasang", "Installed")}: v${BuildConfig.VERSION_NAME}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.updateInfo?.hasUpdate == true) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ZiiEmerald.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "v${state.updateInfo.latestVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ZiiEmerald,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            state.updateInfo?.let { info ->
                val statusMsg = when {
                    info.hasUpdate -> tr(
                        lang,
                        "Pembaruan v${info.latestVersion} tersedia (${info.sourceLabel}${if (info.fileSize.isNotBlank()) " · ${info.fileSize}" else ""}).",
                        "Update v${info.latestVersion} available (${info.sourceLabel}).",
                    )
                    info.error != null -> info.error
                    else -> tr(
                        lang,
                        "Anda sudah menggunakan versi terbaru (v${info.latestVersion}).",
                        "You are on the latest version (v${info.latestVersion}).",
                    )
                }
                Text(
                    text = statusMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info.hasUpdate) ZiiEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onCheckUpdate,
                    enabled = !state.isCheckingUpdate,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("check_update_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (state.isCheckingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Mengecek...", "Checking..."))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Cek Update", "Check Update"))
                    }
                }
                if (state.updateInfo?.hasUpdate == true && state.updateInfo.downloadUrl.isNotBlank()) {
                    Button(
                        onClick = onOpenUpdateUrl,
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_update_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Unduh Update", "Get Update"))
                    }
                }
            }

            // Active official announcement preview inside Update & Announcements card
            val activeAnnouncement = state.announcement?.takeIf { it.isVisibleOnZiiYou }
            if (activeAnnouncement != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (state.darkTheme) Color(0xFF2E1065).copy(alpha = 0.45f) else ZiiPurpleSoft,
                    border = BorderStroke(1.dp, ZiiPurple.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("profile_active_announcement_box"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Campaign, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(16.dp))
                            Text(
                                text = activeAnnouncement.title.ifBlank {
                                    tr(lang, "Pengumuman Resmi", "Official Announcement")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (activeAnnouncement.message.isNotBlank()) {
                            Text(
                                text = activeAnnouncement.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (activeAnnouncement.buttonUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = onOpenAnnouncementLink,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_announcement_link_button"),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    activeAnnouncement.buttonText.ifBlank {
                                        tr(lang, "Buka Tautan Pengumuman", "Open Announcement Link")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (state.isAdmin) {
                var urlInput by remember(state.updateInfo?.downloadUrl) {
                    mutableStateOf(state.updateInfo?.downloadUrl.orEmpty())
                }
                var versionInput by remember(state.updateInfo?.latestVersion) {
                    mutableStateOf(state.updateInfo?.latestVersion.orEmpty())
                }
                var sizeInput by remember(state.updateInfo?.fileSize) {
                    mutableStateOf(state.updateInfo?.fileSize.orEmpty())
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Text(
                    text = tr(lang, "Admin: Link Update APK", "Admin: APK Update Link"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ZiiPurple,
                )
                Text(
                    text = tr(
                        lang,
                        "Masukkan link download sendiri (bukan GitHub) agar pengguna dapat mengunduh dari menu Profil.",
                        "Enter a custom download URL so users can download updates from the Profile menu.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(tr(lang, "Link Download (https://...)", "Download Link (https://...)")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_url_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = versionInput,
                        onValueChange = { versionInput = it },
                        label = { Text(tr(lang, "Versi Terbaru", "Latest Version")) },
                        placeholder = { Text("1.0.9") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_update_version_input"),
                    )
                    OutlinedTextField(
                        value = sizeInput,
                        onValueChange = { sizeInput = it },
                        label = { Text(tr(lang, "Ukuran (opsional)", "Size (optional)")) },
                        placeholder = { Text("42 MB") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_update_size_input"),
                    )
                }
                Button(
                    onClick = { onSaveCustomUpdateConfig(urlInput, versionInput, sizeInput) },
                    enabled = !state.isSavingUpdateConfig,
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_save_update_link_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (state.isSavingUpdateConfig) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Menyimpan...", "Saving..."))
                    } else {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Simpan Link Update", "Save Update Link"))
                    }
                }

                // Admin: Announcement Publisher
                var annEnabled by remember(state.announcement?.enabled, state.announcement?.updatedAtMs) {
                    mutableStateOf(state.announcement?.enabled ?: false)
                }
                var annTitle by remember(state.announcement?.title, state.announcement?.updatedAtMs) {
                    mutableStateOf(state.announcement?.title.orEmpty())
                }
                var annMessage by remember(state.announcement?.message, state.announcement?.updatedAtMs) {
                    mutableStateOf(state.announcement?.message.orEmpty())
                }
                var annButtonText by remember(state.announcement?.buttonText, state.announcement?.updatedAtMs) {
                    mutableStateOf(state.announcement?.buttonText.orEmpty())
                }
                var annButtonUrl by remember(state.announcement?.buttonUrl, state.announcement?.updatedAtMs) {
                    mutableStateOf(state.announcement?.buttonUrl.orEmpty())
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { annEnabled = !annEnabled },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(lang, "Admin: Pengumuman Resmi", "Admin: Official Announcement"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = ZiiPurple,
                        )
                        Text(
                            text = tr(
                                lang,
                                "Tampilkan popup di Home & kirim notifikasi pengumuman ke pengguna.",
                                "Show Home popup & send announcement notification to users.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = annEnabled,
                        onCheckedChange = { annEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ZiiPurple,
                        ),
                        modifier = Modifier.testTag("admin_announcement_enabled_switch"),
                    )
                }
                OutlinedTextField(
                    value = annTitle,
                    onValueChange = { annTitle = it.take(120) },
                    label = { Text(tr(lang, "Judul Pengumuman", "Announcement Title")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_announcement_title_input"),
                )
                OutlinedTextField(
                    value = annMessage,
                    onValueChange = { annMessage = it.take(2000) },
                    label = { Text(tr(lang, "Isi Pengumuman", "Announcement Message")) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_announcement_message_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = annButtonText,
                        onValueChange = { annButtonText = it.take(60) },
                        label = { Text(tr(lang, "Teks Tombol (opsional)", "Button Text (optional)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_announcement_btn_text_input"),
                    )
                    OutlinedTextField(
                        value = annButtonUrl,
                        onValueChange = { annButtonUrl = it.take(500) },
                        label = { Text(tr(lang, "Link Tombol (opsional)", "Button Link (optional)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_announcement_btn_url_input"),
                    )
                }
                Button(
                    onClick = {
                        onSaveAnnouncementConfig(
                            annEnabled,
                            annTitle,
                            annMessage,
                            annButtonUrl,
                            annButtonText,
                        )
                    },
                    enabled = !state.isSavingAnnouncement,
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiTealDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_save_announcement_button"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    if (state.isSavingAnnouncement) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Menyimpan...", "Saving..."))
                    } else {
                        Icon(Icons.Outlined.Campaign, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "Simpan Pengumuman", "Save Announcement"))
                    }
                }
            }
        }
    }

    // Recordings card inside account modal
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (state.darkTheme) Color(0xFF2E1065).copy(alpha = 0.35f) else ZiiPurpleSoft,
        border = BorderStroke(1.dp, ZiiPurple.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, ZiiPurple.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Movie, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = tr(lang, "Hasil Rekaman & Unduh", "Recordings & Downloads"),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = tr(lang, "Disimpan sementara 24 jam", "Kept temporarily for 24 hours"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ZiiPurple.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "${state.recordings.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ZiiPurple,
                    )
                }
            }
            Button(
                onClick = onOpenRecordings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_recordings_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
            ) {
                Text(
                    text = tr(lang, "Lihat Daftar Rekaman (${state.recordings.size})", "View Recordings (${state.recordings.size})"),
                )
            }
        }
    }
}

@Composable
private fun RecordingsModalContent(
    state: ZiiYouUiState,
    onDownload: (RecordedClip) -> Unit,
    onShare: (RecordedClip) -> Unit,
    onOpen: (RecordedClip) -> Unit,
    onDelete: (String) -> Unit,
    onToggleWatermark: (String) -> Unit,
) {
    val lang = state.lang
    val now = System.currentTimeMillis()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (state.darkTheme) Color(0xFF2E1065).copy(alpha = 0.35f) else ZiiPurpleSoft,
        border = BorderStroke(1.dp, ZiiPurple.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = ZiiPurple, modifier = Modifier.size(18.dp))
            Text(
                text = tr(
                    lang,
                    "Rekaman rapat disimpan sementara selama 24 jam. Tekan Unduh untuk menyimpannya permanen ke folder Downloads/ZiiYou.",
                    "Meeting recordings are stored temporarily for 24 hours. Tap Download to save permanently to Downloads/ZiiYou.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (state.recordings.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = tr(lang, "Belum ada hasil rekaman tersimpan", "No saved recordings yet"),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = tr(
                    lang,
                    "Tekan tombol Rekam di dalam rapat untuk menyimpan sesi.",
                    "Tap Record inside a meeting to save your session.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        state.recordings.forEach { clip ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = clip.filename,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${clip.roomCode} · ${formatDuration(clip.durationSec)} · ${formatBytes(clip.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ZiiAmberSoftLight)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = formatRemainingRetention(clip.expiresAt, now, lang),
                                style = MaterialTheme.typography.labelSmall,
                                color = ZiiAmber,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { onToggleWatermark(clip.id) },
                        ) {
                            Checkbox(
                                checked = clip.includeWatermark,
                                onCheckedChange = { onToggleWatermark(clip.id) },
                                colors = CheckboxDefaults.colors(checkedColor = ZiiPurple),
                            )
                            Text(
                                text = tr(lang, "Watermark Zii You!", "Zii You! Watermark"),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = { onDelete(clip.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = tr(lang, "Hapus", "Delete"),
                                tint = ZiiRed,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onDownload(clip) },
                            colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_recording_button"),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "Unduh", "Download"), style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onOpen(clip) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "Buka", "Play"), style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onShare(clip) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.minimumInteractiveSize(): Modifier = this.minimumInteractiveComponentSize()
