package com.solyakov.runion.core.crypto.context

import androidx.test.platform.app.InstrumentationRegistry
import com.solyakov.runion.core.crypto.cipher.Serpent
import com.solyakov.runion.core.crypto.mode.CipherMode
import com.solyakov.runion.core.crypto.padding.PaddingMode
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class FileCipherTest {

    @Test
    fun largeBinaryFile() = runBlocking {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val directory = java.nio.file.Files.createTempDirectory(cache.toPath(), "crypto").toFile()
        try {
            val source = File(directory, "source")
            val encrypted = File(directory, "encrypted")
            val restored = File(directory, "restored")
            val chunk = ByteArray(65536) { (it * 17).toByte() }
            source.outputStream().use { output ->
                repeat(256) {
                    chunk[0] = it.toByte()
                    output.write(chunk)
                }
                output.write(ByteArray(17))
            }
            val cipher = Serpent(ByteArray(32))
            val mode = CipherMode.CTR
            val context = CipherContext(PaddingMode.ZEROS, mode, cipher, mode.generateIv(16))
            source.inputStream().use { input ->
                encrypted.outputStream().use { output ->
                    context.encrypt(source.length(), input::read, output::write)
                }
            }
            encrypted.inputStream().use { input ->
                restored.outputStream().use { output ->
                    context.decrypt(encrypted.length(), input::read, output::write, source.length())
                }
            }
            assertEquals(source.length(), restored.length())
            assertContentEquals(source.digest(), restored.digest())
        } finally {
            directory.deleteRecursively()
        }
        Unit
    }

    private fun File.digest(): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        forEachBlock { bytes, size -> digest.update(bytes, 0, size) }
        return digest.digest()
    }
}
