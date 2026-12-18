package com.solyakov.runion.core.network

import com.solyakov.runion.core.crypto.cipher.Magenta
import com.solyakov.runion.core.crypto.cipher.Serpent
import com.solyakov.runion.core.crypto.context.CipherContext
import com.solyakov.runion.core.crypto.keyexchange.DiffieHellman
import com.solyakov.runion.core.crypto.keyexchange.authenticateBytes
import com.solyakov.runion.core.crypto.mode.CipherMode
import com.solyakov.runion.core.crypto.padding.PaddingMode
import com.solyakov.runion.protocol.chat.*
import io.ktor.websocket.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Serializable
internal data class Fragment(val id: String, val index: Int, val count: Int, val name: String, val bytes: ByteArray)

class RoomConnection internal constructor(
    private val room: Room,
    private val owner: Long,
    private val socket: WebSocketSession,
    private val history: History,
    private val dh: DiffieHellman,
    private val session: DiffieHellman.PrivateSession
) {
    private val peer = if (owner == room.creatorId) room.contactId else room.creatorId
    private val peerReady = MutableStateFlow(false)
    val ready = peerReady.asStateFlow()
    private val receiving = MutableStateFlow<Float?>(null)
    val receiveProgress = receiving.asStateFlow()
    private val publication = Channel<Unit>(1)
    private val sendLock = Mutex()
    private val mode = CipherMode.valueOf(room.options.mode.name)

    private data class Keys(val encryption: ByteArray, val authentication: ByteArray)
    private val keys = MutableStateFlow<Keys?>(null)

    internal suspend fun receive() {
        socket.send(Frame.Text(Base64.encode(session.publicKey)))
        var lastPeerKey: String? = null
        var pending: ByteArray? = null
        for (frame in socket.incoming) {
            when (frame) {
                is Frame.Text -> {
                    val text = frame.readText()
                    if (text == "published") {
                        publication.trySend(Unit)
                        continue
                    }
                    val state = Json.decodeFromString<RoomState>(text)
                    if (state.closed) return
                    val key = state.publicKeys[peer]
                    if (key != null && key != lastPeerKey) {
                        val context = "Runion/${room.id}/${room.options}"
                        keys.value = key.let {
                            val publicKey = Base64.decode(it)
                            Keys(
                                dh.deriveKey(session, publicKey, "$context/encryption".encodeToByteArray(), 32),
                                dh.deriveKey(session, publicKey, "$context/authentication".encodeToByteArray(), 32)
                            )
                        }
                        lastPeerKey = key
                    }
                    peerReady.value = key != null
                    if (keys.value != null) {
                        pending?.let { accept(it) }
                        pending = null
                    }
                }
                is Frame.Binary -> {
                    if (keys.value == null) pending = frame.readBytes()
                    else accept(frame.readBytes())
                }
                else -> Unit
            }
        }
    }

    private suspend fun accept(bytes: ByteArray) {
        val packet = bytes
        require(packet.size > 8)
        val tag = packet.take(8).fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 255) }
        val active = checkNotNull(keys.value)
        val part = decrypt(active, packet.copyOfRange(8, packet.size))
        if (part != null) {
            require(part.index in 0 until part.count && part.name.length <= 255)
            require(part.name.isNotEmpty() || part.count == 1)
            history.add(owner, room.id, part, false)
            receiving.value = if (part.index + 1 == part.count) null else (part.index + 1f) / part.count
        }
        socket.send(Frame.Text("ack $tag"))
    }

    suspend fun sendText(text: String, progress: (Long, Long) -> Unit = { _, _ -> }) {
        val content = text.encodeToByteArray()
        require(content.size in 1..8192)
        send("", content.size.toLong(), { content }, progress)
    }

    suspend fun sendFile(
        name: String, size: Long, read: suspend (Int) -> ByteArray,
        progress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        require(name.length in 1..255)
        send(name, size, read, progress)
    }

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun send(
        name: String, size: Long, read: suspend (Int) -> ByteArray, progress: (Long, Long) -> Unit
    ) = sendLock.withLock {
        val active = checkNotNull(keys.value) { "Ожидаем подключения собеседника" }
        require(size in 0..(16L * 1024 * Int.MAX_VALUE))
        val count = ((size + 16383) / 16384).toInt().coerceAtLeast(1)
        val id = Uuid.random().toString()
        var sent = 0L
        progress(0, size)
        repeat(count) { index ->
            check(peerReady.value && keys.value === active) { "Ключ комнаты изменился" }
            val length = minOf(size - sent, 16384).toInt()
            val content = if (length == 0) ByteArray(0) else read(length)
            require(content.size == length) { "Файл изменился во время чтения" }
            val part = Fragment(id, index, count, name, content)
            socket.send(Frame.Binary(true, encrypt(active, part)))
            publication.receive()
            history.add(owner, room.id, part, true)
            sent += length
            progress(sent, size)
        }
    }

    private fun context(key: ByteArray, iv: ByteArray?, delta: ByteArray?) = CipherContext(
        PaddingMode.valueOf(room.options.padding.name), mode,
        if (room.options.algorithm == Algorithm.MAGENTA) Magenta(key) else Serpent(key), iv, delta
    )

    private suspend fun encrypt(keys: Keys, part: Fragment): ByteArray {
        val iv = mode.generateIv(16)
        val delta = if (mode == CipherMode.RANDOM_DELTA) CipherContext.generateDelta(16) else null
        val plain = Json.encodeToString(part).encodeToByteArray()
        val size = ByteArray(4) { (plain.size ushr (24 - 8 * it)).toByte() }
        val payload = size + (iv ?: ByteArray(0)) + (delta ?: ByteArray(0)) +
            context(keys.encryption, iv, delta).encrypt(plain)
        return payload + authenticateBytes(keys.authentication, payload)
    }

    private suspend fun decrypt(keys: Keys, packet: ByteArray): Fragment? {
        if (packet.size < 52) return null
        val data = packet.copyOf(packet.size - 32)
        val signature = authenticateBytes(keys.authentication, data)
        var mismatch = 0
        for (i in signature.indices) mismatch = mismatch or (signature[i].toInt() xor packet[data.size + i].toInt())
        if (mismatch != 0) return null
        val size = data.take(4).fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 255) }
        var offset = 4
        fun nextBlock() = data.copyOfRange(offset, offset + 16).also { offset += 16 }
        val iv = if (mode == CipherMode.ECB) null else nextBlock()
        val delta = if (mode == CipherMode.RANDOM_DELTA) nextBlock() else null
        val plain = context(keys.encryption, iv, delta).decrypt(data.copyOfRange(offset, data.size), size)
        return Json.decodeFromString(plain.decodeToString())
    }
}
