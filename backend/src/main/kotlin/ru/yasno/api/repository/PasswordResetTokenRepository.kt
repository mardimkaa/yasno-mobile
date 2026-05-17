package ru.yasno.api.repository

import java.time.Instant
import java.util.UUID
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ru.yasno.api.model.PasswordResetTokens
import ru.yasno.api.service.PasswordResetTokenRecord
import ru.yasno.api.service.PasswordResetTokenStore

object PasswordResetTokenRepository : PasswordResetTokenStore {

    override fun save(
        userId: String,
        tokenHash: String,
        expiresAt: Instant,
        requestedIp: String?,
        requestedUserAgent: String?,
    ) {
        transaction {
        PasswordResetTokens.insert {
            it[id] = UUID.randomUUID().toString()
            it[PasswordResetTokens.userId] = userId
            it[PasswordResetTokens.tokenHash] = tokenHash
            it[PasswordResetTokens.expiresAt] = expiresAt
            it[PasswordResetTokens.requestedIp] = requestedIp
            it[PasswordResetTokens.requestedUserAgent] = requestedUserAgent
            it[createdAt] = Instant.now()
        }
        }
    }

    override fun findByTokenHash(tokenHash: String): PasswordResetTokenRecord? = transaction {
        PasswordResetTokens.selectAll()
            .where { PasswordResetTokens.tokenHash eq tokenHash }
            .singleOrNull()
            ?.toPasswordResetTokenRecord()
    }

    override fun invalidateActiveTokensForUser(userId: String, consumedAt: Instant) {
        transaction {
            PasswordResetTokens.update({
                (PasswordResetTokens.userId eq userId) and PasswordResetTokens.consumedAt.isNull()
            }) {
                it[PasswordResetTokens.consumedAt] = consumedAt
            }
        }
    }
}

private fun ResultRow.toPasswordResetTokenRecord(): PasswordResetTokenRecord =
    PasswordResetTokenRecord(
        id = this[PasswordResetTokens.id],
        userId = this[PasswordResetTokens.userId],
        expiresAt = this[PasswordResetTokens.expiresAt],
        consumedAt = this[PasswordResetTokens.consumedAt],
    )
