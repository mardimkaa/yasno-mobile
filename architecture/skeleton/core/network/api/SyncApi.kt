package app.yasno.core.network.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Delta sync endpoints for offline-first data synchronization.
 * See: migration/RUNBOOK.md §4.2
 *
 * Protocol:
 *   1. Client sends last sync token (server_updated_at timestamp)
 *   2. Server returns changed + deleted entities since that timestamp
 *   3. Client upserts changes, deletes removed entities, stores new token
 *   4. If has_more=true, client pages through until complete
 */
interface SyncApi {

    @GET("api/v1/events/sync")
    suspend fun syncEvents(
        @Query("since") since: String,
        @Query("limit") limit: Int = 100,
    ): Response<SyncResponse<EventDto>>

    @GET("api/v1/sno/sync")
    suspend fun syncSnos(
        @Query("since") since: String,
        @Query("limit") limit: Int = 100,
    ): Response<SyncResponse<SnoDto>>
}

@JsonClass(generateAdapter = true)
data class SyncResponse<T>(
    val data: List<T>,
    @Json(name = "deleted_ids") val deletedIds: List<String>,
    @Json(name = "sync_token") val syncToken: String,
    @Json(name = "has_more") val hasMore: Boolean,
)
