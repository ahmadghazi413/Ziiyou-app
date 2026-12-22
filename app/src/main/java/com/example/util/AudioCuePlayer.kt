package com.example.util

import android.content.Context
import android.media.MediaPlayer
import android.util.Base64
import androidx.annotation.RawRes
import java.io.File

object AudioCuePlayer {
    fun playCue(context: Context, @RawRes resId: Int) {
        runCatching {
            val player = MediaPlayer.create(context.applicationContext, resId) ?: return
            player.setOnCompletionListener { mp -> mp.release() }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                true
            }
            player.start()
        }
    }

    fun playBase64Audio(context: Context, audioBase64: String) {
        runCatching {
            val clean = audioBase64.substringAfter("base64,", audioBase64).trim()
            if (clean.isEmpty()) return
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            if (bytes.isEmpty()) return
            val tempFile = File.createTempFile("ziiyou_tts_", ".mp3", context.cacheDir)
            tempFile.writeBytes(bytes)
            val player = MediaPlayer()
            player.setDataSource(tempFile.absolutePath)
            player.setOnCompletionListener { mp ->
                mp.release()
                runCatching { tempFile.delete() }
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                runCatching { tempFile.delete() }
                true
            }
            player.setOnPreparedListener { mp -> mp.start() }
            player.prepareAsync()
        }
    }
}
