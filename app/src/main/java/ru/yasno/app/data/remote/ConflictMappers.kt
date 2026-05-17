package ru.yasno.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import retrofit2.HttpException
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.domain.social.VersionConflict

data class ConflictResponseDto(
    val error: String = "version_conflict",
    @Json(name = "entity_type")
    val entityType: String,
    @Json(name = "entity_id")
    val entityId: String,
    @Json(name = "expected_version")
    val expectedVersion: Int? = null,
    @Json(name = "actual_version")
    val actualVersion: Int,
    @Json(name = "server_updated_at")
    val serverUpdatedAt: String? = null,
    @Json(name = "conflicting_fields")
    val conflictingFields: List<String> = emptyList(),
    val message: String = "Данные были изменены другим пользователем",
)

fun Throwable.toConflictAwareRepositoryError(moshi: Moshi): Throwable {
    if (this is HttpException && code() == 409) {
        val parsed =
            runCatching {
                val body = response()?.errorBody()?.string().orEmpty()
                if (body.isBlank()) null else moshi.adapter(ConflictResponseDto::class.java).fromJson(body)
            }.getOrNull()

        return parsed?.let {
            VersionConflict(
                entityType = it.entityType,
                entityId = it.entityId,
                expectedVersion = it.expectedVersion,
                actualVersion = it.actualVersion,
                serverUpdatedAt = it.serverUpdatedAt.orEmpty(),
                conflictingFields = it.conflictingFields,
                message = it.message,
            )
        } ?: VersionConflict(
            entityType = "unknown",
            entityId = "",
            expectedVersion = null,
            actualVersion = -1,
        )
    }

    return toReadableRepositoryError()
}
