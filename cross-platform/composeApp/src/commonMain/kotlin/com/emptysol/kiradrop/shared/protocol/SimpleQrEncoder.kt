package com.emptysol.kiradrop.shared.protocol

import com.emptysol.kiradrop.shared.model.QrMatrix
import kotlin.experimental.xor

/**
 * Compact pure-Kotlin Byte-mode QR Code encoder (Versions 1..9, ECC Level L)
 * so iOS and WebAssembly targets render sharp native QR codes in Compose Canvas
 * with zero platform pointer/JS dependencies.
 */
object SimpleQrEncoder {
    private data class VersionSpec(val version: Int, val size: Int, val totalCodewords: Int, val dataCodewords: Int, val eccPerBlock: Int, val align: IntArray)

    private val SPECS = listOf(
        VersionSpec(1, 21, 26, 19, 7, intArrayOf()),
        VersionSpec(2, 25, 44, 34, 10, intArrayOf(6, 18)),
        VersionSpec(3, 29, 70, 55, 15, intArrayOf(6, 22)),
        VersionSpec(4, 33, 100, 80, 20, intArrayOf(6, 26)),
        VersionSpec(5, 37, 134, 108, 26, intArrayOf(6, 30)),
    )

    fun encode(text: String): QrMatrix? {
        val bytes = text.encodeToByteArray()
        val spec = SPECS.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: return null
        val n = spec.size
        val data = buildDataCodewords(bytes, spec.dataCodewords)
        val ecc = computeReedSolomon(data, spec.eccPerBlock)
        val all = data + ecc

        val modules = BooleanArray(n * n)
        val isFunc = BooleanArray(n * n)

        fun setFn(x: Int, y: Int, black: Boolean) {
            if (x in 0 until n && y in 0 until n) {
                modules[y * n + x] = black
                isFunc[y * n + x] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until n && y in 0 until n) {
                        setFn(x, y, dist != 2 && dist != 4)
                    }
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(n - 4, 3)
        drawFinder(3, n - 4)

        // Timing patterns
        for (i in 0 until n) {
            val bit = i % 2 == 0
            if (!isFunc[6 * n + i]) setFn(i, 6, bit)
            if (!isFunc[i * n + 6]) setFn(6, i, bit)
        }

        // Alignment patterns
        for (ax in spec.align) {
            for (ay in spec.align) {
                if ((ax == 6 && ay == 6) || (ax == 6 && ay == n - 7) || (ax == n - 7 && ay == 6)) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        setFn(ax + dx, ay + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
                    }
                }
            }
        }

        // Reserve format info + dark module
        for (i in 0..8) {
            if (!isFunc[8 * n + i]) setFn(i, 8, false)
            if (!isFunc[i * n + 8]) setFn(8, i, false)
        }
        for (i in 0..7) {
            setFn(n - 1 - i, 8, false)
            if (i < 7) setFn(8, n - 1 - i, false)
        }
        setFn(8, n - 8, true)

        // Place data bits in zig-zag
        var bitIdx = 0
        val totalBits = all.size * 8
        var up = true
        var right = n - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until n) {
                val y = if (up) n - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunc[y * n + x]) {
                        val b = if (bitIdx < totalBits) {
                            ((all[bitIdx ushr 3].toInt() and 0xFF) ushr (7 - (bitIdx and 7))) and 1 == 1
                        } else false
                        // Mask 0: (x + y) % 2 == 0
                        modules[y * n + x] = b xor ((x + y) % 2 == 0)
                        bitIdx++
                    }
                }
            }
            up = !up
            right -= 2
        }

        // Format info for ECC L (01) + Mask 0 (000) -> 01000 = 0x08 -> BCH -> 0x77C4 -> XOR 0x5412 -> 0x23D6?
        // Standard precomputed 15-bit format bits for ECC-L + Mask 0: 111011111000100 (0x77C4)
        val fmt = 0b111011111000100
        for (i in 0..5) {
            val v = ((fmt ushr i) and 1) == 1
            modules[i * n + 8] = v
            modules[8 * n + (n - 1 - i)] = v
        }
        modules[7 * n + 8] = ((fmt ushr 6) and 1) == 1
        modules[8 * n + 8] = ((fmt ushr 7) and 1) == 1
        modules[8 * n + 7] = ((fmt ushr 8) and 1) == 1
        modules[8 * n + (n - 7)] = ((fmt ushr 6) and 1) == 1
        modules[8 * n + (n - 8)] = ((fmt ushr 7) and 1) == 1
        for (i in 9..14) {
            val v = ((fmt ushr i) and 1) == 1
            modules[8 * n + (14 - i)] = v
            modules[(n - 15 + i) * n + 8] = v
        }

        return QrMatrix(n, modules)
    }

    private fun buildDataCodewords(payload: ByteArray, capacity: Int): ByteArray {
        val bits = ArrayList<Int>(capacity * 8)
        fun push(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        push(0b0100, 4) // Byte mode
        push(payload.size, 8)
        for (b in payload) push(b.toInt() and 0xFF, 8)
        repeat(minOf(4, capacity * 8 - bits.size)) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)
        val out = ByteArray(capacity)
        for (i in 0 until minOf(capacity, bits.size / 8)) {
            var v = 0
            for (j in 0..7) v = (v shl 1) or bits[i * 8 + j]
            out[i] = v.toByte()
        }
        var padIdx = bits.size / 8
        var alt = true
        while (padIdx < capacity) {
            out[padIdx++] = (if (alt) 0xEC else 0x11).toByte()
            alt = !alt
        }
        return out
    }

    private fun computeReedSolomon(data: ByteArray, eccLen: Int): ByteArray {
        val gen = IntArray(eccLen)
        gen[eccLen - 1] = 1
        var root = 1
        for (i in 0 until eccLen) {
            for (j in gen.indices) {
                gen[j] = gfMul(gen[j], root)
                if (j + 1 < gen.size) gen[j] = gen[j] xor gen[j + 1]
            }
            root = gfMul(root, 0x02)
        }
        val res = ByteArray(eccLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor (res[0].toInt() and 0xFF)
            for (i in 0 until eccLen - 1) res[i] = res[i + 1]
            res[eccLen - 1] = 0
            for (i in 0 until eccLen) {
                res[i] = res[i] xor gfMul(gen[i], factor).toByte()
            }
        }
        return res
    }

    private fun gfMul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z and 0xFF
    }
}
