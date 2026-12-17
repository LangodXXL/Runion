package com.solyakov.runion.protocol.account

import kotlinx.serialization.Serializable

@Serializable
class Credentials(val username: String, val password: String)

@Serializable
data class User(val id: Long, val username: String)

@Serializable
class Session(val user: User, val token: String)

@Serializable
data class ContactRequests(val incoming: List<User>, val outgoing: List<User>)

@Serializable
data class ApiError(val message: String)
