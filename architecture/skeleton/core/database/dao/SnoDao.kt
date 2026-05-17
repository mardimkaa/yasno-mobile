package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.yasno.core.database.entity.SnoEntity
import app.yasno.core.database.entity.SnoMembershipEntity
import app.yasno.core.database.entity.SnoSocialLinkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SnoDao {

    @Query("SELECT * FROM sno ORDER BY fullName ASC")
    fun observeAll(): Flow<List<SnoEntity>>

    @Query("SELECT * FROM sno WHERE universityId = :universityId ORDER BY fullName ASC")
    fun observeByUniversity(universityId: String): Flow<List<SnoEntity>>

    @Query("SELECT * FROM sno WHERE id = :snoId")
    suspend fun getById(snoId: String): SnoEntity?

    @Upsert
    suspend fun upsert(sno: SnoEntity)

    @Upsert
    suspend fun upsertAll(snoList: List<SnoEntity>)

    @Query("DELETE FROM sno WHERE id = :snoId")
    suspend fun deleteById(snoId: String)

    @Query("DELETE FROM sno")
    suspend fun deleteAll()

    // ── Social links ──────────────────────────────────────────

    @Query("SELECT * FROM sno_social_links WHERE snoId = :snoId")
    suspend fun getSocialLinks(snoId: String): List<SnoSocialLinkEntity>

    @Upsert
    suspend fun upsertSocialLinks(links: List<SnoSocialLinkEntity>)

    @Query("DELETE FROM sno_social_links WHERE snoId = :snoId")
    suspend fun deleteSocialLinks(snoId: String)

    // ── Memberships ───────────────────────────────────────────

    @Query("SELECT * FROM sno_memberships WHERE snoId = :snoId AND status = 'approved' ORDER BY position")
    fun observeMembers(snoId: String): Flow<List<SnoMembershipEntity>>

    @Query("SELECT * FROM sno_memberships WHERE userId = :userId")
    fun observeUserMemberships(userId: String): Flow<List<SnoMembershipEntity>>

    @Query("SELECT * FROM sno_memberships WHERE snoId = :snoId AND status = 'pending'")
    fun observePendingRequests(snoId: String): Flow<List<SnoMembershipEntity>>

    @Query("SELECT * FROM sno_memberships WHERE id = :membershipId")
    suspend fun getMembership(membershipId: String): SnoMembershipEntity?

    @Query("SELECT * FROM sno_memberships WHERE snoId = :snoId AND userId = :userId")
    suspend fun getMembershipBySnoAndUser(snoId: String, userId: String): SnoMembershipEntity?

    @Upsert
    suspend fun upsertMembership(membership: SnoMembershipEntity)

    @Upsert
    suspend fun upsertMemberships(memberships: List<SnoMembershipEntity>)

    @Query("DELETE FROM sno_memberships WHERE id = :membershipId")
    suspend fun deleteMembership(membershipId: String)

    @Transaction
    suspend fun upsertWithLinks(sno: SnoEntity, links: List<SnoSocialLinkEntity>) {
        upsert(sno)
        deleteSocialLinks(sno.id)
        upsertSocialLinks(links)
    }

    @Query("SELECT COUNT(*) FROM sno_memberships WHERE snoId = :snoId AND status = 'approved'")
    suspend fun countApprovedMembers(snoId: String): Int
}
