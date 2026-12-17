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

internal fun Route.roomRoutes(accounts: Accounts, contacts: Contacts, rooms: Rooms) {
    suspend fun ApplicationCall.owner() = accounts.authenticate(request.headers[HttpHeaders.Authorization])
    route("/rooms") {
        get { call.respond(rooms.list(call.owner())) }
        post {
            val owner = call.owner()
            val request = call.receive<CreateRoom>()
            if (contacts.list(owner).none { it.id == request.contactId }) {
                throw ApiException(HttpStatusCode.Forbidden, "Room requires an accepted contact")
            }
            call.respond(HttpStatusCode.Created, rooms.create(owner, request))
        }
        delete("/{id}") {
            rooms.close(call.parameters["id"].orEmpty(), call.owner())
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
                    val updates = launch {
                        state.first { snapshot ->
                            send(Frame.Text(Json.encodeToString(snapshot)))
                            snapshot.closed
                        }
                        close(CloseReason(CloseReason.Codes.NORMAL, "Room closed"))
                    }
                    try {
                        for (frame in incoming) {
                            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unexpected frame"))
                            break
                        }
                    } finally {
                        updates.cancel()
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
