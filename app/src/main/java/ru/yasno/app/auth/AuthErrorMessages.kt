package ru.yasno.app.auth

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ru.yasno.app.R
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Translates an auth-flow [Throwable] into a Russian, user-facing string.
 * Centralised so every auth ViewModel renders identical wording for the same backend `error_code`.
 *
 * Exposed as an interface so unit tests can supply a fake without an Android Context.
 */
interface AuthMessageResolver {
    fun resolve(error: Throwable, fallbackRes: Int? = null): String
}

@Singleton
class ContextAuthMessageResolver @Inject constructor(
    @ApplicationContext private val context: Context,
) : AuthMessageResolver {
    override fun resolve(error: Throwable, fallbackRes: Int?): String = when (error) {
        is AuthError.ExistingEmailRequiresPasswordLogin -> context.getString(R.string.auth_error_existing_email_requires_password_login)
        is AuthError.AccountNotFoundRegisterRequired -> context.getString(R.string.auth_error_account_not_found_register_required)
        is AuthError.ProviderAlreadyLinked -> context.getString(R.string.auth_error_provider_already_linked)
        is AuthError.ProviderAlreadyLinkedToAnotherAccount -> context.getString(R.string.auth_error_provider_already_linked_to_another_account)
        is AuthError.ProviderEmailMismatch -> context.getString(R.string.auth_error_provider_email_mismatch)
        is AuthError.ProviderEmailRequired -> context.getString(R.string.auth_error_provider_email_required)
        is AuthError.CannotUnlinkLastLoginMethod -> context.getString(R.string.auth_error_cannot_unlink_last_login_method)
        is AuthError.ProviderNotLinked -> context.getString(R.string.auth_error_provider_not_linked)
        is AuthError.OAuthNotConfigured -> context.getString(R.string.auth_error_oauth_not_configured)
        is AuthError.OAuthInvalidToken -> context.getString(R.string.auth_error_oauth_invalid_token)
        is AuthError.BackendUnavailable -> context.getString(R.string.auth_error_backend_unavailable)
        else -> error.message
            ?.takeIf { it.isNotBlank() && !it.matches(Regex("^[a-z_]+$")) }
            ?: fallbackRes?.let(context::getString)
            ?: context.getString(R.string.auth_error_generic)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthMessageResolverModule {
    @Binds
    @Singleton
    abstract fun bindAuthMessageResolver(impl: ContextAuthMessageResolver): AuthMessageResolver
}
