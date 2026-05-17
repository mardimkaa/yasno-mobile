package ru.yasno.api.plugins

import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import ru.yasno.api.auth.JwtConfig

lateinit var jwtConfig: JwtConfig
    private set

fun Application.configureSecurity() {
    jwtConfig = JwtConfig(environment)

    install(Authentication) {
        jwt("auth-jwt") {
            realm = jwtConfig.realm
            verifier(jwtConfig.verifier)
            validate { credential ->
                val userId = credential.payload.subject
                val audience = credential.payload.audience
                val tokenType = credential.payload.getClaim("type").asString()
                if (
                    userId != null &&
                    audience.contains(jwtConfig.audience) &&
                    tokenType != "refresh"
                ) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }
            challenge { _, _ ->
                throw AuthenticationException()
            }
        }
    }
}

/** Extract authenticated user ID from JWT principal. */
val JWTPrincipal.userId: String
    get() = payload.subject

/** Extract role from JWT principal. */
val JWTPrincipal.role: String
    get() = payload.getClaim("role").asString() ?: "student"
