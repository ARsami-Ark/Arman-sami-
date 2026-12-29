package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Synthesizes a loud, clear, 3-strike celebratory metallic bell ring
 * with harmonic/inharmonic bell overtones and dynamic range compression
 * for high perceived loudness without clipping or distortion.
 */
class BellSoundPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playChime() {
        scope.launch {
            runCatching {
                val sampleRate = 44100
                val totalDurationSec = 2.6
                val totalSamples = (sampleRate * totalDurationSec).toInt()
                val mix = DoubleArray(totalSamples)

                // Three bright celebratory metallic bell strikes (rising slightly in brightness)
                data class BellStrike(
                    val startSec: Double,
                    val fundamentalHz: Double,
                    val gain: Double,
                    val decaySec: Double
                )

                val strikes = listOf(
                    BellStrike(startSec = 0.00, fundamentalHz = 880.0, gain = 1.00, decaySec = 0.95),
                    BellStrike(startSec = 0.36, fundamentalHz = 1046.5, gain = 1.05, decaySec = 1.05),
                    BellStrike(startSec = 0.74, fundamentalHz = 1318.5, gain = 1.20, decaySec = 1.55)
                )

                // Classic metallic bell partial ratios & relative amplitudes
                val partials = listOf(
                    Triple(1.00, 1.00, 1.00), // Fundamental
                    Triple(2.00, 0.55, 0.80), // Octave
                    Triple(2.76, 0.42, 0.62), // Metallic minor third overtone
                    Triple(4.07, 0.28, 0.42), // Shimmer upper partial
                    Triple(5.40, 0.16, 0.28)  // Crisp strike transient
                )

                val attackSec = 0.003

                for (strike in strikes) {
                    val startIdx = (strike.startSec * sampleRate).toInt()
                    val endIdx = ((strike.startSec + strike.decaySec * 2.2) * sampleRate)
                        .toInt()
                        .coerceAtMost(totalSamples)

                    for (i in startIdx until endIdx) {
                        val t = (i - startIdx).toDouble() / sampleRate
                        val attack = if (t < attackSec) t / attackSec else 1.0
                        var sample = 0.0
                        for ((ratio, amp, decayFactor) in partials) {
                            val freq = strike.fundamentalHz * ratio
                            val env = exp(-t / (strike.decaySec * decayFactor))
                            sample += sin(2.0 * PI * freq * t) * amp * env
                        }
                        // Add a tiny bright metallic clapper transient at the strike onset
                        val clapper = if (t < 0.015) {
                            sin(2.0 * PI * (strike.fundamentalHz * 6.2) * t) * exp(-t / 0.004) * 0.25
                        } else {
                            0.0
                        }
                        mix[i] += (sample + clapper) * attack * strike.gain
                    }
                }

                // Soft-knee dynamic range compressor (similar to DynamicsCompressorNode)
                // followed by peak normalization to maximize loudness without distortion.
                val compressed = DoubleArray(totalSamples)
                val threshold = 0.55
                val ratio = 6.0
                val makeUpGain = 1.65
                var maxAbs = 0.0001

                for (i in 0 until totalSamples) {
                    val driven = mix[i] * 0.82
                    val absVal = abs(driven)
                    val out = if (absVal > threshold) {
                        val over = absVal - threshold
                        val compAbs = threshold + (over / ratio)
                        if (driven >= 0.0) compAbs else -compAbs
                    } else {
                        driven
                    }
                    // Smooth limiter via tanh saturation to guarantee zero harsh digital clipping
                    val limited = tanh(out * makeUpGain)
                    compressed[i] = limited
                    val a = abs(limited)
                    if (a > maxAbs) maxAbs = a
                }

                val targetPeak = 0.97
                val scale = targetPeak / maxAbs
                val pcm = ShortArray(totalSamples)
                for (i in 0 until totalSamples) {
                    pcm[i] = (compressed[i] * scale * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }

                val bufferSizeBytes = pcm.size * 2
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
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSizeBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.setVolume(AudioTrack.getMaxVolume())
                audioTrack.write(pcm, 0, pcm.size)
                audioTrack.play()
                delay(((totalDurationSec + 0.15) * 1000).toLong())
                runCatching {
                    audioTrack.stop()
                    audioTrack.release()
                }
            }
        }
    }
}
