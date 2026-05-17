package ru.yasno.api.repository

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ru.yasno.api.model.UploadedImageDto
import ru.yasno.api.model.UploadedImages
import java.time.Instant
import java.util.UUID

object UploadedImageRepository {
    fun findBySha256(sha256: String): UploadedImageDto? = transaction {
        UploadedImages
            .selectAll()
            .where { UploadedImages.sha256 eq sha256 }
            .singleOrNull()
            ?.toDto()
    }

    fun touch(sha256: String) {
        transaction {
            UploadedImages.update({ UploadedImages.sha256 eq sha256 }) {
                it[lastUsedAt] = Instant.now()
            }
        }
    }

    fun findByCanonicalPath(canonicalPath: String): UploadedImageDto? = transaction {
        UploadedImages
            .selectAll()
            .where { canonicalPathCondition(canonicalPath) }
            .firstOrNull()
            ?.toDto()
    }

    fun touchByCanonicalPath(canonicalPath: String): Boolean = transaction {
        UploadedImages.update({ canonicalPathCondition(canonicalPath) }) {
            it[lastUsedAt] = Instant.now()
        } > 0
    }

    fun requireKnownCanonicalPath(canonicalPath: String): UploadedImageDto =
        findByCanonicalPath(canonicalPath)?.also { touchByCanonicalPath(canonicalPath) }
            ?: throw IllegalArgumentException("Image must be uploaded before use")

    fun insert(
        sha256: String,
        url: String,
        mimeType: String,
        sizeBytes: Long,
        width: Int?,
        height: Int?,
        createdByUserId: String?,
    ): UploadedImageDto = transaction {
        val now = Instant.now()
        val id = UUID.randomUUID().toString()
        UploadedImages.insert {
            it[UploadedImages.id] = id
            it[UploadedImages.sha256] = sha256
            it[UploadedImages.url] = url
            it[UploadedImages.mimeType] = mimeType
            it[UploadedImages.sizeBytes] = sizeBytes
            it[UploadedImages.width] = width
            it[UploadedImages.height] = height
            it[UploadedImages.createdByUserId] = createdByUserId
            it[UploadedImages.createdAt] = now
            it[UploadedImages.lastUsedAt] = now
        }
        UploadedImageDto(
            url = url,
            sha256 = sha256,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
        )
    }

    fun upsert(
        sha256: String,
        urlIfNew: String,
        mimeType: String,
        sizeBytes: Long,
        width: Int?,
        height: Int?,
        createdByUserId: String?,
    ): UploadedImageDto {
        findBySha256(sha256)?.let {
            touch(sha256)
            return it
        }
        return insert(sha256, urlIfNew, mimeType, sizeBytes, width, height, createdByUserId)
    }

    private fun canonicalPathCondition(canonicalPath: String): Op<Boolean> =
        (UploadedImages.url eq canonicalPath) or (UploadedImages.url like "%$canonicalPath")

    private fun org.jetbrains.exposed.sql.ResultRow.toDto(): UploadedImageDto = UploadedImageDto(
        url = normalizeOptionalUploadedImageReference(this[UploadedImages.url]) ?: this[UploadedImages.url],
        sha256 = this[UploadedImages.sha256],
        mimeType = this[UploadedImages.mimeType],
        sizeBytes = this[UploadedImages.sizeBytes],
        width = this[UploadedImages.width],
        height = this[UploadedImages.height],
    )
}
