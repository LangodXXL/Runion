package com.solyakov.runion.core.crypto.cipher

class Serpent(key: ByteArray) : SymmetricCipher {

    override val blockSize = 16

    private val roundKeys: Array<IntArray>

    init {
        require(key.size == 16 || key.size == 24 || key.size == 32)
        val padded = key.copyOf(32)
        if (key.size < padded.size) padded[key.size] = 1

        val words = IntArray(140)
        for (i in 0 until 8) words[i] = padded.readWord(i)
        for (i in 0 until 132) {
            words[i + 8] = (words[i] xor words[i + 3] xor words[i + 5] xor words[i + 7] xor
                0x9e3779b9.toInt() xor i).rotateLeft(11)
        }

        roundKeys = Array(33) { i ->
            val start = 8 + 4 * i
            val subkey = words.copyOfRange(start, start + 4)
            substitute(subkey, boxes[(3 - i) and 7])
            subkey
        }
    }

    override fun encrypt(block: ByteArray): ByteArray {
        val state = readBlock(block)
        for (i in 0 until 32) {
            mixKey(state, roundKeys[i])
            substitute(state, boxes[i % 8])
            if (i < 31) transform(state)
        }
        mixKey(state, roundKeys[32])
        return state.toBlock()
    }

    override fun decrypt(block: ByteArray): ByteArray {
        val state = readBlock(block)
        mixKey(state, roundKeys[32])
        for (i in 31 downTo 0) {
            if (i < 31) inverseTransform(state)
            substitute(state, inverseBoxes[i % 8])
            mixKey(state, roundKeys[i])
        }
        return state.toBlock()
    }

    private fun mixKey(state: IntArray, key: IntArray) {
        for (i in state.indices) state[i] = state[i] xor key[i]
    }

    private fun substitute(state: IntArray, box: IntArray) {
        var a = 0
        var b = 0
        var c = 0
        var d = 0
        for (i in box.indices) {
            var mask = -1
            for (j in state.indices) {
                val word = if (i and (1 shl j) == 0) state[j].inv() else state[j]
                mask = mask and word
            }
            val value = box[i]
            if (value and 1 != 0) a = a or mask
            if (value and 2 != 0) b = b or mask
            if (value and 4 != 0) c = c or mask
            if (value and 8 != 0) d = d or mask
        }
        state[0] = a
        state[1] = b
        state[2] = c
        state[3] = d
    }

    private fun transform(x: IntArray) {
        x[0] = x[0].rotateLeft(13)
        x[2] = x[2].rotateLeft(3)
        x[1] = (x[1] xor x[0] xor x[2]).rotateLeft(1)
        x[3] = (x[3] xor x[2] xor (x[0] shl 3)).rotateLeft(7)
        x[0] = (x[0] xor x[1] xor x[3]).rotateLeft(5)
        x[2] = (x[2] xor x[3] xor (x[1] shl 7)).rotateLeft(22)
    }

    private fun inverseTransform(x: IntArray) {
        x[2] = x[2].rotateRight(22) xor x[3] xor (x[1] shl 7)
        x[0] = x[0].rotateRight(5) xor x[1] xor x[3]
        x[3] = x[3].rotateRight(7) xor x[2] xor (x[0] shl 3)
        x[1] = x[1].rotateRight(1) xor x[0] xor x[2]
        x[2] = x[2].rotateRight(3)
        x[0] = x[0].rotateRight(13)
    }

    private fun readBlock(block: ByteArray): IntArray {
        require(block.size == blockSize)
        return IntArray(4) { block.readWord(it) }
    }

    private fun ByteArray.readWord(index: Int): Int {
        val offset = index * 4
        return (this[offset].toInt() and 0xff) or
            ((this[offset + 1].toInt() and 0xff) shl 8) or
            ((this[offset + 2].toInt() and 0xff) shl 16) or
            (this[offset + 3].toInt() shl 24)
    }

    private fun IntArray.toBlock() = ByteArray(blockSize) { i ->
        (this[i / 4] ushr (8 * (i % 4))).toByte()
    }

    private companion object {
        val boxes = arrayOf(
            intArrayOf(3, 8, 15, 1, 10, 6, 5, 11, 14, 13, 4, 2, 7, 0, 9, 12),
            intArrayOf(15, 12, 2, 7, 9, 0, 5, 10, 1, 11, 14, 8, 6, 13, 3, 4),
            intArrayOf(8, 6, 7, 9, 3, 12, 10, 15, 13, 1, 14, 4, 0, 11, 5, 2),
            intArrayOf(0, 15, 11, 8, 12, 9, 6, 3, 13, 1, 2, 4, 10, 7, 5, 14),
            intArrayOf(1, 15, 8, 3, 12, 0, 11, 6, 2, 5, 4, 10, 9, 14, 7, 13),
            intArrayOf(15, 5, 2, 11, 4, 10, 9, 12, 0, 3, 14, 8, 13, 6, 7, 1),
            intArrayOf(7, 2, 12, 5, 8, 4, 6, 11, 14, 9, 1, 15, 13, 3, 10, 0),
            intArrayOf(1, 13, 15, 0, 14, 8, 2, 11, 7, 4, 12, 10, 9, 3, 5, 6)
        )

        val inverseBoxes = boxes.map { box -> IntArray(16) { box.indexOf(it) } }
    }
}
