package com.solyakov.runion.core.crypto.keyexchange

import com.solyakov.runion.core.crypto.randomBytes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DiffieHellman(private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {

    class PrivateSession internal constructor(
        internal val secret: ByteArray,
        val publicKey: ByteArray
    )

    suspend fun createSession(): PrivateSession = withContext(dispatcher) {
        var secret: ByteArray
        do {
            secret = randomBytes(32)
        } while (secret.dropLast(1).all { it.toInt() == 0 } && (secret.last().toInt() and 0xff) < 2)
        PrivateSession(secret, Modp2048.modPow(Modp2048.generator, secret))
    }

    suspend fun deriveKey(
        session: PrivateSession,
        remotePublic: ByteArray,
        context: ByteArray,
        keySize: Int
    ): ByteArray = withContext(dispatcher) {
        require(keySize == 16 || keySize == 24 || keySize == 32)
        val peer = remotePublic.copyOf()
        require(Modp2048.validRange(peer)) { "Invalid DH public value" }
        val check = Modp2048.modPow(peer, Modp2048.subgroupOrder)
        require(check.last().toInt() == 1 && check.dropLast(1).all { it.toInt() == 0 }) {
            "Public value is not in the expected DH subgroup"
        }
        val shared = Modp2048.modPow(peer, session.secret)
        try {
            HkdfSha256.derive(shared, context, keySize)
        } finally {
            shared.fill(0)
        }
    }
}
