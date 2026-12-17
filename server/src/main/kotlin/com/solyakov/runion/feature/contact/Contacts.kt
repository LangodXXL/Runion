package com.solyakov.runion.feature.contact

import com.solyakov.runion.data.Database
import com.solyakov.runion.data.rows
import com.solyakov.runion.data.update
import com.solyakov.runion.feature.account.ApiException
import com.solyakov.runion.feature.account.user
import com.solyakov.runion.protocol.account.ContactRequests
import io.ktor.http.HttpStatusCode

internal class Contacts(private val db: Database) {
    suspend fun search(owner: Long, name: String) = db.query {
        rows("SELECT id, username FROM app_user WHERE id <> ? AND strpos(lower(username), lower(?)) > 0 ORDER BY username LIMIT 50",
            owner, name) { it.user() }
    }

    suspend fun list(owner: Long) = db.query {
        rows("""SELECT u.id, u.username FROM contact c JOIN app_user u
            ON u.id = CASE WHEN c.sender = ? THEN c.recipient ELSE c.sender END
            WHERE ? IN (c.sender, c.recipient) AND c.accepted ORDER BY u.username""",
            owner, owner) { it.user() }
    }

    suspend fun requests(owner: Long) = db.query {
        val pending = rows("""SELECT u.id, u.username, c.recipient = ? AS incoming FROM contact c JOIN app_user u
            ON u.id = CASE WHEN c.sender = ? THEN c.recipient ELSE c.sender END
            WHERE ? IN (c.sender, c.recipient) AND NOT c.accepted ORDER BY u.username""",
            owner, owner, owner) { it.user() to it.getBoolean("incoming") }
        val (incoming, outgoing) = pending.partition { it.second }
        ContactRequests(incoming.map { it.first }, outgoing.map { it.first })
    }

    suspend fun send(owner: Long, target: Long) {
        if (owner == target) throw ApiException(HttpStatusCode.BadRequest, "Cannot add yourself")
        db.query {
            if (rows("SELECT id FROM app_user WHERE id = ?", target) { it.getLong(1) }.isEmpty()) missing()
            if (update("INSERT INTO contact(sender, recipient) VALUES (?, ?) ON CONFLICT DO NOTHING", owner, target) == 0) {
                throw ApiException(HttpStatusCode.Conflict, "Contact or request already exists")
            }
        }
    }

    suspend fun accept(owner: Long, sender: Long) = db.query {
        if (update("UPDATE contact SET accepted = TRUE WHERE sender = ? AND recipient = ? AND NOT accepted",
                sender, owner) == 0) missing()
    }

    suspend fun reject(owner: Long, sender: Long) = db.query {
        if (update("DELETE FROM contact WHERE sender = ? AND recipient = ? AND NOT accepted", sender, owner) == 0) missing()
    }

    suspend fun remove(owner: Long, target: Long) = db.query {
        if (update("DELETE FROM contact WHERE accepted AND ((sender = ? AND recipient = ?) OR (sender = ? AND recipient = ?))",
                owner, target, target, owner) == 0) missing()
    }

    private fun missing(): Nothing = throw ApiException(HttpStatusCode.NotFound, "User or relationship not found")
}
