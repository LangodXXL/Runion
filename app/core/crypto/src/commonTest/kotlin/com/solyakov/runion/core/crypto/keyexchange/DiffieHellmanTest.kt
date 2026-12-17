package com.solyakov.runion.core.crypto.keyexchange

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class DiffieHellmanTest {

    @Test
    fun exchange() = runBlocking {
        val dh = DiffieHellman()
        val alice = dh.createSession()
        val bob = dh.createSession()
        val context = "Runion".encodeToByteArray()
        assertFalse(alice.publicKey.contentEquals(bob.publicKey))
        for (size in listOf(16, 24, 32)) {
            val first = dh.deriveKey(alice, bob.publicKey, context, size)
            val second = dh.deriveKey(bob, alice.publicKey, context, size)
            assertContentEquals(first, second)
            kotlin.test.assertEquals(size, first.size)
        }
    }

    @Test
    fun invalidPeer() = runBlocking {
        val dh = DiffieHellman()
        val session = dh.createSession()
        val invalid = listOf(
            ByteArray(255),
            ByteArray(256),
            ByteArray(256).apply { this[lastIndex] = 1 },
            ByteArray(256) { -1 },
            ByteArray(256).apply { this[lastIndex] = 11 }
        )
        for (key in invalid) {
            assertFailsWith<IllegalArgumentException> {
                dh.deriveKey(session, key, byteArrayOf(), 16)
            }
        }
    }

    @Test
    fun hkdfRfc5869CaseThree() {
        val key = HkdfSha256.derive(ByteArray(22) { 0x0b }, byteArrayOf(), 32)
        assertContentEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d".hexToByteArray(),
            key
        )
    }
}
