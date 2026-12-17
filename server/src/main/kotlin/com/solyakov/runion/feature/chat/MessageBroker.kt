package com.solyakov.runion.feature.chat

import com.rabbitmq.client.ConnectionFactory
import com.rabbitmq.client.DeliverCallback
import com.solyakov.runion.protocol.chat.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

internal class MessageBroker(private val uri: () -> String) : AutoCloseable {
    private val connection = lazy {
        ConnectionFactory().apply {
            setUri(uri())
            isAutomaticRecoveryEnabled = true
        }.newConnection("runion")
    }

    private fun queue(room: Room, user: Long) = "runion.${room.id}.$user"

    suspend fun create(room: Room) = withContext(Dispatchers.IO) {
        connection.value.createChannel().use { channel ->
            for (user in listOf(room.creatorId, room.contactId)) {
                channel.queueDeclare(queue(room, user), false, true, false, emptyMap())
            }
        }
    }

    suspend fun delete(room: Room) = withContext(Dispatchers.IO) {
        for (user in listOf(room.creatorId, room.contactId)) {
            connection.value.createChannel().use { it.queueDelete(queue(room, user)) }
        }
    }

    suspend fun open(room: Room, user: Long): DeliverySession = withContext(Dispatchers.IO) {
        val peer = if (room.creatorId == user) room.contactId else room.creatorId
        val channel = connection.value.createChannel()
        try {
            DeliverySession(channel, queue(room, user), queue(room, peer))
        } catch (error: Exception) {
            channel.abort()
            throw error
        }
    }

    override fun close() {
        if (connection.isInitialized()) connection.value.close()
    }
}

internal class DeliverySession(
    private val channel: com.rabbitmq.client.Channel,
    source: String,
    private val target: String
) : AutoCloseable {
    val deliveries = Channel<ByteArray>(1)
    private var pending: Long? = null

    init {
        channel.basicQos(1)
        channel.confirmSelect()
        channel.addShutdownListener { deliveries.close() }
        channel.basicConsume(source, false, DeliverCallback { _, delivery ->
            val tag = delivery.envelope.deliveryTag
            synchronized(this) { pending = tag }
            val packet = ByteBuffer.allocate(8 + delivery.body.size).putLong(tag).put(delivery.body).array()
            deliveries.trySend(packet)
        }, { _: String -> deliveries.close() })
    }

    suspend fun publish(data: ByteArray) = withContext(Dispatchers.IO) {
        channel.basicPublish("", target, null, data)
        channel.waitForConfirmsOrDie(TimeUnit.SECONDS.toMillis(10))
    }

    suspend fun acknowledge(tag: Long) = withContext(Dispatchers.IO) {
        synchronized(this@DeliverySession) {
            require(pending == tag) { "Invalid delivery acknowledgement" }
            pending = null
        }
        channel.basicAck(tag, false)
    }

    override fun close() {
        deliveries.close()
        if (channel.isOpen) channel.abort()
    }
}
