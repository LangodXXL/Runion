package com.solyakov.runion.feature.chat

import com.solyakov.runion.feature.account.ApiException
import com.solyakov.runion.protocol.chat.*
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

internal class Rooms {
    private class Entry(val room: Room) {
        val state = MutableStateFlow(RoomState(emptyMap()))
    }

    private val entries = mutableMapOf<String, Entry>()

    @Synchronized
    fun create(owner: Long, request: CreateRoom): Room {
        val id = UUID.randomUUID().toString()
        val room = Room(id, owner, request.contactId, request.options)
        entries[id] = Entry(room)
        return room
    }

    @Synchronized
    fun list(owner: Long) = entries.values.map { it.room }.filter { it.includes(owner) }

    @Synchronized
    fun join(id: String, owner: Long, publicKey: String): StateFlow<RoomState> {
        val state = entry(id, owner).state
        val keys = state.value.publicKeys
        if (owner in keys) throw ApiException(HttpStatusCode.Conflict, "Already connected")
        state.value = RoomState(keys + (owner to publicKey))
        return state
    }

    @Synchronized
    fun leave(id: String, owner: Long) {
        val state = entries[id]?.state ?: return
        state.value = RoomState(state.value.publicKeys - owner)
    }

    @Synchronized
    fun close(id: String, owner: Long) {
        entry(id, owner).state.value = RoomState(emptyMap(), closed = true)
        entries.remove(id)
    }

    @Synchronized
    fun get(id: String, owner: Long): Room = entry(id, owner).room

    private fun entry(id: String, owner: Long) = entries[id]?.takeIf { it.room.includes(owner) }
        ?: throw ApiException(HttpStatusCode.NotFound, "Room not found")

    private fun Room.includes(user: Long) = creatorId == user || contactId == user
}
