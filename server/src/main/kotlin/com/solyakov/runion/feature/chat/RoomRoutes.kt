package com.solyakov.runion.feature.chat

import com.solyakov.runion.feature.account.Accounts
import com.solyakov.runion.feature.account.ApiException
import com.solyakov.runion.feature.contact.Contacts
import com.solyakov.runion.protocol.chat.CreateRoom
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.util.Base64

internal fun Route.roomRoutes(accounts: Accounts, contacts: Contacts, rooms: Rooms, broker: MessageBroker) {
    suspend fun ApplicationCall.owner() = accounts.authenticate(request.headers[HttpHeaders.Authorization])
    route("/rooms") {
        get { call.respond(rooms.list(call.owner())) }
        post {
            val owner = call.owner()
            val request = call.receive<CreateRoom>()
            if (contacts.list(owner).none { it.id == request.contactId }) {
                throw ApiException(HttpStatusCode.Forbidden, "Room requires an accepted contact")
            }
            val room = rooms.create(owner, request)
            try {
                broker.create(room)
            } catch (error: Exception) {
                rooms.close(room.id, owner)
                throw error
            }
            call.respond(HttpStatusCode.Created, room)
        }
        delete("/{id}") {
            val owner = call.owner()
            val room = rooms.get(call.parameters["id"].orEmpty(), owner)
            rooms.close(room.id, owner)
            broker.delete(room)
            call.respond(HttpStatusCode.NoContent)
        }
        webSocket("/{id}/connect") {
            val id = call.parameters["id"].orEmpty()
            try {
                val owner = call.owner()
                val hello = withTimeoutOrNull(10_000) { incoming.receiveCatching().getOrNull() } as? Frame.Text
                val key = hello?.readText().orEmpty()
                if (key.length != 344 || runCatching { Base64.getDecoder().decode(key).size }.getOrNull() != 256) {
                    throw ApiException(HttpStatusCode.BadRequest, "Expected a public key")
                }
                val state = rooms.join(id, owner, key)
                try {
                    broker.open(rooms.get(id, owner), owner).use { delivery ->
                    val messages = launch {
                        for (packet in delivery.deliveries) send(Frame.Binary(true, packet))
                    }
                    val updates = launch {
                        state.first { snapshot ->
                            send(Frame.Text(Json.encodeToString(snapshot)))
                            snapshot.closed
                        }
                        close(CloseReason(CloseReason.Codes.NORMAL, "Room closed"))
                    }
                    try {
                        for (frame in incoming) {
                            when (frame) {
                                is Frame.Binary -> {
                                    val bytes = frame.readBytes()
                                    require(bytes.size in 1..120 * 1024)
                                    delivery.publish(bytes)
                                    send(Frame.Text("published"))
                                }
                                is Frame.Text -> {
                                    val ack = frame.readText()
                                    require(ack.startsWith("ack "))
                                    delivery.acknowledge(ack.substring(4).toLong())
                                }
                                else -> Unit
                            }
                        }
                    } finally {
                        updates.cancel()
                        messages.cancel()
                    }
                    }
                } finally {
                    rooms.leave(id, owner)
                }
            } catch (error: ApiException) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, error.message.orEmpty()))
            }
        }
    }
}
