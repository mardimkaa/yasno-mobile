package ru.yasno.api.service

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ru.yasno.api.model.UserDto
import ru.yasno.api.model.VkAuthRequest
import ru.yasno.api.plugins.AuthFlowException
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ServiceUnavailableException

class VkAuthServiceTest {

    @Test
    fun authenticate_returnsExistingUser_forKnownVkSubject() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(
                vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-1"),
            ),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val outcome = service.authenticate(vkRequest(), OAuthFlowMode.LOGIN)

        assertEquals("user-1", outcome.user.id)
        assertFalse(outcome.isNewUser)
        assertEquals(0, store.createdCount)
    }

    @Test
    fun authenticate_createsUser_forNewVkAccount_inRegisterMode() = runBlocking {
        val store = InMemoryVkAuthUserStore()
        val service = VkAuthService(
            verifier = FixedVkVerifier(
                vkAccount(
                    subject = "vk-2",
                    email = "new@yasno.ru",
                    firstName = "Anna",
                    lastName = "Smirnova",
                ),
            ),
            userStore = store,
        )

        val outcome = service.authenticate(vkRequest(), OAuthFlowMode.REGISTER)

        assertEquals("new@yasno.ru", outcome.user.email)
        assertTrue(outcome.isNewUser)
        assertEquals(1, store.createdCount)
    }

    @Test
    fun authenticate_rejectsNewVkAccount_inLoginMode() = runBlocking {
        val store = InMemoryVkAuthUserStore()
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-2", email = "new@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.authenticate(vkRequest(), OAuthFlowMode.LOGIN)
        }
        assertEquals(AuthErrorCodes.ACCOUNT_NOT_FOUND_REGISTER_REQUIRED, error.errorCode)
    }

    @Test
    fun authenticate_rejectsExistingPasswordUser_withSameEmail() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-3", email = "student@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.authenticate(vkRequest(), OAuthFlowMode.REGISTER)
        }
        assertEquals(AuthErrorCodes.EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN, error.errorCode)
    }

    @Test
    fun authenticate_rejectsExistingVkUser_whenUserIsInactive() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(
                vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-1", isActive = false),
            ),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<AuthorizationException> {
            service.authenticate(vkRequest(), OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_rejectsNewVkUser_whenEmailIsMissing() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-4", email = null)),
            userStore = InMemoryVkAuthUserStore(),
        )

        val error = assertFailsWith<AuthFlowException> {
            service.authenticate(vkRequest(), OAuthFlowMode.REGISTER)
        }
        assertEquals(AuthErrorCodes.PROVIDER_EMAIL_REQUIRED, error.errorCode)
    }

    @Test
    fun authenticate_rejectsInvalidVkAuthData() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(account = null),
            userStore = InMemoryVkAuthUserStore(),
        )

        assertFailsWith<AuthenticationException> {
            service.authenticate(vkRequest(), OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_rejectsBlankRequest() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-5", email = "student@yasno.ru")),
            userStore = InMemoryVkAuthUserStore(),
        )

        assertFailsWith<IllegalArgumentException> {
            service.authenticate(vkRequest(code = " "), OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun authenticate_returnsServiceUnavailable_whenVerifierIsNotConfigured() = runBlocking {
        val service = VkAuthService(
            verifier = null,
            userStore = InMemoryVkAuthUserStore(),
        )

        assertFailsWith<ServiceUnavailableException> {
            service.authenticate(vkRequest(), OAuthFlowMode.LOGIN)
        }
        Unit
    }

    @Test
    fun linkToCurrentUser_linksUser_whenVkEmailMatches() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        service.linkToCurrentUser("user-1", vkRequest())

        assertEquals("vk-1", store.recordsByUserId["user-1"]?.vkSub)
    }

    @Test
    fun linkToCurrentUser_rejects_whenSameVkAlreadyLinkedToSameAccount() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-1")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenVkLinkedToAnotherUser() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(
                vkRecord(userId = "user-1", email = "student@yasno.ru"),
                vkRecord(userId = "user-2", email = "other@yasno.ru", vkSub = "vk-1"),
            ),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenCurrentAccountLinkedToDifferentVk() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-old")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        assertEquals(AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejects_whenVkEmailDoesNotMatch() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "other@yasno.ru")),
            userStore = store,
        )

        val error = assertFailsWith<AuthFlowException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        assertEquals(AuthErrorCodes.PROVIDER_EMAIL_MISMATCH, error.errorCode)
    }

    @Test
    fun linkToCurrentUser_rejectsMissingVkConfig() = runBlocking {
        val service = VkAuthService(
            verifier = null,
            userStore = InMemoryVkAuthUserStore(
                records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
            ),
        )

        assertFailsWith<ServiceUnavailableException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkToCurrentUser_rejectsInactiveCurrentUser() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru", isActive = false)),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<AuthorizationException> {
            service.linkToCurrentUser("user-1", vkRequest())
        }
        Unit
    }
}

private class FixedVkVerifier(
    private val account: VerifiedVkAccount?,
) : VkIdentityVerifier {
    override suspend fun verify(authorizationCode: VkAuthorizationCode): VerifiedVkAccount? = account
}

private class InMemoryVkAuthUserStore(
    records: List<VkAuthUserRecord> = emptyList(),
) : VkAuthUserStore {
    val recordsByUserId: MutableMap<String, VkAuthUserRecord> =
        records.associateBy { it.user.id }.toMutableMap()
    var createdCount: Int = 0
        private set

    override fun findByUserId(userId: String): VkAuthUserRecord? =
        recordsByUserId[userId]

    override fun findByVkSub(vkSub: String): VkAuthUserRecord? =
        recordsByUserId.values.firstOrNull { it.vkSub == vkSub }

    override fun findByEmail(email: String): VkAuthUserRecord? =
        recordsByUserId.values.firstOrNull { it.user.email == email }

    override fun linkVkSub(userId: String, vkSub: String): VkAuthUserRecord? {
        val current = recordsByUserId[userId] ?: return null
        val updated = current.copy(vkSub = vkSub)
        recordsByUserId[userId] = updated
        return updated
    }

    override fun createVkUser(account: VerifiedVkAccount): VkAuthUserRecord {
        val record = vkRecord(
            userId = "created-${createdCount + 1}",
            email = requireNotNull(account.email),
            vkSub = account.subject,
            firstName = account.firstName ?: "new",
            lastName = account.lastName ?: "VK",
        )
        recordsByUserId[record.user.id] = record
        createdCount += 1
        return record
    }
}

private fun vkRequest(
    code: String = "vk-code",
    deviceId: String = "vk-device",
    codeVerifier: String = "vk-code-verifier",
): VkAuthRequest =
    VkAuthRequest(
        code = code,
        deviceId = deviceId,
        codeVerifier = codeVerifier,
    )

private fun vkAccount(
    subject: String,
    email: String?,
    firstName: String? = "Student",
    lastName: String? = "VK",
): VerifiedVkAccount =
    VerifiedVkAccount(
        subject = subject,
        email = email,
        firstName = firstName,
        lastName = lastName,
    )

private fun vkRecord(
    userId: String,
    email: String,
    vkSub: String? = null,
    firstName: String = "Ivan",
    lastName: String = "Petrov",
    isActive: Boolean = true,
): VkAuthUserRecord =
    VkAuthUserRecord(
        user = UserDto(
            id = userId,
            email = email,
            firstName = firstName,
            lastName = lastName,
            role = "student",
            isActive = isActive,
        ),
        vkSub = vkSub,
    )
