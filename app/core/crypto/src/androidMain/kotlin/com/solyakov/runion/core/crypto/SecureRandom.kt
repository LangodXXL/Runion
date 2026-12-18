package com.solyakov.runion.core.crypto

import java.security.SecureRandom

private val random = SecureRandom()

internal actual fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)
