package ru.yasno.api.service

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import ru.yasno.api.model.UserDto
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ConflictException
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

        val user = service.authenticate("valid-token")

        assertEquals("user-1", user.id)
        assertEquals(0, store.createdCount)
        assertEquals(0, store.linkedCount)
    }

    @Test
    fun authenticate_createsUser_forNewVerifiedGoogleAccount() = runBlocking {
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

        val user = service.authenticate("valid-token")

        assertEquals("new@yasno.ru", user.email)
        assertEquals("Anna", user.firstName)
        assertEquals("Smirnova", user.lastName)
        assertEquals(1, store.createdCount)
    }

    @Test
    fun authenticate_linksExistingPasswordUser_forAuthoritativeGoogleEmail() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "student@gmail.com")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(
                googleAccount(subject = "google-3", email = "student@gmail.com"),
            ),
            userStore = store,
        )

        val user = service.authenticate("valid-token")

        assertEquals("user-1", user.id)
        assertEquals("google-3", assertNotNull(store.findByEmail("student@gmail.com")).googleSub)
        assertEquals(1, store.linkedCount)
    }

    @Test
    fun authenticate_rejectsExistingPasswordUser_whenGoogleEmailIsNotAuthoritative() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(googleRecord(userId = "user-1", email = "student@example.com")),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(
                googleAccount(subject = "google-4", email = "student@example.com"),
            ),
            userStore = store,
        )

        assertFailsWith<ConflictException> {
            service.authenticate("valid-token")
        }
        Unit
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
            service.authenticate("valid-token")
        }
        Unit
    }

    @Test
    fun authenticate_rejectsExistingEmailLinkedToDifferentGoogleAccount() = runBlocking {
        val store = InMemoryGoogleAuthUserStore(
            records = listOf(
                googleRecord(
                    userId = "user-1",
                    email = "student@gmail.com",
                    googleSub = "google-other",
                ),
            ),
        )
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(googleAccount(subject = "google-5", email = "student@gmail.com")),
            userStore = store,
        )

        assertFailsWith<ConflictException> {
            service.authenticate("valid-token")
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

        assertFailsWith<ConflictException> {
            service.authenticate("valid-token")
        }
        Unit
    }

    @Test
    fun authenticate_rejectsInvalidToken() = runBlocking {
        val service = GoogleAuthService(
            verifier = FixedGoogleVerifier(account = null),
            userStore = InMemoryGoogleAuthUserStore(),
        )

        assertFailsWith<AuthenticationException> {
            service.authenticate("invalid-token")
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
            service.authenticate(" ")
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
            service.authenticate("valid-token")
        }
        Unit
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
