package com.solyakov.runion.app.shared.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solyakov.runion.core.network.History
import com.solyakov.runion.core.network.HistoryItem
import com.solyakov.runion.core.network.MessengerRepository
import com.solyakov.runion.core.network.RoomConnection
import com.solyakov.runion.protocol.chat.Room
import com.solyakov.runion.protocol.chat.RoomOptions
import io.github.vinceglb.filekit.*
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ChatState(
    val rooms: List<Room> = emptyList(),
    val room: Room? = null,
    val history: List<HistoryItem> = emptyList(),
    val connected: Boolean = false,
    val ready: Boolean = false,
    val busy: Boolean = false,
    val progress: Float? = null,
    val receiveProgress: Float? = null,
    val error: String? = null
)

internal class ChatViewModel(private val api: MessengerRepository, private val history: History) : ViewModel() {
    private val current = MutableStateFlow(ChatState())
    val state = current.asStateFlow()
    val userId get() = checkNotNull(api.session.value).user.id

    private var socket: Job? = null
    private var watcher: Job? = null
    private var operation: Job? = null
    private var connection: RoomConnection? = null

    fun refresh() = perform { current.update { it.copy(rooms = api.rooms()) } }

    fun create(contact: Long, options: RoomOptions) = perform {
        val room = api.create(contact, options)
        current.update { it.copy(rooms = it.rooms + room) }
        select(room)
    }

    fun select(room: Room) {
        disconnect()
        current.update { it.copy(room = room, history = emptyList(), error = null) }
        watcher?.cancel()
        val user = userId
        watcher = viewModelScope.launch {
            history.updates.collect {
                val items = history.list(user, room.id)
                current.update { it.copy(history = items) }
            }
        }
        connect()
    }

    fun connect() {
        val room = current.value.room ?: return
        if (socket?.isActive == true) return
        socket = viewModelScope.launch {
            try {
                api.connect(room, history) { active ->
                    connection = active
                    active.ready.combine(active.receiveProgress) { ready, progress -> ready to progress }
                        .collect { (ready, progress) ->
                            current.update { it.copy(connected = true, ready = ready, receiveProgress = progress) }
                        }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                report(error)
            } finally {
                connection = null
                current.update { it.copy(connected = false, ready = false, receiveProgress = null) }
            }
        }
    }

    fun disconnect() {
        socket?.cancel()
        operation?.cancel()
        current.update { it.copy(connected = false, ready = false, receiveProgress = null) }
    }

    fun back() {
        disconnect()
        watcher?.cancel()
        current.update { it.copy(room = null, history = emptyList()) }
    }

    fun closeRoom() = perform {
        val room = checkNotNull(current.value.room)
        api.close(room)
        socket?.cancel()
        watcher?.cancel()
        current.update { it.copy(room = null, rooms = it.rooms.filter { candidate -> candidate != room }) }
    }

    fun send(text: String) = perform {
        checkNotNull(connection).sendText(text, ::progress)
    }

    fun sendFile(file: PlatformFile) = perform {
        val active = checkNotNull(connection)
        withContext(Dispatchers.IO) {
            file.source().buffered().use { source ->
                active.sendFile(file.name, file.size(), { count -> source.readByteArray(count) }, ::progress)
            }
        }
    }

    fun save(item: HistoryItem, target: PlatformFile) = perform {
        withContext(Dispatchers.IO) {
            target.sink().buffered().use { sink ->
                history.save(userId, checkNotNull(current.value.room).id, item) { sink.write(it) }
            }
        }
    }

    suspend fun preview(item: HistoryItem): ByteArray? {
        val room = current.value.room ?: return null
        val chunks = mutableListOf<ByteArray>()
        var size = 0
        try {
            history.save(userId, room.id, item) {
                size += it.size
                if (size > 4 * 1024 * 1024) throw PreviewLimit()
                chunks.add(it)
            }
        } catch (_: PreviewLimit) {
            return null
        }
        var offset = 0
        return ByteArray(size).also { target ->
            for (chunk in chunks) {
                chunk.copyInto(target, offset)
                offset += chunk.size
            }
        }
    }

    fun cancel() {
        operation?.cancel()
        if (current.value.ready) disconnect()
    }

    private fun progress(done: Long, total: Long) {
        current.update { it.copy(progress = if (total == 0L) 1f else done.toFloat() / total) }
    }

    private fun perform(action: suspend () -> Unit) {
        if (operation?.isActive == true) return
        operation = viewModelScope.launch {
            current.update { it.copy(busy = true, error = null) }
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                report(error)
            } finally {
                current.update { it.copy(busy = false, progress = null) }
            }
        }
    }

    private fun report(error: Exception) {
        current.update { it.copy(error = error.message ?: "Не удалось выполнить операцию") }
    }

    private class PreviewLimit : RuntimeException()
}
