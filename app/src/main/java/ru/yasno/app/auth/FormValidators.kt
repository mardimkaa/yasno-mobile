package ru.yasno.app.auth

/**
 * Client-side form validators for auth screens.
 * Mirrors the current backend contract to avoid rejecting server-valid input.
 */
object FormValidators {
    private const val MIN_EMAIL_LENGTH = 5
    const val MAX_EMAIL_LENGTH = 254
    const val MAX_PASSWORD_LENGTH = 128
    const val MIN_LOGIN_PASSWORD_LENGTH = 6
    const val MIN_REGISTER_PASSWORD_LENGTH = 8
    const val MAX_NAME_LENGTH = 50

    fun validateEmail(email: String): String? =
        when {
            email.isBlank() -> "Введите email"
            email.trim().length > MAX_EMAIL_LENGTH -> "Email не должен превышать $MAX_EMAIL_LENGTH символа"
            email.trim().length < MIN_EMAIL_LENGTH || !email.trim().contains("@") -> "Некорректный формат email"
            else -> null
        }

    fun validateLoginPassword(password: String): String? =
        when {
            password.isBlank() -> "Введите пароль"
            password.length < MIN_LOGIN_PASSWORD_LENGTH -> "Пароль должен быть не менее $MIN_LOGIN_PASSWORD_LENGTH символов"
            password.length > MAX_PASSWORD_LENGTH -> "Пароль не должен превышать $MAX_PASSWORD_LENGTH символов"
            else -> null
        }

    fun validateRegistrationPassword(password: String): String? =
        when {
            password.isBlank() -> "Введите пароль"
            password.length < MIN_REGISTER_PASSWORD_LENGTH -> "Пароль должен быть не менее $MIN_REGISTER_PASSWORD_LENGTH символов"
            password.length > MAX_PASSWORD_LENGTH -> "Пароль не должен превышать $MAX_PASSWORD_LENGTH символов"
            else -> null
        }

    fun validateConfirmPassword(
        password: String,
        confirmPassword: String,
    ): String? =
        when {
            confirmPassword.isBlank() -> "Подтвердите пароль"
            confirmPassword != password -> "Пароли не совпадают"
            else -> null
        }

    /**
     * Returns password strength as a float 0..1 for the strength indicator.
     * 0 = empty/very weak, 1 = strong.
     */
    fun passwordStrength(password: String): Float {
        if (password.isEmpty()) return 0f
        var score = 0
        if (password.length >= MIN_REGISTER_PASSWORD_LENGTH) score++
        if (password.length >= 12) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { it.isLetter() }) score++
        if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        return (score.coerceAtMost(5) / 5f).coerceIn(0f, 1f)
    }

    fun validateName(
        name: String,
        fieldLabel: String,
    ): String? =
        when {
            name.isBlank() -> "Введите $fieldLabel"
            name.trim().length > MAX_NAME_LENGTH -> "Поле не должно превышать $MAX_NAME_LENGTH символов"
            name.trim().length !in 2..MAX_NAME_LENGTH -> "Некорректное $fieldLabel (2-50 символов)"
            else -> null
        }
}
