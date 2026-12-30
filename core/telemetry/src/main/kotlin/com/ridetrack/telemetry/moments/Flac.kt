package com.ridetrack.telemetry.moments

import kotlin.math.min

/**
 * Lossless sound: 16-bit PCM to FLAC (the mics exactly as recorded, about half the size of a WAV).
 * Fixed predictors (orders 0–4) with partitioned Rice codes, and for two channels the best of
 * left/right, left/side, side/right and mid/side, each block on its own. Plain and fast enough to
 * run beside the recording. [header] first, then [frame] per block of up to [BLOCK] frames; the
 * total length goes into the header at the end ([header] again, written over the first). Pure.
 */
class FlacEncoder(val rate: Int, val channels: Int) {
    init { require(channels in 1..2 && rate in 1..655_350) }

    private var frameNumber = 0L

    /** "fLaC" and STREAMINFO for [totalFrames] frames (0 = not known yet). Always [HEADER_BYTES] long. */
    fun header(totalFrames: Long): ByteArray {
        val w = Bits()
        for (c in "fLaC") w.put(c.code.toLong(), 8)
        w.put(1, 1); w.put(0, 7); w.put(34, 24) // last metadata block: STREAMINFO, 34 bytes
        w.put(BLOCK.toLong(), 16); w.put(BLOCK.toLong(), 16)
        w.put(0, 24); w.put(0, 24) // frame sizes not known
        w.put(rate.toLong(), 20); w.put((channels - 1).toLong(), 3); w.put(15, 5)
        w.put(totalFrames and 0xF_FFFF_FFFFL, 36)
        repeat(16) { w.put(0, 8) } // no MD5
        return w.bytes()
    }

    /** One block: [pcm] interleaved ([channels] per frame), [frames] ≤ [BLOCK] frames of it. */
    fun frame(pcm: ShortArray, frames: Int): ByteArray {
        require(frames in 1..BLOCK)
        val chans = Array(channels) { c -> IntArray(frames) { pcm[it * channels + c].toInt() } }
        val w = Bits()
        // The header, with the best channel layout chosen first.
        var assign = 0
        val sub: List<Sub>
        if (channels == 1) {
            assign = 0
            sub = listOf(Sub(chans[0], 16))
        } else {
            val l = chans[0]; val r = chans[1]
            val sl = Sub(l, 16); val sr = Sub(r, 16)
            val ss = Sub(IntArray(frames) { l[it] - r[it] }, 17)
            val sm = Sub(IntArray(frames) { (l[it] + r[it]) shr 1 }, 16)
            val cl = sl.bits; val cr = sr.bits; val cs = ss.bits; val cm = sm.bits
            val best = minOf(cl + cr, cl + cs, cs + cr, cm + cs)
            sub = when (best) {
                cl + cr -> { assign = 1; listOf(sl, sr) }
                cl + cs -> { assign = 8; listOf(sl, ss) }
                cs + cr -> { assign = 9; listOf(ss, sr) }
                else -> { assign = 10; listOf(sm, ss) }
            }
        }
        w.put(0x3FFE, 14); w.put(0, 1); w.put(0, 1) // sync, fixed block size
        val sizeCode = if (frames == BLOCK) 12 else 7
        w.put(sizeCode.toLong(), 4)
        w.put(rateCode().toLong(), 4)
        w.put(assign.toLong(), 4)
        w.put(4, 3); w.put(0, 1) // 16 bits per sample
        utf8(w, frameNumber++)
        if (sizeCode == 7) w.put((frames - 1).toLong(), 16)
        w.put(crc8(w.bytes()).toLong(), 8)
        for (x in sub) subframe(w, x)
        w.align()
        val head = w.bytes()
        val crc = crc16(head)
        return head + byteArrayOf((crc shr 8).toByte(), crc.toByte())
    }

    private fun rateCode() = when (rate) {
        48_000 -> 10; 44_100 -> 9; 32_000 -> 8; 24_000 -> 7; 22_050 -> 6; 16_000 -> 5; 96_000 -> 11; 88_200 -> 1
        else -> 0 // from STREAMINFO
    }

    /** One channel's samples, [bps] bits each, and its cheapest subframe worked out once. */
    private inner class Sub(val x: IntArray, val bps: Int) {
        val bits: Long
        val choice: IntArray
        init { val b = best(x, bps); bits = b.first; choice = b.second }
    }

    /** (bits, order: -1 verbatim, partition order, Rice parameters) of the cheapest subframe. */
    private fun best(x: IntArray, bps: Int): Pair<Long, IntArray> {
        val n = x.size
        var bestBits = 8L + n.toLong() * bps // verbatim
        var choice = intArrayOf(-1)
        for (order in 0..min(4, n - 1)) {
            val res = residual(x, order)
            val (bits, params) = rice(res, order, n)
            val total = 8L + order.toLong() * bps + 6 + bits
            if (total < bestBits) { bestBits = total; choice = intArrayOf(order) + params }
        }
        return bestBits to choice
    }

    private fun residual(x: IntArray, order: Int): IntArray {
        val n = x.size
        val r = IntArray(n - order)
        for (i in order until n) {
            r[i - order] = when (order) {
                0 -> x[i]
                1 -> x[i] - x[i - 1]
                2 -> x[i] - 2 * x[i - 1] + x[i - 2]
                3 -> x[i] - 3 * x[i - 1] + 3 * x[i - 2] - x[i - 3]
                else -> x[i] - 4 * x[i - 1] + 6 * x[i - 2] - 4 * x[i - 3] + x[i - 4]
            }
        }
        return r
    }

    /** (bits, [partition order, k per partition…]) of the cheapest partitioning of [res] (method 0, 4-bit k). */
    private fun rice(res: IntArray, order: Int, n: Int): Pair<Long, IntArray> {
        // The finest partitioning allowed, its sums, then each coarser one from pairs of them.
        var top = 0
        while (top < 8 && n % (2 shl top) == 0 && n / (2 shl top) > order) top++
        var parts = 1 shl top
        var sums = LongArray(parts)
        var lens = IntArray(parts)
        run {
            val size = n / parts
            var start = 0
            for (q in 0 until parts) {
                val len = if (q == 0) size - order else size
                var sum = 0L
                for (i in start until start + len) sum += zig(res[i])
                sums[q] = sum; lens[q] = len
                start += len
            }
        }
        var bestBits = Long.MAX_VALUE
        var bestParams = intArrayOf(0, 0)
        var p = top
        while (true) {
            var bits = 6L
            val ks = IntArray(parts)
            for (q in 0 until parts) {
                val (k, b) = kFor(sums[q], lens[q])
                ks[q] = k
                bits += 4 + b
            }
            if (bits < bestBits) { bestBits = bits; bestParams = intArrayOf(p) + ks }
            if (p == 0) break
            parts /= 2
            sums = LongArray(parts) { sums[2 * it] + sums[2 * it + 1] }
            lens = IntArray(parts) { lens[2 * it] + lens[2 * it + 1] }
            p--
        }
        return bestBits to bestParams
    }

    /** The best Rice parameter for [len] values summing to [sum] (zigzagged), and the bits they'd take. */
    private fun kFor(sum: Long, len: Int): Pair<Int, Long> {
        if (len == 0) return 0 to 0L
        var bestK = 0
        var bestB = Long.MAX_VALUE
        // Bits ≈ len·(k+1) + sum >> k; the minimum is near log2(sum/len).
        val guess = (63 - java.lang.Long.numberOfLeadingZeros(maxOf(1L, sum / len))).coerceIn(0, 14)
        for (k in maxOf(0, guess - 1)..min(14, guess + 1)) {
            val b = len.toLong() * (k + 1) + (sum shr k)
            if (b < bestB) { bestB = b; bestK = k }
        }
        return bestK to bestB
    }

    private fun subframe(w: Bits, sub: Sub) {
        val x = sub.x
        val bps = sub.bps
        val choice = sub.choice
        val order = choice[0]
        w.put(0, 1)
        if (order < 0) {
            w.put(1, 6); w.put(0, 1)
            for (v in x) w.putSigned(v, bps)
            return
        }
        w.put((8 or order).toLong(), 6); w.put(0, 1)
        for (i in 0 until order) w.putSigned(x[i], bps)
        val res = residual(x, order)
        val p = choice[1]
        w.put(0, 2); w.put(p.toLong(), 4)
        val parts = 1 shl p
        val size = x.size / parts
        var start = 0
        for (q in 0 until parts) {
            val len = if (q == 0) size - order else size
            val k = choice[2 + q]
            w.put(k.toLong(), 4)
            for (i in start until start + len) {
                val u = zig(res[i])
                w.unary(u shr k)
                if (k > 0) w.put(u and ((1L shl k) - 1), k)
            }
            start += len
        }
    }

    private fun utf8(w: Bits, v: Long) {
        when {
            v < 0x80 -> w.put(v, 8)
            v < 0x800 -> { w.put(0xC0 or (v shr 6).toInt(), 8); w.put(0x80 or (v and 0x3F).toInt(), 8) }
            v < 0x10000 -> { w.put(0xE0 or (v shr 12).toInt(), 8); cont(w, v, 2) }
            v < 0x200000 -> { w.put(0xF0 or (v shr 18).toInt(), 8); cont(w, v, 3) }
            v < 0x4000000 -> { w.put(0xF8 or (v shr 24).toInt(), 8); cont(w, v, 4) }
            else -> { w.put(0xFC or (v shr 30).toInt(), 8); cont(w, v, 5) }
        }
    }

    private fun cont(w: Bits, v: Long, n: Int) {
        for (i in n - 1 downTo 0) w.put(0x80 or ((v shr (6 * i)) and 0x3F).toInt(), 8)
    }

    private fun Bits.put(v: Int, n: Int) = put(v.toLong(), n)

    /** A growing bit string, most significant bit first. */
    private class Bits {
        private var buf = ByteArray(16_384)
        private var len = 0
        private var acc = 0L
        private var accBits = 0

        fun put(v: Long, n: Int) {
            if (n > 32) { put(v ushr 32, n - 32); put(v and 0xFFFF_FFFFL, 32); return }
            if (n == 0) return
            acc = (acc shl n) or (v and ((1L shl n) - 1))
            accBits += n
            while (accBits >= 8) {
                accBits -= 8
                if (len == buf.size) buf = buf.copyOf(buf.size * 2)
                buf[len++] = (acc ushr accBits).toByte()
            }
            acc = acc and ((1L shl accBits) - 1)
        }

        fun putSigned(v: Int, n: Int) = put(v.toLong() and ((1L shl n) - 1), n)

        fun unary(q: Long) {
            var z = q
            while (z >= 32) { put(0, 32); z -= 32 }
            put(1, z.toInt() + 1)
        }

        fun align() { if (accBits > 0) put(0, 8 - accBits) }

        fun bytes(): ByteArray {
            val b = buf.copyOf(len + if (accBits > 0) 1 else 0)
            if (accBits > 0) b[len] = (acc shl (8 - accBits)).toByte()
            return b
        }
    }

    companion object {
        /** Frames per block. */
        const val BLOCK = 4096
        const val HEADER_BYTES = 42

        private fun zig(v: Int): Long = if (v >= 0) 2L * v else -2L * v - 1

        fun crc8(b: ByteArray): Int {
            var c = 0
            for (x in b) {
                c = c xor (x.toInt() and 0xFF)
                repeat(8) { c = if (c and 0x80 != 0) ((c shl 1) xor 0x07) and 0xFF else (c shl 1) and 0xFF }
            }
            return c
        }

        fun crc16(b: ByteArray): Int {
            var c = 0
            for (x in b) {
                c = c xor ((x.toInt() and 0xFF) shl 8)
                repeat(8) { c = if (c and 0x8000 != 0) ((c shl 1) xor 0x8005) and 0xFFFF else (c shl 1) and 0xFFFF }
            }
            return c
        }
    }
}
