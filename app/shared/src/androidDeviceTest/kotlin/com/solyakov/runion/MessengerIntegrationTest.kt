package com.solyakov.runion

import androidx.test.platform.app.InstrumentationRegistry
import com.solyakov.runion.core.network.*
import com.solyakov.runion.protocol.chat.*
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.test.*

class MessengerIntegrationTest {
    @Test
    fun twoClientsExchangeMessagesAndFiles() = runBlocking {
        withTimeout(90_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val prefix = UUID.randomUUID().toString()
            val history = History(File(context.cacheDir, "$prefix.db").absolutePath)
            val client = HttpClientFactory.create(OkHttp.create(), "http://127.0.0.1:8080/")
            try {
                val alice = MessengerRepository(client)
                val bob = MessengerRepository(client)
                alice.register("${prefix}a", "Integration passphrase")
                bob.register("${prefix}b", "Integration passphrase")
                val a = checkNotNull(alice.session.value).user.id
                val b = alice.search("${prefix}b").single().id
                alice.invite(b)
                assertEquals(a, bob.requests().incoming.single().id)
                bob.accept(a)
                assertEquals(b, alice.contacts().single().id)
                val room = alice.create(b, RoomOptions(Algorithm.SERPENT, Mode.CTR, Padding.ZEROS))
                assertEquals(room, bob.rooms().single())
                coroutineScope {
                    val left = CompletableDeferred<RoomConnection>()
                    var right = CompletableDeferred<RoomConnection>()
                    val jobA = launch { alice.connect(room, history) { left.complete(it) } }
                    var jobB = launch { bob.connect(room, history) { right.complete(it) } }
                    val sender = left.await()
                    sender.ready.first { it }
                    sender.sendText("Привет")
                    history.updates.first { history.list(b, room.id).any { it.text == "Привет" } }
                    jobB.cancelAndJoin()
                    sender.ready.first { !it }
                    right = CompletableDeferred()
                    jobB = launch { bob.connect(room, history) { right.complete(it) } }
                    right.await().ready.first { it }
                    sender.ready.first { it }
                    val file = ByteArray(72_213) { (it * 31).toByte() }
                    var offset = 0
                    var sent = 0L
                    sender.sendFile("payload.bin", file.size.toLong(), { count ->
                        file.copyOfRange(offset, offset + count).also { offset += count }
                    }) { done, _ -> sent = done }
                    assertEquals(file.size.toLong(), sent)
                    history.updates.first { history.list(b, room.id).any { it.name == "payload.bin" } }
                    val item = history.list(b, room.id).single { it.name == "payload.bin" }
                    val saved = File(context.cacheDir, "$prefix.bin")
                    saved.outputStream().use { output -> history.save(b, room.id, item, output::write) }
                    assertContentEquals(file, saved.readBytes())
                    saved.delete()
                    val image = "89504e470d0a1a0a0000000d4948445200000001000000010804000000b51c0c020000000b4944415478da6364f80f00010501012718e3660000000049454e44ae426082".hexToByteArray()
                    right.await().sendFile("pixel.png", image.size.toLong(), { image })
                    history.updates.first { history.list(a, room.id).any { it.name == "pixel.png" } }
                    val preview = history.list(a, room.id).single { it.name == "pixel.png" }
                    history.save(a, room.id, preview) { assertContentEquals(image, it) }
                    alice.close(room)
                    jobA.join()
                    jobB.join()
                    assertTrue(bob.rooms().isEmpty())
                }
            } finally {
                client.close()
            }
        }
        Unit
    }
}
