package ru.yasno.api.plugins

import io.ktor.serialization.JsonConvertException
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import ru.yasno.api.model.ConflictResponse
import ru.yasno.api.model.UserSummaryDto

private val logger = LoggerFactory.getLogger("StatusPages")

@OptIn(ExperimentalSerializationApi::class)
fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<IllegalArgumentException> { call, cause ->
            logger.warn("Bad request: ${cause.message}")
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: "Bad request"))
        }
        exception<BadRequestException> { call, cause ->
            logger.warn("Malformed request body: ${cause.toReadableBodyMessage()}")
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.toReadableBodyMessage()))
        }
        exception<MissingFieldException> { call, cause ->
            logger.warn("Malformed request body: ${cause.toReadableBodyMessage()}")
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.toReadableBodyMessage()))
        }
        exception<JsonConvertException> { call, cause ->
            logger.warn("Malformed request body: ${cause.toReadableBodyMessage()}")
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.toReadableBodyMessage()))
        }
        exception<ContentTransformationException> { call, cause ->
            logger.warn("Malformed request body: ${cause.toReadableBodyMessage()}")
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.toReadableBodyMessage()))
        }
        exception<AuthenticationException> { call, _ ->
            call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid credentials"))
        }
        exception<AuthorizationException> { call, _ ->
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("Access denied"))
        }
        exception<NotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, ErrorResponse(cause.message ?: "Not found"))
        }
        exception<ConflictException> { call, cause ->
            call.respond(HttpStatusCode.Conflict, ErrorResponse(cause.message ?: "Conflict"))
        }
        exception<VersionConflictException> { call, cause ->
            call.respond(
                HttpStatusCode.Conflict,
                ConflictResponse(
                    entityType = cause.entityType,
                    entityId = cause.entityId,
                    expectedVersion = cause.expectedVersion,
                    actualVersion = cause.actualVersion,
                    serverUpdatedAt = cause.serverUpdatedAt,
                    serverUpdatedBy = cause.serverUpdatedBy,
                    conflictingFields = cause.conflictingFields,
                    message = cause.message ?: "Entity was changed by another user",
                ),
            )
        }
        exception<GoneException> { call, cause ->
            call.respond(HttpStatusCode.Gone, ErrorResponse(cause.message ?: "Gone"))
        }
        exception<ServiceUnavailableException> { call, cause ->
            call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse(cause.message ?: "Service unavailable"))
        }
        exception<AuthFlowException> { call, cause ->
            call.respond(
                cause.statusCode,
                ErrorResponse(error = cause.message ?: cause.errorCode, errorCode = cause.errorCode),
            )
        }
        exception<Throwable> { call, cause ->
            logger.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse("Internal server error"),
            )
        }
    }
}

@OptIn(ExperimentalSerializationApi::class)
private fun Throwable.toReadableBodyMessage(): String = when (this) {
    is BadRequestException -> cause?.toReadableBodyMessage() ?: (message ?: "Malformed request body")
    is MissingFieldException -> "Missing required fields: ${missingFields.joinToString(", ")}"
    is JsonConvertException -> cause?.toReadableBodyMessage() ?: "Malformed request body"
    is ContentTransformationException -> cause?.toReadableBodyMessage() ?: "Malformed request body"
    else -> message ?: "Malformed request body"
}

@Serializable
data class ErrorResponse(
    val error: String,
    @SerialName("error_code") val errorCode: String? = null,
)

class AuthenticationException : RuntimeException()
class AuthorizationException : RuntimeException()
class NotFoundException(message: String) : RuntimeException(message)
class ConflictException(message: String) : RuntimeException(message)
class GoneException(message: String) : RuntimeException(message)
class ServiceUnavailableException(message: String) : RuntimeException(message)

/**
 * Auth flow errors that need to be machine-readable on the client.
 * The error code is a stable contract — see also [ru.yasno.api.service.AuthErrorCodes].
 */
class AuthFlowException(
    val errorCode: String,
    val statusCode: HttpStatusCode,
    message: String,
) : RuntimeException(message)
class VersionConflictException(
    val entityType: String,
    val entityId: String,
    val expectedVersion: Int?,
    val actualVersion: Int,
    val serverUpdatedAt: String? = null,
    val serverUpdatedBy: UserSummaryDto? = null,
    val conflictingFields: List<String> = emptyList(),
    message: String = "Entity was changed by another user",
) : RuntimeException(message)
