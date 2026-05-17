package app.yasno.core.domain.usecase

import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import javax.inject.Inject

// ============================================================
// Use Cases — single-responsibility business rules
// Each use case = one action, injectable, testable
// Source: Дипл.docx §3.3 (auth), §3.4 (admin auth)
// ============================================================

class LoginUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(email: String, password: String): Result<User> {
        if (!email.contains("@") || email.length < 5) {
            return Result.failure(IllegalArgumentException("Invalid email format"))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }
        return authRepository.login(email, password)
    }
}

class RegisterUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<User> {
        if (!NameValidator.isValid(firstName)) {
            return Result.failure(IllegalArgumentException("Invalid first name"))
        }
        if (!NameValidator.isValid(lastName)) {
            return Result.failure(IllegalArgumentException("Invalid last name"))
        }
        if (middleName != null && !NameValidator.isValid(middleName)) {
            return Result.failure(IllegalArgumentException("Invalid middle name"))
        }
        if (!email.contains("@") || email.length < 5) {
            return Result.failure(IllegalArgumentException("Invalid email"))
        }
        if (password.length < 8) {
            return Result.failure(IllegalArgumentException("Password too short"))
        }
        return authRepository.register(email, password, firstName, lastName, middleName)
    }
}

class LoginWithGoogleUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(idToken: String): Result<User> {
        if (idToken.isBlank()) {
            return Result.failure(IllegalArgumentException("ID token is blank"))
        }
        return authRepository.loginWithGoogle(idToken)
    }
}

class LogoutUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke() = authRepository.logout()
}

class ChangePasswordUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> {
        if (newPassword.length < 8) {
            return Result.failure(IllegalArgumentException("New password too short"))
        }
        if (currentPassword == newPassword) {
            return Result.failure(IllegalArgumentException("New password must differ"))
        }
        return authRepository.changePassword(currentPassword, newPassword)
    }
}

// Diploma §3.3 — regex validator (fixed: no 'val private fun' syntax error)
object NameValidator {
    // Either all-Cyrillic or all-Latin name, starting with uppercase
    private val CYRILLIC = Regex("""^[А-ЯЁ][а-яё\-]{1,49}$""")
    private val LATIN = Regex("""^[A-Z][a-zA-Z\-]{1,49}$""")
    fun isValid(name: String): Boolean = CYRILLIC.matches(name) || LATIN.matches(name)
}
