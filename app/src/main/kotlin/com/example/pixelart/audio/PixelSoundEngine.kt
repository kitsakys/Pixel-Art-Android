package com.example.pixelart.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.example.pixelart.R
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

object PixelSoundEngine {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "PixelSoundThread").apply { isDaemon = true }
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastPopMs = 0L

    @Volatile
    private var musicEnabled = false

    @Volatile
    private var selectedTrack = 1

    @Volatile
    private var appInForeground = true

    private val musicLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var loadedTrackId = 0

    @Volatile
    private var soundPool: SoundPool? = null
    private val popSoundIds = IntArray(8)
    @Volatile
    private var colorDoneSoundId = 0
    @Volatile
    private var completeSoundId = 0
    @Volatile
    private var sfxInitialized = false

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (sfxInitialized) return
        sfxInitialized = true
        executor.execute {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val sp = SoundPool.Builder()
                    .setMaxStreams(8)
                    .setAudioAttributes(attrs)
                    .build()

                // Versioned cache folder so updated site-exact WAVs always regenerate cleanly
                val dir = File(ctx.cacheDir, "sfx_v2").apply { mkdirs() }

                // Exact site pop sound: sine wave with exponential pitch sweep (baseFreq -> baseFreq*1.45 in 60ms)
                // and smooth exponential decay over 75ms
                for (i in 0 until 8) {
                    val f = File(dir, "pop_$i.wav")
                    writeSitePopWav(f, 420.0 + i * 35.0)
                    popSoundIds[i] = sp.load(f.absolutePath, 1)
                }

                // Exact site colorDone: 3 overlapping sine notes [523.25, 659.25, 783.99] spaced by 55ms
                val cdFile = File(dir, "color_done.wav")
                writeArpeggioWav(
                    file = cdFile,
                    freqs = doubleArrayOf(523.25, 659.25, 783.99),
                    stepMs = 55,
                    noteDurMs = 170,
                    peakAmp = 0.24,
                    triangle = false
                )
                colorDoneSoundId = sp.load(cdFile.absolutePath, 1)

                // Exact site complete: 4 overlapping triangle notes [523.25, 659.25, 783.99, 1046.5] spaced by 90ms
                val compFile = File(dir, "complete.wav")
                writeArpeggioWav(
                    file = compFile,
                    freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.5),
                    stepMs = 90,
                    noteDurMs = 340,
                    peakAmp = 0.28,
                    triangle = true
                )
                completeSoundId = sp.load(compFile.absolutePath, 1)

                soundPool = sp
            } catch (_: Throwable) {
            }
        }
    }

    fun playPop(enabled: Boolean, step: Int = 0) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastPopMs < 48L) return
        lastPopMs = now
        val sp = soundPool ?: return
        val sid = popSoundIds[(step and 0x7FFFFFFF) % popSoundIds.size]
        if (sid != 0) {
            sp.play(sid, 0.92f, 0.92f, 1, 0, 1f)
        }
    }

    fun playColorDone(enabled: Boolean) {
        if (!enabled) return
        val sp = soundPool ?: return
        if (colorDoneSoundId != 0) {
            sp.play(colorDoneSoundId, 0.95f, 0.95f, 2, 0, 1f)
        }
    }

    fun playComplete(enabled: Boolean) {
        if (!enabled) return
        val sp = soundPool ?: return
        if (completeSoundId != 0) {
            sp.play(completeSoundId, 1f, 1f, 3, 0, 1f)
        }
    }

    fun configureMusic(enabled: Boolean, trackId: Int = selectedTrack) {
        musicEnabled = enabled
        selectedTrack = trackId.coerceIn(1, 3)
        updateMusicState()
    }

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
        updateMusicState()
    }

    private fun trackRawRes(trackId: Int): Int = when (trackId) {
        2 -> R.raw.bg_music_2
        3 -> R.raw.bg_music_3
        else -> R.raw.bg_music_1
    }

    private fun updateMusicState() {
        executor.execute {
            synchronized(musicLock) {
                val shouldPlay = musicEnabled && appInForeground
                if (shouldPlay) {
                    val ctx = appContext ?: return@synchronized
                    val wantedTrack = selectedTrack
                    try {
                        var mp = mediaPlayer
                        if (mp != null && loadedTrackId != wantedTrack) {
                            try {
                                if (mp.isPlaying) mp.stop()
                                mp.release()
                            } catch (_: Throwable) {
                            }
                            mp = null
                            mediaPlayer = null
                            loadedTrackId = 0
                        }
                        if (mp == null) {
                            mp = MediaPlayer.create(ctx, trackRawRes(wantedTrack))?.apply {
                                isLooping = true
                                setVolume(0.28f, 0.28f)
                            }
                            mediaPlayer = mp
                            loadedTrackId = wantedTrack
                        }
                        if (mp != null && !mp.isPlaying) {
                            mp.start()
                        }
                    } catch (_: Throwable) {
                    }
                } else {
                    try {
                        val mp = mediaPlayer
                        if (mp != null) {
                            if (mp.isPlaying) mp.pause()
                            if (!musicEnabled) {
                                mp.release()
                                mediaPlayer = null
                                loadedTrackId = 0
                            }
                        }
                    } catch (_: Throwable) {
                        mediaPlayer = null
                        loadedTrackId = 0
                    }
                }
            }
        }
    }

    private fun writeSitePopWav(file: File, baseFreq: Double) {
        val sampleRate = 44100
        val durSec = 0.080
        val count = (sampleRate * durSec).toInt()
        val pcm = ShortArray(count)
        var phase = 0.0
        val sweepDur = 0.060
        val decayDur = 0.075
        val attackSec = 0.0025
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            // Exponential pitch sweep: baseFreq -> baseFreq * 1.45 over 60ms
            val sweepFrac = (t / sweepDur).coerceIn(0.0, 1.0)
            val freq = baseFreq * 1.45.pow(sweepFrac)
            phase += 2.0 * PI * freq / sampleRate

            // Smooth tiny attack to eliminate speaker click + exponential decay like Web Audio
            val attack = (t / attackSec).coerceIn(0.0, 1.0)
            val decay = if (t < decayDur) (0.001 / 0.065).pow(t / decayDur) else 0.0
            val env = attack * decay
            val sample = (sin(phase) * env * 0.34 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = sample.toShort()
        }
        writeWavFile(file, pcm, sampleRate)
    }

    private fun writeArpeggioWav(
        file: File,
        freqs: DoubleArray,
        stepMs: Int,
        noteDurMs: Int,
        peakAmp: Double,
        triangle: Boolean
    ) {
        val sampleRate = 44100
        val totalMs = (freqs.size - 1) * stepMs + noteDurMs + 10
        val totalSamples = (sampleRate * totalMs) / 1000
        val mix = DoubleArray(totalSamples)
        val noteSamples = (sampleRate * noteDurMs) / 1000
        val noteDurSec = noteDurMs / 1000.0
        for ((idx, freq) in freqs.withIndex()) {
            val start = (sampleRate * idx * stepMs) / 1000
            for (i in 0 until noteSamples) {
                val pos = start + i
                if (pos >= totalSamples) break
                val t = i.toDouble() / sampleRate
                val attack = (t / 0.004).coerceIn(0.0, 1.0)
                val decay = exp(-4.2 * (t / noteDurSec))
                val wave = if (triangle) {
                    val cyc = (freq * t) % 1.0
                    1.0 - 4.0 * abs(cyc - 0.5)
                } else {
                    sin(2.0 * PI * freq * t)
                }
                mix[pos] += wave * attack * decay * peakAmp
            }
        }
        val pcm = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            pcm[i] = (mix[i].coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
        writeWavFile(file, pcm, sampleRate)
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val byteRate = sampleRate * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        putLeInt(header, 4, 36 + dataSize)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        putLeInt(header, 16, 16)
        putLeShort(header, 20, 1)
        putLeShort(header, 22, 1)
        putLeInt(header, 24, sampleRate)
        putLeInt(header, 28, byteRate)
        putLeShort(header, 32, 2)
        putLeShort(header, 34, 16)
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        putLeInt(header, 40, dataSize)

        val body = ByteArray(dataSize)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            body[i * 2] = (s and 0xFF).toByte()
            body[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(body)
        }
    }

    private fun putLeInt(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
        b[off + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private fun putLeShort(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
    }
}
