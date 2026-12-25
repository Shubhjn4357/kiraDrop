package com.example.core.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.core.model.ReceiveChime
import com.example.core.model.SoundTheme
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
    MESH_MESSAGE,
}

/**
 * Provides optional synthesized AudioTrack chimes (with user-selectable receive tones)
 * and tactile haptic pulses. Zero bundled audio files needed.
 */
class FeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticEnabled: Boolean = true

    @Volatile
    var receiveChime: ReceiveChime = ReceiveChime.CRYSTAL

    @Volatile
    var soundTheme: SoundTheme = SoundTheme.CLASSIC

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
        if (soundEnabled && !(cue == FeedbackCue.INCOMING_REQUEST && receiveChime == ReceiveChime.SILENT)) {
            scope.launch {
                runCatching { playToneSequence(cue, receiveChime, soundTheme) }
            }
        }
    }

    fun playForPeer(cue: FeedbackCue, isMuted: Boolean, overrideChime: ReceiveChime?) {
        if (isMuted) return
        val chosenChime = overrideChime ?: receiveChime
        if (hapticEnabled) triggerHaptic(cue)
        if (soundEnabled && chosenChime != ReceiveChime.SILENT) {
            scope.launch {
                runCatching {
                    val effectiveCue = if (overrideChime != null && cue == FeedbackCue.MESH_MESSAGE) {
                        FeedbackCue.INCOMING_REQUEST
                    } else {
                        cue
                    }
                    playToneSequence(effectiveCue, chosenChime, soundTheme)
                }
            }
        }
    }

    fun previewChime(chime: ReceiveChime) {
        if (chime == ReceiveChime.SILENT) return
        scope.launch {
            runCatching { playToneSequence(FeedbackCue.INCOMING_REQUEST, chime, soundTheme) }
        }
    }

    fun previewSoundTheme(theme: SoundTheme) {
        scope.launch {
            runCatching { playToneSequence(FeedbackCue.SUCCESS, receiveChime, theme) }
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
                    FeedbackCue.MESH_MESSAGE -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                }
                v.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(if (cue == FeedbackCue.TAP) 12L else 30L)
            }
        }
    }

    private fun playToneSequence(
        cue: FeedbackCue,
        chime: ReceiveChime,
        theme: SoundTheme = soundTheme,
    ) {
        val sampleRate = 24000
        val pitchShift = when (theme) {
            SoundTheme.CLASSIC -> 1.0
            SoundTheme.SOFT -> 0.78
            SoundTheme.SCI_FI -> 1.24
            SoundTheme.RETRO -> 1.08
        }
        val baseNotes: List<Pair<Double, Int>> = when (cue) {
            FeedbackCue.TAP -> listOf(780.0 to 35)
            FeedbackCue.DISCOVER -> listOf(587.3 to 70, 880.0 to 90)
            FeedbackCue.SEND_START -> listOf(523.3 to 60, 784.0 to 80)
            FeedbackCue.INCOMING_REQUEST -> when (chime) {
                ReceiveChime.CRYSTAL -> listOf(659.3 to 90, 987.8 to 110, 1318.5 to 120)
                ReceiveChime.PULSE -> listOf(440.0 to 70, 554.4 to 70, 659.3 to 130)
                ReceiveChime.SOFT_BELL -> listOf(523.3 to 160, 784.0 to 200)
                ReceiveChime.RETRO_PING -> listOf(880.0 to 55, 1174.7 to 95)
                ReceiveChime.SILENT -> return
            }
            FeedbackCue.SUCCESS -> listOf(523.3 to 80, 659.3 to 80, 1046.5 to 160)
            FeedbackCue.ERROR -> listOf(311.1 to 110, 233.1 to 160)
            FeedbackCue.MESH_MESSAGE -> listOf(740.0 to 55, 987.8 to 75)
        }
        val notes = baseNotes.map { (f, d) ->
            val durScale = when (theme) {
                SoundTheme.SOFT -> 1.25
                SoundTheme.RETRO -> 0.8
                else -> 1.0
            }
            (f * pitchShift) to (d * durScale).toInt().coerceAtLeast(25)
        }
        val gapSamples = (sampleRate * 0.015).toInt()
        val pcmChunks = notes.map { (freq, durMs) ->
            val count = (sampleRate * durMs) / 1000
            ShortArray(count) { i ->
                val t = i.toDouble() / sampleRate
                val attack = (i / (sampleRate * 0.008)).coerceAtMost(1.0)
                val decay = when (theme) {
                    SoundTheme.SOFT -> exp(-t * 9.0)
                    SoundTheme.SCI_FI -> exp(-t * 11.0)
                    SoundTheme.RETRO -> exp(-t * 16.0)
                    SoundTheme.CLASSIC -> exp(-t * 14.0)
                }
                val rawWave = when (theme) {
                    SoundTheme.CLASSIC -> sin(2.0 * PI * freq * t) + 0.25 * sin(4.0 * PI * freq * t)
                    SoundTheme.SOFT -> sin(2.0 * PI * freq * t) * 0.85
                    SoundTheme.SCI_FI -> sin(2.0 * PI * (freq * (1.0 + 0.14 * sin(2.0 * PI * 18.0 * t))) * t)
                    SoundTheme.RETRO -> if (sin(2.0 * PI * freq * t) >= 0.0) 0.55 else -0.55
                }
                val sample = rawWave * 0.35 * attack * decay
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
