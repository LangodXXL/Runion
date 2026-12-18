package com.solyakov.runion.core.crypto.cipher

interface SymmetricCipher {

    val blockSize: Int

    fun encrypt(block: ByteArray): ByteArray

    fun decrypt(block: ByteArray): ByteArray
}
