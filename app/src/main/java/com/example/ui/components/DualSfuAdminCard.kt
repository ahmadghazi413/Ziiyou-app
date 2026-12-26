package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLang
import com.example.model.CloudflareSfuAdminConfig
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiRed
import com.example.ui.theme.ZiiTealDark
import com.example.util.tr

@Composable
fun DualSfuAdminCard(
    lang: AppLang,
    config: CloudflareSfuAdminConfig,
    onRefresh: () -> Unit,
    onTestCloudflare: (appId: String, appSecret: String?) -> Unit,
    onSave: (
        enabled: Boolean,
        appId: String,
        appSecret: String?,
        clearSecret: Boolean,
        routingMode: String,
        maxLiveKit: Int,
        autoSwitchThreshold: Int,
    ) -> Unit,
) {
    var enabled by remember(config.enabled, config.source) { mutableStateOf(config.enabled) }
    var appId by remember(config.appId, config.source) { mutableStateOf(config.appId) }
    var appSecret by remember(config.hasSecret, config.source) { mutableStateOf("") }
    var clearSecret by remember(config.hasSecret, config.source) { mutableStateOf(false) }
    var showSecret by remember { mutableStateOf(false) }
    var routingMode by remember(config.routingMode, config.source) { mutableStateOf(config.routingMode) }
    var maxLiveKitInput by remember(config.maxLiveKitParticipants, config.source) {
        mutableStateOf(config.maxLiveKitParticipants.toString())
    }
    var thresholdInput by remember(config.autoSwitchThreshold, config.source) {
        mutableStateOf(config.autoSwitchThreshold.toString())
    }

    val cap = config.capacity
    val maxCap = cap.maxLiveKitParticipants.coerceAtLeast(1)
    val usedRatio = (cap.livekitActiveParticipants.toFloat() / maxCap.toFloat()).coerceIn(0f, 1f)
    val thresholdRatio = (cap.autoSwitchThreshold.toFloat() / maxCap.toFloat()).coerceIn(0f, 1f)
    val meterColor = when {
        cap.livekitActiveParticipants >= cap.autoSwitchThreshold -> ZiiAmber
        else -> ZiiEmerald
    }
    val canTest = !config.isTesting &&
        appId.trim().isNotEmpty() &&
        (appSecret.trim().isNotEmpty() || (config.hasSecret && !clearSecret))

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.testTag("admin_dual_sfu_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Title header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudSync,
                    contentDescription = null,
                    tint = ZiiPurple,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(
                            lang,
                            "Dual SFU & Kapasitas Peserta (LiveKit + Cloudflare)",
                            "Dual SFU & Capacity (LiveKit + Cloudflare)",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = tr(
                            lang,
                            "Secret tersimpan aman hanya di server ziiyou.web.id (tidak pernah di APK).",
                            "Secrets stay strictly on ziiyou.web.id (never stored in the APK).",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Real-time Capacity Meter
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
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
                        Text(
                            text = "LiveKit: ${cap.livekitActiveParticipants} / ${cap.maxLiveKitParticipants} · Sisa ${cap.livekitRemaining}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val nextLabel = when (cap.nextRoomProvider.lowercase()) {
                            "cloudflare" -> "Cloudflare"
                            "p2p" -> "P2P"
                            else -> "LiveKit"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (nextLabel == "Cloudflare") ZiiAmber.copy(alpha = 0.16f)
                                    else ZiiEmerald.copy(alpha = 0.16f),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = tr(lang, "Berikut: $nextLabel", "Next: $nextLabel"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (nextLabel == "Cloudflare") ZiiAmber else ZiiEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Progress track with threshold marker line
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    ) {
                        val barWidth = maxWidth
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(usedRatio)
                                .background(meterColor),
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = (barWidth * thresholdRatio).coerceIn(0.dp, barWidth - 2.dp))
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(Color(0xFF0F172A)),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "LK: ${cap.livekitActiveParticipants}p / ${cap.livekitRoomsCount}r",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "CF: ${cap.cloudflareActiveParticipants}p / ${cap.cloudflareRoomsCount}r",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "P2P: ${cap.p2pActiveParticipants}p / ${cap.p2pRoomsCount}r",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 3-Button Routing Mode Selector
            Text(
                text = tr(lang, "Mode Routing Rapat Baru", "New Room Routing Mode"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "auto" to tr(lang, "Otomatis", "Auto"),
                    "livekit" to tr(lang, "Paksa LiveKit", "LiveKit"),
                    "cloudflare" to tr(lang, "Paksa Cloudflare", "Cloudflare"),
                ).forEach { (value, label) ->
                    val selected = routingMode == value
                    Surface(
                        onClick = { routingMode = value },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ZiiPurple else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) ZiiPurple else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dual_sfu_mode_$value"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Numeric inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = maxLiveKitInput,
                    onValueChange = { maxLiveKitInput = it.filter(Char::isDigit).take(5) },
                    label = { Text(tr(lang, "Batas Maks. LiveKit", "LiveKit Max")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dual_sfu_max_input"),
                )
                OutlinedTextField(
                    value = thresholdInput,
                    onValueChange = { thresholdInput = it.filter(Char::isDigit).take(5) },
                    label = { Text(tr(lang, "Ambang Pindah", "Auto Threshold")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dual_sfu_threshold_input"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            // Enable Cloudflare checkbox
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { enabled = !enabled }
                    .testTag("dual_sfu_enable_cf_row"),
            ) {
                Checkbox(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    colors = CheckboxDefaults.colors(checkedColor = ZiiPurple),
                )
                Text(
                    text = tr(lang, "Aktifkan Cloudflare Realtime SFU", "Enable Cloudflare Realtime SFU"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }

            OutlinedTextField(
                value = appId,
                onValueChange = { appId = it.trim() },
                label = { Text("Cloudflare App ID") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dual_sfu_app_id_input"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cloudflare App Secret",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (config.hasSecret && !clearSecret) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = tr(lang, "sudah tersimpan", "saved"),
                                style = MaterialTheme.typography.labelSmall,
                                color = ZiiEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = {
                                    clearSecret = true
                                    appSecret = ""
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = tr(lang, "Hapus secret tersimpan", "Clear saved secret"),
                                    tint = ZiiRed,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else if (clearSecret) {
                        Text(
                            text = tr(lang, "akan dihapus saat simpan", "will be cleared on save"),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZiiRed,
                        )
                    }
                }
                OutlinedTextField(
                    value = appSecret,
                    onValueChange = {
                        appSecret = it
                        if (it.isNotEmpty()) clearSecret = false
                    },
                    placeholder = {
                        Text(
                            if (config.hasSecret && !clearSecret) {
                                tr(lang, "Biarkan kosong untuk tetap pakai secret lama", "Leave blank to keep saved secret")
                            } else {
                                tr(lang, "Masukkan App Secret baru", "Enter new App Secret")
                            },
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = tr(lang, "Tampilkan/sembunyikan secret", "Show/hide secret"),
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ZiiPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dual_sfu_app_secret_input"),
                )
            }

            if (!config.statusMessage.isNullOrBlank()) {
                val statusColor = if (config.statusIsError) ZiiRed else ZiiEmerald
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = config.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !config.isLoading,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dual_sfu_refresh_button"),
                ) {
                    if (config.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr(lang, "Segarkan", "Refresh"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = { onTestCloudflare(appId.trim(), appSecret.trim().ifBlank { null }) },
                    enabled = canTest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dual_sfu_test_button"),
                ) {
                    if (config.isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text(tr(lang, "Uji Cloudflare", "Test CF"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Button(
                onClick = {
                    val maxLk = maxLiveKitInput.toIntOrNull()?.coerceIn(1, 10000) ?: 100
                    val thr = thresholdInput.toIntOrNull()?.coerceIn(1, maxLk) ?: (maxLk * 9 / 10).coerceAtLeast(1)
                    onSave(
                        enabled,
                        appId.trim(),
                        appSecret.trim().ifBlank { null },
                        clearSecret,
                        routingMode,
                        maxLk,
                        thr,
                    )
                },
                enabled = !config.isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = ZiiTealDark),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("dual_sfu_save_button"),
            ) {
                if (config.isSaving) {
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
                    Text(tr(lang, "Simpan Dual SFU", "Save Dual SFU"))
                }
            }
        }
    }
}
