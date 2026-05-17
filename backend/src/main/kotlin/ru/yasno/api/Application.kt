package ru.yasno.api

import io.ktor.server.application.*
import ru.yasno.api.config.configureDatabaseAndMigrate
import ru.yasno.api.plugins.configureRouting
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.plugins.configureWebSockets
import ru.yasno.api.plugins.configureCors
import ru.yasno.api.plugins.configureCallLogging
import ru.yasno.api.plugins.configureCaching

fun main(args: Array<String>): Unit = io.ktor.server.netty.EngineMain.main(args)

fun Application.module() {
    configureDatabaseAndMigrate()
    configureSerialization()
    configureWebSockets()
    configureSecurity()
    configureStatusPages()
    configureCors()
    configureCallLogging()
    configureCaching()
    configureRouting()
}
