package ru.yasno.api.routes

import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages

class UniversityRoutesTest {

    @Test
    fun universitiesRoute_isRegisteredBehindAuth() = testApplication {
        environment {
            config = MapApplicationConfig(
                "ktor.development" to "true",
                "jwt.secret" to "test-jwt-secret-for-unit-tests-32chars!!",
                "jwt.issuer" to "yasno-api",
                "jwt.audience" to "yasno-android",
                "jwt.realm" to "yasno",
                "jwt.accessTokenExpireMs" to "3600000",
                "jwt.refreshTokenExpireMs" to "2592000000",
            )
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                universityRoutes()
            }
        }

        val response = client.get("/api/v1/universities")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }
}
