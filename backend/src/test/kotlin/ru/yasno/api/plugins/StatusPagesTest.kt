package ru.yasno.api.plugins

import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.yasno.api.model.RegisterRequest

class StatusPagesTest {

    @Test
    fun missingRequiredRegisterFields_returnsBadRequestInsteadOfInternalServerError() = testApplication {
        application {
            configureSerialization()
            configureStatusPages()
            routing {
                post("/api/v1/auth/register") {
                    call.receive<RegisterRequest>()
                    call.respond(HttpStatusCode.Created)
                }
            }
        }

        val response = client.post("/api/v1/auth/register") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(
                """
                {
                  "email": "student@yasno.ru",
                  "password": "test1234"
                }
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("Missing required fields"))
        assertTrue(body.contains("first_name"))
        assertTrue(body.contains("last_name"))
    }
}
