package com.example.core.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.util.Log
import com.example.core.model.PeerDevice
import com.example.core.protocol.FluxProtocol
import com.example.core.security.TlsIdentityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.nio.ByteBuffer
import kotlin.math.sqrt

private const val TAG = "WalkieTalkieLive"
private const val SAMPLE_RATE = 16_000
private const val FRAME_SAMPLES = 320 // 20 ms at 16 kHz
private const val FRAME_BYTES = FRAME_SAMPLES * 2 // 640 bytes PCM 16-bit LE

private val MAGIC = byteArrayOf('K'.code.toByte(), 'D'.code.toByte(), 'W'.code.toByte(), 'K'.code.toByte())
private const val PKT_AUDIO: Byte = 1
private const val PKT_PTT_START: Byte = 2
private const val PKT_PTT_END: Byte = 3

data class WalkieLiveUiState(
    val isListening: Boolean = false,
    val isTalking: Boolean = false,
    val isReceiving: Boolean = false,
    val activeSpeakerAlias: String = "",
    val activeSpeakerChannel: String = "",
    val audioLevel: Float = 0f,
    val talkDurationSec: Int = 0,
    val isSpeakerOn: Boolean = true,
    val isMuted: Boolean = false,
    val statusText: String = "Ready · Hold to talk",
)

/**
 * Real-time peer-to-peer Walkie-Talkie live PCM audio streamer over LAN (UDP multicast + unicast).
 * Plays incoming live voice immediately through AudioTrack — zero record/play button delay.
 */
class WalkieTalkieLiveEngine(
    context: Context,
    private val selfAlias: () -> String,
    private val selfFingerprint: () -> String,
    private val multicastGroup: () -> String,
    private val peersProvider: () -> List<PeerDevice>,
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(WalkieLiveUiState())
    val uiState: StateFlow<WalkieLiveUiState> = _uiState.asStateFlow()

    private var socket: MulticastSocket? = null
    private var listenJob: Job? = null
    private var talkJob: Job? = null
    private var timerJob: Job? = null
    private var rxTimeoutJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var activeChannelFilter: String = ""
    private var seqCounter: Short = 0
    private var previousAudioMode: Int? = null
    private var previousSpeaker: Boolean? = null

    fun startListening(channelName: String = "") {
        activeChannelFilter = channelName.trim().lowercase()
        if (listenJob?.isActive == true) {
            _uiState.update { it.copy(isListening = true, statusText = "Ready · Hold to talk") }
            return
        }
        configureAudioForRadio()
        ensureAudioTrack()
        listenJob = scope.launch {
            runCatching {
                val sock = MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(FluxProtocol.WALKIE_LIVE_PORT))
                    runCatching { joinGroup(InetAddress.getByName(multicastGroup().ifBlank { FluxProtocol.MULTICAST_GROUP })) }
                }
                socket = sock
                _uiState.update { it.copy(isListening = true, statusText = "Ready · Hold to talk") }
                val buf = ByteArray(2048)
                val myFp = selfFingerprint()
                val localIps = TlsIdentityManager.getLocalIpv4Addresses()

                while (isActive) {
                    val packet = DatagramPacket(buf, buf.size)
                    sock.receive(packet)
                    val senderIp = packet.address.hostAddress.orEmpty()
                    if (senderIp in localIps) continue
                    parseAndPlayPacket(packet.data, packet.offset, packet.length, myFp)
                }
            }.onFailure { e ->
                if (isActive) Log.w(TAG, "Walkie listener stopped: ${e.localizedMessage}")
            }
        }
    }

    fun updateChannelFilter(channelName: String) {
        activeChannelFilter = channelName.trim().lowercase()
    }

    fun stopListening() {
        stopTalking()
        listenJob?.cancel()
        listenJob = null
        rxTimeoutJob?.cancel()
        rxTimeoutJob = null
        runCatching { socket?.close() }
        socket = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        restoreAudio()
        _uiState.value = WalkieLiveUiState()
    }

    @SuppressLint("MissingPermission")
    fun startTalking(targetChannel: String = "", targetFingerprint: String = "") {
        if (talkJob?.isActive == true) return
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAME_BYTES * 2)

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf,
            )
        }.getOrNull()

        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            _uiState.update { it.copy(statusText = "Microphone unavailable") }
            return
        }

        playRogerBeep(start = true)
        _uiState.update {
            it.copy(
                isTalking = true,
                talkDurationSec = 0,
                audioLevel = 0.08f,
                statusText = "LIVE · Transmitting…",
            )
        }
        timerJob?.cancel()
        timerJob = scope.launch {
            var sec = 0
            while (isActive) {
                delay(1_000L)
                sec++
                _uiState.update { it.copy(talkDurationSec = sec) }
            }
        }

        talkJob = scope.launch {
            val pcm = ByteArray(FRAME_BYTES)
            val channel = targetChannel.trim().lowercase()
            val alias = selfAlias().ifBlank { "kiraDrop" }.take(24)
            val fp = selfFingerprint().take(16)
            sendPacket(buildPacket(PKT_PTT_START, fp, alias, channel, ByteArray(0)), targetFingerprint)
            try {
                record.startRecording()
                while (isActive) {
                    val read = record.read(pcm, 0, pcm.size)
                    if (read > 0) {
                        val payload = if (read == pcm.size) pcm else pcm.copyOf(read)
                        sendPacket(buildPacket(PKT_AUDIO, fp, alias, channel, payload), targetFingerprint)
                        val level = computeRmsLevel(payload)
                        _uiState.update { it.copy(audioLevel = level) }
                    }
                }
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                sendPacket(buildPacket(PKT_PTT_END, fp, alias, channel, ByteArray(0)), targetFingerprint)
            }
        }
    }

    fun stopTalking() {
        val wasTalking = talkJob?.isActive == true
        talkJob?.cancel()
        talkJob = null
        timerJob?.cancel()
        timerJob = null
        if (wasTalking) {
            playRogerBeep(start = false)
            _uiState.update {
                it.copy(
                    isTalking = false,
                    audioLevel = 0f,
                    talkDurationSec = 0,
                    statusText = if (it.isReceiving) "Receiving from ${it.activeSpeakerAlias}" else "Ready · Hold to talk",
                )
            }
        }
    }

    fun toggleSpeaker() {
        val next = !_uiState.value.isSpeakerOn
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = next
        }
        _uiState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = next) }
    }

    fun release() {
        stopListening()
    }

    private fun parseAndPlayPacket(data: ByteArray, offset: Int, length: Int, myFp: String) {
        if (length < 9) return
        if (data[offset] != MAGIC[0] || data[offset + 1] != MAGIC[1] || data[offset + 2] != MAGIC[2] || data[offset + 3] != MAGIC[3]) {
            return
        }
        var idx = offset + 4
        val end = offset + length
        val type = data[idx++]
        if (idx >= end) return
        val fpLen = data[idx++].toInt() and 0xFF
        if (idx + fpLen > end) return
        val senderFp = String(data, idx, fpLen, Charsets.UTF_8)
        idx += fpLen
        if (senderFp.isNotBlank() && senderFp == myFp.take(16)) return

        if (idx >= end) return
        val aliasLen = data[idx++].toInt() and 0xFF
        if (idx + aliasLen > end) return
        val alias = String(data, idx, aliasLen, Charsets.UTF_8).ifBlank { "Nearby" }
        idx += aliasLen

        if (idx >= end) return
        val chLen = data[idx++].toInt() and 0xFF
        if (idx + chLen + 2 > end) return
        val ch = String(data, idx, chLen, Charsets.UTF_8)
        idx += chLen
        idx += 2 // skip sequence number

        if (activeChannelFilter.isNotBlank() && ch.isNotBlank() && ch != activeChannelFilter) return

        when (type) {
            PKT_PTT_START -> {
                if (!_uiState.value.isMuted) playRogerBeep(start = true)
                _uiState.update {
                    it.copy(
                        isReceiving = true,
                        activeSpeakerAlias = alias,
                        activeSpeakerChannel = ch,
                        statusText = "Receiving live from $alias",
                    )
                }
                bumpRxTimeout()
            }
            PKT_PTT_END -> {
                rxTimeoutJob?.cancel()
                _uiState.update {
                    it.copy(
                        isReceiving = false,
                        activeSpeakerAlias = "",
                        audioLevel = if (it.isTalking) it.audioLevel else 0f,
                        statusText = if (it.isTalking) "LIVE · Transmitting…" else "Ready · Hold to talk",
                    )
                }
            }
            PKT_AUDIO -> {
                val pcmLen = end - idx
                if (pcmLen <= 0) return
                if (!_uiState.value.isMuted && !_uiState.value.isTalking) {
                    val track = ensureAudioTrack()
                    runCatching { track?.write(data, idx, pcmLen) }
                }
                val level = computeRmsLevel(data, idx, pcmLen)
                _uiState.update {
                    it.copy(
                        isReceiving = true,
                        activeSpeakerAlias = alias,
                        activeSpeakerChannel = ch,
                        audioLevel = if (it.isTalking) it.audioLevel else level,
                        statusText = if (it.isTalking) "LIVE · Transmitting…" else "Receiving live from $alias",
                    )
                }
                bumpRxTimeout()
            }
        }
    }

    private fun bumpRxTimeout() {
        rxTimeoutJob?.cancel()
        rxTimeoutJob = scope.launch {
            delay(900L)
            _uiState.update {
                it.copy(
                    isReceiving = false,
                    activeSpeakerAlias = "",
                    audioLevel = if (it.isTalking) it.audioLevel else 0f,
                    statusText = if (it.isTalking) "LIVE · Transmitting…" else "Ready · Hold to talk",
                )
            }
        }
    }

    private fun ensureAudioTrack(): AudioTrack? {
        audioTrack?.let { if (it.state == AudioTrack.STATE_INITIALIZED) return it }
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAME_BYTES * 3)
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .apply { play() }
        }.getOrNull()?.also { audioTrack = it }
    }

    private fun buildPacket(
        type: Byte,
        fp: String,
        alias: String,
        channel: String,
        pcm: ByteArray,
    ): ByteArray {
        val fpBytes = fp.toByteArray(Charsets.UTF_8).take(16).toByteArray()
        val aliasBytes = alias.toByteArray(Charsets.UTF_8).take(24).toByteArray()
        val chBytes = channel.toByteArray(Charsets.UTF_8).take(20).toByteArray()
        val total = 4 + 1 + 1 + fpBytes.size + 1 + aliasBytes.size + 1 + chBytes.size + 2 + pcm.size
        val bb = ByteBuffer.allocate(total)
        bb.put(MAGIC)
        bb.put(type)
        bb.put(fpBytes.size.toByte())
        bb.put(fpBytes)
        bb.put(aliasBytes.size.toByte())
        bb.put(aliasBytes)
        bb.put(chBytes.size.toByte())
        bb.put(chBytes)
        bb.putShort(seqCounter++)
        bb.put(pcm)
        return bb.array()
    }

    private fun sendPacket(bytes: ByteArray, targetFingerprint: String) {
        val sock = socket ?: return
        // Multicast to local LAN
        runCatching {
            val group = InetAddress.getByName(multicastGroup().ifBlank { FluxProtocol.MULTICAST_GROUP })
            sock.send(DatagramPacket(bytes, bytes.size, group, FluxProtocol.WALKIE_LIVE_PORT))
        }
        // Also unicast directly to discovered LAN peers (works even on routers that block multicast)
        val targets = peersProvider().filter { p ->
            p.ip.isNotBlank() && (targetFingerprint.isBlank() || p.fingerprint == targetFingerprint)
        }.take(10)
        targets.forEach { peer ->
            runCatching {
                val addr = InetAddress.getByName(peer.ip)
                sock.send(DatagramPacket(bytes, bytes.size, addr, FluxProtocol.WALKIE_LIVE_PORT))
            }
        }
    }

    private fun computeRmsLevel(bytes: ByteArray, offset: Int = 0, len: Int = bytes.size): Float {
        if (len < 2) return 0f
        var sumSq = 0.0
        var count = 0
        var i = offset
        while (i + 1 < offset + len) {
            val sample = (bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xFF)
            val norm = sample.toShort() / 32768.0
            sumSq += norm * norm
            count++
            i += 2
        }
        if (count == 0) return 0f
        return (sqrt(sumSq / count) * 3.8).toFloat().coerceIn(0f, 1f)
    }

    private fun playRogerBeep(start: Boolean) {
        scope.launch {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
                tone.startTone(if (start) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK, 70)
                delay(110L)
                tone.release()
            }
        }
    }

    private fun configureAudioForRadio() {
        runCatching {
            val am = audioManager ?: return
            if (previousAudioMode == null) previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            if (previousSpeaker == null) previousSpeaker = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = _uiState.value.isSpeakerOn
        }
    }

    private fun restoreAudio() {
        runCatching {
            val am = audioManager ?: return
            previousAudioMode?.let { am.mode = it }
            @Suppress("DEPRECATION")
            previousSpeaker?.let { am.isSpeakerphoneOn = it }
            previousAudioMode = null
            previousSpeaker = null
        }
    }
}
