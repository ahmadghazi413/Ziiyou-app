package com.example.util

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.model.AppLang
import com.example.model.MeetingNote
import com.example.model.RecordedClip
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MeetingRecorder(private val context: Context) {

    private var mediaRecorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var audioActive = false
    private var localMuted = false
    private var audioPaused = false
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null

    fun startRecording(roomCode: String, startMuted: Boolean = false): Boolean {
        stopActiveRecorderSafely()
        localMuted = startMuted
        audioPaused = false
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val safeRoom = roomCode.replace(Regex("[^a-zA-Z0-9\\-_]"), "-")

        if (!hasMic) {
            activeFile = File(dir, "$safeRoom-$stamp.txt")
            audioActive = false
            return false
        }

        val audioFile = File(dir, "$safeRoom-$stamp.m4a")
        return runCatching {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(audioFile.absolutePath)
                prepare()
                start()
                if (startMuted) {
                    runCatching {
                        pause()
                        audioPaused = true
                    }
                }
            }
            mediaRecorder = recorder
            activeFile = audioFile
            audioActive = true
            registerAudioDeviceReconnectCallback()
            true
        }.getOrElse {
            runCatching { audioFile.delete() }
            mediaRecorder = null
            activeFile = File(dir, "$safeRoom-$stamp.txt")
            audioActive = false
            false
        }
    }

    fun setLocalMuted(muted: Boolean) {
        localMuted = muted
        if (!audioActive) return
        val recorder = mediaRecorder ?: return
        runCatching {
            if (muted && !audioPaused) {
                recorder.pause()
                audioPaused = true
            } else if (!muted && audioPaused) {
                recorder.resume()
                audioPaused = false
            }
        }
    }

    private fun registerAudioDeviceReconnectCallback() {
        unregisterAudioDeviceReconnectCallback()
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                if (audioActive && !localMuted && audioPaused) {
                    runCatching {
                        mediaRecorder?.resume()
                        audioPaused = false
                    }
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                if (audioActive && !localMuted && !audioPaused) {
                    // Re-sync pause/resume cycle cleanly when mic route drops
                    runCatching {
                        mediaRecorder?.pause()
                        mediaRecorder?.resume()
                    }
                }
            }
        }
        audioDeviceCallback = cb
        runCatching { am.registerAudioDeviceCallback(cb, null) }
    }

    private fun unregisterAudioDeviceReconnectCallback() {
        val cb = audioDeviceCallback ?: return
        audioDeviceCallback = null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return
        runCatching { am.unregisterAudioDeviceCallback(cb) }
    }

    fun stopRecording(
        roomCode: String,
        meetingTitle: String,
        durationSec: Int,
        notes: List<MeetingNote>,
    ): File {
        val currentFile = activeFile
        if (audioActive && mediaRecorder != null && currentFile != null) {
            runCatching {
                if (audioPaused) mediaRecorder?.resume()
                mediaRecorder?.stop()
            }
            stopActiveRecorderSafely()
            if (currentFile.exists() && currentFile.length() > 100L) {
                activeFile = null
                audioActive = false
                audioPaused = false
                return currentFile
            }
        }
        stopActiveRecorderSafely()

        // Fallback: save a real meeting summary text file so the user can always download & share
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val safeRoom = roomCode.replace(Regex("[^a-zA-Z0-9\\-_]"), "-")
        val fallbackFile = if (currentFile != null && currentFile.name.endsWith(".txt")) {
            currentFile
        } else {
            File(dir, "$safeRoom-$stamp-ringkasan.txt")
        }
        val summaryText = buildSessionSummaryText(roomCode, meetingTitle, durationSec, notes)
        fallbackFile.writeText(summaryText, Charsets.UTF_8)
        activeFile = null
        audioActive = false
        audioPaused = false
        return fallbackFile
    }

    private fun stopActiveRecorderSafely() {
        unregisterAudioDeviceReconnectCallback()
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        audioPaused = false
    }

    fun release() {
        stopActiveRecorderSafely()
    }

    companion object {
        private fun buildSessionSummaryText(
            roomCode: String,
            meetingTitle: String,
            durationSec: Int,
            notes: List<MeetingNote>,
        ): String = buildString {
            appendLine("=== Zii You! Session Recording Summary ===")
            appendLine("Room Code : $roomCode")
            if (meetingTitle.isNotBlank()) appendLine("Title     : $meetingTitle")
            appendLine("Duration  : ${formatDuration(durationSec)}")
            appendLine("Recorded  : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())}")
            appendLine()
            if (notes.isNotEmpty()) {
                appendLine("Meeting Notes:")
                notes.forEach { n ->
                    appendLine("- ${n.authorName}: ${n.content}")
                }
            } else {
                appendLine("(Microphone permission was not granted during recording; audio stream omitted.)")
            }
        }

        private fun ensureClipFile(
            context: Context,
            clip: RecordedClip,
            notes: List<MeetingNote>,
        ): File {
            if (clip.localFilePath.isNotBlank()) {
                val existing = File(clip.localFilePath)
                if (existing.exists() && existing.length() > 0L) return existing
            }
            val dir = File(context.filesDir, "recordings").apply { mkdirs() }
            val fallbackName = if (clip.filename.endsWith(".txt")) {
                clip.filename
            } else {
                clip.filename.substringBeforeLast('.') + ".txt"
            }
            val out = File(dir, fallbackName)
            if (!out.exists() || out.length() == 0L) {
                out.writeText(
                    buildSessionSummaryText(clip.roomCode, clip.roomCode, clip.durationSec, notes),
                    Charsets.UTF_8,
                )
            }
            return out
        }

        suspend fun saveRecordingToDownloads(
            context: Context,
            clip: RecordedClip,
            notes: List<MeetingNote>,
            lang: AppLang,
        ): Result<String> = withContext(Dispatchers.IO) {
            runCatching {
                val sourceFile = ensureClipFile(context, clip, notes)
                val targetName = sourceFile.name
                val mimeType = when {
                    targetName.endsWith(".m4a", true) || targetName.endsWith(".mp4", true) -> "audio/mp4"
                    else -> "text/plain"
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOWNLOADS}/ZiiYou",
                        )
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error(tr(lang, "Gagal membuat file di folder Unduhan.", "Failed to create file in Downloads."))

                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: error(tr(lang, "Tidak dapat menulis ke folder Unduhan.", "Unable to write to Downloads."))

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    "Downloads/ZiiYou/$targetName"
                } else {
                    // API 26-28: export to app external Downloads dir (no runtime permission required)
                    val appDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.filesDir, "recordings")
                    appDownloads.mkdirs()
                    val dest = File(appDownloads, targetName)
                    FileInputStream(sourceFile).use { input ->
                        FileOutputStream(dest).use { out ->
                            input.copyTo(out)
                        }
                    }
                    dest.absolutePath
                }
            }
        }

        fun shareRecordingFile(
            context: Context,
            clip: RecordedClip,
            notes: List<MeetingNote>,
            lang: AppLang,
        ): Result<Unit> = runCatching {
            val file = ensureClipFile(context, clip, notes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val mimeType = if (file.name.endsWith(".m4a", true) || file.name.endsWith(".mp4", true)) {
                "audio/*"
            } else {
                "text/plain"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(
                    intent,
                    tr(lang, "Simpan atau Bagikan Rekaman", "Save or Share Recording"),
                ),
            )
        }

        fun openRecordingFile(
            context: Context,
            clip: RecordedClip,
            notes: List<MeetingNote>,
            lang: AppLang,
        ): Result<Unit> = runCatching {
            val file = ensureClipFile(context, clip, notes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val mimeType = if (file.name.endsWith(".m4a", true) || file.name.endsWith(".mp4", true)) {
                "audio/mp4"
            } else {
                "text/plain"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(
                    intent,
                    tr(lang, "Putar Rekaman", "Open Recording"),
                ),
            )
        }
    }
}
