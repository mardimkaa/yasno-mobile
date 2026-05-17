package ru.yasno.api.service

import at.favre.lib.crypto.bcrypt.BCrypt
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.text.Charsets.UTF_8
import ru.yasno.api.repository.PasswordResetTokenRepository
import ru.yasno.api.repository.RefreshTokenRepository
import ru.yasno.api.repository.UserRepository

data class PasswordResetUser(
    val id: String,
    val email: String,
)

data class PasswordResetTokenRecord(
    val id: String,
    val userId: String,
    val expiresAt: Instant,
    val consumedAt: Instant?,
)

interface PasswordResetTokenStore {
    fun save(
        userId: String,
        tokenHash: String,
        expiresAt: Instant,
        requestedIp: String?,
        requestedUserAgent: String?,
    )

    fun findByTokenHash(tokenHash: String): PasswordResetTokenRecord?

    fun invalidateActiveTokensForUser(userId: String, consumedAt: Instant = Instant.now())
}

sealed interface PasswordResetValidationResult {
    data object Valid : PasswordResetValidationResult
    data object InvalidToken : PasswordResetValidationResult
    data object ExpiredOrUsed : PasswordResetValidationResult
}

sealed interface PasswordResetConfirmResult {
    data object Success : PasswordResetConfirmResult
    data object InvalidToken : PasswordResetConfirmResult
    data object ExpiredOrUsed : PasswordResetConfirmResult
    data class PasswordPolicyFailed(val message: String) : PasswordResetConfirmResult
}

class PasswordResetService(
    private val findUserByEmail: (String) -> PasswordResetUser?,
    private val updatePasswordHash: (String, String) -> Boolean,
    private val revokeAllRefreshTokens: (String) -> Unit,
    private val tokenStore: PasswordResetTokenStore,
    private val emailService: EmailService,
    private val clock: Clock = Clock.systemUTC(),
    private val resetBaseUrl: String = DEFAULT_RESET_BASE_URL,
    private val tokenGenerator: () -> String = { generateRawToken() },
) {

    fun requestReset(
        email: String,
        requestedIp: String?,
        requestedUserAgent: String?,
    ) {
        val user = findUserByEmail(email.trim()) ?: return
        val now = clock.instant()
        val rawToken = tokenGenerator()

        tokenStore.invalidateActiveTokensForUser(user.id, now)
        tokenStore.save(
            userId = user.id,
            tokenHash = hashToken(rawToken),
            expiresAt = now.plus(RESET_TOKEN_TTL),
            requestedIp = requestedIp,
            requestedUserAgent = requestedUserAgent,
        )
        emailService.sendPasswordResetEmail(
            recipientEmail = user.email,
            resetLink = "${resetBaseUrl.trimEnd('/')}/reset-password?token=$rawToken",
        )
    }

    fun validateToken(token: String): PasswordResetValidationResult {
        if (!looksLikeResetToken(token)) return PasswordResetValidationResult.InvalidToken

        val now = clock.instant()
        val record = tokenStore.findByTokenHash(hashToken(token)) ?: return PasswordResetValidationResult.ExpiredOrUsed
        return if (record.consumedAt != null || record.expiresAt.isBefore(now)) {
            PasswordResetValidationResult.ExpiredOrUsed
        } else {
            PasswordResetValidationResult.Valid
        }
    }

    fun confirmReset(token: String, newPassword: String): PasswordResetConfirmResult {
        if (!looksLikeResetToken(token)) return PasswordResetConfirmResult.InvalidToken
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            return PasswordResetConfirmResult.PasswordPolicyFailed(
                "Password must be at least $MIN_PASSWORD_LENGTH characters",
            )
        }

        val now = clock.instant()
        val record = tokenStore.findByTokenHash(hashToken(token)) ?: return PasswordResetConfirmResult.ExpiredOrUsed
        if (record.consumedAt != null || record.expiresAt.isBefore(now)) {
            return PasswordResetConfirmResult.ExpiredOrUsed
        }

        val passwordHash = BCrypt.withDefaults().hashToString(12, newPassword.toCharArray())
        check(updatePasswordHash(record.userId, passwordHash)) { "Unable to update password for user ${record.userId}" }
        tokenStore.invalidateActiveTokensForUser(record.userId, now)
        revokeAllRefreshTokens(record.userId)
        return PasswordResetConfirmResult.Success
    }

    companion object {
        private const val MIN_PASSWORD_LENGTH = 8
        private val RESET_TOKEN_TTL: Duration = Duration.ofMinutes(30)
        private const val DEFAULT_RESET_BASE_URL = "https://yasno.ru"
        private val TOKEN_REGEX = Regex("^[A-Za-z0-9_-]{32,128}$")

        fun default(): PasswordResetService =
            PasswordResetService(
                findUserByEmail = { email -> UserRepository.findPasswordResetUserByEmail(email) },
                updatePasswordHash = UserRepository::updatePasswordHash,
                revokeAllRefreshTokens = RefreshTokenRepository::deleteAllForUser,
                tokenStore = PasswordResetTokenRepository,
                emailService = EmailServices.fromEnvironment(),
                resetBaseUrl = System.getenv("RESET_PASSWORD_BASE_URL") ?: DEFAULT_RESET_BASE_URL,
            )

        internal fun looksLikeResetToken(token: String): Boolean = TOKEN_REGEX.matches(token)

        internal fun hashToken(token: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(UTF_8))
            return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        }

        private fun generateRawToken(): String {
            val entropy = UUID.randomUUID().toString().replace("-", "") +
                UUID.randomUUID().toString().replace("-", "")
            return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(entropy.toByteArray(UTF_8))
        }

        fun hashTokenForTest(token: String): String = hashToken(token)
    }
}
