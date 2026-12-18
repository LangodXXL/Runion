package com.solyakov.runion.feature.chat

import com.solyakov.runion.protocol.chat.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeNotNull
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.test.*

class MessageBrokerTest {
    @Test
    fun redeliveryUntilAcknowledged() {
        val uri = System.getenv("TEST_RABBITMQ_URL")
        assumeNotNull(uri)
        runBlocking {
            val room = Room(UUID.randomUUID().toString(), 1, 2, RoomOptions(Algorithm.MAGENTA, Mode.CBC, Padding.PKCS7))
            val payload = byteArrayOf(1, 0, -1)
            MessageBroker { uri }.use { broker ->
                broker.create(room)
                broker.open(room, 1).use { it.publish(payload) }
                repeat(2) { attempt ->
                    broker.open(room, 2).use { consumer ->
                        val packet = withTimeout(5000) { consumer.deliveries.receive() }
                        assertContentEquals(payload, packet.copyOfRange(8, packet.size))
                        if (attempt == 1) consumer.acknowledge(ByteBuffer.wrap(packet).long)
                    }
                }
                broker.delete(room)
            }
        }
    }
}
