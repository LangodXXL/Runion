package com.solyakov.runion.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

internal class Database(private val url: String, private val user: String, private val password: String) {
    suspend fun <T> query(action: Connection.() -> T): T = withContext(Dispatchers.IO) {
        DriverManager.getConnection(url, user, password).use(action)
    }

    suspend fun migrate() = query {
        autoCommit = false
        createStatement().use { statement ->
            statement.execute("SELECT pg_advisory_xact_lock(743910502)")
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER PRIMARY KEY)")
            val installed = statement.executeQuery("SELECT 1 FROM schema_version WHERE version = 1").use { it.next() }
            if (!installed) {
                val sql = checkNotNull(Database::class.java.getResource("/db/V1__accounts.sql")).readText()
                statement.execute(sql)
                statement.executeUpdate("INSERT INTO schema_version VALUES (1)")
            }
        }
        commit()
    }
}

private fun PreparedStatement.bind(args: Array<out Any>) {
    args.forEachIndexed { index, value -> setObject(index + 1, value) }
}

internal fun Connection.update(sql: String, vararg args: Any): Int =
    prepareStatement(sql).use { statement ->
        statement.bind(args)
        statement.executeUpdate()
    }

internal fun <T> Connection.rows(sql: String, vararg args: Any, map: (ResultSet) -> T): List<T> =
    prepareStatement(sql).use { statement ->
        statement.bind(args)
        statement.executeQuery().use { result ->
            buildList { while (result.next()) add(map(result)) }
        }
    }
