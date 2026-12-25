package com.example.core.network

import com.example.core.model.PeerDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class SpeedTestResult(
    val peerAlias: String,
    val peerIp: String,
    val latencyMs: Int,
    val uploadBytesPerSec: Long,
    val downloadBytesPerSec: Long,
    val testedBytes: Long,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Runs a real LAN HTTP throughput and RTT latency benchmark against a kiraDrop peer's
 * `/api/kira/speedtest` endpoint using zero extra dependencies.
 */
object SpeedTestClient {

    private const val TEST_PAYLOAD_BYTES = 4 * 1024 * 1024 // 4 MB
    private const val CHUNK_BYTES = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 12_000

    suspend fun runBenchmark(
        peer: PeerDevice,
        onStage: (String) -> Unit = {},
    ): Result<SpeedTestResult> = withContext(Dispatchers.IO) {
        runCatching {
            onStage("Measuring latency…")
            val rttSamples = (1..3).mapNotNull { runCatching { measureRtt(peer.ip, peer.port) }.getOrNull() }
            val avgRtt = if (rttSamples.isNotEmpty()) rttSamples.average().toInt().coerceAtLeast(1)
            else error("Could not reach ${peer.alias} on port ${peer.port}")

            onStage("Testing upload speed…")
            val uploadBps = measureUpload(peer.ip, peer.port, TEST_PAYLOAD_BYTES)

            onStage("Testing download speed…")
            val downloadBps = measureDownload(peer.ip, peer.port, TEST_PAYLOAD_BYTES)

            SpeedTestResult(
                peerAlias = peer.alias,
                peerIp = peer.ip,
                latencyMs = avgRtt,
                uploadBytesPerSec = uploadBps,
                downloadBytesPerSec = downloadBps,
                testedBytes = TEST_PAYLOAD_BYTES.toLong(),
            )
        }
    }

    private fun measureRtt(host: String, port: Int): Int {
        val start = System.nanoTime()
        Socket().use { sock ->
            sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            sock.soTimeout = READ_TIMEOUT_MS
            val out = sock.getOutputStream()
            out.write("GET /api/localsend/v2/info HTTP/1.1\r\nHost: $host:$port\r\nConnection: close\r\n\r\n".toByteArray(Charsets.UTF_8))
            out.flush()
            sock.getInputStream().read()
        }
        return ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
    }

    private fun measureUpload(host: String, port: Int, sizeBytes: Int): Long {
        val buf = ByteArray(CHUNK_BYTES)
        val start = System.nanoTime()
        var sent = 0L
        Socket().use { sock ->
            sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            sock.soTimeout = READ_TIMEOUT_MS
            val out = BufferedOutputStream(sock.getOutputStream(), CHUNK_BYTES)
            val header = "POST /api/kira/speedtest HTTP/1.1\r\nHost: $host:$port\r\nContent-Type: application/octet-stream\r\nContent-Length: $sizeBytes\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(Charsets.UTF_8))
            while (sent < sizeBytes) {
                val n = minOf(CHUNK_BYTES.toLong(), sizeBytes - sent).toInt()
                out.write(buf, 0, n)
                sent += n
            }
            out.flush()
            // Wait for first byte of HTTP response so socket buffers flush through peer
            sock.getInputStream().read()
        }
        val elapsedSec = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.01)
        return (sent / elapsedSec).toLong()
    }

    private fun measureDownload(host: String, port: Int, sizeBytes: Int): Long {
        val buf = ByteArray(CHUNK_BYTES)
        val start = System.nanoTime()
        var bodyBytes = 0L
        Socket().use { sock ->
            sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            sock.soTimeout = READ_TIMEOUT_MS
            val out = sock.getOutputStream()
            val req = "GET /api/kira/speedtest?bytes=$sizeBytes HTTP/1.1\r\nHost: $host:$port\r\nConnection: close\r\n\r\n"
            out.write(req.toByteArray(Charsets.UTF_8))
            out.flush()

            val input = BufferedInputStream(sock.getInputStream(), CHUNK_BYTES)
            // Skip HTTP response headers until blank line (\r\n\r\n)
            var matched = 0
            while (matched < 4) {
                val b = input.read()
                if (b == -1) break
                matched = when {
                    matched == 0 && b == '\r'.code -> 1
                    matched == 1 && b == '\n'.code -> 2
                    matched == 2 && b == '\r'.code -> 3
                    matched == 3 && b == '\n'.code -> 4
                    b == '\r'.code -> 1
                    else -> 0
                }
            }
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                bodyBytes += read
            }
        }
        val elapsedSec = ((System.nanoTime() - start) / 1_000_000_000.0).coerceAtLeast(0.01)
        return (bodyBytes / elapsedSec).toLong()
    }
}
