package app.yasno.feature.auth.viewmodel

import android.util.Patterns

/**
 * Client-side form validators for auth screens.
 * Server-side validation remains in UseCases — these give instant UI feedback.
 */
object FormValidators {

    fun validateEmail(email: String): String? = when {
        email.isBlank() -> "Введите email"
        !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Некорректный формат email"
        else -> null
    }

    fun validatePassword(password: String): String? = when {
        password.isBlank() -> "Введите пароль"
        password.length < 6 -> "Пароль должен быть не менее 6 символов"
        else -> null
    }

    fun validateRegistrationPassword(password: String): String? = when {
        password.isBlank() -> "Введите пароль"
        password.length < 8 -> "Пароль должен быть не менее 8 символов"
        else -> null
    }

    private val CYRILLIC_NAME = Regex("""^[А-ЯЁ][а-яё\-]{1,49}$""")
    private val LATIN_NAME = Regex("""^[A-Z][a-zA-Z\-]{1,49}$""")

    fun validateName(name: String, fieldLabel: String): String? = when {
        name.isBlank() -> "Введите $fieldLabel"
        !CYRILLIC_NAME.matches(name) && !LATIN_NAME.matches(name) ->
            "Некорректное $fieldLabel (кириллица или латиница, с заглавной буквы)"
        else -> null
    }
}
