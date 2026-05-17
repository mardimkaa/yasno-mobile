package ru.yasno.api.service

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailServiceTest {

    @Test
    fun redactSensitiveQueryValues_masksPasswordResetToken() {
        val token = "sentinel-reset-token-1234567890ABCDE"
        val link = "https://yasno.ru/reset-password?token=$token"

        val redacted = EmailServices.redactSensitiveQueryValues(link)

        assertEquals("https://yasno.ru/reset-password?token=***", redacted)
        assertFalse(redacted.contains(token))
    }

    @Test
    fun formatPasswordResetLogMessage_doesNotContainRawResetToken() {
        val token = "sentinel-reset-token-1234567890ABCDE"
        val link = "https://yasno.ru/reset-password?token=$token&utm_source=email"

        val message = EmailServices.formatPasswordResetLogMessage("student@yasno.ru", link)

        assertTrue(message.contains("student@yasno.ru"))
        assertTrue(message.contains("token=***"))
        assertFalse(message.contains(token))
    }

    @Test
    fun fromEnvironment_rejectsMissingDeliveryModeOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            EmailServices.fromEnvironment(emptyMap(), isDevelopmentMode = false)
        }
    }

    @Test
    fun fromEnvironment_rejectsLoggingModeOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            EmailServices.fromEnvironment(
                mapOf("MAIL_DELIVERY_MODE" to "logging"),
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun fromEnvironment_allowsLoggingModeInDevelopmentMode() {
        val service = EmailServices.fromEnvironment(
            mapOf("MAIL_DELIVERY_MODE" to "logging"),
            isDevelopmentMode = true,
        )

        assertTrue(service is LoggingEmailService)
    }

    @Test
    fun fromEnvironment_requiresSmtpCredentials() {
        assertFailsWith<IllegalStateException> {
            EmailServices.fromEnvironment(
                mapOf(
                    "MAIL_DELIVERY_MODE" to "smtp",
                    "SMTP_HOST" to "smtp.example.com",
                    "SMTP_USERNAME" to "mailer",
                    "MAIL_FROM_EMAIL" to "noreply@yasno.ru",
                ),
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun fromEnvironment_acceptsCompleteSmtpConfiguration() {
        val service = EmailServices.fromEnvironment(
            mapOf(
                "MAIL_DELIVERY_MODE" to "smtp",
                "SMTP_HOST" to "smtp.example.com",
                "SMTP_USERNAME" to "mailer",
                "SMTP_PASSWORD" to "smtp-password",
                "MAIL_FROM_EMAIL" to "noreply@yasno.ru",
                "SMTP_PORT" to "587",
                "SMTP_STARTTLS" to "true",
            ),
            isDevelopmentMode = false,
        )

        assertTrue(service is SmtpEmailService)
    }
}
