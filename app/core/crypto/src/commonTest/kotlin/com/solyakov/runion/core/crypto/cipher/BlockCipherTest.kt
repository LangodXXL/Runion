package com.solyakov.runion.core.crypto.cipher

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class BlockCipherTest {

    @Test
    fun magentaAesSubmission() {
        checkVector(Magenta(firstBit(16)), "d923ff2b95212ca5581693f71137aafa")
        checkVector(Magenta(firstBit(24)), "588ebee01ddf366998f50d3ff58beaec")
        checkVector(Magenta(firstBit(32)), "9a199e39c2df1f1c17cea243f8e5147e")
        checkVector(
            Magenta(ByteArray(16) { (255 - it).toByte() }),
            "0909105491f0ef3d363eae828a504e2b",
            ByteArray(16) { it.toByte() }
        )
    }

    @Test
    fun serpentNessieSetOne() {
        checkVector(Serpent(firstBit(16)), "264e5481eff42a4606abda06c0bfda3d")
        checkVector(Serpent(firstBit(24)), "9e274ead9b737bb21efcfca548602689")
        checkVector(Serpent(firstBit(32)), "a223aa1288463c0e2be38ebd825616c0")
    }

    @Test
    fun invalidLengths() {
        for (size in listOf(0, 15, 17, 25, 33)) {
            assertFailsWith<IllegalArgumentException> { Magenta(ByteArray(size)) }
            assertFailsWith<IllegalArgumentException> { Serpent(ByteArray(size)) }
            for (cipher in listOf(Magenta(firstBit(16)), Serpent(firstBit(16)))) {
                assertFailsWith<IllegalArgumentException> { cipher.encrypt(ByteArray(size)) }
                assertFailsWith<IllegalArgumentException> { cipher.decrypt(ByteArray(size)) }
            }
        }
    }

    private fun firstBit(size: Int) = ByteArray(size).apply { this[0] = 0x80.toByte() }

    private fun checkVector(cipher: SymmetricCipher, expected: String, plain: ByteArray = ByteArray(16)) {
        val encrypted = expected.hexToByteArray()
        assertContentEquals(encrypted, cipher.encrypt(plain))
        assertContentEquals(plain, cipher.decrypt(encrypted))
    }
}
