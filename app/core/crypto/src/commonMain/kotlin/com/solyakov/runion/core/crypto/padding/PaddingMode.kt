package com.solyakov.runion.core.crypto.padding

import com.solyakov.runion.core.crypto.randomBytes

enum class PaddingMode {
    ZEROS, ANSI_X923, PKCS7, ISO_10126
}

internal fun PaddingMode.pad(data: ByteArray, blockSize: Int): ByteArray {
    val count = blockSize - data.size % blockSize
    val extension = when (this) {
        PaddingMode.ZEROS -> ByteArray(count)
        PaddingMode.ANSI_X923 -> ByteArray(count).also { it[it.lastIndex] = count.toByte() }
        PaddingMode.PKCS7 -> ByteArray(count) { count.toByte() }
        PaddingMode.ISO_10126 -> randomBytes(count).also { it[it.lastIndex] = count.toByte() }
    }
    return data + extension
}

internal fun PaddingMode.unpad(data: ByteArray, blockSize: Int, zeroCount: Int): ByteArray {
    require(data.isNotEmpty() && data.size % blockSize == 0)
    val count = if (this == PaddingMode.ZEROS) zeroCount else data.last().toInt() and 0xff
    require(count in 1..blockSize)
    val start = data.size - count
    when (this) {
        PaddingMode.ZEROS -> require((start until data.size).all { data[it].toInt() == 0 })
        PaddingMode.ANSI_X923 -> require((start until data.lastIndex).all { data[it].toInt() == 0 })
        PaddingMode.PKCS7 -> require((start until data.size).all { data[it] == count.toByte() })
        PaddingMode.ISO_10126 -> Unit
    }
    return data.copyOf(start)
}
