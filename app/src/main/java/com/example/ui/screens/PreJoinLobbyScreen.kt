package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppLang
import com.example.model.LobbyModal
import com.example.model.MeetingRecord
import com.example.model.MeetingStatus
import com.example.ui.components.PoweredByBadge
import com.example.ui.components.ZiiYouLogoFull
import com.example.ui.components.ZiiYouMarkTile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiAmberBorderLight
import com.example.ui.theme.ZiiAmberSoftLight
import com.example.ui.theme.ZiiAmberText
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiOrangeEnd
import com.example.ui.theme.ZiiOrangeStart
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiPurpleDark
import com.example.ui.theme.ZiiPurpleSoft
import com.example.ui.theme.ZiiRed
import com.example.ui.theme.ZiiTeal
import com.example.ui.theme.ZiiTealDark
import com.example.ui.theme.ZiiTealSoft
import com.example.util.formatLiveClock
import com.example.util.formatLiveDate
import com.example.util.formatScheduleRange
import com.example.util.getInitials
import com.example.util.tr
import com.example.viewmodel.ZiiYouUiState
import java.util.Date
import kotlinx.coroutines.delay

@Composable
fun PreJoinLobbyScreen(
    state: ZiiYouUiState,
    onOpenModal: (LobbyModal) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleLang: () -> Unit,
    onJoinSavedMeeting: (MeetingRecord) -> Unit,
    onDeleteSavedMeeting: (String) -> Unit,
    onShareSavedMeeting: (MeetingRecord) -> Unit,
    onClearAutoStoppedNotice: () -> Unit,
    onDismissUpdatePopup: () -> Unit,
    onDismissAnnouncement: () -> Unit,
    onOpenAnnouncementLink: () -> Unit,
) {
    val lang = state.lang
    var showAnnouncementDetailDialog by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = Date()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            // Crisp white header matching web PreJoinLobby.tsx
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp,
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Official ZiiYou! transparent logo (blue-purple + teal-green mark)
                        if (state.darkTheme) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ZiiYouMarkTile(size = 30.dp)
                                Text(
                                    text = "Zii ",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "You!",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = ZiiPurple,
                                )
                            }
                        } else {
                            ZiiYouLogoFull(height = 28.dp)
                        }

                        // Account / Login pill
                        Surface(
                            onClick = { onOpenModal(LobbyModal.LOGIN) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("header_account_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val user = state.currentUser
                                val photoUrl = user?.photoUrl?.toString()
                                val headerLabel = user?.displayName?.takeIf { it.isNotBlank() }
                                    ?: state.displayName.takeIf { it.isNotBlank() }
                                if (user != null || !headerLabel.isNullOrBlank()) {
                                    Box(modifier = Modifier.size(26.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .align(Alignment.Center)
                                                .clip(CircleShape)
                                                .background(ZiiPurple.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (!photoUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = photoUrl,
                                                    contentDescription = tr(lang, "Foto profil", "Profile photo"),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape),
                                                )
                                            } else {
                                                Text(
                                                    text = getInitials(headerLabel ?: "Z"),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ZiiPurpleDark,
                                                )
                                            }
                                        }
                                        if (user != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .padding(1.dp)
                                                    .clip(CircleShape)
                                                    .background(ZiiEmerald),
                                            )
                                        }
                                    }
                                    Text(
                                        text = headerLabel ?: tr(lang, "Akun", "Account"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 110.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Login,
                                        contentDescription = null,
                                        tint = ZiiPurple,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = tr(lang, "Masuk", "Sign in"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }

            // Main scrollable canvas
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // In-app update available notice (opens Profile menu, never direct GitHub link)
                    val updateInfo = state.updateInfo
                    if (updateInfo?.hasUpdate == true) {
                        Surface(
                            onClick = { onOpenModal(LobbyModal.LOGIN) },
                            shape = RoundedCornerShape(14.dp),
                            color = ZiiTealSoft,
                            border = BorderStroke(1.dp, ZiiTeal.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("lobby_update_banner"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = ZiiTealDark, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tr(
                                            lang,
                                            "Update v${updateInfo.latestVersion} tersedia",
                                            "Update v${updateInfo.latestVersion} available",
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFF0F172A),
                                    )
                                    Text(
                                        text = tr(
                                            lang,
                                            "Unduh melalui menu Profil",
                                            "Download in the Profile menu",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ZiiTealDark,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.PersonOutline,
                                    contentDescription = tr(lang, "Buka Profil", "Open Profile"),
                                    tint = ZiiTealDark,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    val activeAnnouncement = state.announcement?.takeIf { it.isVisibleOnZiiYou }
                    if (activeAnnouncement != null) {
                        Surface(
                            onClick = { showAnnouncementDetailDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = if (state.darkTheme) Color(0xFF2E1065).copy(alpha = 0.45f) else ZiiPurpleSoft,
                            border = BorderStroke(1.dp, ZiiPurple.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("lobby_announcement_banner"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Campaign,
                                    contentDescription = null,
                                    tint = ZiiPurple,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeAnnouncement.title.ifBlank {
                                            tr(lang, "Pengumuman Resmi", "Official Announcement")
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (activeAnnouncement.message.isNotBlank()) {
                                        Text(
                                            text = activeAnnouncement.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = tr(lang, "Detail", "View"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ZiiPurple,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // Auto-stopped notice banner
                    state.autoStoppedNotice?.let { notice ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZiiAmberSoftLight,
                            border = BorderStroke(1.dp, ZiiAmberBorderLight),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, tint = ZiiAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ZiiAmberText,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = tr(lang, "Tutup", "Close"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ZiiAmberText,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onClearAutoStoppedNotice)
                                        .padding(6.dp),
                                )
                            }
                        }
                    }

                    // 4-Box Primary Action Grid matching web PreJoinLobby.tsx
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Box 1: New Meeting (Orange gradient)
                        ActionSquareTile(
                            label = tr(lang, "Rapat Baru", "New Meeting"),
                            labelBold = true,
                            onClick = { onOpenModal(LobbyModal.NEW) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("action_new_meeting"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .shadow(8.dp, RoundedCornerShape(18.dp), spotColor = ZiiOrangeEnd.copy(alpha = 0.32f))
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(listOf(ZiiOrangeStart, ZiiOrangeEnd)))
                                    .border(1.5.dp, ZiiOrangeStart.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = tr(lang, "Rapat Baru", "New Meeting"),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        // Box 2: Join (Teal-Green gradient matching ZiiYou logo bottom!)
                        ActionSquareTile(
                            label = tr(lang, "Gabung", "Join"),
                            onClick = { onOpenModal(LobbyModal.JOIN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("action_join_meeting"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .shadow(8.dp, RoundedCornerShape(18.dp), spotColor = ZiiTeal.copy(alpha = 0.3f))
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(listOf(ZiiTeal, ZiiEmerald))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = tr(lang, "Gabung", "Join"),
                                        tint = ZiiTealDark,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }

                        // Box 3: Schedule (White card with Purple calendar icon matching logo top!)
                        ActionSquareTile(
                            label = tr(lang, "Jadwal", "Schedule"),
                            onClick = { onOpenModal(LobbyModal.SCHEDULE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("action_schedule_meeting"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = tr(lang, "Jadwal", "Schedule"),
                                    tint = ZiiPurple,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        // Box 4: Account (White card with Teal icon, or Purple when name saved)
                        ActionSquareTile(
                            label = if (state.displayName.isNotBlank()) {
                                tr(lang, "Akun", "Account")
                            } else {
                                tr(lang, "Profil", "Profile")
                            },
                            onClick = { onOpenModal(LobbyModal.LOGIN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("action_account"),
                        ) {
                            val hasProfile = state.displayName.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (hasProfile) ZiiPurple else MaterialTheme.colorScheme.surface)
                                    .border(
                                        1.dp,
                                        if (hasProfile) ZiiPurple else MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(18.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (hasProfile) Icons.Outlined.PersonOutline else Icons.AutoMirrored.Outlined.Login,
                                    contentDescription = tr(lang, "Akun", "Account"),
                                    tint = if (hasProfile) Color.White else ZiiTealDark,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }

                    // Right-style Clock Hero + Meeting Schedule Card (white card with subtle purple->teal wash)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shadowElevation = 1.dp,
                    ) {
                        Column {
                            // Clock Hero Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            if (state.darkTheme) {
                                                listOf(Color(0xFF18181B), Color(0xFF18181B), Color(0xFF27272A))
                                            } else {
                                                listOf(ZiiPurpleSoft, Color.White, ZiiTealSoft)
                                            },
                                        ),
                                    )
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = formatLiveClock(now, lang),
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = formatLiveDate(now, lang),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        onClick = { onOpenModal(LobbyModal.NEW) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.testTag("test_camera_audio_button"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Tune,
                                                contentDescription = null,
                                                tint = ZiiPurple,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = tr(lang, "Tes Kamera", "Test Camera"),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (state.displayName.isNotBlank()) {
                                            "${tr(lang, "Halo", "Hi")}, ${state.displayName}"
                                        } else {
                                            tr(lang, "Siap memulai rapat", "Ready to meet")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                            // Meeting Schedule Section
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column {
                                        Text(
                                            text = tr(lang, "Jadwal Rapat", "Meeting Schedule"),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = tr(
                                                lang,
                                                "Tersimpan di perangkat ini.",
                                                "Saved on this device.",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "${state.meetings.size} ${tr(lang, "ruang", if (state.meetings.size == 1) "room" else "rooms")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (state.meetings.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                            .padding(horizontal = 16.dp, vertical = 22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = tr(
                                                lang,
                                                "Belum ada jadwal rapat. Buat jadwal baru lalu bagikan link ke peserta.",
                                                "No scheduled meetings yet. Create one and share the link with participants.",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                        Button(
                                            onClick = { onOpenModal(LobbyModal.SCHEDULE) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("empty_schedule_cta_button"),
                                        ) {
                                            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(tr(lang, "Buat Jadwal Rapat", "Schedule a Meeting"))
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        state.meetings.take(10).forEach { meeting ->
                                            MeetingScheduleRow(
                                                meeting = meeting,
                                                lang = lang,
                                                onShare = { onShareSavedMeeting(meeting) },
                                                onOpen = { onJoinSavedMeeting(meeting) },
                                                onDelete = { onDeleteSavedMeeting(meeting.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom-right EN/ID & Day/Night toggles (matching web PreJoinLobby)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onToggleLang,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("lang_toggle_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = stringResource(R.string.cd_toggle_lang),
                                    tint = ZiiPurple,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (lang == AppLang.ID) "EN" else "ID",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = onToggleTheme,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("theme_toggle_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.darkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme),
                                    tint = if (state.darkTheme) ZiiPurple else ZiiAmber,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (state.darkTheme) tr(lang, "Malam", "Night") else tr(lang, "Siang", "Day"),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

            // Crisp Footer matching web PreJoinLobby
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        PoweredByBadge()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ZiiYouMarkTile(size = 20.dp)
                            Text(
                                text = "© 2026 Zii You!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    val popupUpdate = state.updateInfo
    if (popupUpdate?.hasUpdate == true && !state.updatePopupDismissed && state.activeModal == LobbyModal.NONE) {
        AlertDialog(
            onDismissRequest = onDismissUpdatePopup,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = ZiiTealDark,
                    modifier = Modifier.size(26.dp),
                )
            },
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = tr(lang, "Update Tersedia", "Update Available"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZiiTealSoft,
                        border = BorderStroke(1.dp, ZiiTeal.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = "v${popupUpdate.latestVersion}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ZiiTealDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            },
            text = {
                Text(
                    text = buildString {
                        append(
                            tr(
                                lang,
                                "Update tersedia, silakan download di menu Profil.",
                                "An update is available, please download it in the Profile menu.",
                            ),
                        )
                        if (popupUpdate.fileSize.isNotBlank()) {
                            append(" (${popupUpdate.fileSize})")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissUpdatePopup,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("update_popup_dismiss_button"),
                ) {
                    Text(tr(lang, "Tutup", "Close"))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissUpdatePopup()
                        onOpenModal(LobbyModal.LOGIN)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("update_popup_profile_button"),
                ) {
                    Text(tr(lang, "Buka Profil", "Open Profile"))
                }
            },
        )
    }

    val isUpdatePopupShowing = popupUpdate?.hasUpdate == true &&
        !state.updatePopupDismissed &&
        state.activeModal == LobbyModal.NONE
    val announcementToShow = state.announcement?.takeIf { it.isVisibleOnZiiYou }
    val shouldShowAnnouncementPopup = announcementToShow != null &&
        state.activeModal == LobbyModal.NONE &&
        !isUpdatePopupShowing &&
        (!state.announcementDismissed || showAnnouncementDetailDialog)
    if (shouldShowAnnouncementPopup && announcementToShow != null) {
        val dismissPopup = {
            showAnnouncementDetailDialog = false
            onDismissAnnouncement()
        }
        AlertDialog(
            onDismissRequest = dismissPopup,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Campaign,
                    contentDescription = null,
                    tint = ZiiPurple,
                    modifier = Modifier.size(26.dp),
                )
            },
            title = {
                Text(
                    text = announcementToShow.title.ifBlank {
                        tr(lang, "Pengumuman Zii You!", "Zii You! Announcement")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (announcementToShow.message.isNotBlank()) {
                        Text(
                            text = announcementToShow.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = dismissPopup,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("announcement_popup_dismiss_button"),
                ) {
                    Text(tr(lang, "Tutup", "Close"))
                }
            },
            confirmButton = {
                if (announcementToShow.buttonUrl.isNotBlank()) {
                    Button(
                        onClick = {
                            dismissPopup()
                            onOpenAnnouncementLink()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("announcement_popup_action_button"),
                    ) {
                        Text(
                            announcementToShow.buttonText.ifBlank {
                                tr(lang, "Buka Tautan", "Open Link")
                            },
                        )
                    }
                } else {
                    Button(
                        onClick = dismissPopup,
                        colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("announcement_popup_ok_button"),
                    ) {
                        Text(tr(lang, "Mengerti", "Got it"))
                    }
                }
            },
        )
    }
}

@Composable
private fun ActionSquareTile(
    label: String,
    labelBold: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        iconContent()
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (labelBold) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MeetingScheduleRow(
    meeting: MeetingRecord,
    lang: AppLang,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusText = when (meeting.status) {
        MeetingStatus.SCHEDULED -> tr(lang, "Terjadwal", "Scheduled")
        MeetingStatus.ACTIVE -> tr(lang, "Aktif", "Active")
        MeetingStatus.ENDED -> tr(lang, "Selesai", "Ended")
    }
    val statusColor = when (meeting.status) {
        MeetingStatus.SCHEDULED -> ZiiPurple
        MeetingStatus.ACTIVE -> ZiiTealDark
        MeetingStatus.ENDED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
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
                Text(
                    text = meeting.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = meeting.roomCode,
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (meeting.hasPassword) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Password",
                        tint = ZiiAmber,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            meeting.scheduledAt?.let { start ->
                if (start > 0L) {
                    Text(
                        text = formatScheduleRange(start, meeting.scheduledEndAt, lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onShare,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(tr(lang, "Bagikan", "Share"), style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = ZiiPurple),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (meeting.status == MeetingStatus.SCHEDULED) {
                            tr(lang, "Mulai", "Start")
                        } else {
                            tr(lang, "Buka", "Open")
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = tr(lang, "Hapus jadwal", "Delete schedule"),
                        tint = ZiiRed,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
