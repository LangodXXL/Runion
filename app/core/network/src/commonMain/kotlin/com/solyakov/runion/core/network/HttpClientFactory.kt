package com.solyakov.runion.core.network

import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object HttpClientFactory {

    fun create(engine: HttpClientEngine, baseUrl: String, enableLogging: Boolean = false) : HttpClient {
        return HttpClient(engine) {
            install(WebSockets)
            if (enableLogging) {
                install(Logging) {
                    level = LogLevel.INFO
                }
            }
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                    }
                )
            }

            install(HttpTimeout) {
                connectTimeoutMillis = 10000
                requestTimeoutMillis = 30000
                socketTimeoutMillis = 15000
            }

            defaultRequest {
                url(baseUrl)
            }
        }
    }
}
