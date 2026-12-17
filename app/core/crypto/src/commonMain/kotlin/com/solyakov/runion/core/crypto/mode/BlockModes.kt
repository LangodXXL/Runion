package com.solyakov.runion.core.crypto.mode

import com.solyakov.runion.core.crypto.cipher.SymmetricCipher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class BlockModes(
    private val cipher: SymmetricCipher,
    private val mode: CipherMode,
    private val encrypt: Boolean,
    iv: ByteArray?,
    delta: ByteArray?
) {
    private val size = cipher.blockSize
    private var previous = iv?.copyOf() ?: ByteArray(size)
    private val step = delta ?: ByteArray(size).apply { this[lastIndex] = 1 }
    private val parallel = when (mode) {
        CipherMode.ECB, CipherMode.CTR, CipherMode.RANDOM_DELTA -> true
        CipherMode.CBC, CipherMode.PCBC, CipherMode.CFB -> !encrypt
        CipherMode.OFB -> false
    }

    suspend fun transform(input: ByteArray): ByteArray = coroutineScope {
        val output = ByteArray(input.size)
        val blocks = input.size / size
        val workers = if (parallel) minOf(4, blocks) else 1
        val counterMode = mode == CipherMode.CTR || mode == CipherMode.RANDOM_DELTA

        suspend fun process(start: Int, end: Int) {
            var feedback = when {
                counterMode -> previous.copyOf().also { addCounter(it, start) }
                start > 0 -> input.copyOfRange((start - 1) * size, start * size)
                else -> previous
            }
            for (index in start until end) {
                currentCoroutineContext().ensureActive()
                val offset = index * size
                val block = input.copyOfRange(offset, offset + size)
                val result = when (mode) {
                    CipherMode.ECB -> if (encrypt) cipher.encrypt(block) else cipher.decrypt(block)
                    CipherMode.CBC -> if (encrypt) {
                        cipher.encrypt(xorBlocks(block, feedback)).also { feedback = it }
                    } else {
                        xorBlocks(cipher.decrypt(block), feedback).also { feedback = block }
                    }
                    CipherMode.PCBC -> if (encrypt) {
                        val encrypted = cipher.encrypt(xorBlocks(block, feedback))
                        feedback = xorBlocks(block, encrypted)
                        encrypted
                    } else {
                        cipher.decrypt(block)
                    }
                    CipherMode.CFB -> {
                        val transformed = xorBlocks(block, cipher.encrypt(feedback))
                        feedback = if (encrypt) transformed else block
                        transformed
                    }
                    CipherMode.OFB -> {
                        feedback = cipher.encrypt(feedback)
                        xorBlocks(block, feedback)
                    }
                    CipherMode.CTR, CipherMode.RANDOM_DELTA -> {
                        val stream = cipher.encrypt(feedback)
                        addCounter(feedback, 1)
                        xorBlocks(block, stream)
                    }
                }
                result.copyInto(output, offset)
            }
            if (!parallel) previous = feedback
        }

        if (workers == 1) {
            process(0, blocks)
        } else {
            coroutineScope {
                repeat(workers) { i ->
                    launch { process(i * blocks / workers, (i + 1) * blocks / workers) }
                }
            }
        }

        when {
            counterMode -> addCounter(previous, blocks)
            !encrypt && mode == CipherMode.PCBC -> {
                for (offset in input.indices step size) {
                    ensureActive()
                    for (i in previous.indices) {
                        val plain = output[offset + i].toInt() xor previous[i].toInt()
                        output[offset + i] = plain.toByte()
                        previous[i] = (input[offset + i].toInt() xor plain).toByte()
                    }
                }
            }
            !encrypt && (mode == CipherMode.CBC || mode == CipherMode.CFB) ->
                previous = input.copyOfRange(input.size - size, input.size)
        }
        output
    }

    private fun addCounter(counter: ByteArray, blocks: Int) {
        var carry = 0
        for (i in counter.indices.reversed()) {
            val sum = (counter[i].toInt() and 0xff) + (step[i].toInt() and 0xff) * blocks + carry
            counter[i] = sum.toByte()
            carry = sum ushr 8
        }
    }

    private fun xorBlocks(first: ByteArray, second: ByteArray): ByteArray {
        require(first.size == second.size)

        return ByteArray(first.size) { index ->
            (first[index].toInt() xor second[index].toInt()).toByte()
        }
    }
}
