package ru.yasno.api.service

import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.Properties
import org.slf4j.LoggerFactory

interface EmailService {
    fun sendPasswordResetEmail(recipientEmail: String, resetLink: String)
}

object EmailServices {
    private const val MAIL_DELIVERY_ERROR =
        "MAIL_DELIVERY_MODE must be smtp in production or logging in explicit development mode"

    private val sensitiveQueryParamRegex = Regex("(?i)([?&](?:token|reset_token|password_reset_token)=)[^&#\\s]+")

    fun fromEnvironment(): EmailService =
        fromEnvironment(System.getenv(), isDevelopmentMode(System.getenv()))

    internal fun fromEnvironment(env: Map<String, String>, isDevelopmentMode: Boolean): EmailService {
        val configuredMode = env["MAIL_DELIVERY_MODE"]?.trim()?.lowercase()
        val deliveryMode = configuredMode?.takeIf { it.isNotEmpty() }
            ?: if (isDevelopmentMode) "logging" else throw IllegalStateException(MAIL_DELIVERY_ERROR)

        return when (deliveryMode) {
            "smtp" -> SmtpEmailService(
                host = requireEnv(env, "SMTP_HOST"),
                port = env["SMTP_PORT"]?.toIntOrNull() ?: 587,
                username = requireEnv(env, "SMTP_USERNAME"),
                password = requireEnv(env, "SMTP_PASSWORD"),
                fromEmail = requireEnv(env, "MAIL_FROM_EMAIL"),
                startTls = env["SMTP_STARTTLS"]?.toBooleanStrictOrNull() ?: true,
            )
            "logging" -> {
                check(isDevelopmentMode) { MAIL_DELIVERY_ERROR }
                LoggingEmailService()
            }
            else -> throw IllegalStateException(MAIL_DELIVERY_ERROR)
        }
    }

    internal fun redactSensitiveQueryValues(value: String): String =
        value.replace(sensitiveQueryParamRegex, "$1***")

    internal fun formatPasswordResetLogMessage(recipientEmail: String, resetLink: String): String =
        "Password reset email for $recipientEmail: ${redactSensitiveQueryValues(resetLink)}"

    private fun requireEnv(env: Map<String, String>, name: String): String {
        val value = env[name]?.trim()
        check(!value.isNullOrEmpty()) { "Missing required env var: $name" }
        return value
    }

    private fun isDevelopmentMode(env: Map<String, String>): Boolean =
        isTruthy(System.getProperty("io.ktor.development")) ||
            isTruthy(env["KTOR_DEVELOPMENT"]) ||
            isTruthy(env["IO_KTOR_DEVELOPMENT"])

    private fun isTruthy(value: String?): Boolean =
        value.equals("true", ignoreCase = true) || value == "1"
}

internal class LoggingEmailService : EmailService {
    private val logger = LoggerFactory.getLogger(LoggingEmailService::class.java)

    override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) {
        logger.info(EmailServices.formatPasswordResetLogMessage(recipientEmail, resetLink))
    }
}

internal class SmtpEmailService(
    private val host: String,
    private val port: Int,
    private val username: String,
    private val password: String,
    private val fromEmail: String,
    private val startTls: Boolean,
) : EmailService {

    override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) {
        val props = Properties().apply {
            put("mail.smtp.host", host)
            put("mail.smtp.port", port.toString())
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", startTls.toString())
        }

        val session = Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication =
                    PasswordAuthentication(username, password)
            },
        )

        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(fromEmail))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipientEmail))
            subject = "Сброс пароля в ЯСНО"
            setText(
                """
                Вы запросили сброс пароля в ЯСНО.

                Перейдите по ссылке, чтобы задать новый пароль:
                $resetLink

                Ссылка действует 30 минут и может быть использована только один раз.
                """.trimIndent(),
            )
        }

        Transport.send(message)
    }
}
