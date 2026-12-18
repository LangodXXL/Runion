package com.solyakov.runion.core.crypto.mode

import com.solyakov.runion.core.crypto.randomBytes

enum class CipherMode {
    ECB, CBC, PCBC, CFB, OFB, CTR, RANDOM_DELTA;

    fun generateIv(blockSize: Int): ByteArray? {
        return if (this == ECB) null else randomBytes(blockSize)
    }
}
