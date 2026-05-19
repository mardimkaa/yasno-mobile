package ru.yasno.api.service

import io.ktor.http.HttpStatusCode
import ru.yasno.api.model.AuthLinksResponse
import ru.yasno.api.plugins.AuthFlowException
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.repository.UserRepository

/** Snapshot of the user's enabled sign-in methods. */
data class AuthMethodsSnapshot(
    val hasPassword: Boolean,
    val googleLinked: Boolean,
    val vkLinked: Boolean,
) {
    val total: Int get() = listOf(hasPassword, googleLinked, vkLinked).count { it }
    fun toResponse(): AuthLinksResponse = AuthLinksResponse(
        vkLinked = vkLinked,
        googleLinked = googleLinked,
        hasPassword = hasPassword,
    )

    companion object {
        fun fromResponse(response: AuthLinksResponse): AuthMethodsSnapshot = AuthMethodsSnapshot(
            hasPassword = response.hasPassword,
            googleLinked = response.googleLinked,
            vkLinked = response.vkLinked,
        )
    }
}

/** Provider identifier accepted by /api/v1/users/me/auth-links/{provider}. */
enum class AuthProvider(val externalName: String) {
    GOOGLE("google"),
    VK("vk");

    companion object {
        fun parse(raw: String?): AuthProvider {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return values().firstOrNull { it.externalName == normalized }
                ?: throw AuthFlowException(
                    errorCode = AuthErrorCodes.UNSUPPORTED_PROVIDER,
                    statusCode = HttpStatusCode.BadRequest,
                    message = "Unsupported provider: $raw",
                )
        }
    }
}

/**
 * Centralises rules that span both Google and VK link/unlink flows so neither
 * service has to re-implement them (and so the "last login method" check is
 * impossible to forget in a new endpoint).
 */
object AuthProviderService {

    fun snapshot(userId: String): AuthMethodsSnapshot {
        val row = UserRepository.findByIdRow(userId) ?: throw AuthenticationException()
        return AuthMethodsSnapshot(
            hasPassword = row[ru.yasno.api.model.Users.hasPassword],
            googleLinked = row[ru.yasno.api.model.Users.googleSub] != null,
            vkLinked = row[ru.yasno.api.model.Users.vkSub] != null,
        )
    }

    /** Throws [AuthFlowException] when unlinking [provider] would leave the user with no way to log in. */
    fun ensureCanUnlink(snapshot: AuthMethodsSnapshot, provider: AuthProvider) {
        val remaining = when (provider) {
            AuthProvider.GOOGLE -> snapshot.copy(googleLinked = false).total
            AuthProvider.VK -> snapshot.copy(vkLinked = false).total
        }
        if (remaining <= 0) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.CANNOT_UNLINK_LAST_LOGIN_METHOD,
                statusCode = HttpStatusCode.Conflict,
                message = "Cannot unlink the last login method",
            )
        }
    }

    /** Throws [AuthFlowException] when [provider] is not currently linked to the user. */
    fun ensureProviderLinked(snapshot: AuthMethodsSnapshot, provider: AuthProvider) {
        val linked = when (provider) {
            AuthProvider.GOOGLE -> snapshot.googleLinked
            AuthProvider.VK -> snapshot.vkLinked
        }
        if (!linked) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_NOT_LINKED,
                statusCode = HttpStatusCode.Conflict,
                message = "Provider is not linked to this account",
            )
        }
    }
}
