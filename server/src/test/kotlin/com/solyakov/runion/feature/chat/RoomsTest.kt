package com.solyakov.runion.feature.chat

import com.solyakov.runion.feature.account.ApiException
import com.solyakov.runion.protocol.chat.*
import kotlin.test.*

class RoomsTest {
    @Test
    fun membershipAndReconnect() {
        val rooms = Rooms()
        val room = rooms.create(1, CreateRoom(2, RoomOptions(Algorithm.SERPENT, Mode.CTR, Padding.PKCS7)))
        assertTrue(rooms.list(3).isEmpty())
        assertFailsWith<ApiException> { rooms.join(room.id, 3, "foreign") }
        val state = rooms.join(room.id, 1, "first")
        rooms.join(room.id, 2, "second")
        assertFailsWith<ApiException> { rooms.join(room.id, 1, "duplicate") }
        rooms.leave(room.id, 2)
        assertEquals(mapOf(1L to "first"), state.value.publicKeys)
        rooms.join(room.id, 2, "new")
        assertEquals("new", state.value.publicKeys[2])
        assertFailsWith<ApiException> { rooms.close(room.id, 3) }
        rooms.close(room.id, 2)
        assertTrue(state.value.closed)
        assertTrue(rooms.list(1).isEmpty())
    }
}
