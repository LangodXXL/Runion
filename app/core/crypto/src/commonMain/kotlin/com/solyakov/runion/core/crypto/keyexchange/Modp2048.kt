package com.solyakov.runion.core.crypto.keyexchange

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// RFC 3526, group 14. Words are stored least significant first.
internal object Modp2048 {
    private const val words = 64
    private const val mask = 0xffffffffL
    private val prime = (
        "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74" +
        "020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F1437" +
        "4FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED" +
        "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF05" +
        "98DA48361C55D39A69163FA8FD24CF5F83655D23DCA3AD961C62F356208552BB" +
        "9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B" +
        "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF695581718" +
        "3995497CEA956AE515D2261898FA051015728E5A8AACAA68FFFFFFFFFFFFFFFF"
    ).hexToByteArray()
    private val modulus = decode(prime)
    private val one = LongArray(words).apply { this[0] = 1 }
    private val rSquared = one.copyOf().apply {
        repeat(words * 64) {
            var carry = 0L
            for (i in indices) {
                val value = 2 * this[i] + carry
                this[i] = value and mask
                carry = value ushr 32
            }
            reduce(this, carry)
        }
    }

    val generator get() = ByteArray(prime.size).apply { this[lastIndex] = 2 }
    val subgroupOrder get() = ByteArray(prime.size) { i ->
        val high = if (i == 0) 0 else prime[i - 1].toInt() shl 7
        (high or ((prime[i].toInt() and 0xff) ushr 1)).toByte()
    }

    fun validRange(value: ByteArray): Boolean {
        if (value.size != prime.size) return false
        if (value.dropLast(1).all { it.toInt() == 0 }) return (value.last().toInt() and 0xff) >= 2
        for (i in value.indices) {
            val limit = (prime[i].toInt() and 0xff) - if (i == prime.lastIndex) 1 else 0
            val byte = value[i].toInt() and 0xff
            if (byte != limit) return byte < limit
        }
        return false
    }

    suspend fun modPow(base: ByteArray, exponent: ByteArray): ByteArray {
        val factor = multiply(decode(base), rSquared)
        var result = multiply(one, rSquared)
        for (byte in exponent) {
            currentCoroutineContext().ensureActive()
            for (bit in 7 downTo 0) {
                val square = multiply(result, result)
                val product = multiply(square, factor)
                val select = -((byte.toLong() ushr bit) and 1L)
                for (i in result.indices) {
                    result[i] = (square[i] and select.inv()) or (product[i] and select)
                }
            }
        }
        result = multiply(result, one)
        return ByteArray(prime.size) { i ->
            val offset = prime.lastIndex - i
            (result[offset / 4] ushr (8 * (offset % 4))).toByte()
        }
    }

    private fun decode(bytes: ByteArray): LongArray {
        require(bytes.size == prime.size)
        val result = LongArray(words)
        for (i in bytes.indices) {
            val byte = bytes[bytes.lastIndex - i].toLong() and 0xff
            result[i / 4] = result[i / 4] or (byte shl (8 * (i % 4)))
        }
        return result
    }

    // Montgomery product. Since p ends in 0xffffffff, -p^-1 mod 2^32 is 1.
    private fun multiply(a: LongArray, b: LongArray): LongArray {
        val result = LongArray(words)
        var high = 0L
        for (word in a) {
            var carry = 0L
            for (j in result.indices) {
                val sum = result[j] + word * b[j] + carry
                result[j] = sum and mask
                carry = sum ushr 32
            }
            high += carry
            val factor = result[0]
            carry = factor
            for (j in 1 until words) {
                val sum = result[j] + factor * modulus[j] + carry
                result[j - 1] = sum and mask
                carry = sum ushr 32
            }
            high += carry
            result[words - 1] = high and mask
            high = high ushr 32
        }
        reduce(result, high)
        return result
    }

    private fun reduce(value: LongArray, high: Long) {
        var borrow = 0L
        for (i in value.indices) {
            val difference = value[i] - modulus[i] + borrow
            value[i] = difference and mask
            borrow = difference shr 32
        }
        val restore = high + borrow
        var carry = 0L
        for (i in value.indices) {
            val sum = value[i] + (modulus[i] and restore) + carry
            value[i] = sum and mask
            carry = sum ushr 32
        }
    }
}
