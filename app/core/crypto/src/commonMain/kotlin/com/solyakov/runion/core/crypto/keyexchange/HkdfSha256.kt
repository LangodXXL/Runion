package com.solyakov.runion.core.crypto.keyexchange

private object Sha256 {
    private val constants = longArrayOf(
        0x428a2f98L, 0x71374491L, 0xb5c0fbcfL, 0xe9b5dba5L, 0x3956c25bL, 0x59f111f1L,
        0x923f82a4L, 0xab1c5ed5L, 0xd807aa98L, 0x12835b01L, 0x243185beL, 0x550c7dc3L,
        0x72be5d74L, 0x80deb1feL, 0x9bdc06a7L, 0xc19bf174L, 0xe49b69c1L, 0xefbe4786L,
        0x0fc19dc6L, 0x240ca1ccL, 0x2de92c6fL, 0x4a7484aaL, 0x5cb0a9dcL, 0x76f988daL,
        0x983e5152L, 0xa831c66dL, 0xb00327c8L, 0xbf597fc7L, 0xc6e00bf3L, 0xd5a79147L,
        0x06ca6351L, 0x14292967L, 0x27b70a85L, 0x2e1b2138L, 0x4d2c6dfcL, 0x53380d13L,
        0x650a7354L, 0x766a0abbL, 0x81c2c92eL, 0x92722c85L, 0xa2bfe8a1L, 0xa81a664bL,
        0xc24b8b70L, 0xc76c51a3L, 0xd192e819L, 0xd6990624L, 0xf40e3585L, 0x106aa070L,
        0x19a4c116L, 0x1e376c08L, 0x2748774cL, 0x34b0bcb5L, 0x391c0cb3L, 0x4ed8aa4aL,
        0x5b9cca4fL, 0x682e6ff3L, 0x748f82eeL, 0x78a5636fL, 0x84c87814L, 0x8cc70208L,
        0x90befffaL, 0xa4506cebL, 0xbef9a3f7L, 0xc67178f2L
    ).map(Long::toInt).toIntArray()

    private fun rotateRight(value: Int, shift: Int): Int =
        (value ushr shift) or (value shl (32 - shift))

    fun digest(data: ByteArray): ByteArray {
        val paddedSize = ((data.size.toLong() + 9 + 63) / 64 * 64).toInt()
        require(paddedSize >= data.size)
        val padded = ByteArray(paddedSize)
        data.copyInto(padded)
        padded[data.size] = 0x80.toByte()
        val bitLength = data.size.toLong() * 8
        for (i in 0..7) padded[paddedSize - 1 - i] = (bitLength ushr (8 * i)).toByte()

        val h = intArrayOf(
            0x6a09e667, 0xbb67ae85L.toInt(), 0x3c6ef372, 0xa54ff53aL.toInt(),
            0x510e527f, 0x9b05688cL.toInt(), 0x1f83d9ab, 0x5be0cd19
        )
        val words = IntArray(64)
        for (start in padded.indices step 64) {
            for (i in 0..15) {
                val offset = start + i * 4
                words[i] = ((padded[offset].toInt() and 0xFF) shl 24) or
                    ((padded[offset + 1].toInt() and 0xFF) shl 16) or
                    ((padded[offset + 2].toInt() and 0xFF) shl 8) or
                    (padded[offset + 3].toInt() and 0xFF)
            }
            for (i in 16..63) {
                val x = words[i - 15]
                val y = words[i - 2]
                val s0 = rotateRight(x, 7) xor rotateRight(x, 18) xor (x ushr 3)
                val s1 = rotateRight(y, 17) xor rotateRight(y, 19) xor (y ushr 10)
                words[i] = words[i - 16] + s0 + words[i - 7] + s1
            }
            var a = h[0]
            var b = h[1]
            var c = h[2]
            var d = h[3]
            var e = h[4]
            var f = h[5]
            var g = h[6]
            var current = h[7]
            for (i in 0..63) {
                val s1 = rotateRight(e, 6) xor rotateRight(e, 11) xor rotateRight(e, 25)
                val choose = (e and f) xor (e.inv() and g)
                val temp1 = current + s1 + choose + constants[i] + words[i]
                val s0 = rotateRight(a, 2) xor rotateRight(a, 13) xor rotateRight(a, 22)
                val majority = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + majority
                current = g
                g = f
                f = e
                e = d + temp1
                d = c
                c = b
                b = a
                a = temp1 + temp2
            }
            h[0] += a
            h[1] += b
            h[2] += c
            h[3] += d
            h[4] += e
            h[5] += f
            h[6] += g
            h[7] += current
        }
        return ByteArray(32) { index ->
            (h[index / 4] ushr (24 - (index % 4) * 8)).toByte()
        }
    }
}

internal object HkdfSha256 {
    internal fun hmac(key: ByteArray, value: ByteArray): ByteArray {
        val normalized = if (key.size > 64) Sha256.digest(key) else key
        val padded = normalized.copyOf(64)
        val outer = ByteArray(64) { (padded[it].toInt() xor 0x5C).toByte() }
        val inner = ByteArray(64) { (padded[it].toInt() xor 0x36).toByte() }
        return Sha256.digest(outer + Sha256.digest(inner + value))
    }

    fun derive(sharedSecret: ByteArray, context: ByteArray, length: Int): ByteArray {
        require(length in 1..32)
        val prk = hmac(ByteArray(32), sharedSecret)
        return hmac(prk, context + 1.toByte()).copyOf(length)
    }
}

fun authenticateBytes(key: ByteArray, bytes: ByteArray): ByteArray = HkdfSha256.hmac(key, bytes)
