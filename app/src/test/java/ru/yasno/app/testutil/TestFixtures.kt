package ru.yasno.app.testutil

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.nio.charset.StandardCharsets

object TestFixtures {
    fun load(path: String): String =
        checkNotNull(TestFixtures::class.java.classLoader?.getResourceAsStream(path)) {
            "Fixture not found: $path"
        }.use { input ->
            input.readBytes().toString(StandardCharsets.UTF_8)
        }
}

fun MockWebServer.enqueueJsonFixture(
    path: String,
    code: Int = 200,
) {
    enqueue(
        MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "application/json")
            .setBody(TestFixtures.load(path)),
    )
}

fun MockWebServer.enqueueEmptyResponse(code: Int = 200) {
    val response = MockResponse().setResponseCode(code)
    if (code != 204 && code != 205) {
        response
            .setHeader("Content-Type", "application/json")
            .setBody("{}")
    }
    enqueue(response)
}
