package ru.yasno.api.service

import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import io.ktor.server.application.ApplicationEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.ResultRow
import ru.yasno.api.model.UserDto
import ru.yasno.api.model.Users
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ConflictException
import ru.yasno.api.plugins.ServiceUnavailableException
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.repository.toUserDto

class GoogleAuthService(
    private val verifier: GoogleIdentityVerifier?,
    private val userStore: GoogleAuthUserStore = ExposedGoogleAuthUserStore,
) {
    suspend fun authenticate(idToken: String): UserDto {
        val normalizedToken = idToken.trim()
        require(normalizedToken.isNotEmpty()) { "Google ID token is required" }

        val configuredVerifier = verifier
            ?: throw ServiceUnavailableException("Google auth is not configured")

        val account = configuredVerifier.verify(normalizedToken)
            ?.takeIf { it.subject.isNotBlank() && it.email.isNotBlank() }
            ?.let {
                it.copy(
                    subject = it.subject.trim(),
                    email = it.email.trim().lowercase(),
                )
            }
            ?: throw AuthenticationException()

        userStore.findByGoogleSub(account.subject)?.let { record ->
            if (!record.user.isActive) throw AuthorizationException()
            return record.user
        }

        val existingByEmail = userStore.findByEmail(account.email)
        if (existingByEmail != null) {
            if (!existingByEmail.user.isActive) throw AuthorizationException()
            if (existingByEmail.googleSub != null && existingByEmail.googleSub != account.subject) {
                throw ConflictException("This email is already linked to a different Google account")
            }
            if (!account.canSafelyLinkToPasswordAccount()) {
                throw ConflictException("Sign in with password before linking this Google account")
            }
            return userStore.linkGoogleSub(existingByEmail.user.id, account.subject)?.user
                ?: throw ConflictException("Unable to link Google account")
        }

        if (!account.emailVerified) {
            throw ConflictException("Google email must be verified")
        }

        return userStore.createGoogleUser(account).user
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

private fun VerifiedGoogleAccount.canSafelyLinkToPasswordAccount(): Boolean =
    emailVerified && (email.endsWith("@gmail.com", ignoreCase = true) || !hostedDomain.isNullOrBlank())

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
