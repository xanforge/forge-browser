package com.xanforge.forgebrowser.core

/**
 * Minimal local QR encoder (byte mode, error-correction level M,
 * versions 1–10, mask 0) for Chrome-style "share via QR code".
 * No external service and no third-party library: the matrix is
 * computed on-device. Capacity at v10-M is 213 bytes, plenty for URLs.
 * Returns a square matrix, true = dark module (no quiet zone).
 */
object QrCode {
    // version -> (total codewords, EC codewords per block, block count)
    private val TABLE = mapOf(
        1 to Triple(26, 10, 1), 2 to Triple(44, 16, 1), 3 to Triple(70, 26, 1),
        4 to Triple(100, 18, 2), 5 to Triple(134, 24, 2), 6 to Triple(172, 16, 4),
        7 to Triple(196, 18, 4), 8 to Triple(242, 22, 4), 9 to Triple(292, 22, 5),
        10 to Triple(346, 26, 5),
    )
    private val ALIGN = mapOf(
        2 to listOf(6, 18), 3 to listOf(6, 22), 4 to listOf(6, 26),
        5 to listOf(6, 30), 6 to listOf(6, 34), 7 to listOf(6, 22, 38),
        8 to listOf(6, 24, 42), 9 to listOf(6, 26, 46), 10 to listOf(6, 28, 50),
    )
    private val REMAINDER_BITS = mapOf(
        1 to 0, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7, 7 to 0, 8 to 0, 9 to 0, 10 to 0,
    )
    // Format information, EC level M, mask 0.
    private const val FORMAT_M_MASK0 = 0b101010000010010
    private val VERSION_INFO = mapOf(
        7 to 0b000111110010010100, 8 to 0b001000010110111100,
        9 to 0b001001101010011001, 10 to 0b001010010011010011,
    )

    fun maxBytes(): Int = dataCapacity(10) - 2

    private fun dataCapacity(version: Int): Int {
        val (total, ecPerBlock, blocks) = TABLE.getValue(version)
        return total - ecPerBlock * blocks
    }

    /** Encode [text] (UTF-8). Null if it exceeds v10-M capacity. */
    fun encode(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val version = (1..10).firstOrNull { v ->
            val headerBits = 4 + if (v <= 9) 8 else 16
            headerBits + bytes.size * 8 <= dataCapacity(v) * 8
        } ?: return null
        val data = buildDataCodewords(bytes, version)
        val finalBits = interleaveWithEc(data, version)
        return drawMatrix(finalBits, version)
    }

    private fun buildDataCodewords(bytes: ByteArray, version: Int): IntArray {
        val capacity = dataCapacity(version)
        val bits = mutableListOf<Boolean>()
        fun push(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits += ((value shr i) and 1) == 1
        }
        push(0b0100, 4) // byte mode
        push(bytes.size, if (version <= 9) 8 else 16)
        bytes.forEach { push(it.toInt() and 0xFF, 8) }
        val terminator = minOf(4, capacity * 8 - bits.size)
        repeat(terminator) { bits += false }
        while (bits.size % 8 != 0) bits += false
        val pads = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < capacity * 8) {
            push(pads[padIdx % 2], 8); padIdx++
        }
        return IntArray(capacity) { i ->
            var v = 0
            for (j in 0 until 8) if (bits[i * 8 + j]) v = v or (1 shl (7 - j))
            v
        }
    }

    private fun interleaveWithEc(data: IntArray, version: Int): List<Boolean> {
        val (_, ecPerBlock, blocks) = TABLE.getValue(version)
        val shortLen = data.size / blocks
        val longCount = data.size % blocks
        val shortCount = blocks - longCount
        val dataBlocks = mutableListOf<IntArray>()
        var offset = 0
        for (b in 0 until blocks) {
            val len = if (b < shortCount) shortLen else shortLen + 1
            dataBlocks += data.copyOfRange(offset, offset + len)
            offset += len
        }
        val ecBlocks = dataBlocks.map { reedSolomon(it, ecPerBlock) }
        val bits = mutableListOf<Boolean>()
        fun pushByte(v: Int) {
            for (i in 7 downTo 0) bits += ((v shr i) and 1) == 1
        }
        val maxLen = dataBlocks.maxOf { it.size }
        for (i in 0 until maxLen) {
            for (block in dataBlocks) if (i < block.size) pushByte(block[i])
        }
        for (i in 0 until ecPerBlock) {
            for (block in ecBlocks) pushByte(block[i])
        }
        repeat(REMAINDER_BITS.getValue(version)) { bits += false }
        return bits
    }

    // GF(256) with primitive polynomial x^8+x^4+x^3+x^2+1 (0x11D).
    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x; LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    private fun reedSolomon(data: IntArray, ecCount: Int): IntArray {
        // Generator polynomial ∏(x − α^i), i = 0..ecCount-1.
        var gen = intArrayOf(1)
        for (i in 0 until ecCount) {
            val next = IntArray(gen.size + 1)
            for (j in gen.indices) {
                next[j] = next[j] xor gfMul(gen[j], EXP[i])
                next[j + 1] = next[j + 1] xor gen[j]
            }
            gen = next
        }
        // gen is in ascending powers; divide data·x^ecCount by it.
        val rem = IntArray(ecCount)
        for (byte in data) {
            val factor = byte xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) {
                    // coefficient of x^(ecCount-1-j) is gen[ecCount-1-j]
                    rem[j] = rem[j] xor gfMul(gen[ecCount - 1 - j], factor)
                }
            }
        }
        return rem
    }

    private fun drawMatrix(bits: List<Boolean>, version: Int): Array<BooleanArray> {
        val size = 17 + version * 4
        val m = Array(size) { BooleanArray(size) }
        val reserved = Array(size) { BooleanArray(size) }
        fun set(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                m[y][x] = dark; reserved[y][x] = true
            }
        }
        fun finder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                set(cx + dx, cy + dy, dist != 2 && dist != 4)
            }
        }
        finder(3, 3); finder(size - 4, 3); finder(3, size - 4)
        // Timing patterns.
        for (i in 0 until size) {
            if (!reserved[6][i]) set(i, 6, i % 2 == 0)
            if (!reserved[i][6]) set(6, i, i % 2 == 0)
        }
        // Alignment patterns.
        val centers = ALIGN[version].orEmpty()
        for (cy in centers) for (cx in centers) {
            val nearFinder = (cx <= 8 && cy <= 8) ||
                (cx >= size - 9 && cy <= 8) || (cx <= 8 && cy >= size - 9)
            if (nearFinder) continue
            for (dy in -2..2) for (dx in -2..2) {
                set(cx + dx, cy + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
            }
        }
        // Reserve format-info areas (+ dark module).
        for (i in 0..8) {
            if (i != 6) { reserved[8][i] = true; reserved[i][8] = true }
        }
        for (i in 0 until 8) {
            reserved[8][size - 1 - i] = true
            reserved[size - 1 - i][8] = true
        }
        set(8, size - 8, true) // dark module
        // Version info areas.
        if (version >= 7) {
            for (i in 0 until 6) for (j in 0 until 3) {
                reserved[i][size - 11 + j] = true
                reserved[size - 11 + j][i] = true
            }
        }
        // Place data bits in the standard zig-zag, mask 0: (x+y) even.
        var bitIdx = 0
        var upward = true
        var x = size - 1
        while (x > 0) {
            if (x == 6) x--
            val ys = if (upward) (size - 1 downTo 0) else (0 until size)
            for (y in ys) {
                for (dx in 0..1) {
                    val xx = x - dx
                    if (!reserved[y][xx]) {
                        var dark = bits.getOrElse(bitIdx) { false }
                        bitIdx++
                        if ((xx + y) % 2 == 0) dark = !dark
                        m[y][xx] = dark
                    }
                }
            }
            upward = !upward
            x -= 2
        }
        // Format information (both copies).
        val fmt = FORMAT_M_MASK0
        fun fmtBit(i: Int) = ((fmt shr i) and 1) == 1
        for (i in 0..5) m[i][8] = fmtBit(i)
        m[7][8] = fmtBit(6); m[8][8] = fmtBit(7); m[8][7] = fmtBit(8)
        for (i in 9..14) m[8][14 - i] = fmtBit(i)
        for (i in 0..7) m[8][size - 1 - i] = fmtBit(i)
        for (i in 8..14) m[size - 15 + i][8] = fmtBit(i)
        m[size - 8][8] = true
        // Version information.
        if (version >= 7) {
            val info = VERSION_INFO.getValue(version)
            for (i in 0 until 18) {
                val dark = ((info shr i) and 1) == 1
                m[i / 3][size - 11 + i % 3] = dark
                m[size - 11 + i % 3][i / 3] = dark
            }
        }
        return m
    }
}
