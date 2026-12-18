package com.solyakov.runion.protocol.chat

import kotlinx.serialization.Serializable

@Serializable
enum class Algorithm { MAGENTA, SERPENT }

@Serializable
enum class Mode { ECB, CBC, PCBC, CFB, OFB, CTR, RANDOM_DELTA }

@Serializable
enum class Padding { ZEROS, ANSI_X923, PKCS7, ISO_10126 }

@Serializable
data class RoomOptions(val algorithm: Algorithm, val mode: Mode, val padding: Padding)

@Serializable
data class CreateRoom(val contactId: Long, val options: RoomOptions)

@Serializable
data class Room(val id: String, val creatorId: Long, val contactId: Long, val options: RoomOptions)

@Serializable
data class RoomState(val publicKeys: Map<Long, String>, val closed: Boolean = false)
