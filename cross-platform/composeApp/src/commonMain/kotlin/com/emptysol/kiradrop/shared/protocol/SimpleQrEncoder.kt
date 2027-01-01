package com.emptysol.kiradrop.shared.protocol

import com.emptysol.kiradrop.shared.model.QrMatrix
import kotlin.experimental.xor
import kotlin.math.abs

/**
 * ISO/IEC 18004 pure-Kotlin Byte-mode QR Code encoder (Versions 1..9, ECC Level L)
 * with multi-block Reed-Solomon interleaving, BCH version & format bits, 8-mask
 * penalty selection, and 4-module quiet zone so iOS and WebAssembly targets
 * produce reliably scannable QR codes across all devices.
 */
object SimpleQrEncoder {
    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val eccPerBlock: Int,
        val blocks: Int,
        val align: IntArray,
    )

    private val SPECS = listOf(
        VersionSpec(1, 21, 19, 7, 1, intArrayOf()),
        VersionSpec(2, 25, 34, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 41, 136, 18, 2, intArrayOf(6, 34)),
        VersionSpec(7, 45, 156, 20, 2, intArrayOf(6, 22, 38)),
        VersionSpec(8, 49, 194, 24, 2, intArrayOf(6, 24, 42)),
        VersionSpec(9, 53, 232, 30, 2, intArrayOf(6, 26, 46)),
    )

    fun encode(text: String, quietZone: Int = 4): QrMatrix? {
        val bytes = text.encodeToByteArray()
        val spec = SPECS.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: return null
        val n = spec.size
        val data = buildDataCodewords(bytes, spec.dataCodewords)
        val all = interleaveBlocks(data, spec)

        val baseModules = BooleanArray(n * n)
        val isFunc = BooleanArray(n * n)

        fun setFn(x: Int, y: Int, black: Boolean) {
            if (x in 0 until n && y in 0 until n) {
                baseModules[y * n + x] = black
                isFunc[y * n + x] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(abs(dx), abs(dy))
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
                        setFn(ax + dx, ay + dy, maxOf(abs(dx), abs(dy)) != 1)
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

        // Version info blocks for v >= 7
        if (spec.version >= 7) {
            val vBits = bchVersionBits(spec.version)
            for (i in 0 until 18) {
                val bit = ((vBits ushr i) and 1) == 1
                val a = i / 3
                val b = (i % 3) + n - 11
                setFn(b, a, bit)
                setFn(a, b, bit)
            }
        }

        // Place raw unmasked data bits in zig-zag order
        val dataBits = BooleanArray(n * n)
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
                        dataBits[y * n + x] = if (bitIdx < totalBits) {
                            (((all[bitIdx ushr 3].toInt() and 0xFF) ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else false
                        bitIdx++
                    }
                }
            }
            up = !up
            right -= 2
        }

        // Evaluate all 8 masks and pick lowest penalty score
        var bestScore = Int.MAX_VALUE
        var bestModules: BooleanArray? = null
        for (mask in 0..7) {
            val cand = baseModules.copyOf()
            for (y in 0 until n) {
                for (x in 0 until n) {
                    val idx = y * n + x
                    if (!isFunc[idx]) {
                        cand[idx] = dataBits[idx] xor maskBit(mask, x, y)
                    }
                }
            }
            applyFormatBits(cand, n, bchFormatBits(0b01, mask)) // ECC Level L = 01
            val score = penaltyScore(cand, n)
            if (score < bestScore) {
                bestScore = score
                bestModules = cand
            }
        }

        val core = bestModules ?: return null
        val qz = quietZone.coerceAtLeast(0)
        if (qz == 0) return QrMatrix(n, core)
        val total = n + qz * 2
        val padded = BooleanArray(total * total)
        for (y in 0 until n) {
            for (x in 0 until n) {
                padded[(y + qz) * total + (x + qz)] = core[y * n + x]
            }
        }
        return QrMatrix(total, padded)
    }

    private fun maskBit(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (x + y) % 2 == 0
        1 -> y % 2 == 0
        2 -> x % 3 == 0
        3 -> (x + y) % 3 == 0
        4 -> ((y / 2) + (x / 3)) % 2 == 0
        5 -> ((y * x) % 2) + ((y * x) % 3) == 0
        6 -> (((y * x) % 2) + ((y * x) % 3)) % 2 == 0
        else -> (((y + x) % 2) + ((y * x) % 3)) % 2 == 0
    }

    private fun bchFormatBits(ecLevelBits: Int, mask: Int): Int {
        val data = (ecLevelBits shl 3) or mask
        var rem = data shl 10
        while (31 - rem.countLeadingZeroBits() >= 10) {
            rem = rem xor (0x537 shl (31 - rem.countLeadingZeroBits() - 10))
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun bchVersionBits(version: Int): Int {
        var rem = version shl 12
        while (31 - rem.countLeadingZeroBits() >= 12) {
            rem = rem xor (0x1F25 shl (31 - rem.countLeadingZeroBits() - 12))
        }
        return (version shl 12) or rem
    }

    private fun applyFormatBits(modules: BooleanArray, n: Int, fmt: Int) {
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
        for (i in 8..14) {
            val v = ((fmt ushr i) and 1) == 1
            if (i >= 9) modules[8 * n + (14 - i)] = v
            modules[(n - 15 + i) * n + 8] = v
        }
    }

    private fun penaltyScore(modules: BooleanArray, n: Int): Int {
        var score = 0
        for (y in 0 until n) {
            var run = 1
            for (x in 1 until n) {
                if (modules[y * n + x] == modules[y * n + x - 1]) run++
                else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (x in 0 until n) {
            var run = 1
            for (y in 1 until n) {
                if (modules[y * n + x] == modules[(y - 1) * n + x]) run++
                else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (y in 0 until n - 1) {
            for (x in 0 until n - 1) {
                val v = modules[y * n + x]
                if (v == modules[y * n + x + 1] && v == modules[(y + 1) * n + x] && v == modules[(y + 1) * n + x + 1]) {
                    score += 3
                }
            }
        }
        var dark = 0
        for (b in modules) if (b) dark++
        val pct = (dark * 100) / (n * n)
        score += (abs(pct - 50) / 5) * 10
        return score
    }

    private fun interleaveBlocks(data: ByteArray, spec: VersionSpec): ByteArray {
        val blockLen = data.size / spec.blocks
        val dataBlocks = Array(spec.blocks) { idx ->
            data.copyOfRange(idx * blockLen, (idx + 1) * blockLen)
        }
        val eccBlocks = Array(spec.blocks) { idx ->
            computeReedSolomon(dataBlocks[idx], spec.eccPerBlock)
        }
        val out = ByteArray(data.size + spec.blocks * spec.eccPerBlock)
        var pos = 0
        for (i in 0 until blockLen) {
            for (b in 0 until spec.blocks) out[pos++] = dataBlocks[b][i]
        }
        for (i in 0 until spec.eccPerBlock) {
            for (b in 0 until spec.blocks) out[pos++] = eccBlocks[b][i]
        }
        return out
    }

    private fun buildDataCodewords(payload: ByteArray, capacity: Int): ByteArray {
        val bits = ArrayList<Int>(capacity * 8)
        fun push(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        push(0b0100, 4) // Byte mode
        push(payload.size, 8) // Valid 8-bit count for Versions 1..9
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
