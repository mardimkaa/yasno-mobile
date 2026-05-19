package ru.yasno.api.service

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ru.yasno.api.model.UserDto
import ru.yasno.api.plugins.AuthFlowException
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ServiceUnavailableException

class GoogleAuthServiceTest {

    @Test
    fun authenticate_returnsExistingUser_forKnownGoogleSubject() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(
                googleRecord(userId = "user-1", email = "student@yasno.ru", googleSub = "google-1"),
            ),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val outcome = service.authenticate("valid-token", OAuthFlowMode.LOGIN)

        assertEquals("user-1", outcome.user.id)
        assertFalse(outcome.isNewUser)
        assertEquals(0, store.createdCount)
        assertEquals(0, store.linkedCount)
    }

    @Test
    fun authenticate_createsUser_forNewVerifiedGoogleAccount_inRegisterMode() = runBlocking {
        val store = InMemoryGoogleAuthUserStore()
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(
                googleAccount(
                    subject = "google-2",
                    email = "new@yasno.ru",
                    givenName = "Anna",
                    familyName = "Smirnova",
                ),
            ),
            userStore = store,
        )

        val outcome = service.authenticate("valid-token", OAuthFlowMode.REGISTER)

        assertEquals("new@yasno.ru", outcome.user.email)
        assertTrue(outcome.isNewUser)
        assertEquals(1, store.createdCount)
    }

    @Test
    fun authenticate_rejectsNewGoogleAccount_inLoginMode() = runBlocking {
        val store = InMemoryGoogleAuthUserStore()
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-2", email = "new@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.authenticate("valid-token", OAuthFlowMode.LOGIN)
        }
        assertEquals(AuthErrorCodes.ACCOUNT_NOT_FOUND_REGISTER_REQUIRED, error.errorCode)
    }

    @Test
    fun authenticate_rejectsExistingEmailWithoutGoogleLink_inEitherMode() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "student@gmail.com")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-3", email = "student@gmail.com")),
            userStore = store,
        )

        val loginError = assertFailsWith<AuthFlowException> {
            service.authenticate("valid-token", OAuthFlowMode.LOGIN)
        }
        val registerError = assertFailsWith<AuthFlowException> {
            service.authenticate("valid-token", OAuthFlowMode.REGISTER)
        }
        assertEquals(AuthErrorCodes.EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN, loginError.errorCode)
        assertEquals(AuthErrorCodes.EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN, registerError.errorCode)
        // Most importantly: Google was NEVER auto-linked to the existing account.
        assertEquals(0, store.linkedCount)
    }

    @Test
    fun authenticate_rejectsExistingGoogleUser_whenUserIsInactive() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(
                googleRecord(
                    userId = "user-1",
                    email = "student@gmail.com",
                    googleSub = "google-1",
                    isActive = false,
                ),
            ),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "student@gmail.com")),
            userStore = store,
        )

        assertFailsWith<AuthorizationException> {
            service.authenticate("valid-token", OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_rejectsNewGoogleUser_whenEmailIsNotVerified() = runBlocking {
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(
                googleAccount(
                    subject = "google-6",
                    email = "new@gmail.com",
                    emailVerified = false,
                ),
            ),
            userStore = InMemoryGoogleAuthUserStore(),
        )

        val error = assertFailsWith<AuthFlowException> {
            service.authenticate("valid-token", OAuthFlowMode.REGISTER)
        }
        assertEquals(AuthErrorCodes.PROVIDER_EMAIL_REQUIRED, error.errorCode)
    }

    @Test
    fun authenticate_rejectsInvalidToken() = runBlocking {
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(account = null),
            userStore = InMemoryGoogleAuthUserStore(),
        )

        assertFailsWith<AuthenticationException> {
            service.authenticate("invalid-token", OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_rejectsBlankToken() = runBlocking {
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-5", email = "student@gmail.com")),
            userStore = InMemoryGoogleAuthUserStore(),
        )

        assertFailsWith<IllegalArgumentException> {
            service.authenticate(" ", OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_returnsServiceUnavailable_whenVerifierIsNotConfigured() = runBlocking {
        val service = GoogleAuthService(
            verifier = null,
            userStore = InMemoryGoogleAuthUserStore(),
        )

        assertFailsWith<ServiceUnavailableException> {
            service.authenticate("valid-token", OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun linkToCurrentUser_succeeds_whenEmailMatchesAndUnlinked() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "student@yasno.ru")),
            userStore = store,
        )

        service.linkToCurrentUser("user-1", "valid-token")

        assertEquals("google-1", store.findByGoogleSub("google-1")?.googleSub)
        assertEquals(1, store.linkedCount)
    }

    @Test
    fun linkToCurrentUser_rejects_whenSameGoogleAlreadyLinked() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "s@yasno.ru", googleSub = "google-1")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "s@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", "valid-token")
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenAnotherGoogleAlreadyOnSameAccount() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "s@yasno.ru", googleSub = "google-old")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-new", email = "s@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", "valid-token")
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenGoogleSubLinkedToOtherAccount() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(
                googleRecord(userId = "user-1", email = "first@yasno.ru"),
                googleRecord(userId = "user-2", email = "second@yasno.ru", googleSub = "google-1"),
            ),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "first@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", "valid-token")
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenEmailDoesNotMatch() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "s@yasno.ru")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-1", email = "other@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", "valid-token")
        }
        assertEquals(AuthErrorCodes.PROVIDER_EMAIL_MISMATCH, error.errorCode)
    }
}

private class FixedGoogleVerifier(
    private val account: VerifiedGoogleAccount?,
) : GoogleIdentityVerifier {
    override suspend fun verify(idToken: String): VerifiedGoogleAccount? = account
}

private class InMemoryGoogleAuthUserStore(
    records: List<GoogleAuthUserRecord> = emptyList(),
) : GoogleAuthUserStore {
    private val recordsByUserId = records.associateBy { it.user.id }.toMutableMap()
    var createdCount: Int = 0
        private set
    var linkedCount: Int = 0
        private set

    override fun findByUserId(userId: String): GoogleAuthUserRecord? =
        recordsByUserId[userId]

    override fun findByGoogleSub(googleSub: String): GoogleAuthUserRecord? =
        recordsByUserId.values.firstOrNull { it.googleSub == googleSub }

    override fun findByEmail(email: String): GoogleAuthUserRecord? =
        recordsByUserId.values.firstOrNull { it.user.email == email }

    override fun linkGoogleSub(userId: String, googleSub: String): GoogleAuthUserRecord? {
        val current = recordsByUserId[userId] ?: return null
        val linked = current.copy(googleSub = googleSub)
        recordsByUserId[userId] = linked
        linkedCount += 1
        return linked
    }

    override fun createGoogleUser(account: VerifiedGoogleAccount): GoogleAuthUserRecord {
        val record = googleRecord(
            userId = "created-${createdCount + 1}",
            email = account.email,
            googleSub = account.subject,
            firstName = account.givenName ?: "new",
            lastName = account.familyName ?: "Google",
        )
        recordsByUserId[record.user.id] = record
        createdCount += 1
        return record
    }
}

private fun googleAccount(
    subject: String,
    email: String,
    emailVerified: Boolean = true,
    givenName: String? = "Student",
    familyName: String? = "Google",
    hostedDomain: String? = null,
): VerifiedGoogleAccount =
    VerifiedGoogleAccount(
        subject = subject,
        email = email,
        emailVerified = emailVerified,
        givenName = givenName,
        familyName = familyName,
        hostedDomain = hostedDomain,
    )

private fun googleRecord(
    userId: String,
    email: String,
    googleSub: String? = null,
    firstName: String = "Ivan",
    lastName: String = "Petrov",
    isActive: Boolean = true,
): GoogleAuthUserRecord =
    GoogleAuthUserRecord(
        user = UserDto(
            id = userId,
            email = email,
            firstName = firstName,
            lastName = lastName,
            role = "student",
            isActive = isActive,
        ),
        googleSub = googleSub,
    )
