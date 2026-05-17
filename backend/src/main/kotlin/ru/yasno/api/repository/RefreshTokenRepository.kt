package ru.yasno.api.repository

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.RefreshTokens
import java.time.Instant
import java.util.*

object RefreshTokenRepository {

    fun save(userId: String, token: String, expiresAt: Instant) = transaction {
        RefreshTokens.insert {
            it[id] = UUID.randomUUID().toString()
            it[RefreshTokens.userId] = userId
            it[RefreshTokens.token] = token
            it[RefreshTokens.expiresAt] = expiresAt
            it[createdAt] = Instant.now()
        }
    }

    fun findByToken(token: String): ResultRow? = transaction {
        RefreshTokens.selectAll()
            .where { RefreshTokens.token eq token }
            .singleOrNull()
    }

    fun deleteByToken(token: String) = transaction {
        RefreshTokens.deleteWhere { RefreshTokens.token eq token }
    }

    fun deleteAllForUser(userId: String) = transaction {
        RefreshTokens.deleteWhere { RefreshTokens.userId eq userId }
    }
}
