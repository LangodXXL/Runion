package com.solyakov.runion.core.network

import com.solyakov.runion.core.crypto.keyexchange.DiffieHellman
import com.solyakov.runion.protocol.account.*
import com.solyakov.runion.protocol.chat.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.plugins.websocket.webSocket
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MessengerRepository(private val http: HttpClient) {
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    suspend fun login(name: String, password: String) {
        current.value = credentials("login", name, password).body()
    }

    suspend fun register(name: String, password: String) {
        credentials("register", name, password)
        login(name, password)
    }

    private suspend fun credentials(action: String, name: String, password: String) =
        http.post("auth/$action") {
            contentType(ContentType.Application.Json)
            setBody(Credentials(name, password))
        }.checked()

    fun logout() { current.value = null }

    private fun token() = checkNotNull(current.value) { "Требуется вход" }.token

    private suspend fun request(path: String, method: HttpMethod = HttpMethod.Get) =
        http.request(path) {
            this.method = method
            bearerAuth(token())
        }.checked()

    suspend fun contacts(): List<User> = request("contacts").body()
    suspend fun requests(): ContactRequests = request("contacts/requests").body()
    suspend fun search(query: String): List<User> = http.get("users") {
        bearerAuth(token())
        parameter("q", query)
    }.checked().body()
    suspend fun invite(id: Long) { request("contacts/requests/$id", HttpMethod.Post) }
    suspend fun accept(id: Long) { request("contacts/requests/$id/accept", HttpMethod.Post) }
    suspend fun reject(id: Long) { request("contacts/requests/$id", HttpMethod.Delete) }
    suspend fun remove(id: Long) { request("contacts/$id", HttpMethod.Delete) }

    suspend fun rooms(): List<Room> = request("rooms").body()
    suspend fun create(contact: Long, options: RoomOptions): Room = http.post("rooms") {
        bearerAuth(token())
        contentType(ContentType.Application.Json)
        setBody(CreateRoom(contact, options))
    }.checked().body()
    suspend fun close(room: Room) { request("rooms/${room.id}", HttpMethod.Delete) }

    private val dh = DiffieHellman()
    private val sessionLock = Mutex()
    private val roomKeys = mutableMapOf<Pair<Long, String>, DiffieHellman.PrivateSession>()

    suspend fun connect(room: Room, history: History, attached: suspend (RoomConnection) -> Unit) {
        val account = checkNotNull(current.value)
        val session = sessionLock.withLock {
            roomKeys.getOrPut(account.user.id to room.id) { dh.createSession() }
        }
        http.webSocket("rooms/${room.id}/connect", request = { bearerAuth(account.token) }) {
            val connection = RoomConnection(room, account.user.id, this, history, dh, session)
            coroutineScope {
                val observer = launch { attached(connection) }
                try {
                    connection.receive()
                } finally {
                    observer.cancel()
                }
            }
        }
    }

    private fun HttpResponse.checked(): HttpResponse {
        if (!status.isSuccess()) throw IllegalStateException("Ошибка запроса (${status.value})")
        return this
    }
}
