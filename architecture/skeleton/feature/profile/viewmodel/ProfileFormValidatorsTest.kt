package app.yasno.feature.profile.viewmodel

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Pure JVM tests for ProfileFormValidators.
 * Note: validateEmail uses Patterns.EMAIL_ADDRESS (Android SDK),
 * run via Robolectric or androidTest for email tests.
 */
class ProfileFormValidatorsTest {

    // ── First name ───────────────────────────────────────────

    @Test
    fun `validateFirstName rejects blank`() {
        assertThat(ProfileFormValidators.validateFirstName("")).isNotNull()
        assertThat(ProfileFormValidators.validateFirstName("   ")).isNotNull()
    }

    @Test
    fun `validateFirstName rejects lowercase start`() {
        assertThat(ProfileFormValidators.validateFirstName("марина")).isNotNull()
    }

    @Test
    fun `validateFirstName rejects mixed script`() {
        assertThat(ProfileFormValidators.validateFirstName("Иvanов")).isNotNull()
    }

    @Test
    fun `validateFirstName accepts Cyrillic`() {
        assertThat(ProfileFormValidators.validateFirstName("Марина")).isNull()
    }

    @Test
    fun `validateFirstName accepts Latin`() {
        assertThat(ProfileFormValidators.validateFirstName("Marina")).isNull()
    }

    @Test
    fun `validateFirstName accepts hyphenated`() {
        assertThat(ProfileFormValidators.validateFirstName("Анна-Мария")).isNull()
    }

    // ── Last name ────────────────────────────────────────────

    @Test
    fun `validateLastName rejects blank`() {
        assertThat(ProfileFormValidators.validateLastName("")).isNotNull()
    }

    @Test
    fun `validateLastName accepts Cyrillic`() {
        assertThat(ProfileFormValidators.validateLastName("Димитренко")).isNull()
    }

    // ── Middle name (optional) ───────────────────────────────

    @Test
    fun `validateMiddleName allows blank`() {
        assertThat(ProfileFormValidators.validateMiddleName("")).isNull()
    }

    @Test
    fun `validateMiddleName rejects invalid when filled`() {
        assertThat(ProfileFormValidators.validateMiddleName("bad")).isNotNull()
    }

    @Test
    fun `validateMiddleName accepts valid when filled`() {
        assertThat(ProfileFormValidators.validateMiddleName("Алексеевна")).isNull()
    }

    // ── Description (optional) ───────────────────────────────

    @Test
    fun `validateDescription allows blank`() {
        assertThat(ProfileFormValidators.validateDescription("")).isNull()
    }

    @Test
    fun `validateDescription rejects over 500 chars`() {
        assertThat(ProfileFormValidators.validateDescription("A".repeat(501))).isNotNull()
    }

    @Test
    fun `validateDescription accepts valid`() {
        assertThat(ProfileFormValidators.validateDescription("Студентка 3 курса")).isNull()
    }
}
