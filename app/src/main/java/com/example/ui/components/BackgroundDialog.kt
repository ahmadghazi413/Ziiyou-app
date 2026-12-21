package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppLang
import com.example.model.VirtualBgMode
import com.example.model.VirtualBgPreset
import com.example.ui.theme.ZiiPurple
import com.example.util.tr

@Composable
fun BackgroundDialog(
    lang: AppLang,
    bgMode: VirtualBgMode,
    blurAmount: Float,
    selectedPreset: VirtualBgPreset,
    customBgUri: String?,
    customBgUris: List<String>,
    mirrorSelfView: Boolean,
    bgMirror: Boolean,
    onSelectNone: () -> Unit,
    onSelectBlur: () -> Unit,
    onBlurAmountChange: (Float) -> Unit,
    onSelectPreset: (VirtualBgPreset) -> Unit,
    onAddCustomBgUri: (android.net.Uri) -> Unit,
    onToggleMirrorSelfView: () -> Unit,
    onToggleBgMirror: () -> Unit,
    onDismiss: () -> Unit,
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onAddCustomBgUri(uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = ZiiPurple,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr(lang, "Latar Belakang Video", "Video Background"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_bg_dialog_button"),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BgOptionTile(
                            label = tr(lang, "Tanpa Efek", "None"),
                            selected = bgMode == VirtualBgMode.NONE,
                            onClick = onSelectNone,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = null,
                                tint = if (bgMode == VirtualBgMode.NONE) ZiiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BgOptionTile(
                            label = "Blur",
                            selected = bgMode == VirtualBgMode.BLUR,
                            onClick = onSelectBlur,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BlurOn,
                                contentDescription = null,
                                tint = if (bgMode == VirtualBgMode.BLUR) ZiiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BgOptionTile(
                            label = tr(lang, "Unggah", "Upload"),
                            selected = false,
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = ZiiPurple,
                            )
                        }
                    }

                    if (bgMode == VirtualBgMode.BLUR) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tr(lang, "Intensitas Blur", "Blur Strength"),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = "${blurAmount.toInt()}px",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ZiiPurple,
                                )
                            }
                            Slider(
                                value = blurAmount,
                                onValueChange = onBlurAmountChange,
                                valueRange = 4f..28f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ZiiPurple,
                                    activeTrackColor = ZiiPurple,
                                ),
                            )
                        }
                    }

                    Text(
                        text = tr(lang, "Preset Latar", "Background Presets"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        VirtualBgPreset.entries.forEach { preset ->
                            val isSelected = bgMode == VirtualBgMode.IMAGE && customBgUri == null && selectedPreset == preset
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) ZiiPurple else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(preset.primaryColor, preset.secondaryColor),
                                            ),
                                        ),
                                    contentAlignment = Alignment.TopEnd,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(18.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(ZiiPurple),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (lang == AppLang.EN) preset.labelEn else preset.labelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                        }
                    }

                    if (customBgUris.isNotEmpty()) {
                        Text(
                            text = tr(lang, "Foto Kustom Anda", "Your Custom Photos"),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            customBgUris.take(3).forEach { uriStr ->
                                AsyncImage(
                                    model = uriStr,
                                    contentDescription = tr(lang, "Latar kustom", "Custom background"),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (customBgUri == uriStr) 2.dp else 1.dp,
                                            color = if (customBgUri == uriStr) ZiiPurple else MaterialTheme.colorScheme.outline,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable { onAddCustomBgUri(android.net.Uri.parse(uriStr)) },
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Flip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = tr(lang, "Cerminkan Kamera Sendiri", "Mirror Self View"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Switch(
                            checked = mirrorSelfView,
                            onCheckedChange = { onToggleMirrorSelfView() },
                            colors = SwitchDefaults.colors(checkedTrackColor = ZiiPurple),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Flip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = tr(lang, "Balik Gambar Latar", "Mirror Background"),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Switch(
                            checked = bgMirror,
                            onCheckedChange = { onToggleBgMirror() },
                            colors = SwitchDefaults.colors(checkedTrackColor = ZiiPurple),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BgOptionTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ZiiPurple.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant,
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ZiiPurple else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ZiiPurple else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
