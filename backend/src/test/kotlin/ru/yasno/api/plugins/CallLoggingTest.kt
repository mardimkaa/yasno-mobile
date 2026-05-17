package ru.yasno.api.plugins

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CallLoggingTest {

    @Test
    fun safeRequestTarget_removesPasswordResetTokenQuery() {
        val token = "sentinel-reset-token-1234567890ABCDE"

        val target = safeRequestTarget("/api/v1/auth/password/reset/validate?token=$token")

        assertEquals("/api/v1/auth/password/reset/validate", target)
        assertFalse(target.contains(token))
    }

    @Test
    fun safeRequestTarget_keepsPathWithoutQuery() {
        assertEquals("/api/v1/auth/login", safeRequestTarget("/api/v1/auth/login"))
    }

    @Test
    fun safeRequestTarget_removesAllQueryParameters() {
        val target = safeRequestTarget("/api/v1/auth/password/reset/validate?token=sentinel&page=1&size=20")

        assertEquals("/api/v1/auth/password/reset/validate", target)
        assertFalse(target.contains("sentinel"))
        assertFalse(target.contains("page=1"))
    }
}
