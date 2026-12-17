package com.solyakov.runion

import com.solyakov.runion.data.Database
import com.solyakov.runion.plugins.configureRouting
import com.solyakov.runion.plugins.configureSerialization
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import java.util.UUID
import kotlin.test.*

class ApplicationTest {
    @Test
    fun accountsAndContacts() {
        val url = System.getenv("TEST_DATABASE_URL")
        assumeTrue("Set TEST_DATABASE_URL for PostgreSQL integration tests", url != null)
        val database = Database(url, System.getenv("TEST_DATABASE_USER"), System.getenv("TEST_DATABASE_PASSWORD"))
        testApplication {
            application {
                database.migrate()
                configureSerialization()
                configureRouting(database)
            }
            assertEquals(HttpStatusCode.OK, client.get("/health").status)
            assertEquals(HttpStatusCode.Unauthorized, client.get("/contacts").status)
            val prefix = UUID.randomUUID().toString()
            suspend fun auth(path: String, name: String, password: String = "test password") =
                client.post("/auth/$path") {
                    contentType(ContentType.Application.Json)
                    setBody(buildJsonObject { put("username", name); put("password", password) }.toString())
                }
            val alice = prefix + "Alice"
            val bob = prefix + "Bob"
            val a = auth("register", alice)
            val b = auth("register", bob)
            assertEquals(HttpStatusCode.Created, a.status)
            assertEquals(HttpStatusCode.Created, b.status)
            val aliceId = Json.parseToJsonElement(a.bodyAsText()).jsonObject.getValue("id").jsonPrimitive.long
            val bobId = Json.parseToJsonElement(b.bodyAsText()).jsonObject.getValue("id").jsonPrimitive.long
            assertEquals(HttpStatusCode.Conflict, auth("register", alice).status)
            assertEquals(HttpStatusCode.Unauthorized, auth("login", bob, "wrong").status)
            suspend fun token(name: String) = Json.parseToJsonElement(auth("login", name).bodyAsText())
                .jsonObject.getValue("token").jsonPrimitive.content
            val first = token(alice)
            val second = token(bob)
            val requests = "/contacts/requests"
            suspend fun send() = client.post("$requests/$bobId") { bearerAuth(first) }.status
            assertTrue(client.get("/users?q=$bob") { bearerAuth(first) }.bodyAsText().contains(bob))
            assertEquals(HttpStatusCode.Created, send())
            assertEquals(HttpStatusCode.Conflict, send())
            assertTrue(client.get(requests) { bearerAuth(second) }.bodyAsText().contains(alice))
            assertEquals(HttpStatusCode.NotFound, client.post("$requests/$bobId/accept") { bearerAuth(first) }.status)
            assertEquals(HttpStatusCode.NoContent, client.delete("$requests/$aliceId") { bearerAuth(second) }.status)
            assertEquals(HttpStatusCode.Created, send())
            assertEquals(HttpStatusCode.NoContent, client.post("$requests/$aliceId/accept") { bearerAuth(second) }.status)
            assertTrue(client.get("/contacts") { bearerAuth(first) }.bodyAsText().contains(bob))
            assertTrue(client.get("/contacts") { bearerAuth(second) }.bodyAsText().contains(alice))
            assertEquals(HttpStatusCode.NoContent, client.delete("/contacts/$bobId") { bearerAuth(first) }.status)
            assertEquals("[]", client.get("/contacts") { bearerAuth(second) }.bodyAsText())
        }
    }
}
