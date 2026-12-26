package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Records compact AAC voice walkie-talkie clips (.m4a, max 15s), compresses
 * inline image previews (<= 48 KB JPEG), persists incoming attachments under
 * filesDir/mesh_media, and manages inline audio playback.
 */
class VoiceNoteManager(private val context: Context) {

    private val mediaDir = File(context.applicationContext.filesDir, "mesh_media").apply { mkdirs() }

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartMs: Long = 0L

    private var player: MediaPlayer? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    data class RecordedNote(
        val file: File,
        val durationSec: Int,
        val base64Data: String,
    )

    data class CompressedImage(
        val file: File,
        val base64Data: String,
    )

    fun startRecording(): Boolean {
        stopPlayback()
        if (_isRecording.value) return true
        val outFile = File(mediaDir, "voice_${UUID.randomUUID()}.m4a")
        return runCatching {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(24_000)
                setAudioChannels(1)
                setMaxDuration(MAX_DURATION_MS)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = r
            recordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _isRecording.value = true
            true
        }.getOrElse {
            outFile.delete()
            releaseRecorder()
            false
        }
    }

    fun stopRecording(): RecordedNote? {
        if (!_isRecording.value) return null
        val file = recordingFile
        val elapsedSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceIn(1, 15)
        runCatching { recorder?.stop() }
        releaseRecorder()
        if (file == null || !file.exists() || file.length() < 256L) {
            file?.delete()
            return null
        }
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size > MAX_MESH_MEDIA_BYTES) {
            file.delete()
            return null
        }
        return RecordedNote(
            file = file,
            durationSec = elapsedSec,
            base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP),
        )
    }

    fun cancelRecording() {
        runCatching { recorder?.stop() }
        releaseRecorder()
        recordingFile?.delete()
        recordingFile = null
    }

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        _isRecording.value = false
    }

    fun togglePlayback(path: String) {
        if (_playingPath.value == path) {
            stopPlayback()
            return
        }
        stopPlayback()
        val file = File(path)
        if (!file.exists()) return
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopPlayback() }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    true
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching { playbackParams = playbackParams.setSpeed(_playbackSpeed.value) }
                }
                start()
            }
            _playingPath.value = path
        }.onFailure {
            stopPlayback()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 2.0f)
        _playbackSpeed.value = clamped
        val p = player ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { p.playbackParams = p.playbackParams.setSpeed(clamped) }
        }
    }

    fun sampleAmplitude(): Float {
        if (!_isRecording.value) return 0f
        return runCatching {
            val raw = recorder?.maxAmplitude ?: 0
            (raw / 28_000f).coerceIn(0.08f, 1f)
        }.getOrDefault(0.15f)
    }

    fun samplePlaybackProgress(): Float {
        val p = player ?: return 0f
        return runCatching {
            if (!p.isPlaying) return@runCatching 0f
            val dur = p.duration.coerceAtLeast(1)
            (p.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    fun seekTo(fraction: Float) {
        val p = player ?: return
        runCatching {
            val target = (p.duration * fraction.coerceIn(0f, 1f)).toInt()
            p.seekTo(target)
        }
    }

    fun stopPlayback() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _playingPath.value = null
    }

    fun compressImageForMesh(uri: Uri): CompressedImage? = runCatching {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 480) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
        var quality = 78
        var jpegBytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            decoded.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            jpegBytes = baos.toByteArray()
            quality -= 12
        } while (jpegBytes.size > MAX_MESH_IMAGE_BYTES && quality >= 24)
        decoded.recycle()
        val outFile = File(mediaDir, "img_${UUID.randomUUID()}.jpg")
        outFile.writeBytes(jpegBytes)
        CompressedImage(
            file = outFile,
            base64Data = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
        )
    }.getOrNull()

    fun saveIncomingAttachment(attachmentType: String, base64Data: String): String? = runCatching {
        if (base64Data.isBlank()) return null
        val bytes = Base64.decode(base64Data, Base64.NO_WRAP)
        if (bytes.isEmpty() || bytes.size > MAX_MESH_MEDIA_BYTES + 8_192) return null
        val ext = if (attachmentType == "VOICE") "m4a" else "jpg"
        val prefix = if (attachmentType == "VOICE") "voice" else "img"
        val outFile = File(mediaDir, "${prefix}_${UUID.randomUUID()}.$ext")
        outFile.writeBytes(bytes)
        outFile.absolutePath
    }.getOrNull()

    fun deleteAttachmentFile(path: String) {
        if (path.isBlank()) return
        runCatching {
            val f = File(path)
            if (f.parentFile?.absolutePath == mediaDir.absolutePath) f.delete()
        }
    }

    fun release() {
        cancelRecording()
        stopPlayback()
    }

    companion object {
        const val MAX_DURATION_MS = 15_000
        const val MAX_MESH_MEDIA_BYTES = 128 * 1024
        const val MAX_MESH_IMAGE_BYTES = 48 * 1024
    }
}
