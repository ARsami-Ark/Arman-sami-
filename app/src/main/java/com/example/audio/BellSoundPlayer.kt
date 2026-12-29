package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure sine-wave acoustic bell synthesizer with zero clipping or overdrive:
 * - playChime(): Two crisp, clean resonant bell strikes (1046.5 Hz fundamental +
 *   2093 Hz soft octave at 0.25 + 3136 Hz faint shimmer at 0.10), struck 240 ms
 *   apart with a 5 ms attack and 1.4 s exponential decay, gently limited below 0.75 peak.
 * - playTickChime(): Soft single-note chime when checking off an individual goal.
 */
class BellSoundPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    @Volatile
    private var activeTrack: AudioTrack? = null

    fun playChime() {
        val now = System.currentTimeMillis()
        synchronized(Companion) {
            if (now - lastChimeStartedAtMs < CHIME_DEBOUNCE_MS) return
            lastChimeStartedAtMs = now
        }
        playSynthesized { generateCompletionBellPcm() }
    }

    fun playTickChime() {
        playSynthesized { generateSingleTickChimePcm() }
    }

    fun release() {
        activeJob?.cancel()
        activeJob = null
        releaseActiveTrack()
    }

    private fun releaseActiveTrack() {
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun playSynthesized(generator: () -> ShortArray) {
        activeJob?.cancel()
        releaseActiveTrack()
        activeJob = scope.launch {
            runCatching {
                val pcm = generator()
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                activeTrack = audioTrack
                audioTrack.setVolume(AudioTrack.getMaxVolume())
                audioTrack.write(pcm, 0, pcm.size)
                audioTrack.play()

                val durationMs = ((pcm.size.toDouble() / SAMPLE_RATE) * 1000.0).toLong() + 120L
                delay(durationMs)
                if (activeTrack === audioTrack) {
                    releaseActiveTrack()
                } else {
                    runCatching { audioTrack.stop() }
                    runCatching { audioTrack.release() }
                }
            }
        }
    }

    companion object {
        internal const val SAMPLE_RATE = 44100
        private const val CHIME_DEBOUNCE_MS = 900L
        @Volatile
        private var lastChimeStartedAtMs = 0L

        internal fun generateCompletionBellPcm(): ShortArray {
            val totalDurationSec = 1.95
            val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt()
            val mix = DoubleArray(totalSamples)

            // Two crisp resonant strikes, 240ms apart, pure sine waves ONLY
            val strikeOffsetsSec = doubleArrayOf(0.0, 0.24)
            val fundamentalHz = 1046.5 // C6
            val octaveHz = 2093.0      // C7
            val shimmerHz = 3136.0     // G7

            val attackSec = 0.005 // Smooth 5ms linear attack (zero click/pop)
            val decaySec = 1.40   // Smooth 1.4s acoustic exponential decay
            val octaveDecaySec = 1.00
            val shimmerDecaySec = 0.65

            for (startSec in strikeOffsetsSec) {
                val startIdx = (startSec * SAMPLE_RATE).toInt()
                for (i in startIdx until totalSamples) {
                    val t = (i - startIdx).toDouble() / SAMPLE_RATE
                    val attack = if (t < attackSec) t / attackSec else 1.0

                    val fundamental = sin(2.0 * PI * fundamentalHz * t) * exp(-t / (decaySec * 0.36))
                    val octave = sin(2.0 * PI * octaveHz * t) * 0.25 * exp(-t / (octaveDecaySec * 0.32))
                    val shimmer = sin(2.0 * PI * shimmerHz * t) * 0.10 * exp(-t / (shimmerDecaySec * 0.28))

                    mix[i] += (fundamental + octave + shimmer) * attack
                }
            }

            // Gentle 30ms fade-out tail so audio ends cleanly at zero
            val fadeOutSamples = (0.030 * SAMPLE_RATE).toInt()
            for (i in (totalSamples - fadeOutSamples).coerceAtLeast(0) until totalSamples) {
                val ratio = (totalSamples - i).toDouble() / fadeOutSamples.toDouble()
                mix[i] *= ratio.coerceIn(0.0, 1.0)
            }

            // Pure linear limiting: keep total summed peak strictly below 0.75 (zero clipping!)
            var maxAbs = 0.0001
            for (s in mix) {
                val a = abs(s)
                if (a > maxAbs) maxAbs = a
            }
            val targetPeak = 0.72
            val gain = targetPeak / maxAbs

            return ShortArray(totalSamples) { i ->
                (mix[i] * gain * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }

        internal fun generateSingleTickChimePcm(): ShortArray {
            val totalDurationSec = 0.28
            val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt()
            val mix = DoubleArray(totalSamples)

            val attackSec = 0.005
            val decaySec = 0.16
            for (i in 0 until totalSamples) {
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (t < attackSec) t / attackSec else 1.0
                val env = exp(-t / (decaySec * 0.45))
                val note = sin(2.0 * PI * 880.0 * t) * 0.88 +
                    sin(2.0 * PI * 1760.0 * t) * 0.12
                mix[i] = note * attack * env
            }

            val fadeOutSamples = (0.020 * SAMPLE_RATE).toInt()
            for (i in (totalSamples - fadeOutSamples).coerceAtLeast(0) until totalSamples) {
                val ratio = (totalSamples - i).toDouble() / fadeOutSamples.toDouble()
                mix[i] *= ratio.coerceIn(0.0, 1.0)
            }

            var maxAbs = 0.0001
            for (s in mix) {
                val a = abs(s)
                if (a > maxAbs) maxAbs = a
            }
            val targetPeak = 0.28
            val gain = targetPeak / maxAbs

            return ShortArray(totalSamples) { i ->
                (mix[i] * gain * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
    }
}
