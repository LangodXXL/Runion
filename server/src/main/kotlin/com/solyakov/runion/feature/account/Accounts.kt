package com.solyakov.runion.feature.account

import com.solyakov.runion.data.Database
import com.solyakov.runion.data.rows
import com.solyakov.runion.data.update
import com.solyakov.runion.protocol.account.Credentials
import com.solyakov.runion.protocol.account.Session
import com.solyakov.runion.protocol.account.User
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.ResultSet
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal class ApiException(val status: HttpStatusCode, message: String) : RuntimeException(message)

internal fun ResultSet.user() = User(getLong("id"), getString("username"))

internal class Accounts(private val db: Database) {
    private val random = SecureRandom()

    private suspend fun hash(password: String, salt: ByteArray): ByteArray = withContext(Dispatchers.Default) {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    suspend fun register(credentials: Credentials): User {
        val name = credentials.username.trim()
        if (name.length !in 1..64 || name.any { it.isISOControl() } || credentials.password.length !in 1..1024) {
            throw ApiException(HttpStatusCode.BadRequest, "Invalid username or password length")
        }
        val salt = ByteArray(16).also(random::nextBytes)
        val digest = hash(credentials.password, salt)
        return db.query {
            rows("INSERT INTO app_user(username, salt, password_hash) VALUES (?, ?, ?) ON CONFLICT DO NOTHING RETURNING id, username",
                name, salt, digest) { it.user() }.singleOrNull()
        } ?: throw ApiException(HttpStatusCode.Conflict, "Username already exists")
    }

    suspend fun login(credentials: Credentials): Session {
        if (credentials.password.length !in 1..1024) unauthorized()
        val account = db.query {
            rows("SELECT id, username, salt, password_hash FROM app_user WHERE username = ?", credentials.username.trim()) {
                Triple(it.user(), it.getBytes("salt"), it.getBytes("password_hash"))
            }.singleOrNull()
        }
        val actual = hash(credentials.password, account?.second ?: ByteArray(16))
        if (account == null || !MessageDigest.isEqual(actual, account.third)) unauthorized()
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        db.query {
            update("INSERT INTO user_session(token_hash, user_id, expires_at) VALUES (?, ?, now() + interval '1 day')",
                tokenHash(token), account.first.id)
        }
        return Session(account.first, token)
    }

    suspend fun authenticate(header: String?): Long {
        val token = header?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }?.substring(7) ?: unauthorized()
        if (token.length != 43) unauthorized()
        return db.query {
            rows("SELECT user_id FROM user_session WHERE token_hash = ? AND expires_at > now()", tokenHash(token)) {
                it.getLong(1)
            }.singleOrNull()
        } ?: unauthorized()
    }

    private fun tokenHash(token: String) = MessageDigest.getInstance("SHA-256").digest(token.encodeToByteArray())

    private fun unauthorized(): Nothing = throw ApiException(HttpStatusCode.Unauthorized, "Invalid credentials")
}
