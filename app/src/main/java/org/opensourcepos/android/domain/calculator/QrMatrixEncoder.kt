package org.opensourcepos.android.domain.calculator

/**
 * Pure Kotlin ISO/IEC 18004 QR Code Matrix Encoder (Byte Mode, ECC Level L, Version 1..16).
 * Zero dependency eksternal; mendukung payload QRIS Indonesia hingga ~530 byte.
 */
data class QrMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

object QrMatrixEncoder {

    // Spec per version (1..16) for ECC Level L:
    // totalCodewords, ecCodewordsPerBlock, numBlocksGroup1, dataCodewordsGroup1, numBlocksGroup2, dataCodewordsGroup2
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int = 0,
        val g2Data: Int = 0
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
        val size: Int get() = 17 + version * 4
    }

    private val SPECS_L = listOf(
        VersionSpec(1, 26, 7, 1, 19),
        VersionSpec(2, 44, 10, 1, 34),
        VersionSpec(3, 70, 15, 1, 55),
        VersionSpec(4, 100, 20, 1, 80),
        VersionSpec(5, 134, 26, 1, 108),
        VersionSpec(6, 172, 18, 2, 68),
        VersionSpec(7, 196, 20, 2, 78),
        VersionSpec(8, 242, 24, 2, 97),
        VersionSpec(9, 292, 30, 2, 116),
        VersionSpec(10, 346, 18, 2, 68, 2, 69),
        VersionSpec(11, 404, 20, 4, 81),
        VersionSpec(12, 466, 24, 2, 92, 2, 93),
        VersionSpec(13, 532, 26, 4, 107),
        VersionSpec(14, 581, 30, 3, 115, 1, 116),
        VersionSpec(15, 655, 22, 5, 87, 1, 88),
        VersionSpec(16, 733, 24, 5, 98, 1, 99)
    )

    private val ALIGNMENT_CENTERS = mapOf(
        1 to intArrayOf(),
        2 to intArrayOf(6, 18),
        3 to intArrayOf(6, 22),
        4 to intArrayOf(6, 26),
        5 to intArrayOf(6, 30),
        6 to intArrayOf(6, 34),
        7 to intArrayOf(6, 22, 38),
        8 to intArrayOf(6, 24, 42),
        9 to intArrayOf(6, 26, 46),
        10 to intArrayOf(6, 28, 50),
        11 to intArrayOf(6, 30, 54),
        12 to intArrayOf(6, 32, 58),
        13 to intArrayOf(6, 34, 62),
        14 to intArrayOf(6, 26, 46, 66),
        15 to intArrayOf(6, 26, 48, 70),
        16 to intArrayOf(6, 26, 50, 74)
    )

    // Precomputed 15-bit format info for ECC Level L (01) with Mask 0..7
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976
    )

    // Precomputed 18-bit version info for Version 7..16
    private val VERSION_INFO = mapOf(
        7 to 0x07C94, 8 to 0x085BC, 9 to 0x09A99, 10 to 0x0A4D3,
        11 to 0x0BBF6, 12 to 0x0C762, 13 to 0x0D847, 14 to 0x0E60D,
        15 to 0x0F928, 16 to 0x10B78
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else GF_EXP[GF_LOG[a] + GF_LOG[b]]

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGeneratorPoly(ecLen)
        val result = IntArray(ecLen)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, ecLen - 1)
            result[ecLen - 1] = 0
            for (i in 0 until ecLen) {
                result[i] = result[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return result
    }

    fun encode(text: String): QrMatrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS_L.firstOrNull { s ->
            val countBits = if (s.version <= 9) 8 else 16
            val neededBits = 4 + countBits + bytes.size * 8
            neededBits <= s.totalDataCodewords * 8
        } ?: throw IllegalArgumentException("Teks QR terlalu panjang (${bytes.size} byte)")

        // 1. Build data bit stream (Byte mode = 0100)
        val bits = ArrayList<Boolean>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add(((value ushr i) and 1) != 0)
        }
        appendBits(0b0100, 4)
        appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
        for (b in bytes) appendBits(b.toInt() and 0xFF, 8)

        val capacityBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, capacityBits - bits.size)
        repeat(terminator) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)

        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < capacityBits) {
            appendBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val dataCodewords = IntArray(spec.totalDataCodewords) { i ->
            var v = 0
            for (b in 0 until 8) {
                if (bits[i * 8 + b]) v = v or (1 shl (7 - b))
            }
            v
        }

        // 2. Split into RS blocks & interleave
        val dataBlocks = mutableListOf<IntArray>()
        val ecBlocks = mutableListOf<IntArray>()
        var offset = 0
        repeat(spec.g1Blocks) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            dataBlocks += blk
            ecBlocks += rsComputeRemainder(blk, spec.ecPerBlock)
        }
        repeat(spec.g2Blocks) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            dataBlocks += blk
            ecBlocks += rsComputeRemainder(blk, spec.ecPerBlock)
        }

        val finalCodewords = ArrayList<Int>(spec.totalCodewords)
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) if (i < blk.size) finalCodewords += blk[i]
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) finalCodewords += ec[i]
        }

        // 3. Place function patterns & data into matrix
        val size = spec.size
        val modules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y * size + x] = dark
                isFunction[y * size + x] = true
            }
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(x, y, dist != 2 && dist != 4)
                }
            }
        }

        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            if (!isFunction[6 * size + i]) setFunc(i, 6, dark)
            if (!isFunction[i * size + 6]) setFunc(6, i, dark)
        }

        // Alignment patterns
        val centers = ALIGNMENT_CENTERS[spec.version].orEmpty()
        for (cy in centers) {
            for (cx in centers) {
                val overlapsFinder =
                    (cx <= 8 && cy <= 8) || (cx >= size - 9 && cy <= 8) || (cx <= 8 && cy >= size - 9)
                if (overlapsFinder) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Dark module & reserve format info
        setFunc(8, size - 8, true)
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8 * size + i] = true
                isFunction[i * size + 8] = true
            }
        }
        for (i in 0 until 8) {
            isFunction[8 * size + (size - 1 - i)] = true
            if (i < 7) isFunction[(size - 1 - i) * size + 8] = true
        }

        // Version info (V7+)
        VERSION_INFO[spec.version]?.let { vInfo ->
            for (i in 0 until 18) {
                val dark = ((vInfo ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(a, b, dark)
                setFunc(b, a, dark)
            }
        }

        // Place data bits in zigzag columns with Mask 0: (x + y) % 2 == 0
        val maskId = 0
        var bitIndex = 0
        val totalBits = finalCodewords.size * 8
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (dx in 0..1) {
                    val x = right - dx
                    if (!isFunction[y * size + x]) {
                        val bit = if (bitIndex < totalBits) {
                            ((finalCodewords[bitIndex / 8] ushr (7 - (bitIndex % 8))) and 1) != 0
                        } else {
                            false
                        }
                        bitIndex++
                        val masked = if ((x + y) % 2 == 0) !bit else bit
                        modules[y * size + x] = masked
                    }
                }
            }
            upward = !upward
            right -= 2
        }

        // Write format info for ECC L + Mask 0
        val fmt = FORMAT_INFO_L[maskId]
        for (i in 0..5) setFunc(8, i, ((fmt ushr i) and 1) != 0)
        setFunc(8, 7, ((fmt ushr 6) and 1) != 0)
        setFunc(8, 8, ((fmt ushr 7) and 1) != 0)
        setFunc(7, 8, ((fmt ushr 8) and 1) != 0)
        for (i in 9..14) setFunc(14 - i, 8, ((fmt ushr i) and 1) != 0)

        for (i in 0..7) setFunc(size - 1 - i, 8, ((fmt ushr i) and 1) != 0)
        for (i in 8..14) setFunc(8, size - 15 + i, ((fmt ushr i) and 1) != 0)

        return QrMatrix(size, modules)
    }
}
