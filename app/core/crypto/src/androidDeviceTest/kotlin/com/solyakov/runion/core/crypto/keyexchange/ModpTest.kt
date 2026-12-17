package com.solyakov.runion.core.crypto.keyexchange

import java.math.BigInteger
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ModpTest {

    @Test
    fun compareWithBigInteger() = runBlocking {
        val prime = BigInteger(1, Modp2048.subgroupOrder).shiftLeft(1) + BigInteger.ONE
        val base = ByteArray(256) { (it * 17 + 3).toByte() }
        val exponent = ByteArray(32) { (255 - it).toByte() }
        val expected = BigInteger(1, base).modPow(BigInteger(1, exponent), prime)
        assertEquals(expected, BigInteger(1, Modp2048.modPow(base, exponent)))
    }
}
