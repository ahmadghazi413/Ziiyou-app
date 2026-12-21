package com.example.util

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/**
 * Samples live microphone RMS amplitude when RECORD_AUDIO permission is granted.
 */
@SuppressLint("MissingPermission")
fun observeMicLevel(enabled: Boolean, hasPermission: Boolean): Flow<Float> = flow {
    if (!enabled || !hasPermission) {
        emit(0f)
        return@flow
    }

    val sampleRate = 16000
    val channelConfig = AudioFormat.CHANNEL_IN_MONO
    val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
    if (minBuffer <= 0) {
        emit(0f)
        return@flow
    }

    val recorder = try {
        AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            minBuffer * 2,
        )
    } catch (_: Exception) {
        emit(0f)
        return@flow
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder.release()
        emit(0f)
        return@flow
    }

    val buffer = ShortArray(minBuffer.coerceAtMost(1024))
    try {
        recorder.startRecording()
        while (currentCoroutineContext().isActive) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
                var sumSq = 0.0
                for (i in 0 until read) {
                    val sample = buffer[i] / 32768.0
                    sumSq += sample * sample
                }
                val rms = sqrt(sumSq / read).toFloat()
                val normalized = (rms * 5.2f).coerceIn(0f, 1f)
                emit(normalized)
            }
            delay(65L)
        }
    } catch (_: Exception) {
        emit(0f)
    } finally {
        runCatching { recorder.stop() }
        recorder.release()
    }
}.flowOn(Dispatchers.IO)
