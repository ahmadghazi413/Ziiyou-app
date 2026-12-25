package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PresentToAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AppLang
import com.example.ui.theme.ZiiAmber
import com.example.ui.theme.ZiiAmberBorderLight
import com.example.ui.theme.ZiiAmberSoftLight
import com.example.ui.theme.ZiiAmberText
import com.example.ui.theme.ZiiEmerald
import com.example.ui.theme.ZiiPurple
import com.example.ui.theme.ZiiTeal
import com.example.util.tr

@Composable
fun ShareDialog(
    lang: AppLang,
    onShareImage: (Uri, String) -> Unit,
    onShareDocument: (Uri, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: tr(lang, "Tangkapan Layar", "Screenshot")
            onShareImage(uri, name)
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = queryDisplayName(context, uri) ?: tr(lang, "Dokumen Materi", "Document")
            val ext = name.substringAfterLast('.', "DOC").uppercase().take(4)
            onShareDocument(uri, name, ext)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = tr(lang, "Bagikan materi atau gambar", "Share document or image"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_share_dialog_button"),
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZiiAmberSoftLight,
                        border = BorderStroke(1.dp, ZiiAmberBorderLight),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PresentToAll,
                                contentDescription = null,
                                tint = ZiiAmber,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tr(
                                    lang,
                                    "Pilih file materi (PDF / Word / Excel / PPT) atau gambar / tangkapan layar untuk langsung ditampilkan & dicoret-coret di ruang rapat.",
                                    "Pick a project file (PDF / Word / Excel / PPT) or image / screenshot to display and annotate live inside the room.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZiiAmberText,
                            )
                        }
                    }

                    ShareChoiceCard(
                        icon = Icons.Outlined.Description,
                        accent = ZiiPurple,
                        title = tr(lang, "File Materi (PDF / PPT / Office / HTML)", "Document File (PDF / PPT / Office / HTML)"),
                        subtitle = tr(
                            lang,
                            "Bagikan slide PPTX, PDF, DOCX, XLSX, atau HTML",
                            "Share PPTX slides, PDF, DOCX, XLSX, or HTML files",
                        ),
                        testTag = "share_document_card",
                        onClick = {
                            documentPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
                                    "application/vnd.openxmlformats-officedocument.presentationml.template",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/html",
                                    "application/xhtml+xml",
                                    "text/csv",
                                    "text/plain",
                                    "application/zip",
                                    "application/octet-stream",
                                ),
                            )
                        },
                    )

                    ShareChoiceCard(
                        icon = Icons.Outlined.Image,
                        accent = ZiiEmerald,
                        title = tr(lang, "Gambar / Tangkapan Layar", "Image / Screenshot"),
                        subtitle = tr(
                            lang,
                            "Pilih dari galeri tanpa izin penyimpanan penuh",
                            "Pick from gallery via Android Photo Picker",
                        ),
                        testTag = "share_image_card",
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )

                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun ShareChoiceCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (accent == ZiiEmerald) ZiiTeal else accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
