package com.example.pixelart.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object PixelSoundEngine {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "PixelSoundThread").apply { isDaemon = true }
    }

    @Volatile
    private var lastPopMs = 0L

    fun playPop(enabled: Boolean, step: Int = 0) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastPopMs < 55L) return
        lastPopMs = now
        val freq = 520.0 + (step % 6) * 45.0
        executor.execute { playToneSync(freq, 45, 0.18) }
    }

    fun playColorDone(enabled: Boolean) {
        if (!enabled) return
        executor.execute { playToneSync(784.0, 110, 0.22) }
    }

    fun playComplete(enabled: Boolean) {
        if (!enabled) return
        executor.execute {
            playToneSync(523.25, 90, 0.22)
            playToneSync(659.25, 90, 0.22)
            playToneSync(783.99, 160, 0.25)
        }
    }

    private fun playToneSync(freq: Double, durationMs: Int, volume: Double) {
        var track: AudioTrack? = null
        try {
            val sampleRate = 22050
            val count = (sampleRate * durationMs) / 1000
            val samples = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 28.0)
                samples[i] = (sin(2.0 * PI * freq * t) * env * volume * Short.MAX_VALUE).toInt().toShort()
            }
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 20L)
            track.stop()
        } catch (_: Exception) {
            // Ignore audio hardware errors
        } finally {
            try {
                track?.release()
            } catch (_: Exception) {
            }
        }
    }
}
