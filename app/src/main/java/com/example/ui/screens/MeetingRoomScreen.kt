package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PresentToAll
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.R
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.PresentationLayoutMode
import com.example.model.RemoteDocumentState
import com.example.model.ServerConnectionMode
import com.example.model.SidePanelTab
import com.example.model.VirtualBgMode
import com.example.util.DocumentRenderer
import com.example.ui.components.AnnotationCanvasOverlay
import com.example.ui.components.CameraPreviewSurface
import com.example.ui.components.ZiiYouMarkTile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiBlueStart
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiMint
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiPurpleLight
import com.example.ui.theme.ZiiRed
import com.example.ui.theme.ZiiRedBright
import com.example.ui.theme.ZiiTeal
import com.example.util.formatDuration
import com.example.util.getInitials
import com.example.util.tr
import com.example.viewmodel.ZiiYouUiState
import io.livekit.android.compose.types.TrackReference
import io.livekit.android.compose.ui.VideoTrackView
import io.livekit.android.room.track.Track

private val ANNOTATION_COLORS = listOf(
    0xFFEF4444L,
    0xFF6D5CE7L,
    0xFF10B981L,
    0xFFFACC15L,
    0xFF0F172AL,
)

@Composable
fun MeetingRoomScreen(
    state: ZiiYouUiState,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    micLevel: Float,
    onRequestPermissions: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleCam: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleHandRaised: () -> Unit,
    onOpenBgDialog: () -> Unit,
    onOpenShareDialog: () -> Unit,
    onStopSharing: () -> Unit,
    onPrevSlide: () -> Unit,
    onNextSlide: () -> Unit,
    onBuildRemoteDocPageUrl: (RemoteDocumentState) -> String,
    onTogglePresentationLayout: () -> Unit,
    onTogglePinPeer: (String) -> Unit,
    onReconnectServer: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleSideTab: (SidePanelTab) -> Unit,
    onToggleInfoPopover: () -> Unit,
    onCopyInvite: () -> Unit,
    onToggleAnnotate: () -> Unit,
    onSelectAnnotateTool: (AnnotationTool) -> Unit,
    onSelectAnnotateColor: (Long) -> Unit,
    onAddStroke: (AnnotationStroke) -> Unit,
    onEraseStroke: (String) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
    onOpenEndDialog: () -> Unit,
    onCloseEndDialog: () -> Unit,
    onLeaveRoom: (Boolean) -> Unit,
) {
    val lang = state.lang
    val isSpeaking = state.micOn && hasMicPermission && micLevel > 0.14f

    BackHandler {
        onOpenEndDialog()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Room Header Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 0.dp,
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Room info button
                            Surface(
                                onClick = onToggleInfoPopover,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.testTag("room_info_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ZiiYouMarkTile(size = 20.dp)
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = ZiiEmerald,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = state.roomCode,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (state.roomPassword.isNotBlank() || state.hasRemotePassword) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = ZiiAmber,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val (connLabel, connColor) = when (state.connectionMode) {
                                    ServerConnectionMode.LIVEKIT -> "LiveKit" to ZiiEmerald
                                    ServerConnectionMode.WEBSOCKET -> "WS" to ZiiTeal
                                    ServerConnectionMode.CONNECTING -> "..." to ZiiAmber
                                    ServerConnectionMode.ERROR, ServerConnectionMode.OFFLINE -> tr(lang, "Lokal", "Local") to ZiiAmber
                                }
                                Surface(
                                    onClick = onToggleInfoPopover,
                                    shape = CircleShape,
                                    color = connColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, connColor.copy(alpha = 0.45f)),
                                ) {
                                    Text(
                                        text = connLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = connColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                if (state.isRecording) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ZiiRed,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FiberManualRecord,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = formatDuration(state.recordingElapsedSec),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = onOpenEndDialog,
                                    shape = RoundedCornerShape(10.dp),
                                    color = ZiiRed,
                                    modifier = Modifier.testTag("room_leave_top_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CallEnd,
                                            contentDescription = stringResource(R.string.cd_leave_room),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = tr(lang, "Keluar", "End"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }

                // Expandable Room Info Popover
                AnimatedVisibility(visible = state.infoPopoverOpen) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = state.meetingTitle.ifBlank { state.roomCode },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "${tr(lang, "Kode Ruang", "Room Code")}: ${state.roomCode}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (state.roomPassword.isNotBlank()) {
                                Text(
                                    text = "Password: ${state.roomPassword}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ZiiAmber,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = ZiiEmerald, modifier = Modifier.size(15.dp))
                                    Column {
                                        Text(
                                            text = "Server: ${state.activeServerHost.ifBlank { state.serverUrl }}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when (state.connectionMode) {
                                                ServerConnectionMode.LIVEKIT -> tr(lang, "Terhubung ke LiveKit SFU (sinkron ziiyou.web.id)", "Connected to LiveKit SFU (ziiyou.web.id)")
                                                ServerConnectionMode.WEBSOCKET -> tr(lang, "Terhubung via WebSocket (sinkron ziiyou.web.id)", "Connected via WebSocket (ziiyou.web.id)")
                                                ServerConnectionMode.CONNECTING -> tr(lang, "Menghubungkan ke ziiyou.web.id...", "Connecting to ziiyou.web.id...")
                                                ServerConnectionMode.ERROR -> state.connectionDetail.ifBlank {
                                                    tr(lang, "Server belum merespons. Coba hubungkan ulang.", "Server unreachable. Try reconnecting.")
                                                }
                                                ServerConnectionMode.OFFLINE -> tr(lang, "Mode lokal", "Local mode")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(onClick = onReconnectServer) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = tr(lang, "Hubungkan ulang", "Reconnect"),
                                        tint = ZiiPurple,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Button(
                                onClick = onCopyInvite,
                                colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr(lang, "Salin Link Undangan", "Copy Invite Link"))
                            }
                        }
                    }
                }

                // Main Stage (either Presentation + Annotation or Full Video Tile)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 92.dp),
                ) {
                    val localMedia = state.sharedMedia
                    val remoteRelay = state.remoteScreenRelay
                    val remoteSnap = state.remoteSnapshot
                    val remoteDoc = state.remoteDocument
                    val hasAnyPresentation = localMedia != null || remoteRelay != null || remoteSnap != null || remoteDoc != null

                    if (hasAnyPresentation) {
                        val headerTypeLabel = when {
                            localMedia != null -> localMedia.fileTypeLabel
                            remoteRelay != null -> tr(lang, "LAYAR", "SCREEN")
                            remoteDoc != null -> remoteDoc.fileType
                            remoteSnap != null -> "IMG"
                            else -> "MEDIA"
                        }
                        val headerTitle = when {
                            localMedia != null -> localMedia.title
                            remoteRelay != null -> "${remoteRelay.senderName} (${tr(lang, "Layar", "Screen")})"
                            remoteDoc != null -> "${remoteDoc.title} · ${remoteDoc.senderName}"
                            remoteSnap != null -> "${remoteSnap.title} · ${remoteSnap.senderName}"
                            else -> ""
                        }
                        val isLocalPresenter = localMedia != null
                        val activeScope = state.activeAnnotationScopeKey
                        val scopedStrokes = remember(state.strokes, activeScope) {
                            state.strokes.filter { it.scopeKey == activeScope || it.scopeKey == "shared" }
                        }

                        var remoteDocRetryKey by remember(remoteDoc?.id, remoteDoc?.currentPage) { mutableIntStateOf(0) }
                        val relayBmp by produceState<Bitmap?>(initialValue = null, key1 = remoteRelay?.dataUrl) {
                            val dataUrl = remoteRelay?.dataUrl ?: return@produceState
                            val decoded = withContext(Dispatchers.Default) {
                                DocumentRenderer.decodeDataUrlToBitmap(dataUrl, maxWidth = 1440)
                            }
                            if (decoded != null) {
                                value = decoded
                            }
                        }
                        val snapBmp by produceState<Bitmap?>(initialValue = null, key1 = remoteSnap?.id, key2 = remoteSnap?.dataUrl) {
                            val dataUrl = remoteSnap?.dataUrl
                            value = if (dataUrl.isNullOrBlank()) {
                                null
                            } else {
                                withContext(Dispatchers.Default) {
                                    DocumentRenderer.decodeDataUrlToBitmap(dataUrl, maxWidth = 1440)
                                }
                            }
                        }

                        val presentationCard: @Composable (Modifier) -> Unit = { cardModifier ->
                            Column(
                                modifier = cardModifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
                            ) {
                                // Presentation Header Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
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
                                                .background(ZiiEmerald.copy(alpha = 0.16f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = headerTypeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ZiiEmerald,
                                            )
                                        }
                                        Text(
                                            text = headerTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (state.isUploadingDocument) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.8.dp,
                                                color = ZiiPurple,
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            onClick = onTogglePresentationLayout,
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("toggle_presentation_layout_button"),
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(6.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (state.presentationLayout == PresentationLayoutMode.TOP_BOTTOM) {
                                                        Icons.Outlined.ViewWeek
                                                    } else {
                                                        Icons.Outlined.ViewAgenda
                                                    },
                                                    contentDescription = tr(lang, "Ubah tata letak", "Switch layout"),
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = onToggleAnnotate,
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (state.annotateOpen) ZiiPurple else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (state.annotateOpen) ZiiPurple else MaterialTheme.colorScheme.outline,
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("toggle_annotate_button"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Draw,
                                                    contentDescription = null,
                                                    tint = if (state.annotateOpen) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = tr(lang, "Coret", "Draw"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (state.annotateOpen) Color.White else MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                        if (isLocalPresenter) {
                                            Surface(
                                                onClick = onStopSharing,
                                                shape = RoundedCornerShape(8.dp),
                                                color = ZiiRed,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("stop_share_button"),
                                            ) {
                                                Text(
                                                    text = "Stop",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Annotation Toolbar
                                AnimatedVisibility(visible = state.annotateOpen) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        ToolChip(Icons.Outlined.Draw, state.annotateTool == AnnotationTool.PEN) {
                                            onSelectAnnotateTool(AnnotationTool.PEN)
                                        }
                                        ToolChip(Icons.Outlined.Brush, state.annotateTool == AnnotationTool.HIGHLIGHTER) {
                                            onSelectAnnotateTool(AnnotationTool.HIGHLIGHTER)
                                        }
                                        ToolChip(Icons.AutoMirrored.Outlined.ArrowForward, state.annotateTool == AnnotationTool.ARROW) {
                                            onSelectAnnotateTool(AnnotationTool.ARROW)
                                        }
                                        ToolChip(Icons.Outlined.CropSquare, state.annotateTool == AnnotationTool.RECT) {
                                            onSelectAnnotateTool(AnnotationTool.RECT)
                                        }
                                        ToolChip(Icons.Outlined.CleaningServices, state.annotateTool == AnnotationTool.ERASER) {
                                            onSelectAnnotateTool(AnnotationTool.ERASER)
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        ANNOTATION_COLORS.forEach { hex ->
                                            val selected = state.annotateColorHex == hex && state.annotateTool != AnnotationTool.ERASER
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(hex))
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) ZiiPurple else MaterialTheme.colorScheme.outline,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable { onSelectAnnotateColor(hex) },
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(
                                            onClick = onUndoStroke,
                                            enabled = scopedStrokes.isNotEmpty(),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = onClearStrokes,
                                            enabled = scopedStrokes.isNotEmpty(),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear", tint = ZiiRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                // Shared Content + Touch Annotation Canvas
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .background(Color(0xFF0F172A)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (localMedia?.imageUri != null) {
                                        SubcomposeAsyncImage(
                                            model = localMedia.imageUri,
                                            contentDescription = localMedia.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = { CircularProgressIndicator(color = ZiiTeal) },
                                            error = {
                                                Text(
                                                    text = tr(lang, "Gagal memuat gambar.", "Failed to load image."),
                                                    color = Color(0xFFCBD5E1),
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            },
                                        )
                                    } else if (localMedia != null && state.isLoadingDocument) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.padding(24.dp),
                                        ) {
                                            CircularProgressIndicator(color = ZiiTeal)
                                            Text(
                                                text = tr(lang, "Membuka materi ${localMedia.title}...", "Loading ${localMedia.title}..."),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White,
                                            )
                                        }
                                    } else if (localMedia != null && state.meetingSlides.isNotEmpty()) {
                                        val safeIndex = state.currentSlideIndex.coerceIn(0, state.meetingSlides.lastIndex)
                                        val slide = state.meetingSlides[safeIndex]
                                        if (slide.bitmap != null) {
                                            Image(
                                                bitmap = slide.bitmap.asImageBitmap(),
                                                contentDescription = slide.title,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            LazyColumn(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(if (slide.isWarning) Color(0xFF1E1B2E) else Color(0xFFF8FAFC))
                                                    .padding(horizontal = 20.dp, vertical = 20.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                item {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = if (slide.isWarning) Icons.Outlined.WarningAmber else Icons.Outlined.Description,
                                                            contentDescription = null,
                                                            tint = if (slide.isWarning) ZiiAmber else ZiiPurple,
                                                            modifier = Modifier.size(22.dp),
                                                        )
                                                        Text(
                                                            text = slide.title,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (slide.isWarning) Color.White else Color(0xFF0F172A),
                                                        )
                                                    }
                                                    Spacer(Modifier.height(6.dp))
                                                    HorizontalDivider(
                                                        color = if (slide.isWarning) Color.White.copy(alpha = 0.2f) else Color(0xFFCBD5E1),
                                                    )
                                                }
                                                items(slide.bodyLines) { line ->
                                                    Text(
                                                        text = "• $line",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = if (slide.isWarning) Color(0xFFE2E8F0) else Color(0xFF1E293B),
                                                    )
                                                }
                                            }
                                        }

                                        if (state.meetingSlides.size > 1) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(bottom = 12.dp),
                                                shape = CircleShape,
                                                color = Color(0xCC0F172A),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 6.dp),
                                                ) {
                                                    IconButton(
                                                        onClick = onPrevSlide,
                                                        enabled = safeIndex > 0,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                                            contentDescription = tr(lang, "Slide sebelumnya", "Previous slide"),
                                                            tint = if (safeIndex > 0) Color.White else Color.Gray,
                                                        )
                                                    }
                                                    Text(
                                                        text = "${safeIndex + 1} / ${state.meetingSlides.size}",
                                                        fontFamily = JetBrainsMonoFamily,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White,
                                                    )
                                                    IconButton(
                                                        onClick = onNextSlide,
                                                        enabled = safeIndex < state.meetingSlides.lastIndex,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                                            contentDescription = tr(lang, "Slide berikutnya", "Next slide"),
                                                            tint = if (safeIndex < state.meetingSlides.lastIndex) Color.White else Color.Gray,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else if (remoteRelay != null) {
                                        val frame = relayBmp
                                        if (frame != null) {
                                            Image(
                                                bitmap = frame.asImageBitmap(),
                                                contentDescription = remoteRelay.senderName,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(color = ZiiTeal)
                                                Text(
                                                    text = tr(lang, "Memuat siaran layar...", "Loading shared screen..."),
                                                    color = Color(0xFFCBD5E1),
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                        }
                                    } else if (remoteDoc != null) {
                                        val pageUrl = remember(
                                            remoteDoc.id,
                                            remoteDoc.currentPage,
                                            state.roomCode,
                                            state.localPeerId,
                                            remoteDocRetryKey,
                                        ) {
                                            val base = onBuildRemoteDocPageUrl(remoteDoc)
                                            if (remoteDocRetryKey == 0) base else "$base&retry=$remoteDocRetryKey"
                                        }
                                        SubcomposeAsyncImage(
                                            model = pageUrl,
                                            contentDescription = remoteDoc.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    CircularProgressIndicator(color = ZiiTeal)
                                                }
                                            },
                                            error = {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(20.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.WarningAmber,
                                                        contentDescription = null,
                                                        tint = ZiiAmber,
                                                        modifier = Modifier.size(32.dp),
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(
                                                        text = tr(lang, "Halaman gagal dimuat dari server.", "Failed to load page from server."),
                                                        color = Color(0xFFE2E8F0),
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                    OutlinedButton(
                                                        onClick = { remoteDocRetryKey++ },
                                                        shape = RoundedCornerShape(8.dp),
                                                    ) {
                                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(tr(lang, "Muat ulang", "Retry"))
                                                    }
                                                }
                                            },
                                        )
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 12.dp),
                                            shape = CircleShape,
                                            color = Color(0xCC0F172A),
                                        ) {
                                            Text(
                                                text = "${remoteDoc.currentPage + 1} / ${remoteDoc.pageCount}",
                                                fontFamily = JetBrainsMonoFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            )
                                        }
                                    } else if (remoteSnap != null) {
                                        val bmp = snapBmp
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = remoteSnap.title,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            CircularProgressIndicator(color = ZiiTeal)
                                        }
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(24.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Description,
                                                contentDescription = null,
                                                tint = ZiiTeal,
                                                modifier = Modifier.size(48.dp),
                                            )
                                            Text(
                                                text = localMedia?.title.orEmpty(),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                            )
                                            Text(
                                                text = tr(
                                                    lang,
                                                    "File ${localMedia?.fileTypeLabel.orEmpty()} siap dicoret-coret bersama.",
                                                    "${localMedia?.fileTypeLabel.orEmpty()} file ready for annotation.",
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFCBD5E1),
                                            )
                                        }
                                    }

                                    AnnotationCanvasOverlay(
                                        strokes = scopedStrokes,
                                        drawingEnabled = state.annotateOpen,
                                        tool = state.annotateTool,
                                        colorHex = state.annotateColorHex,
                                        localPeerId = state.localPeerId,
                                        localName = state.displayName.ifBlank { tr(lang, "Anda", "You") },
                                        onAddStroke = onAddStroke,
                                        onEraseNear = onEraseStroke,
                                    )
                                }
                            }
                        }

                        val hasVideoStrip = state.remoteVideoSlots.isNotEmpty() || (state.camOn && hasCameraPermission)
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useSideBySide = state.presentationLayout == PresentationLayoutMode.SIDE_BY_SIDE &&
                                hasVideoStrip &&
                                maxWidth >= 520.dp

                            if (useSideBySide) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    presentationCard(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                    LazyColumn(
                                        modifier = Modifier
                                            .width(126.dp)
                                            .fillMaxHeight(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(state.remoteVideoSlots, key = { it.participantIdentity }) { slot ->
                                            CompactRemoteVideoTile(
                                                slot = slot,
                                                room = state.liveKitRoom,
                                                isPinned = state.pinnedPeerId == slot.participantIdentity,
                                                onClick = { onTogglePinPeer(slot.participantIdentity) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(94.dp),
                                            )
                                        }
                                        if (state.camOn && hasCameraPermission) {
                                            item(key = "__local_cam__") {
                                                CompactLocalPreviewTile(
                                                    state = state,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(94.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    presentationCard(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    )
                                    if (hasVideoStrip) {
                                        LazyRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(86.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            items(state.remoteVideoSlots, key = { it.participantIdentity }) { slot ->
                                                CompactRemoteVideoTile(
                                                    slot = slot,
                                                    room = state.liveKitRoom,
                                                    isPinned = state.pinnedPeerId == slot.participantIdentity,
                                                    onClick = { onTogglePinPeer(slot.participantIdentity) },
                                                    modifier = Modifier
                                                        .width(120.dp)
                                                        .fillMaxHeight(),
                                                )
                                            }
                                            if (state.camOn && hasCameraPermission) {
                                                item(key = "__local_cam__") {
                                                    CompactLocalPreviewTile(
                                                        state = state,
                                                        modifier = Modifier
                                                            .width(120.dp)
                                                            .fillMaxHeight(),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Multi-participant Video Stage with pinning support
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.remoteVideoSlots.isNotEmpty()) {
                                val primarySlot = state.remoteVideoSlots.firstOrNull {
                                    it.participantIdentity == state.pinnedPeerId
                                } ?: state.remoteVideoSlots.firstOrNull { it.isScreenShare }
                                    ?: state.remoteVideoSlots.first()
                                val extraSlots = state.remoteVideoSlots.filterNot {
                                    it.participantIdentity == primarySlot.participantIdentity
                                }
                                val isPinned = state.pinnedPeerId == primarySlot.participantIdentity

                                Box(
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF0F172A))
                                        .border(
                                            width = if (primarySlot.isSpeaking || isPinned) 2.5.dp else 1.dp,
                                            color = when {
                                                primarySlot.isSpeaking -> ZiiEmerald
                                                isPinned -> ZiiPurple
                                                else -> MaterialTheme.colorScheme.outline
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                        )
                                        .clickable { onTogglePinPeer(primarySlot.participantIdentity) },
                                ) {
                                    if (primarySlot.videoPublication?.track != null && !primarySlot.videoPublication.muted && state.liveKitRoom != null) {
                                        VideoTrackView(
                                            trackReference = TrackReference(
                                                participant = primarySlot.participant,
                                                publication = primarySlot.videoPublication,
                                                source = if (primarySlot.isScreenShare) Track.Source.SCREEN_SHARE else Track.Source.CAMERA,
                                            ),
                                            room = state.liveKitRoom,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .background(Brush.linearGradient(listOf(ZiiBlueStart, ZiiPurple, ZiiTeal))),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = getInitials(primarySlot.displayName),
                                                    fontSize = 26.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                )
                                            }
                                        }
                                    }
                                    if (primarySlot.handRaised) {
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(10.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            color = ZiiAmber,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(Icons.Outlined.BackHand, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                                Text(tr(lang, "Tangan", "Hand"), style = MaterialTheme.typography.labelSmall, color = Color.White)
                                            }
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp),
                                        shape = CircleShape,
                                        color = if (isPinned) ZiiPurple else Color(0x880F172A),
                                    ) {
                                        Box(modifier = Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.PushPin,
                                                contentDescription = tr(lang, "Sematkan peserta", "Pin participant"),
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(10.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xBF0F172A),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            if (!primarySlot.micOn) {
                                                Icon(Icons.Outlined.MicOff, contentDescription = null, tint = ZiiRedBright, modifier = Modifier.size(13.dp))
                                            }
                                            Text(
                                                text = primarySlot.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }

                                if (extraSlots.isNotEmpty()) {
                                    LazyRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(92.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(extraSlots, key = { it.participantIdentity }) { slot ->
                                            Box(
                                                modifier = Modifier
                                                    .width(124.dp)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF0F172A))
                                                    .border(
                                                        width = if (slot.isSpeaking) 2.dp else 1.dp,
                                                        color = if (slot.isSpeaking) ZiiEmerald else MaterialTheme.colorScheme.outline,
                                                        shape = RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable { onTogglePinPeer(slot.participantIdentity) },
                                            ) {
                                                if (slot.videoPublication?.track != null && !slot.videoPublication.muted && state.liveKitRoom != null) {
                                                    VideoTrackView(
                                                        trackReference = TrackReference(
                                                            participant = slot.participant,
                                                            publication = slot.videoPublication,
                                                            source = if (slot.isScreenShare) Track.Source.SCREEN_SHARE else Track.Source.CAMERA,
                                                        ),
                                                        room = state.liveKitRoom,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Text(
                                                            text = getInitials(slot.displayName),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = Color.White,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(4.dp),
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xBF0F172A),
                                                ) {
                                                    Text(
                                                        text = slot.displayName,
                                                        fontSize = 10.sp,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Primary Local Video Tile
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (state.camOn && hasCameraPermission) {
                                            Color.Black
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                    )
                                    .border(
                                        width = if (isSpeaking) 2.5.dp else 1.dp,
                                        color = if (isSpeaking) ZiiEmerald else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(16.dp),
                                    ),
                            ) {
                                val lkRoom = state.liveKitRoom
                                val lkLocalPub = state.localVideoPublication
                                if (state.camOn && hasCameraPermission) {
                                    if (lkRoom != null && lkLocalPub?.track != null && !lkLocalPub.muted) {
                                        VideoTrackView(
                                            trackReference = TrackReference(
                                                participant = lkRoom.localParticipant,
                                                publication = lkLocalPub,
                                                source = Track.Source.CAMERA,
                                            ),
                                            room = lkRoom,
                                            mirror = state.mirrorSelfView && state.useFrontCamera,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else if (lkRoom == null) {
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
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(color = ZiiPurple)
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.linearGradient(
                                                    if (state.darkTheme) {
                                                        listOf(Color(0xFF18181B), Color(0xFF09090B), Color(0xFF27272A))
                                                    } else {
                                                        listOf(Color.White, Color(0xFFF8FAFC), Color(0xFFF5F3FF))
                                                    },
                                                ),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(96.dp)
                                                    .clip(RoundedCornerShape(24.dp))
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(ZiiBlueStart, ZiiPurple, ZiiTeal),
                                                        ),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = getInitials(state.displayName.ifBlank { tr(lang, "Anda", "You") }),
                                                    fontSize = 32.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                )
                                            }
                                            if (!hasCameraPermission || !hasMicPermission) {
                                                Button(
                                                    onClick = onRequestPermissions,
                                                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                                                    shape = RoundedCornerShape(10.dp),
                                                ) {
                                                    Text(tr(lang, "Izinkan Kamera & Mikrofon", "Allow Camera & Mic"))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Top-left Raise Hand badge
                                if (state.handRaised) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(12.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = ZiiAmber,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Outlined.BackHand, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = tr(lang, "Angkat Tangan", "Hand Raised"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }

                                // Top-right Flip Camera button
                                if (state.camOn && hasCameraPermission) {
                                    Surface(
                                        onClick = onSwitchCamera,
                                        shape = CircleShape,
                                        color = Color(0x990F172A),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(12.dp)
                                            .testTag("room_switch_camera_button"),
                                    ) {
                                        Box(
                                            modifier = Modifier.size(48.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Cameraswitch,
                                                contentDescription = stringResource(R.string.cd_switch_camera),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }

                                // Bottom-left Name tag with inline mute & signal bars
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xBF0F172A),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (!state.micOn) {
                                            Icon(
                                                imageVector = Icons.Outlined.MicOff,
                                                contentDescription = null,
                                                tint = ZiiRedBright,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Text(
                                            text = "${state.displayName.ifBlank { tr(lang, "Anda", "You") }}${tr(lang, " (Anda)", " (You)")}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Box(Modifier.width(3.dp).height(5.dp).background(ZiiMint, RoundedCornerShape(1.dp)))
                                            Box(Modifier.width(3.dp).height(8.dp).background(ZiiMint, RoundedCornerShape(1.dp)))
                                            Box(Modifier.width(3.dp).height(11.dp).background(ZiiMint, RoundedCornerShape(1.dp)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating TTS Speech Banner
            AnimatedVisibility(
                visible = state.ttsBanner != null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp),
            ) {
                state.ttsBanner?.let { notice ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xE60F172A),
                        border = BorderStroke(1.dp, ZiiTeal.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VolumeUp,
                                contentDescription = null,
                                tint = ZiiTeal,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${notice.senderName}: ${notice.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Floating Rounded Pill Bottom Control Dock (mirroring web MeetingRoom.tsx)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .shadow(14.dp, CircleShape, spotColor = Color(0x300F172A)),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Mic button with vertical level meter bar
                    DockActionButton(
                        label = if (state.micOn) "Mute" else "Unmute",
                        isActiveDanger = !state.micOn,
                        onClick = {
                            if (!hasMicPermission && !state.micOn) onRequestPermissions()
                            onToggleMic()
                        },
                        testTag = "dock_mic_button",
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = if (state.micOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                                contentDescription = stringResource(R.string.cd_mic_toggle),
                                tint = if (state.micOn) MaterialTheme.colorScheme.onSurface else ZiiRedBright,
                                modifier = Modifier.size(20.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.outline),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (state.micOn && hasMicPermission) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(micLevel.coerceIn(0.08f, 1f))
                                            .background(if (micLevel >= 0.72f) ZiiPurple else ZiiMint),
                                    )
                                }
                            }
                        }
                    }

                    // Camera button
                    DockActionButton(
                        label = if (state.camOn) "Stop" else "Video",
                        isActiveDanger = !state.camOn,
                        onClick = {
                            if (!hasCameraPermission && !state.camOn) onRequestPermissions()
                            onToggleCam()
                        },
                        testTag = "dock_cam_button",
                    ) {
                        Icon(
                            imageVector = if (state.camOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                            contentDescription = stringResource(R.string.cd_cam_toggle),
                            tint = if (state.camOn) MaterialTheme.colorScheme.onSurface else ZiiRedBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Virtual Background
                    DockActionButton(
                        label = tr(lang, "Latar", "Bg"),
                        isActivePurple = state.bgMode != VirtualBgMode.NONE,
                        onClick = onOpenBgDialog,
                        testTag = "dock_bg_button",
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_virtual_bg),
                            tint = if (state.bgMode != VirtualBgMode.NONE) ZiiPurple else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Participants
                    DockActionButton(
                        label = tr(lang, "Peserta", "People"),
                        badge = state.participants.size.toString(),
                        isActivePurple = state.sideTab == SidePanelTab.PARTICIPANTS,
                        onClick = { onToggleSideTab(SidePanelTab.PARTICIPANTS) },
                        testTag = "dock_people_button",
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = tr(lang, "Peserta", "Participants"),
                            tint = if (state.sideTab == SidePanelTab.PARTICIPANTS) ZiiPurple else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Chat
                    DockActionButton(
                        label = tr(lang, "Obrolan", "Chat"),
                        badge = if (state.messages.isNotEmpty()) state.messages.size.toString() else null,
                        isActivePurple = state.sideTab == SidePanelTab.CHAT,
                        onClick = { onToggleSideTab(SidePanelTab.CHAT) },
                        testTag = "dock_chat_button",
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = tr(lang, "Obrolan", "Chat"),
                            tint = if (state.sideTab == SidePanelTab.CHAT) ZiiPurple else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Raise Hand
                    DockActionButton(
                        label = if (state.handRaised) tr(lang, "Turun", "Lower") else tr(lang, "Angkat", "Raise"),
                        isActiveAmber = state.handRaised,
                        onClick = onToggleHandRaised,
                        testTag = "dock_raise_hand_button",
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BackHand,
                            contentDescription = stringResource(R.string.cd_raise_hand),
                            tint = if (state.handRaised) ZiiAmber else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Teal-Green Share Screen Pill
                    Surface(
                        onClick = if (state.sharedMedia != null) onStopSharing else onOpenShareDialog,
                        shape = CircleShape,
                        color = if (state.sharedMedia != null) ZiiRed else ZiiEmerald,
                        modifier = Modifier.testTag("dock_share_button"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = if (state.sharedMedia != null) Icons.Outlined.Stop else Icons.Outlined.PresentToAll,
                                contentDescription = stringResource(R.string.cd_share_screen),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = if (state.sharedMedia != null) "Stop" else tr(lang, "Bagikan", "Share"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    // Record
                    DockActionButton(
                        label = if (state.isRecording) formatDuration(state.recordingElapsedSec) else tr(lang, "Rekam", "Rec"),
                        isActiveDanger = state.isRecording,
                        onClick = onToggleRecording,
                        testTag = "dock_record_button",
                    ) {
                        Icon(
                            imageVector = if (state.isRecording) Icons.Outlined.Stop else Icons.Outlined.RadioButtonChecked,
                            contentDescription = stringResource(R.string.cd_record),
                            tint = if (state.isRecording) ZiiRedBright else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Notes
                    DockActionButton(
                        label = tr(lang, "Catatan", "Notes"),
                        isActivePurple = state.sideTab == SidePanelTab.NOTES,
                        onClick = { onToggleSideTab(SidePanelTab.NOTES) },
                        testTag = "dock_notes_button",
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = tr(lang, "Catatan", "Notes"),
                            tint = if (state.sideTab == SidePanelTab.NOTES) ZiiPurple else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    // Leave / End Meeting Confirmation Dialog
    if (state.endDialogOpen) {
        AlertDialog(
            onDismissRequest = onCloseEndDialog,
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(tr(lang, "Akhiri atau keluar rapat?", "End or leave meeting?"))
            },
            text = {
                Text(
                    tr(
                        lang,
                        "Anda dapat keluar dari ruang ini atau menandai jadwal rapat sebagai selesai.",
                        "You can leave this room or mark this meeting as ended.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                if (state.isLocalHost) {
                    Button(
                        onClick = { onLeaveRoom(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiRed),
                    ) {
                        Text(tr(lang, "Akhiri Semua", "End for All"))
                    }
                } else {
                    Button(
                        onClick = { onLeaveRoom(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiRed),
                    ) {
                        Text(tr(lang, "Keluar", "Leave"))
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onCloseEndDialog) {
                        Text(tr(lang, "Batal", "Cancel"))
                    }
                    if (state.isLocalHost) {
                        OutlinedButton(onClick = { onLeaveRoom(false) }) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "Keluar", "Leave"))
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun DockActionButton(
    label: String,
    badge: String? = null,
    isActiveDanger: Boolean = false,
    isActivePurple: Boolean = false,
    isActiveAmber: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
    icon: @Composable () -> Unit,
) {
    val bgColor = when {
        isActiveDanger -> ZiiRed.copy(alpha = 0.12f)
        isActivePurple -> ZiiPurpleLight.copy(alpha = 0.2f)
        isActiveAmber -> ZiiAmber.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    val labelColor = when {
        isActiveDanger -> ZiiRedBright
        isActivePurple -> ZiiPurple
        isActiveAmber -> ZiiAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box {
                icon()
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(ZiiPurple)
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            text = badge,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) ZiiPurple else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) ZiiPurple else MaterialTheme.colorScheme.outline),
        modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CompactRemoteVideoTile(
    slot: com.example.network.RemoteVideoSlot,
    room: io.livekit.android.room.Room?,
    isPinned: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0F172A))
            .border(
                width = if (slot.isSpeaking || isPinned) 2.dp else 1.dp,
                color = when {
                    slot.isSpeaking -> ZiiEmerald
                    isPinned -> ZiiPurple
                    else -> MaterialTheme.colorScheme.outline
                },
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
    ) {
        if (slot.videoPublication?.track != null && !slot.videoPublication.muted && room != null) {
            VideoTrackView(
                trackReference = TrackReference(
                    participant = slot.participant,
                    publication = slot.videoPublication,
                    source = if (slot.isScreenShare) Track.Source.SCREEN_SHARE else Track.Source.CAMERA,
                ),
                room = room,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = getInitials(slot.displayName),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
            shape = RoundedCornerShape(6.dp),
            color = Color(0xBF0F172A),
        ) {
            Text(
                text = slot.displayName,
                fontSize = 10.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun CompactLocalPreviewTile(
    state: ZiiYouUiState,
    modifier: Modifier = Modifier,
) {
    val lang = state.lang
    val lkRoom = state.liveKitRoom
    val lkLocalPub = state.localVideoPublication
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
    ) {
        if (lkRoom != null && lkLocalPub?.track != null && !lkLocalPub.muted) {
            VideoTrackView(
                trackReference = TrackReference(
                    participant = lkRoom.localParticipant,
                    publication = lkLocalPub,
                    source = Track.Source.CAMERA,
                ),
                room = lkRoom,
                mirror = state.mirrorSelfView && state.useFrontCamera,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (lkRoom == null) {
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
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ZiiPurple, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
            shape = RoundedCornerShape(6.dp),
            color = Color(0xBF0F172A),
        ) {
            Text(
                text = tr(lang, "Anda", "You"),
                fontSize = 10.sp,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

