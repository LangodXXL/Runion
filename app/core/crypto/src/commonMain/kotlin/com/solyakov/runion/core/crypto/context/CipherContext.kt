package com.solyakov.runion.core.crypto.context

import com.solyakov.runion.core.crypto.cipher.SymmetricCipher
import com.solyakov.runion.core.crypto.mode.BlockModes
import com.solyakov.runion.core.crypto.mode.CipherMode
import com.solyakov.runion.core.crypto.padding.PaddingMode
import com.solyakov.runion.core.crypto.padding.pad
import com.solyakov.runion.core.crypto.padding.unpad
import com.solyakov.runion.core.crypto.randomBytes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class CipherContext(
    private val paddingMode: PaddingMode,
    private val cipherMode: CipherMode,
    private val cipher: SymmetricCipher,
    iv: ByteArray? = null,
    delta: ByteArray? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val blockSize = cipher.blockSize
    private val iv = iv?.copyOf()
    private val delta = delta?.copyOf()

    init {
        require(blockSize in 1..255)
        require(if (cipherMode == CipherMode.ECB) iv == null else iv?.size == blockSize)
        if (cipherMode == CipherMode.RANDOM_DELTA) {
            require(delta != null && delta.size == blockSize && delta.last().toInt() and 1 == 1)
        } else {
            require(delta == null)
        }
    }

    suspend fun encrypt(data: ByteArray, onProgress: (Long, Long) -> Unit = { _, _ -> }): ByteArray {
        return transform(data, true, null, onProgress)
    }

    suspend fun decrypt(
        data: ByteArray,
        originalSize: Long? = null,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): ByteArray = transform(data, false, originalSize, onProgress)

    private suspend fun transform(
        data: ByteArray,
        encrypt: Boolean,
        originalSize: Long?,
        onProgress: (Long, Long) -> Unit
    ): ByteArray = withContext(dispatcher) {
        val size = data.size.toLong()
        val capacity = if (encrypt) paddedSize(size) else size
        require(capacity <= Int.MAX_VALUE)
        val output = ByteArray(capacity.toInt())
        var source = 0
        var target = 0
        process(size, encrypt, originalSize, { buffer, offset, count ->
            data.copyInto(buffer, offset, source, source + count)
            source += count
            count
        }, { bytes ->
            bytes.copyInto(output, target)
            target += bytes.size
        }, onProgress)
        if (encrypt) output else output.copyOf(target)
    }

    suspend fun encrypt(
        size: Long,
        read: suspend (ByteArray, Int, Int) -> Int,
        write: suspend (ByteArray) -> Unit,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) = process(size, true, null, read, write, onProgress)

    suspend fun decrypt(
        size: Long,
        read: suspend (ByteArray, Int, Int) -> Int,
        write: suspend (ByteArray) -> Unit,
        originalSize: Long? = null,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) = process(size, false, originalSize, read, write, onProgress)

    private suspend fun process(
        size: Long,
        encrypt: Boolean,
        originalSize: Long?,
        read: suspend (ByteArray, Int, Int) -> Int,
        write: suspend (ByteArray) -> Unit,
        onProgress: (Long, Long) -> Unit
    ) = withContext(dispatcher) {
        val total = if (encrypt) paddedSize(size) else size
        require(total > 0 && total % blockSize == 0L)
        if (!encrypt && paddingMode == PaddingMode.ZEROS) requireNotNull(originalSize)
        if (originalSize != null) require(paddedSize(originalSize) == total)

        val modes = BlockModes(cipher, cipherMode, encrypt, iv, delta)
        val chunkSize = blockSize * 4096L
        var processed = 0L
        onProgress(0, total)
        while (processed < total) {
            ensureActive()
            val length = minOf(total - processed, chunkSize)
            val last = processed + length == total
            val input = ByteArray(minOf(size - processed, length).toInt())
            var offset = 0
            while (offset < input.size) {
                ensureActive()
                val count = read(input, offset, input.size - offset)
                require(count in 1..input.size - offset) { "Invalid read count or truncated input" }
                offset += count
            }
            val padded = if (encrypt && last) paddingMode.pad(input, blockSize) else input
            val result = modes.transform(padded)
            val output = if (!encrypt && last) {
                val count = originalSize?.let { (total - it).toInt() } ?: 0
                paddingMode.unpad(result, blockSize, count).also {
                    require(originalSize == null || processed + it.size == originalSize)
                }
            } else {
                result
            }
            ensureActive()
            if (output.isNotEmpty()) write(output)
            ensureActive()
            processed += length
            onProgress(processed, total)
        }
    }

    private fun paddedSize(size: Long): Long {
        require(size in 0..Long.MAX_VALUE - blockSize)
        return size + (blockSize - size % blockSize)
    }

    companion object {
        fun generateDelta(blockSize: Int): ByteArray {
            require(blockSize in 1..255)
            return randomBytes(blockSize).apply {
                this[lastIndex] = (last().toInt() or 1).toByte()
            }
        }
    }
}
