package com.solyakov.runion.feature.health


import com.solyakov.runion.protocol.health.HealthResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get


fun Route.healthRoutes() {
    get("/health") {
        val response = HealthResponse("ok")
        call.respond(HttpStatusCode.OK, response)
    }
}