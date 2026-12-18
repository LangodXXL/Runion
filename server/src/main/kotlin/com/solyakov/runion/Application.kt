package com.solyakov.runion

import com.solyakov.runion.data.Database
import com.solyakov.runion.plugins.configureRouting
import com.solyakov.runion.plugins.configureSerialization
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

fun main() {
    embeddedServer(
        Netty,
        port = System.getenv("PORT")?.toInt() ?: 8080,
        host = System.getenv("HOST") ?: "0.0.0.0",
        module = Application::module
    ).start(wait = true)
}

suspend fun Application.module() {
    fun required(name: String) = requireNotNull(System.getenv(name)) { "Missing environment variable $name" }
    val database = Database(required("DATABASE_URL"), required("DATABASE_USER"), required("DATABASE_PASSWORD"))
    database.migrate()
    configureSerialization()
    configureRouting(database)
}
