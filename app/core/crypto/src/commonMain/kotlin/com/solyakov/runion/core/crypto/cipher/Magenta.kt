package com.solyakov.runion.core.crypto.cipher

class Magenta(key: ByteArray) : SymmetricCipher {

    override val blockSize = 16

    private val roundKeys = when (key.size) {
        16 -> listOf(0, 0, 1, 1, 0, 0)
        24 -> listOf(0, 1, 2, 2, 1, 0)
        32 -> listOf(0, 1, 2, 3, 3, 2, 1, 0)
        else -> throw IllegalArgumentException("Invalid MAGENTA key length")
    }.map { key.copyOfRange(it * 8, it * 8 + 8) }

    override fun encrypt(block: ByteArray): ByteArray = process(block, false)

    override fun decrypt(block: ByteArray): ByteArray = process(block, true)

    private fun process(block: ByteArray, decrypt: Boolean): ByteArray {
        require(block.size == blockSize)
        val halfSize = blockSize / 2
        var left = block.copyOfRange(0, halfSize)
        var right = block.copyOfRange(halfSize, blockSize)
        if (decrypt) left = right.also { right = left }

        val input = IntArray(blockSize)
        val state = IntArray(blockSize)
        val temp = IntArray(blockSize)
        for (roundKey in roundKeys) {
            for (i in right.indices) {
                input[i] = right[i].toInt() and 0xff
                input[i + halfSize] = roundKey[i].toInt() and 0xff
            }
            input.copyInto(state)
            repeat(3) { round ->
                if (round > 0) {
                    for (i in right.indices) {
                        temp[i] = input[i] xor state[2 * i]
                        temp[i + halfSize] = input[i + halfSize] xor state[2 * i + 1]
                    }
                    temp.copyInto(state)
                }
                repeat(2) {
                    permute(state, temp)
                    permute(temp, state)
                }
            }
            for (i in left.indices) {
                left[i] = (left[i].toInt() xor state[2 * i]).toByte()
            }
            val oldRight = right
            right = left
            left = oldRight
        }
        return if (decrypt) right + left else left + right
    }

    private fun permute(input: IntArray, output: IntArray) {
        for (i in 0 until 8) {
            val x = input[i]
            val y = input[i + 8]
            output[2 * i] = f[x xor f[y]]
            output[2 * i + 1] = f[y xor f[x]]
        }
    }

    private companion object {
        val f = IntArray(256).apply {
            var value = 1
            for (i in 0 until 255) {
                this[i] = value
                val highBit = value and 0x80
                value = (value shl 1) and 0xff
                if (highBit != 0) value = value xor 0x65
            }
        }
    }
}
