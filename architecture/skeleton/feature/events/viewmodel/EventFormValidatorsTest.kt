package app.yasno.feature.events.viewmodel

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class EventFormValidatorsTest {

    // ── Title ────────────────────────────────────────────────

    @Test
    fun `validateTitle rejects blank`() {
        assertThat(EventFormValidators.validateTitle("")).isNotNull()
        assertThat(EventFormValidators.validateTitle("   ")).isNotNull()
    }

    @Test
    fun `validateTitle rejects short`() {
        assertThat(EventFormValidators.validateTitle("AB")).isNotNull()
    }

    @Test
    fun `validateTitle rejects too long`() {
        assertThat(EventFormValidators.validateTitle("A".repeat(201))).isNotNull()
    }

    @Test
    fun `validateTitle accepts valid`() {
        assertThat(EventFormValidators.validateTitle("Хакатон 2026")).isNull()
    }

    // ── Description ──────────────────────────────────────────

    @Test
    fun `validateDescription rejects blank`() {
        assertThat(EventFormValidators.validateDescription("")).isNotNull()
    }

    @Test
    fun `validateDescription rejects too short`() {
        assertThat(EventFormValidators.validateDescription("Коротко")).isNotNull()
    }

    @Test
    fun `validateDescription accepts valid`() {
        assertThat(EventFormValidators.validateDescription("Описание мероприятия достаточной длины")).isNull()
    }

    // ── Start date ───────────────────────────────────────────

    @Test
    fun `validateStartDate rejects null`() {
        assertThat(EventFormValidators.validateStartDate(null)).isNotNull()
    }

    @Test
    fun `validateStartDate rejects past`() {
        val past = Instant.now().minusSeconds(3600)
        assertThat(EventFormValidators.validateStartDate(past)).isNotNull()
    }

    @Test
    fun `validateStartDate accepts future`() {
        val future = Instant.now().plusSeconds(86400)
        assertThat(EventFormValidators.validateStartDate(future)).isNull()
    }

    // ── End date ─────────────────────────────────────────────

    @Test
    fun `validateEndDate rejects null`() {
        assertThat(EventFormValidators.validateEndDate(null, null)).isNotNull()
    }

    @Test
    fun `validateEndDate rejects end before start`() {
        val start = Instant.now().plusSeconds(86400)
        val end = Instant.now().plusSeconds(3600)
        assertThat(EventFormValidators.validateEndDate(start, end)).isNotNull()
    }

    @Test
    fun `validateEndDate accepts end after start`() {
        val start = Instant.now().plusSeconds(86400)
        val end = Instant.now().plusSeconds(172800)
        assertThat(EventFormValidators.validateEndDate(start, end)).isNull()
    }

    // ── Location ─────────────────────────────────────────────

    @Test
    fun `validateLocation rejects blank when offline`() {
        assertThat(EventFormValidators.validateLocation("", isOnline = false)).isNotNull()
    }

    @Test
    fun `validateLocation allows blank when online`() {
        assertThat(EventFormValidators.validateLocation("", isOnline = true)).isNull()
    }

    @Test
    fun `validateLocation accepts filled when offline`() {
        assertThat(EventFormValidators.validateLocation("Корпус Б", isOnline = false)).isNull()
    }

    // ── Online link ──────────────────────────────────────────

    @Test
    fun `validateOnlineLink rejects blank when online`() {
        assertThat(EventFormValidators.validateOnlineLink("", isOnline = true)).isNotNull()
    }

    @Test
    fun `validateOnlineLink allows blank when offline`() {
        assertThat(EventFormValidators.validateOnlineLink("", isOnline = false)).isNull()
    }

    // ── SNO ID ───────────────────────────────────────────────

    @Test
    fun `validateSnoId rejects blank`() {
        assertThat(EventFormValidators.validateSnoId("")).isNotNull()
    }

    @Test
    fun `validateSnoId accepts filled`() {
        assertThat(EventFormValidators.validateSnoId("sno-1")).isNull()
    }
}
