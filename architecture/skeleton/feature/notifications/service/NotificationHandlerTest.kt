package app.yasno.feature.notifications.service

import app.yasno.core.domain.model.NotificationType
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.NotificationRepository
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class NotificationHandlerTest {

    private val notificationRepository = mockk<NotificationRepository>()
    private val authRepository = mockk<AuthRepository>()
    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-03-18T12:00:00Z"),
        ZoneOffset.UTC,
    )
    private val testUser = User(
        id = "u-1",
        email = "test@yasno.ru",
        firstName = "Тест",
        lastName = "Тестов",
    )
    private lateinit var handler: NotificationHandler

    @Before
    fun setup() {
        handler = NotificationHandler(notificationRepository, authRepository, fixedClock)
        coEvery { notificationRepository.save(any()) } returns Result.success(Unit)
        coEvery { authRepository.getCurrentUser() } returns testUser
    }

    // ── Successful handling ──────────────────────────────────

    @Test
    fun `handleFcmData saves notification with all fields`() = runTest {
        val data = mapOf(
            "title" to "Новое мероприятие",
            "body" to "Конференция по ML",
            "user_id" to "u-1",
            "type" to "event_new",
            "event_id" to "e-42",
            "notification_id" to "n-100",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNotNull()
        assertThat(result!!.id).isEqualTo("n-100")
        assertThat(result.userId).isEqualTo("u-1")
        assertThat(result.title).isEqualTo("Новое мероприятие")
        assertThat(result.body).isEqualTo("Конференция по ML")
        assertThat(result.type).isEqualTo(NotificationType.EVENT_NEW)
        assertThat(result.isRead).isFalse()
        assertThat(result.payload).containsEntry("event_id", "e-42")
        assertThat(result.payload).doesNotContainKey("notification_id")
    }

    @Test
    fun `handleFcmData stores payload without reserved keys`() = runTest {
        val data = mapOf(
            "title" to "Тест",
            "body" to "Тело",
            "user_id" to "u-1",
            "type" to "system",
            "notification_id" to "n-50",
            "custom_key" to "custom_value",
            "screen" to "event_detail",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNotNull()
        assertThat(result!!.payload).doesNotContainKey("title")
        assertThat(result.payload).doesNotContainKey("body")
        assertThat(result.payload).doesNotContainKey("user_id")
        assertThat(result.payload).doesNotContainKey("type")
        assertThat(result.payload).doesNotContainKey("notification_id")
        assertThat(result.payload).containsEntry("custom_key", "custom_value")
        assertThat(result.payload).containsEntry("screen", "event_detail")
    }

    @Test
    fun `handleFcmData calls repository save`() = runTest {
        val data = mapOf(
            "title" to "Тест",
            "user_id" to "u-1",
        )

        handler.handleFcmData(data)

        coVerify(exactly = 1) { notificationRepository.save(any()) }
    }

    @Test
    fun `handleFcmData generates id when notification_id is missing`() = runTest {
        val data = mapOf(
            "title" to "Тест",
            "user_id" to "u-1",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNotNull()
        assertThat(result!!.id).isNotEmpty()
    }

    // ── Missing required fields ──────────────────────────────

    @Test
    fun `handleFcmData returns null when title is missing`() = runTest {
        val data = mapOf(
            "user_id" to "u-1",
            "type" to "system",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNull()
    }

    @Test
    fun `handleFcmData returns null when user_id is missing`() = runTest {
        val data = mapOf(
            "title" to "Тест",
            "type" to "system",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNull()
    }

    // ── Security: user_id validation ───────────────────────────

    @Test
    fun `handleFcmData rejects notification with mismatched user_id`() = runTest {
        val data = mapOf(
            "title" to "Spoofed",
            "user_id" to "u-attacker",
            "type" to "system",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNull()
        coVerify(exactly = 0) { notificationRepository.save(any()) }
    }

    @Test
    fun `handleFcmData rejects notification when user not authenticated`() = runTest {
        coEvery { authRepository.getCurrentUser() } returns null

        val data = mapOf(
            "title" to "Тест",
            "user_id" to "u-1",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNull()
        coVerify(exactly = 0) { notificationRepository.save(any()) }
    }

    // ── Type parsing ─────────────────────────────────────────

    @Test
    fun `parseNotificationType maps event_new correctly`() {
        assertThat(NotificationHandler.parseNotificationType("event_new"))
            .isEqualTo(NotificationType.EVENT_NEW)
    }

    @Test
    fun `parseNotificationType maps application_status correctly`() {
        assertThat(NotificationHandler.parseNotificationType("application_status"))
            .isEqualTo(NotificationType.APPLICATION_STATUS)
    }

    @Test
    fun `parseNotificationType maps membership_status correctly`() {
        assertThat(NotificationHandler.parseNotificationType("membership_status"))
            .isEqualTo(NotificationType.MEMBERSHIP_STATUS)
    }

    @Test
    fun `parseNotificationType defaults to SYSTEM for unknown type`() {
        assertThat(NotificationHandler.parseNotificationType("unknown"))
            .isEqualTo(NotificationType.SYSTEM)
    }

    @Test
    fun `parseNotificationType defaults to SYSTEM for null`() {
        assertThat(NotificationHandler.parseNotificationType(null))
            .isEqualTo(NotificationType.SYSTEM)
    }

    // ── Repository failure ───────────────────────────────────

    @Test
    fun `handleFcmData returns null when repository save fails`() = runTest {
        coEvery {
            notificationRepository.save(any())
        } returns Result.failure(RuntimeException("DB error"))

        val data = mapOf(
            "title" to "Тест",
            "user_id" to "u-1",
        )

        val result = handler.handleFcmData(data)

        assertThat(result).isNull()
    }

    // ── Notification type from data ──────────────────────────

    @Test
    fun `handleFcmData defaults to SYSTEM when type is absent`() = runTest {
        val data = mapOf(
            "title" to "Тест",
            "user_id" to "u-1",
        )

        val result = handler.handleFcmData(data)

        assertThat(result!!.type).isEqualTo(NotificationType.SYSTEM)
    }
}
