package ru.yasno.api.service

import io.ktor.http.HttpStatusCode
import ru.yasno.api.plugins.AuthFlowException

/**
 * Stable machine-readable error codes returned by the OAuth flows.
 * The Android client maps these codes 1:1 to UI states / localized strings.
 *
 * Do not rename existing codes — they are part of the API contract.
 */
object AuthErrorCodes {
    const val EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN = "existing_email_requires_password_login"
    const val ACCOUNT_NOT_FOUND_REGISTER_REQUIRED = "account_not_found_register_required"
    const val PROVIDER_ALREADY_LINKED = "provider_already_linked"
    const val PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT = "provider_already_linked_to_another_account"
    const val PROVIDER_EMAIL_MISMATCH = "provider_email_mismatch"
    const val PROVIDER_EMAIL_REQUIRED = "provider_email_required"
    const val CANNOT_UNLINK_LAST_LOGIN_METHOD = "cannot_unlink_last_login_method"
    const val PROVIDER_NOT_LINKED = "provider_not_linked"
    const val UNSUPPORTED_PROVIDER = "unsupported_provider"
    const val INVALID_OAUTH_MODE = "invalid_oauth_mode"
}

/** Valid values for [ru.yasno.api.model.GoogleAuthRequest.mode] / [ru.yasno.api.model.VkAuthRequest.mode]. */
enum class OAuthFlowMode {
    LOGIN,
    REGISTER;

    companion object {
        /** Parses an external string; null/blank ⇒ LOGIN (backward compatible). */
        fun parse(raw: String?): OAuthFlowMode {
            if (raw.isNullOrBlank()) return LOGIN
            return when (raw.trim().lowercase()) {
                "login" -> LOGIN
                "register" -> REGISTER
                else -> throw AuthFlowException(
                    errorCode = AuthErrorCodes.INVALID_OAUTH_MODE,
                    statusCode = HttpStatusCode.BadRequest,
                    message = "Unsupported OAuth mode: $raw",
                )
            }
        }
    }
}

/** Outcome returned by Google/VK [authenticate] — knowing isNewUser lets routes flag the response. */
data class OAuthAuthenticationOutcome(
    val user: ru.yasno.api.model.UserDto,
    val isNewUser: Boolean,
)
