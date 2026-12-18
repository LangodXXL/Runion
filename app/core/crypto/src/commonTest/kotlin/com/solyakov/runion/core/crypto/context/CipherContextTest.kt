package com.solyakov.runion.core.crypto.context

import com.solyakov.runion.core.crypto.cipher.Magenta
import com.solyakov.runion.core.crypto.cipher.Serpent
import com.solyakov.runion.core.crypto.mode.CipherMode
import com.solyakov.runion.core.crypto.padding.PaddingMode
import com.solyakov.runion.core.crypto.padding.pad
import com.solyakov.runion.core.crypto.padding.unpad
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CipherContextTest {

    private val key = ByteArray(32) { it.toByte() }
    private val iv = ByteArray(16) { -1 }
    private val cipher = Serpent(key)

    @Test
    fun modesAndPadding() = runBlocking {
        for (mode in CipherMode.entries) {
            val vector = mode.generateIv(16)
            val delta = if (mode == CipherMode.RANDOM_DELTA) CipherContext.generateDelta(16) else null
            for (padding in PaddingMode.entries) {
                for (algorithm in listOf(cipher, Magenta(key))) {
                    val sender = CipherContext(padding, mode, algorithm, vector, delta)
                    val receiver = CipherContext(padding, mode, algorithm, vector, delta)
                    for (size in listOf(0, 1, 8, 15, 16, 17, 31, 32, 113)) {
                        val input = ByteArray(size) { if (it < size - 3) it.toByte() else 0 }
                        val encrypted = sender.encrypt(input)
                        assertEquals((size / 16 + 1) * 16, encrypted.size)
                        val originalSize = if (padding == PaddingMode.ZEROS) size.toLong() else null
                        assertContentEquals(input, receiver.decrypt(encrypted, originalSize))
                    }
                }
            }
        }
    }

    @Test
    fun counterCarryAndDelta() = runBlocking {
        val delta = ByteArray(16).apply { this[lastIndex] = 3 }
        val context = CipherContext(PaddingMode.PKCS7, CipherMode.RANDOM_DELTA, cipher, iv, delta)
        val result = context.encrypt(ByteArray(48))
        assertContentEquals(cipher.encrypt(iv), result.copyOfRange(0, 16))
        assertContentEquals(cipher.encrypt(ByteArray(16).apply { this[15] = 2 }), result.copyOfRange(16, 32))
        assertContentEquals(cipher.encrypt(ByteArray(16).apply { this[15] = 5 }), result.copyOfRange(32, 48))
    }

    @Test
    fun paddingBytes() {
        val data = byteArrayOf(1, 2, 0)
        assertContentEquals(data + ByteArray(13), PaddingMode.ZEROS.pad(data, 16))
        assertContentEquals(data + ByteArray(12) + 13.toByte(), PaddingMode.ANSI_X923.pad(data, 16))
        assertContentEquals(data + ByteArray(13) { 13 }, PaddingMode.PKCS7.pad(data, 16))
        assertEquals(13, PaddingMode.ISO_10126.pad(data, 16).last().toInt())
        for (mode in PaddingMode.entries) {
            assertFailsWith<IllegalArgumentException> { mode.unpad(ByteArray(16), 16, 0) }
        }
        val malformed = ByteArray(16).apply { this[14] = 1; this[15] = 2 }
        for (mode in listOf(PaddingMode.PKCS7, PaddingMode.ANSI_X923, PaddingMode.ZEROS)) {
            assertFailsWith<IllegalArgumentException> { mode.unpad(malformed, 16, 2) }
        }
    }

    @Test
    fun invalidParameters() = runBlocking {
        assertFailsWith<IllegalArgumentException> {
            CipherContext(PaddingMode.PKCS7, CipherMode.CBC, cipher, ByteArray(8))
        }
        assertFailsWith<IllegalArgumentException> {
            CipherContext(PaddingMode.PKCS7, CipherMode.RANDOM_DELTA, cipher, iv, ByteArray(16))
        }
        val context = CipherContext(PaddingMode.ZEROS, CipherMode.CTR, cipher, iv)
        for (size in listOf(0, 15, 17, 32)) {
            assertFailsWith<IllegalArgumentException> { context.decrypt(ByteArray(size), 0) }
        }
        assertFailsWith<IllegalArgumentException> { context.decrypt(ByteArray(16)) }
        assertFailsWith<IllegalArgumentException> { context.encrypt(123, { _, _, _ -> -1 }, {}) }
        Unit
    }

    @Test
    fun chunkBoundariesAndProgress() = runBlocking {
        for (mode in CipherMode.entries) {
            val delta = if (mode == CipherMode.RANDOM_DELTA) CipherContext.generateDelta(16) else null
            val context = CipherContext(PaddingMode.PKCS7, mode, cipher, mode.generateIv(16), delta)
            val data = ByteArray(65536) { (it * 31).toByte() }
            val progress = mutableListOf<Long>()
            val encrypted = context.encrypt(data) { done, total ->
                assertEquals(65552L, total)
                progress.add(done)
            }
            assertEquals(listOf(0L, 65536L, 65552L), progress)
            val decrypted = mutableListOf<Long>()
            val result = context.decrypt(encrypted) { done, _ -> decrypted.add(done) }
            assertEquals(progress, decrypted)
            assertContentEquals(data, result)
        }
    }

    @Test
    fun cancellationStopsFurtherOutput() = runBlocking {
        val context = CipherContext(PaddingMode.PKCS7, CipherMode.CTR, cipher, iv)
        var writes = 0
        val job = launch {
            context.encrypt(1L shl 33, { _, _, count -> minOf(127, count) }, { writes++ }) { done, _ ->
                if (done > 0) cancel()
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, writes)
    }
}
