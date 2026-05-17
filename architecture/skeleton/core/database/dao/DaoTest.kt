package app.yasno.core.database.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import app.yasno.core.database.YasnoDatabase
import app.yasno.core.database.entity.AuditLogEntity
import app.yasno.core.database.entity.EventApplicationEntity
import app.yasno.core.database.entity.EventEntity
import app.yasno.core.database.entity.EventTagEntity
import app.yasno.core.database.entity.NotificationEntity
import app.yasno.core.database.entity.SnoEntity
import app.yasno.core.database.entity.SnoMembershipEntity
import app.yasno.core.database.entity.UserEntity
import app.yasno.core.database.entity.UserSocialLinkEntity
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * DAO unit tests using in-memory Room database.
 * Runs on JVM via Robolectric — no device/emulator needed.
 *
 * Run: ./gradlew test --tests "*DaoTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class DaoTest {

    private lateinit var db: YasnoDatabase
    private lateinit var userDao: UserDao
    private lateinit var eventDao: EventDao
    private lateinit var snoDao: SnoDao
    private lateinit var applicationDao: EventApplicationDao
    private lateinit var notificationDao: NotificationDao
    private lateinit var auditLogDao: AuditLogDao

    // ── Test data ─────────────────────────────────────────────

    private val testUser = UserEntity(
        id = "user-1",
        email = "test@yasno.ru",
        firstName = "Марина",
        lastName = "Димитренко",
        role = "student",
    )

    private val testUser2 = UserEntity(
        id = "user-2",
        email = "admin@yasno.ru",
        firstName = "Иван",
        lastName = "Петров",
        role = "leader",
    )

    private val testSno = SnoEntity(
        id = "sno-1",
        fullName = "НОЦ Информатика",
        universityId = "uni-1",
        headId = "user-2",
    )

    private val testEvent = EventEntity(
        id = "event-1",
        title = "Хакатон 2026",
        description = "Весенний хакатон",
        startDateTime = 1700000000000L,
        endDateTime = 1700100000000L,
        organizerId = "user-2",
        snoId = "sno-1",
        status = "planned",
        approvalStatus = "approved",
    )

    private val testEvent2 = EventEntity(
        id = "event-2",
        title = "Семинар",
        startDateTime = 1700200000000L,
        endDateTime = 1700300000000L,
        organizerId = "user-2",
        snoId = "sno-1",
        status = "planned",
        approvalStatus = "pending",
    )

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            YasnoDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()

        userDao = db.userDao()
        eventDao = db.eventDao()
        snoDao = db.snoDao()
        applicationDao = db.eventApplicationDao()
        notificationDao = db.notificationDao()
        auditLogDao = db.auditLogDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ══════════════════════════════════════════════════════════
    // UserDao
    // ══════════════════════════════════════════════════════════

    @Test
    fun `upsert and getById returns user`() = runTest {
        userDao.upsert(testUser)

        val result = userDao.getById("user-1")

        assertThat(result).isNotNull()
        assertThat(result!!.email).isEqualTo("test@yasno.ru")
        assertThat(result.firstName).isEqualTo("Марина")
    }

    @Test
    fun `upsert overwrites existing user`() = runTest {
        userDao.upsert(testUser)
        userDao.upsert(testUser.copy(firstName = "Обновлённое"))

        val result = userDao.getById("user-1")
        assertThat(result!!.firstName).isEqualTo("Обновлённое")
    }

    @Test
    fun `getById returns null for missing user`() = runTest {
        val result = userDao.getById("nonexistent")
        assertThat(result).isNull()
    }

    @Test
    fun `observeById emits updates`() = runTest {
        userDao.upsert(testUser)

        userDao.observeById("user-1").test {
            assertThat(awaitItem()!!.firstName).isEqualTo("Марина")

            userDao.upsert(testUser.copy(firstName = "Анна"))
            assertThat(awaitItem()!!.firstName).isEqualTo("Анна")

            cancel()
        }
    }

    @Test
    fun `deleteById removes user`() = runTest {
        userDao.upsert(testUser)
        userDao.deleteById("user-1")

        assertThat(userDao.getById("user-1")).isNull()
    }

    @Test
    fun `social links cascade on user delete`() = runTest {
        userDao.upsert(testUser)
        val link = UserSocialLinkEntity(
            id = "link-1", userId = "user-1",
            platform = "telegram", url = "https://t.me/test",
        )
        userDao.upsertSocialLink(link)

        assertThat(userDao.getSocialLinks("user-1")).hasSize(1)

        userDao.deleteById("user-1")
        assertThat(userDao.getSocialLinks("user-1")).isEmpty()
    }

    @Test
    fun `upsertWithSocialLinks replaces all links`() = runTest {
        userDao.upsert(testUser)
        val oldLink = UserSocialLinkEntity(
            id = "link-old", userId = "user-1",
            platform = "vk", url = "https://vk.com/old",
        )
        userDao.upsertSocialLink(oldLink)

        val newLinks = listOf(
            UserSocialLinkEntity(id = "link-1", userId = "user-1", platform = "telegram", url = "t.me/new"),
            UserSocialLinkEntity(id = "link-2", userId = "user-1", platform = "github", url = "github.com/new"),
        )
        userDao.upsertWithSocialLinks(testUser, newLinks)

        val links = userDao.getSocialLinks("user-1")
        assertThat(links).hasSize(2)
        assertThat(links.map { it.platform }).containsExactly("telegram", "github")
    }

    // ══════════════════════════════════════════════════════════
    // EventDao
    // ══════════════════════════════════════════════════════════

    @Test
    fun `observeApproved returns only approved non-archived events`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)   // approved
        eventDao.upsert(testEvent2)  // pending

        eventDao.observeApproved().test {
            val events = awaitItem()
            assertThat(events).hasSize(1)
            assertThat(events[0].id).isEqualTo("event-1")
            cancel()
        }
    }

    @Test
    fun `search finds events by title`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)
        eventDao.upsert(testEvent2)

        val results = eventDao.search("Хакатон")
        assertThat(results).hasSize(1)
        assertThat(results[0].title).isEqualTo("Хакатон 2026")
    }

    @Test
    fun `search with filters narrows results`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)
        eventDao.upsert(testEvent.copy(id = "event-online", title = "Онлайн-хак", isOnline = true))

        val all = eventDao.search("хак", isOnline = null)
        assertThat(all).hasSize(2)

        val onlineOnly = eventDao.search("хак", isOnline = true)
        assertThat(onlineOnly).hasSize(1)
        assertThat(onlineOnly[0].isOnline).isTrue()
    }

    @Test
    fun `upsertWithTags stores and replaces tags`() = runTest {
        seedUsersAndSno()
        eventDao.upsertWithTags(testEvent, listOf("kotlin", "android"))

        var tags = eventDao.getTagNames("event-1")
        assertThat(tags).containsExactly("kotlin", "android")

        // Replace tags
        eventDao.upsertWithTags(testEvent, listOf("compose", "hilt"))
        tags = eventDao.getTagNames("event-1")
        assertThat(tags).containsExactly("compose", "hilt")
    }

    @Test
    fun `tags cascade on event delete`() = runTest {
        seedUsersAndSno()
        eventDao.upsertWithTags(testEvent, listOf("tag1", "tag2"))
        eventDao.deleteById("event-1")

        assertThat(eventDao.getTagNames("event-1")).isEmpty()
    }

    // ══════════════════════════════════════════════════════════
    // SnoDao + Memberships
    // ══════════════════════════════════════════════════════════

    @Test
    fun `observeAll returns sorted by name`() = runTest {
        userDao.upsert(testUser2) // head
        snoDao.upsert(testSno)
        snoDao.upsert(testSno.copy(id = "sno-2", fullName = "АСИ Физика"))

        snoDao.observeAll().test {
            val list = awaitItem()
            assertThat(list).hasSize(2)
            assertThat(list[0].fullName).isEqualTo("АСИ Физика") // А before Н
            cancel()
        }
    }

    @Test
    fun `membership unique constraint per user per sno`() = runTest {
        seedUsersAndSno()
        val m1 = SnoMembershipEntity(
            id = "mem-1", snoId = "sno-1", userId = "user-1", status = "pending",
        )
        snoDao.upsertMembership(m1)

        val result = snoDao.getMembershipBySnoAndUser("sno-1", "user-1")
        assertThat(result).isNotNull()
        assertThat(result!!.status).isEqualTo("pending")
    }

    @Test
    fun `countApprovedMembers counts only approved`() = runTest {
        seedUsersAndSno()
        snoDao.upsertMembership(SnoMembershipEntity(
            id = "m-1", snoId = "sno-1", userId = "user-1", status = "approved",
        ))
        snoDao.upsertMembership(SnoMembershipEntity(
            id = "m-2", snoId = "sno-1", userId = "user-2", status = "pending",
        ))

        assertThat(snoDao.countApprovedMembers("sno-1")).isEqualTo(1)
    }

    // ══════════════════════════════════════════════════════════
    // EventApplicationDao
    // ══════════════════════════════════════════════════════════

    @Test
    fun `observeByEvent emits applications for event`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)
        val app = EventApplicationEntity(
            id = "app-1", userId = "user-1", eventId = "event-1",
            status = "pending", createdAt = System.currentTimeMillis(),
        )
        applicationDao.upsert(app)

        applicationDao.observeByEvent("event-1").test {
            val list = awaitItem()
            assertThat(list).hasSize(1)
            assertThat(list[0].userId).isEqualTo("user-1")
            cancel()
        }
    }

    @Test
    fun `getByUserAndEvent returns exact match`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)
        applicationDao.upsert(EventApplicationEntity(
            id = "app-1", userId = "user-1", eventId = "event-1",
            status = "approved", createdAt = 1000L,
        ))

        val result = applicationDao.getByUserAndEvent("user-1", "event-1")
        assertThat(result).isNotNull()
        assertThat(result!!.status).isEqualTo("approved")

        val miss = applicationDao.getByUserAndEvent("user-1", "event-999")
        assertThat(miss).isNull()
    }

    @Test
    fun `countApproved counts only approved applications`() = runTest {
        seedUsersAndSno()
        eventDao.upsert(testEvent)
        applicationDao.upsert(EventApplicationEntity(
            id = "a-1", userId = "user-1", eventId = "event-1", status = "approved", createdAt = 1L,
        ))
        applicationDao.upsert(EventApplicationEntity(
            id = "a-2", userId = "user-2", eventId = "event-1", status = "pending", createdAt = 2L,
        ))

        assertThat(applicationDao.countApproved("event-1")).isEqualTo(1)
    }

    // ══════════════════════════════════════════════════════════
    // NotificationDao
    // ══════════════════════════════════════════════════════════

    @Test
    fun `notifications CRUD and mark as read`() = runTest {
        userDao.upsert(testUser)
        val n1 = NotificationEntity(
            id = "notif-1", userId = "user-1", type = "event_new",
            title = "Новое мероприятие", isRead = false,
        )
        val n2 = NotificationEntity(
            id = "notif-2", userId = "user-1", type = "system",
            title = "Обновление", isRead = false,
        )
        notificationDao.upsertAll(listOf(n1, n2))

        // unread count
        notificationDao.observeUnreadCount("user-1").test {
            assertThat(awaitItem()).isEqualTo(2)

            notificationDao.markAsRead("notif-1")
            assertThat(awaitItem()).isEqualTo(1)

            notificationDao.markAllAsRead("user-1")
            assertThat(awaitItem()).isEqualTo(0)

            cancel()
        }
    }

    @Test
    fun `notifications cascade on user delete`() = runTest {
        userDao.upsert(testUser)
        notificationDao.upsert(NotificationEntity(
            id = "n-1", userId = "user-1", type = "system", title = "Test",
        ))

        userDao.deleteById("user-1")

        assertThat(notificationDao.getById("n-1")).isNull()
    }

    // ══════════════════════════════════════════════════════════
    // AuditLogDao
    // ══════════════════════════════════════════════════════════

    @Test
    fun `audit log insert and query`() = runTest {
        val entry = AuditLogEntity(
            actorId = "user-1",
            action = "login",
            entityType = "user",
            entityId = "user-1",
        )
        val id = auditLogDao.insert(entry)
        assertThat(id).isGreaterThan(0)

        val recent = auditLogDao.getRecent(limit = 10)
        assertThat(recent).hasSize(1)
        assertThat(recent[0].action).isEqualTo("login")
    }

    @Test
    fun `audit log deleteOlderThan prunes old entries`() = runTest {
        val old = AuditLogEntity(
            actorId = "user-1", action = "login",
            entityType = "user", createdAt = 1000L,
        )
        val recent = AuditLogEntity(
            actorId = "user-1", action = "update",
            entityType = "event", createdAt = System.currentTimeMillis(),
        )
        auditLogDao.insertAll(listOf(old, recent))

        val deleted = auditLogDao.deleteOlderThan(2000L)
        assertThat(deleted).isEqualTo(1)
        assertThat(auditLogDao.getRecent()).hasSize(1)
    }

    // ── Helpers ───────────────────────────────────────────────

    private suspend fun seedUsersAndSno() {
        userDao.upsertAll(listOf(testUser, testUser2))
        snoDao.upsert(testSno)
    }
}
