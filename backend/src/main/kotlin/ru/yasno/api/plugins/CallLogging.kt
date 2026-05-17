package ru.yasno.api.plugins

import io.ktor.server.application.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.request.*
import org.slf4j.event.Level

fun Application.configureCallLogging() {
    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.path().startsWith("/api/") }
        format { call ->
            val status = call.response.status()
            val method = call.request.httpMethod.value
            val requestTarget = safeRequestTarget(call.request.uri)
            "$method $requestTarget -> $status"
        }
    }
}

internal fun safeRequestTarget(uri: String): String =
    uri.substringBefore('?').ifBlank { "/" }
