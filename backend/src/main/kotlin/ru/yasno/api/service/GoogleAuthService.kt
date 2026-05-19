package ru.yasno.api.service

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.ResultRow
import ru.yasno.api.model.UserDto
import ru.yasno.api.model.Users
import ru.yasno.api.plugins.AuthFlowException
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ServiceUnavailableException
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.repository.toUserDto

class GoogleAuthService(
    private val verifier: GoogleIdentityVerifier?,
    private val userStore: GoogleAuthUserStore = ExposedGoogleAuthUserStore,
) {
    /**
     * Verifies a Google ID token and returns the authenticated user.
     * Behaviour depends on [mode]:
     *  - LOGIN    — only existing accounts; unknown email throws account_not_found_register_required.
     *  - REGISTER — creates a new account; collision with an existing email (without Google linked)
     *               throws existing_email_requires_password_login.
     * The previous "silent link to a password account" behaviour has been removed: linking now
     * happens only via the explicit POST /users/me/auth-links/google endpoint.
     */
    suspend fun authenticate(idToken: String, mode: OAuthFlowMode = OAuthFlowMode.LOGIN): OAuthAuthenticationOutcome {
        val account = verifyAccount(idToken)

        userStore.findByGoogleSub(account.subject)?.let { record ->
            if (!record.user.isActive) throw AuthorizationException()
            return OAuthAuthenticationOutcome(user = record.user, isNewUser = false)
        }

        val existingByEmail = userStore.findByEmail(account.email)
        if (existingByEmail != null) {
            if (!existingByEmail.user.isActive) throw AuthorizationException()
            // The email is taken but Google is NOT linked to that account → never auto-link.
            // The user must first sign in with their password and link Google from settings.
            throw AuthFlowException(
                errorCode = AuthErrorCodes.EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN,
                statusCode = HttpStatusCode.Conflict,
                message = "Email is already registered. Sign in with password and link Google in settings.",
            )
        }

        if (mode == OAuthFlowMode.LOGIN) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.ACCOUNT_NOT_FOUND_REGISTER_REQUIRED,
                statusCode = HttpStatusCode.NotFound,
                message = "No account found for this Google identity. Register first.",
            )
        }

        if (!account.emailVerified) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_EMAIL_REQUIRED,
                statusCode = HttpStatusCode.Conflict,
                message = "Google email must be verified",
            )
        }

        val created = userStore.createGoogleUser(account).user
        return OAuthAuthenticationOutcome(user = created, isNewUser = true)
    }

    /**
     * Attaches the verified Google identity to an authenticated user.
     * The route layer is responsible for returning the refreshed link state to the caller.
     */
    suspend fun linkToCurrentUser(userId: String, idToken: String) {
        val normalizedUserId = userId.trim()
        require(normalizedUserId.isNotEmpty()) { "User ID is required" }

        val currentUser = userStore.findByUserId(normalizedUserId)
            ?: throw AuthenticationException()
        if (!currentUser.user.isActive) throw AuthorizationException()

        val account = verifyAccount(idToken)

        currentUser.googleSub?.let { existing ->
            if (existing == account.subject) {
                throw AuthFlowException(
                    errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED,
                    statusCode = HttpStatusCode.Conflict,
                    message = "Google is already linked to this account",
                )
            }
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                statusCode = HttpStatusCode.Conflict,
                message = "This account is already linked to a different Google identity",
            )
        }

        userStore.findByGoogleSub(account.subject)?.let { otherUser ->
            if (otherUser.user.id != currentUser.user.id) {
                throw AuthFlowException(
                    errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                    statusCode = HttpStatusCode.Conflict,
                    message = "This Google identity is already linked to another account",
                )
            }
        }

        if (!account.email.equals(currentUser.user.email, ignoreCase = true)) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_EMAIL_MISMATCH,
                statusCode = HttpStatusCode.Conflict,
                message = "Google email does not match the current account",
            )
        }

        userStore.linkGoogleSub(currentUser.user.id, account.subject)
            ?: throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                statusCode = HttpStatusCode.Conflict,
                message = "Unable to link Google identity",
            )
    }

    private suspend fun verifyAccount(idToken: String): VerifiedGoogleAccount {
        val normalizedToken = idToken.trim()
        require(normalizedToken.isNotEmpty()) { "Google ID token is required" }

        val configuredVerifier = verifier
            ?: throw ServiceUnavailableException("Google auth is not configured")

        return configuredVerifier.verify(normalizedToken)
            ?.takeIf { it.subject.isNotBlank() && it.email.isNotBlank() }
            ?.let {
                it.copy(
                    subject = it.subject.trim(),
                    email = it.email.trim().lowercase(),
                )
            }
            ?: throw AuthenticationException()
    }

    companion object {
        fun default(environment: ApplicationEnvironment? = null): GoogleAuthService {
            val clientIds = resolveClientIds(
                envClientIds = System.getenv("GOOGLE_CLIENT_IDS"),
                configClientIds = environment?.config?.propertyOrNull("google.auth.clientIds")?.getString(),
            )
            val verifier = clientIds
                .takeIf { it.isNotEmpty() }
                ?.let(::GoogleApiClientIdentityVerifier)
            return GoogleAuthService(verifier)
        }

        internal fun resolveClientIds(envClientIds: String?, configClientIds: String?): List<String> =
            (envClientIds ?: configClientIds)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
    }
}

interface GoogleIdentityVerifier {
    suspend fun verify(idToken: String): VerifiedGoogleAccount?
}

data class VerifiedGoogleAccount(
    val subject: String,
    val email: String,
    val emailVerified: Boolean,
    val givenName: String? = null,
    val familyName: String? = null,
    val name: String? = null,
    val pictureUrl: String? = null,
    val hostedDomain: String? = null,
)

data class GoogleAuthUserRecord(
    val user: UserDto,
    val googleSub: String?,
)

interface GoogleAuthUserStore {
    fun findByUserId(userId: String): GoogleAuthUserRecord?
    fun findByGoogleSub(googleSub: String): GoogleAuthUserRecord?
    fun findByEmail(email: String): GoogleAuthUserRecord?
    fun linkGoogleSub(userId: String, googleSub: String): GoogleAuthUserRecord?
    fun createGoogleUser(account: VerifiedGoogleAccount): GoogleAuthUserRecord
}

private class GoogleApiClientIdentityVerifier(
    clientIds: List<String>,
) : GoogleIdentityVerifier {
    private val verifier = GoogleIdTokenVerifier.Builder(
        NetHttpTransport(),
        GsonFactory.getDefaultInstance(),
    )
        .setAudience(clientIds)
        .build()

    override suspend fun verify(idToken: String): VerifiedGoogleAccount? = withContext(Dispatchers.IO) {
        verifier.verify(idToken)?.payload?.let { payload ->
            VerifiedGoogleAccount(
                subject = payload.subject.orEmpty(),
                email = payload.email.orEmpty(),
                emailVerified = payload.emailVerified == true,
                givenName = payload["given_name"] as? String,
                familyName = payload["family_name"] as? String,
                name = payload["name"] as? String,
                pictureUrl = payload["picture"] as? String,
                hostedDomain = payload.hostedDomain,
            )
        }
    }
}

private object ExposedGoogleAuthUserStore : GoogleAuthUserStore {
    override fun findByUserId(userId: String): GoogleAuthUserRecord? =
        UserRepository.findByIdRow(userId)?.toGoogleAuthUserRecord()

    override fun findByGoogleSub(googleSub: String): GoogleAuthUserRecord? =
        UserRepository.findByGoogleSub(googleSub)?.toGoogleAuthUserRecord()

    override fun findByEmail(email: String): GoogleAuthUserRecord? =
        UserRepository.findByEmail(email)?.toGoogleAuthUserRecord()

    override fun linkGoogleSub(userId: String, googleSub: String): GoogleAuthUserRecord? {
        UserRepository.linkGoogleSub(userId, googleSub) ?: return null
        return UserRepository.findByGoogleSub(googleSub)?.toGoogleAuthUserRecord()
    }

    override fun createGoogleUser(account: VerifiedGoogleAccount): GoogleAuthUserRecord {
        val name = account.toUserName()
        val user = UserRepository.createGoogleUser(
            email = account.email,
            googleSub = account.subject,
            firstName = name.firstName,
            lastName = name.lastName,
            middleName = null,
            profileImageUrl = account.pictureUrl?.takeIf { it.isNotBlank() },
        )
        return GoogleAuthUserRecord(user = user, googleSub = account.subject)
    }
}

private data class GoogleUserName(
    val firstName: String,
    val lastName: String,
)

private fun VerifiedGoogleAccount.toUserName(): GoogleUserName {
    val trimmedGiven = givenName?.trim()?.takeIf { it.isNotBlank() }
    val trimmedFamily = familyName?.trim()?.takeIf { it.isNotBlank() }
    val fullNameParts = name
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.filter { it.isNotBlank() }
        .orEmpty()
    val fallbackFirst = email.substringBefore("@").trim().takeIf { it.isNotBlank() } ?: "Google"

    return GoogleUserName(
        firstName = (trimmedGiven ?: fullNameParts.firstOrNull() ?: fallbackFirst).take(100),
        lastName = (trimmedFamily ?: fullNameParts.drop(1).joinToString(" ").takeIf { it.isNotBlank() } ?: "Google")
            .take(100),
    )
}

private fun ResultRow.toGoogleAuthUserRecord(): GoogleAuthUserRecord =
    GoogleAuthUserRecord(
        user = toUserDto(),
        googleSub = this[Users.googleSub],
    )
