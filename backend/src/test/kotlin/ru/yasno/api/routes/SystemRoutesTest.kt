package ru.yasno.api.routes

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.systemRoutes

class SystemRoutesTest {

    @Test
    fun assetLinks_returnsConfiguredStatements() = testApplication {
        environment {
            config = MapApplicationConfig(
                "android.assetlinks.releasePackage" to "ru.yasno.app",
                "android.assetlinks.releaseSha256" to "AA:BB:CC,DD:EE:FF",
                "android.assetlinks.debugPackage" to "ru.yasno.app.debug",
                "android.assetlinks.debugSha256" to "11:22:33",
            )
        }
        application {
            configureSerialization()
            routing {
                systemRoutes(this@application)
            }
        }

        val response = client.get("/.well-known/assetlinks.json")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("ru.yasno.app"))
        assertTrue(body.contains("ru.yasno.app.debug"))
        assertTrue(body.contains("AA:BB:CC"))
        assertTrue(body.contains("11:22:33"))
    }
}
