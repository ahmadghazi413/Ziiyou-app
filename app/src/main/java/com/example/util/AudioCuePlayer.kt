package com.example.util

import android.content.Context
import android.media.MediaPlayer
import androidx.annotation.RawRes

object AudioCuePlayer {
    fun playCue(context: Context, @RawRes resId: Int) {
        runCatching {
            val player = MediaPlayer.create(context.applicationContext, resId) ?: return
            player.setOnCompletionListener { mp ->
                mp.release()
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                true
            }
            player.start()
        }
    }
}
