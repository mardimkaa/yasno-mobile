package ru.yasno.api.service

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PasswordResetServiceTest {

    @Test
    fun requestReset_existingUser_invalidatesOldTokens_andSendsLink() {
        val tokenStore = InMemoryPasswordResetTokenStore()
        val emailSender = CollectingEmailService()
        val clock = Clock.fixed(Instant.parse("2026-04-13T12:00:00Z"), ZoneOffset.UTC)
        val service = PasswordResetService(
            findUserByEmail = { email -> if (email == "student@yasno.ru") PasswordResetUser("user-1", email) else null },
            updatePasswordHash = { _, _ -> true },
            revokeAllRefreshTokens = { },
            tokenStore = tokenStore,
            emailService = emailSender,
            clock = clock,
            resetBaseUrl = "https://yasno.ru",
            tokenGenerator = { "valid-reset-token-1234567890ABCDE" },
        )

        service.requestReset("student@yasno.ru", "127.0.0.1", "JUnit")

        assertEquals(1, tokenStore.tokens.size)
        assertEquals("student@yasno.ru", emailSender.recipientEmail)
        assertTrue(emailSender.resetLink!!.contains("https://yasno.ru/reset-password?token=valid-reset-token-1234567890ABCDE"))
    }

    @Test
    fun requestReset_unknownUser_isNoOp() {
        val tokenStore = InMemoryPasswordResetTokenStore()
        val emailSender = CollectingEmailService()
        val service = PasswordResetService(
            findUserByEmail = { null },
            updatePasswordHash = { _, _ -> true },
            revokeAllRefreshTokens = { },
            tokenStore = tokenStore,
            emailService = emailSender,
            tokenGenerator = { "valid-reset-token-1234567890ABCDE" },
        )

        service.requestReset("missing@yasno.ru", null, null)

        assertTrue(tokenStore.tokens.isEmpty())
        assertEquals(null, emailSender.recipientEmail)
    }

    @Test
    fun validateToken_returnsExpiredForConsumedToken() {
        val now = Instant.parse("2026-04-13T12:00:00Z")
        val tokenStore = InMemoryPasswordResetTokenStore(
            mutableListOf(
                StoredToken(
                    id = "token-1",
                    userId = "user-1",
                    tokenHash = PasswordResetService.hashTokenForTest("valid-reset-token-1234567890ABCDE"),
                    expiresAt = now.plusSeconds(300),
                    consumedAt = now,
                ),
            ),
        )
        val service = PasswordResetService(
            findUserByEmail = { null },
            updatePasswordHash = { _, _ -> true },
            revokeAllRefreshTokens = { },
            tokenStore = tokenStore,
            emailService = CollectingEmailService(),
            clock = Clock.fixed(now, ZoneOffset.UTC),
        )

        val result = service.validateToken("valid-reset-token-1234567890ABCDE")

        assertEquals(PasswordResetValidationResult.ExpiredOrUsed, result)
    }

    @Test
    fun confirmReset_updatesPassword_andRevokesSessions() {
        val now = Instant.parse("2026-04-13T12:00:00Z")
        val tokenStore = InMemoryPasswordResetTokenStore(
            mutableListOf(
                StoredToken(
                    id = "token-1",
                    userId = "user-1",
                    tokenHash = PasswordResetService.hashTokenForTest("valid-reset-token-1234567890ABCDE"),
                    expiresAt = now.plusSeconds(300),
                    consumedAt = null,
                ),
            ),
        )
        var updatedHash: String? = null
        var revokedUserId: String? = null
        val service = PasswordResetService(
            findUserByEmail = { null },
            updatePasswordHash = { userId, hash ->
                if (userId == "user-1") {
                    updatedHash = hash
                    true
                } else {
                    false
                }
            },
            revokeAllRefreshTokens = { userId -> revokedUserId = userId },
            tokenStore = tokenStore,
            emailService = CollectingEmailService(),
            clock = Clock.fixed(now, ZoneOffset.UTC),
        )

        val result = service.confirmReset("valid-reset-token-1234567890ABCDE", "newPassword123")

        assertEquals(PasswordResetConfirmResult.Success, result)
        assertTrue(updatedHash!!.isNotBlank())
        assertEquals("user-1", revokedUserId)
        assertTrue(tokenStore.tokens.all { it.consumedAt == now })
    }
}

private class CollectingEmailService : EmailService {
    var recipientEmail: String? = null
    var resetLink: String? = null

    override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) {
        this.recipientEmail = recipientEmail
        this.resetLink = resetLink
    }
}

private class InMemoryPasswordResetTokenStore(
    val tokens: MutableList<StoredToken> = mutableListOf(),
) : PasswordResetTokenStore {

    override fun save(
        userId: String,
        tokenHash: String,
        expiresAt: Instant,
        requestedIp: String?,
        requestedUserAgent: String?,
    ) {
        tokens += StoredToken(
            id = "token-${tokens.size + 1}",
            userId = userId,
            tokenHash = tokenHash,
            expiresAt = expiresAt,
            consumedAt = null,
        )
    }

    override fun findByTokenHash(tokenHash: String): PasswordResetTokenRecord? =
        tokens.firstOrNull { it.tokenHash == tokenHash }?.let {
            PasswordResetTokenRecord(
                id = it.id,
                userId = it.userId,
                expiresAt = it.expiresAt,
                consumedAt = it.consumedAt,
            )
        }

    override fun invalidateActiveTokensForUser(userId: String, consumedAt: Instant) {
        tokens.replaceAll { token ->
            if (token.userId == userId && token.consumedAt == null) token.copy(consumedAt = consumedAt) else token
        }
    }
}

private data class StoredToken(
    val id: String,
    val userId: String,
    val tokenHash: String,
    val expiresAt: Instant,
    val consumedAt: Instant?,
)
