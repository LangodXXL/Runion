package com.solyakov.runion.plugins

import com.solyakov.runion.data.Database
import com.solyakov.runion.feature.account.Accounts
import com.solyakov.runion.feature.account.ApiException
import com.solyakov.runion.feature.contact.Contacts
import com.solyakov.runion.feature.health.healthRoutes
import com.solyakov.runion.protocol.account.ApiError
import com.solyakov.runion.protocol.account.Credentials
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.solyakov.runion.feature.chat.MessageBroker
import com.solyakov.runion.feature.chat.Rooms
import com.solyakov.runion.feature.chat.roomRoutes
import io.ktor.server.websocket.WebSockets
import java.sql.SQLException

internal fun Application.configureRouting(database: Database) {
    val accounts = Accounts(database)
    val contacts = Contacts(database)
    val rooms = Rooms()
    val broker = MessageBroker { requireNotNull(System.getenv("RABBITMQ_URL")) { "Missing RABBITMQ_URL" } }
    monitor.subscribe(ApplicationStopped) { broker.close() }
    install(WebSockets) { maxFrameSize = 128 * 1024 }
    install(StatusPages) {
        exception<ApiException> { call, error -> call.respond(error.status, ApiError(error.message.orEmpty())) }
        exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("Invalid request")) }
        exception<SQLException> { call, _ -> call.respond(HttpStatusCode.InternalServerError, ApiError("Database error")) }
    }
    suspend fun ApplicationCall.owner() = accounts.authenticate(request.headers[HttpHeaders.Authorization])
    fun ApplicationCall.target() = parameters["id"]?.toLongOrNull()?.takeIf { it > 0 }
        ?: throw ApiException(HttpStatusCode.BadRequest, "Invalid user ID")

    routing {
        healthRoutes()
        roomRoutes(accounts, contacts, rooms, broker)
        post("/auth/register") { call.respond(HttpStatusCode.Created, accounts.register(call.receive<Credentials>())) }
        post("/auth/login") { call.respond(accounts.login(call.receive<Credentials>())) }
        get("/users") {
            val owner = call.owner()
            val name = call.request.queryParameters["q"]?.trim().orEmpty()
            if (name.length !in 1..64) throw ApiException(HttpStatusCode.BadRequest, "Invalid search query")
            call.respond(contacts.search(owner, name))
        }
        route("/contacts") {
            get { call.respond(contacts.list(call.owner())) }
            delete("/{id}") {
                contacts.remove(call.owner(), call.target())
                call.respond(HttpStatusCode.NoContent)
            }
            route("/requests") {
                get { call.respond(contacts.requests(call.owner())) }
                post("/{id}") {
                    contacts.send(call.owner(), call.target())
                    call.respond(HttpStatusCode.Created)
                }
                post("/{id}/accept") {
                    contacts.accept(call.owner(), call.target())
                    call.respond(HttpStatusCode.NoContent)
                }
                delete("/{id}") {
                    contacts.reject(call.owner(), call.target())
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }
}
