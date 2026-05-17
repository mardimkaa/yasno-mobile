package ru.yasno.api.service

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import ru.yasno.api.model.UserDto
import ru.yasno.api.model.VkAuthRequest
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ConflictException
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

        val user = service.authenticate(vkRequest())

        assertEquals("user-1", user.id)
        assertEquals(0, store.createdCount)
    }

    @Test
    fun authenticate_createsUser_forNewVkAccount() = runBlocking {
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

        val user = service.authenticate(vkRequest())

        assertEquals("new@yasno.ru", user.email)
        assertEquals("Anna", user.firstName)
        assertEquals("Smirnova", user.lastName)
        assertEquals(1, store.createdCount)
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

        assertFailsWith<ConflictException> {
            service.authenticate(vkRequest())
        }
        Unit
    }

    @Test
    fun authenticate_rejectsExistingVkUser_whenUserIsInactive() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(
                vkRecord(
                    userId = "user-1",
                    email = "student@yasno.ru",
                    vkSub = "vk-1",
                    isActive = false,
                ),
            ),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<AuthorizationException> {
            service.authenticate(vkRequest())
        }
        Unit
    }

    @Test
    fun authenticate_rejectsNewVkUser_whenEmailIsMissing() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-4", email = null)),
            userStore = InMemoryVkAuthUserStore(),
        )

        assertFailsWith<ConflictException> {
            service.authenticate(vkRequest())
        }
        Unit
    }

    @Test
    fun authenticate_rejectsInvalidVkAuthData() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(account = null),
            userStore = InMemoryVkAuthUserStore(),
        )

        assertFailsWith<AuthenticationException> {
            service.authenticate(vkRequest())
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
            service.authenticate(vkRequest(code = " "))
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
            service.authenticate(vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_linksCurrentUser_whenVkEmailMatches() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val linked = service.linkVk("user-1", vkRequest())

        assertEquals("user-1", linked.user.id)
        assertEquals("vk-1", linked.vkSub)
    }

    @Test
    fun linkVk_returnsCurrentUser_whenSameVkAlreadyLinked() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-1")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        val linked = service.linkVk("user-1", vkRequest())

        assertEquals("vk-1", linked.vkSub)
    }

    @Test
    fun linkVk_allowsMissingVkEmail() = runBlocking {
        val store = InMemoryVkAuthUserStore(
            records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
        )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = null)),
            userStore = store,
        )

        val linked = service.linkVk("user-1", vkRequest())

        assertEquals("vk-1", linked.vkSub)
    }

    @Test
    fun linkVk_rejectsMissingVkConfig() = runBlocking {
        val service = VkAuthService(
            verifier = null,
            userStore =
                InMemoryVkAuthUserStore(
                    records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
                ),
        )

        assertFailsWith<ServiceUnavailableException> {
            service.linkVk("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_rejectsInvalidVkAuthData() = runBlocking {
        val service = VkAuthService(
            verifier = FixedVkVerifier(account = null),
            userStore =
                InMemoryVkAuthUserStore(
                    records = listOf(vkRecord(userId = "user-1", email = "student@yasno.ru")),
                ),
        )

        assertFailsWith<AuthenticationException> {
            service.linkVk("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_rejectsInactiveCurrentUser() = runBlocking {
        val store =
            InMemoryVkAuthUserStore(
                records =
                    listOf(
                        vkRecord(
                            userId = "user-1",
                            email = "student@yasno.ru",
                            isActive = false,
                        ),
                    ),
            )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<AuthorizationException> {
            service.linkVk("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_rejectsVkAlreadyLinkedToAnotherUser() = runBlocking {
        val store =
            InMemoryVkAuthUserStore(
                records =
                    listOf(
                        vkRecord(userId = "user-1", email = "student@yasno.ru"),
                        vkRecord(userId = "user-2", email = "other@yasno.ru", vkSub = "vk-1"),
                    ),
            )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<ConflictException> {
            service.linkVk("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_rejectsCurrentAccountLinkedToDifferentVk() = runBlocking {
        val store =
            InMemoryVkAuthUserStore(
                records =
                    listOf(
                        vkRecord(userId = "user-1", email = "student@yasno.ru", vkSub = "vk-old"),
                    ),
            )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "student@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<ConflictException> {
            service.linkVk("user-1", vkRequest())
        }
        Unit
    }

    @Test
    fun linkVk_rejectsVkEmailMismatch() = runBlocking {
        val store =
            InMemoryVkAuthUserStore(
                records =
                    listOf(
                        vkRecord(userId = "user-1", email = "student@yasno.ru"),
                    ),
            )
        val service = VkAuthService(
            verifier = FixedVkVerifier(vkAccount(subject = "vk-1", email = "other@yasno.ru")),
            userStore = store,
        )

        assertFailsWith<ConflictException> {
            service.linkVk("user-1", vkRequest())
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
    private val recordsByUserId = records.associateBy { it.user.id }.toMutableMap()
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
