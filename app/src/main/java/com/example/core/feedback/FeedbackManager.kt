package com.example.core.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class FeedbackCue {
    TAP,
    DISCOVER,
    SEND_START,
    INCOMING_REQUEST,
    SUCCESS,
    ERROR,
}

/**
 * Provides optional synthesized AudioTrack chimes and tactile haptic pulses.
 * Zero bundled audio files needed — crisp harmonic sine tones with smooth envelopes.
 */
class FeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticEnabled: Boolean = true

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun play(cue: FeedbackCue) {
        if (hapticEnabled) triggerHaptic(cue)
        if (soundEnabled) {
            scope.launch {
                runCatching { playToneSequence(cue) }
            }
        }
    }

    private fun triggerHaptic(cue: FeedbackCue) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (cue) {
                    FeedbackCue.TAP -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    FeedbackCue.DISCOVER -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    FeedbackCue.SEND_START -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    FeedbackCue.INCOMING_REQUEST -> VibrationEffect.createWaveform(longArrayOf(0, 35, 60, 55), -1)
                    FeedbackCue.SUCCESS -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    FeedbackCue.ERROR -> VibrationEffect.createWaveform(longArrayOf(0, 50, 45, 50, 45, 70), -1)
                }
                v.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(if (cue == FeedbackCue.TAP) 12L else 30L)
            }
        }
    }

    private fun playToneSequence(cue: FeedbackCue) {
        val sampleRate = 24000
        val notes: List<Pair<Double, Int>> = when (cue) {
            FeedbackCue.TAP -> listOf(780.0 to 35)
            FeedbackCue.DISCOVER -> listOf(587.3 to 70, 880.0 to 90)
            FeedbackCue.SEND_START -> listOf(523.3 to 60, 784.0 to 80)
            FeedbackCue.INCOMING_REQUEST -> listOf(659.3 to 90, 987.8 to 110, 1318.5 to 120)
            FeedbackCue.SUCCESS -> listOf(523.3 to 80, 659.3 to 80, 1046.5 to 160)
            FeedbackCue.ERROR -> listOf(311.1 to 110, 233.1 to 160)
        }
        val gapSamples = (sampleRate * 0.015).toInt()
        val pcmChunks = notes.map { (freq, durMs) ->
            val count = (sampleRate * durMs) / 1000
            ShortArray(count) { i ->
                val t = i.toDouble() / sampleRate
                val attack = (i / (sampleRate * 0.008)).coerceAtMost(1.0)
                val decay = exp(-t * 14.0)
                val sample = (sin(2.0 * PI * freq * t) + 0.25 * sin(4.0 * PI * freq * t)) * 0.35 * attack * decay
                (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        val totalLen = pcmChunks.sumOf { it.size + gapSamples }
        val buffer = ShortArray(totalLen)
        var cursor = 0
        pcmChunks.forEach { chunk ->
            chunk.copyInto(buffer, cursor)
            cursor += chunk.size + gapSamples
        }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(buffer.size * 2)
            .build()

        track.write(buffer, 0, buffer.size)
        track.play()
        val totalDurationMs = (totalLen * 1000L) / sampleRate + 60L
        Thread.sleep(totalDurationMs)
        track.stop()
        track.release()
    }
}
