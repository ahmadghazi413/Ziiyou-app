package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RecordedClip
import com.example.model.SidePanelTab
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiBlueStart
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiRed
import com.example.ui.theme.ZiiTeal
import com.example.util.formatBytes
import com.example.util.formatDuration
import com.example.util.formatRemainingRetention
import com.example.util.getInitials
import com.example.util.tr
import com.example.viewmodel.ZiiYouUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeetingSideSheet(
    state: ZiiYouUiState,
    onSelectTab: (SidePanelTab) -> Unit,
    onDismiss: () -> Unit,
    onShareInvite: () -> Unit,
    onSendMessage: (String, Boolean) -> Unit,
    onToggleTts: () -> Unit,
    onAddNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDownloadRecording: (RecordedClip) -> Unit,
    onShareRecording: (RecordedClip) -> Unit,
    onOpenRecording: (RecordedClip) -> Unit,
    onDeleteRecording: (String) -> Unit,
    onRenameSelf: (String) -> Unit,
    onHostMutePeer: (String) -> Unit,
    onHostDisableCamPeer: (String) -> Unit,
) {
    if (state.sideTab == SidePanelTab.NONE) return
    val lang = state.lang
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(state.displayName) { mutableStateOf(state.displayName.take(40)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 560.dp)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val heading = when (state.sideTab) {
                    SidePanelTab.PARTICIPANTS -> "${tr(lang, "Peserta", "Participants")} (${state.participants.size})"
                    SidePanelTab.CHAT -> tr(lang, "Obrolan Rapat", "Meeting Chat")
                    SidePanelTab.NOTES -> tr(lang, "Catatan Rapat", "Meeting Notes")
                    SidePanelTab.RECORDINGS -> "${tr(lang, "Rekaman", "Recordings")} (${state.recordings.size})"
                    SidePanelTab.NONE -> ""
                }
                Text(heading, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 4-tab switcher matching web SidePanel.tsx
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SideTabPill(
                    label = tr(lang, "Peserta", "People"),
                    icon = Icons.Outlined.Group,
                    selected = state.sideTab == SidePanelTab.PARTICIPANTS,
                    onClick = { onSelectTab(SidePanelTab.PARTICIPANTS) },
                    modifier = Modifier.weight(1f),
                )
                SideTabPill(
                    label = tr(lang, "Obrolan", "Chat"),
                    icon = Icons.Outlined.ChatBubbleOutline,
                    selected = state.sideTab == SidePanelTab.CHAT,
                    onClick = { onSelectTab(SidePanelTab.CHAT) },
                    modifier = Modifier.weight(1f),
                )
                SideTabPill(
                    label = tr(lang, "Catatan", "Notes"),
                    icon = Icons.Outlined.Description,
                    selected = state.sideTab == SidePanelTab.NOTES,
                    onClick = { onSelectTab(SidePanelTab.NOTES) },
                    modifier = Modifier.weight(1f),
                )
                SideTabPill(
                    label = tr(lang, "Rekam", "Clips"),
                    icon = Icons.Outlined.Movie,
                    selected = state.sideTab == SidePanelTab.RECORDINGS,
                    onClick = { onSelectTab(SidePanelTab.RECORDINGS) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))

            when (state.sideTab) {
                SidePanelTab.PARTICIPANTS -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.participants, key = { it.id }) { p ->
                            val canModerate = (state.isLocalHost || state.isCreatorOfCurrentRoom) && !p.isLocal
                            var selfMenuOpen by remember(p.id) { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(ZiiBlueStart, ZiiPurple, ZiiTeal))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = getInitials(p.name),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${p.name}${if (p.isLocal) tr(lang, " (Anda)", " (You)") else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val isHost = (!state.hostPeerId.isNullOrBlank() && p.id == state.hostPeerId) ||
                                        (state.hostPeerId.isNullOrBlank() && p.isLocal)
                                    Text(
                                        text = when {
                                            isHost && p.isLocal -> tr(lang, "Host / Anda", "Host / You")
                                            isHost -> "Host"
                                            p.isLocal -> tr(lang, "Peserta (Anda)", "Participant (You)")
                                            else -> tr(lang, "Peserta", "Participant")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isHost) ZiiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (p.handRaised) {
                                    Icon(
                                        imageVector = Icons.Outlined.BackHand,
                                        contentDescription = tr(lang, "Angkat tangan", "Hand raised"),
                                        tint = ZiiAmber,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (canModerate) {
                                    IconButton(
                                        onClick = { if (p.micOn) onHostMutePeer(p.id) },
                                        enabled = p.micOn,
                                        modifier = Modifier.testTag("host_mute_peer_${p.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (p.micOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                                            contentDescription = if (p.micOn) tr(lang, "Bisukan mikrofon", "Mute microphone") else tr(lang, "Mikrofon mati", "Mic muted"),
                                            tint = if (p.micOn) ZiiEmerald else ZiiRed,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (p.camOn) onHostDisableCamPeer(p.id) },
                                        enabled = p.camOn,
                                        modifier = Modifier.testTag("host_cam_off_peer_${p.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (p.camOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                            contentDescription = if (p.camOn) tr(lang, "Matikan kamera", "Turn off camera") else tr(lang, "Kamera mati", "Camera off"),
                                            tint = if (p.camOn) ZiiPurple else ZiiRed,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (p.micOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                                        contentDescription = null,
                                        tint = if (p.micOn) ZiiEmerald else ZiiRed,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (p.camOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                        contentDescription = null,
                                        tint = if (p.camOn) ZiiPurple else ZiiRed,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (p.isLocal) {
                                    Box {
                                        IconButton(
                                            onClick = { selfMenuOpen = true },
                                            modifier = Modifier.testTag("self_participant_menu_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = tr(lang, "Menu peserta", "Participant menu"),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = selfMenuOpen,
                                            onDismissRequest = { selfMenuOpen = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(tr(lang, "Rename", "Rename")) },
                                                onClick = {
                                                    selfMenuOpen = false
                                                    renameDraft = state.displayName.take(40)
                                                    showRenameDialog = true
                                                },
                                                modifier = Modifier.testTag("self_rename_menu_item"),
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.width(6.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onShareInvite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sheet_share_invite_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "Bagikan Undangan Ruang", "Share Room Invite"))
                    }
                    Spacer(Modifier.height(18.dp))
                }

                SidePanelTab.CHAT -> {
                    var draft by remember { mutableStateOf("") }
                    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.messages.isEmpty()) {
                            item {
                                Text(
                                    text = tr(
                                        lang,
                                        "Belum ada pesan. Sapa peserta di ruang rapat ini.",
                                        "No messages yet. Say hello to everyone in the room.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 20.dp),
                                )
                            }
                        }
                        items(state.messages, key = { it.id }) { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(msg.senderName, style = MaterialTheme.typography.labelLarge, color = ZiiPurple)
                                            if (msg.hasTts) {
                                                Icon(
                                                    imageVector = Icons.Outlined.VolumeUp,
                                                    contentDescription = "TTS",
                                                    tint = ZiiTeal,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            timeFmt.format(Date(msg.timestamp)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onToggleTts,
                            modifier = Modifier.testTag("chat_tts_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (state.ttsEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                                contentDescription = tr(lang, "Aktifkan suara TTS", "Toggle TTS voice"),
                                tint = if (state.ttsEnabled) ZiiTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text(tr(lang, "Tulis pesan...", "Write a message...")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input"),
                        )
                        Surface(
                            onClick = {
                                if (draft.isNotBlank()) {
                                    onSendMessage(draft, state.ttsEnabled)
                                    draft = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = ZiiPurple,
                            modifier = Modifier.testTag("chat_send_button"),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = tr(lang, "Kirim", "Send"),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                SidePanelTab.NOTES -> {
                    var noteDraft by remember { mutableStateOf("") }
                    val notes = state.activeRoomNotes

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (notes.isEmpty()) {
                            item {
                                Text(
                                    text = if (state.currentUser != null) {
                                        tr(
                                            lang,
                                            "Belum ada catatan untuk ruangan ini. Catatan tersinkron ke Cloud.",
                                            "No notes for this room yet. Notes sync to the Cloud.",
                                        )
                                    } else {
                                        tr(
                                            lang,
                                            "Belum ada catatan untuk ruangan ini. Catatan tersimpan di perangkat.",
                                            "No notes for this room yet. Notes are saved on this device.",
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 20.dp),
                                )
                            }
                        }
                        items(notes, key = { it.id }) { note ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(note.authorName, style = MaterialTheme.typography.labelMedium, color = ZiiPurple)
                                        Spacer(Modifier.height(2.dp))
                                        Text(note.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = tr(lang, "Hapus catatan", "Delete note"),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            placeholder = { Text(tr(lang, "Tambah catatan rapat...", "Add meeting note...")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiTeal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("note_input"),
                        )
                        Surface(
                            onClick = {
                                if (noteDraft.isNotBlank()) {
                                    onAddNote(noteDraft)
                                    noteDraft = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = ZiiEmerald,
                            modifier = Modifier.testTag("note_save_button"),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = tr(lang, "Simpan", "Save"),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                SidePanelTab.RECORDINGS -> {
                    val now = System.currentTimeMillis()
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.recordings.isEmpty()) {
                            item {
                                Text(
                                    text = tr(
                                        lang,
                                        "Belum ada rekaman. Tekan tombol Rekam pada bilah kontrol.",
                                        "No recordings yet. Tap Record on the control bar.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 20.dp),
                                )
                            }
                        }
                        items(state.recordings, key = { it.id }) { clip ->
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
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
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
                                                text = "${formatDuration(clip.durationSec)} · ${formatBytes(clip.sizeBytes)} · ${formatRemainingRetention(clip.expiresAt, now, lang)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteRecording(clip.id) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = tr(lang, "Hapus rekaman", "Delete recording"),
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
                                            onClick = { onDownloadRecording(clip) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ZiiEmerald),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("sheet_download_recording_button"),
                                        ) {
                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "Unduh", "Download"), style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(onClick = { onOpenRecording(clip) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.PlayArrow,
                                                contentDescription = tr(lang, "Putar", "Play"),
                                                tint = ZiiPurple,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(onClick = { onShareRecording(clip) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Share,
                                                contentDescription = tr(lang, "Bagikan", "Share"),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SidePanelTab.NONE -> Unit
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(tr(lang, "Ubah Nama (Rename)", "Rename")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it.take(40) },
                        label = { Text(tr(lang, "Nama tampilan", "Display name")) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                        supportingText = { Text("${renameDraft.length}/40") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_dialog_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = renameDraft.trim().take(40)
                        if (clean.isNotEmpty()) {
                            onRenameSelf(clean)
                            showRenameDialog = false
                        }
                    },
                    enabled = renameDraft.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                    modifier = Modifier.testTag("rename_dialog_save_button"),
                ) {
                    Text(tr(lang, "Simpan", "Save"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(tr(lang, "Batal", "Cancel"))
                }
            },
        )
    }
}

@Composable
private fun SideTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) ZiiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ZiiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
