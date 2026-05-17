package ru.yasno.app.auth

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FormValidatorsTest {
    @Test
    fun validateEmail_allowsBackendValidAddressWithoutTopLevelDomain() {
        assertThat(FormValidators.validateEmail("ab@cd")).isNull()
    }

    @Test
    fun validateRegistrationPassword_allowsBackendValidPasswordWithoutDigitRequirement() {
        assertThat(FormValidators.validateRegistrationPassword("password")).isNull()
    }

    @Test
    fun validateName_allowsBackendValidLowercaseName() {
        assertThat(FormValidators.validateName("ivan", "name")).isNull()
    }
}
