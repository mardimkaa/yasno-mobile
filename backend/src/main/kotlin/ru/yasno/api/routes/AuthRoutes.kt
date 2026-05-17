package ru.yasno.api.routes

import at.favre.lib.crypto.bcrypt.BCrypt
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.yasno.api.model.*
import ru.yasno.api.plugins.*
import ru.yasno.api.repository.RefreshTokenRepository
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.repository.toUserDto
import ru.yasno.api.service.GoogleAuthService
import ru.yasno.api.service.PasswordResetConfirmResult
import ru.yasno.api.service.PasswordResetService
import ru.yasno.api.service.PasswordResetValidationResult
import ru.yasno.api.service.VkAuthService
import java.time.Instant

fun Route.authRoutes(
    passwordResetService: PasswordResetService = PasswordResetService.default(),
    googleAuthService: GoogleAuthService = GoogleAuthService.default(),
    vkAuthService: VkAuthService = VkAuthService.default(),
    saveRefreshToken: (String, String, Instant) -> Unit = RefreshTokenRepository::save,
) {
    route("/api/v1/auth") {

        // POST /api/v1/auth/login
        post("/login") {
            val request = call.receive<LoginRequest>()
            require(request.email.contains("@") && request.email.length >= 5) { "Invalid email" }
            require(request.password.length >= 6) { "Password too short" }

            val row = UserRepository.findByEmail(request.email)
                ?: throw AuthenticationException()

            if (!UserRepository.verifyPassword(row, request.password)) {
                throw AuthenticationException()
            }

            val user = row.toUserDto()
            val accessToken = jwtConfig.generateAccessToken(user.id, user.role)
            val refreshToken = jwtConfig.generateRefreshToken(user.id)

            saveRefreshToken(user.id, refreshToken, Instant.now().plusSeconds(30L * 24 * 3600))

            call.respond(AuthResponse(
                user = user,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresIn = jwtConfig.getExpiresInSeconds(),
            ))
        }

        // POST /api/v1/auth/register
        post("/register") {
            val request = call.receive<RegisterRequest>()
            require(request.email.contains("@") && request.email.length >= 5) { "Invalid email" }
            require(request.password.length >= 8) { "Password must be at least 8 characters" }
            require(request.firstName.length in 2..50) { "Invalid first name" }
            require(request.lastName.length in 2..50) { "Invalid last name" }

            if (UserRepository.findByEmail(request.email) != null) {
                throw ConflictException("Email already registered")
            }

            val user = UserRepository.create(request)
            val accessToken = jwtConfig.generateAccessToken(user.id, user.role)
            val refreshToken = jwtConfig.generateRefreshToken(user.id)

            saveRefreshToken(user.id, refreshToken, Instant.now().plusSeconds(30L * 24 * 3600))

            call.respond(HttpStatusCode.Created, AuthResponse(
                user = user,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresIn = jwtConfig.getExpiresInSeconds(),
            ))
        }

        // POST /api/v1/auth/google
        post("/google") {
            val request = call.receive<GoogleAuthRequest>()
            val user = googleAuthService.authenticate(request.idToken)
            val accessToken = jwtConfig.generateAccessToken(user.id, user.role)
            val refreshToken = jwtConfig.generateRefreshToken(user.id)

            saveRefreshToken(user.id, refreshToken, Instant.now().plusSeconds(30L * 24 * 3600))

            call.respond(AuthResponse(
                user = user,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresIn = jwtConfig.getExpiresInSeconds(),
            ))
        }

        // POST /api/v1/auth/vk
        post("/vk") {
            val request = call.receive<VkAuthRequest>()
            val user = vkAuthService.authenticate(request)
            val accessToken = jwtConfig.generateAccessToken(user.id, user.role)
            val refreshToken = jwtConfig.generateRefreshToken(user.id)

            saveRefreshToken(user.id, refreshToken, Instant.now().plusSeconds(30L * 24 * 3600))

            call.respond(AuthResponse(
                user = user,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresIn = jwtConfig.getExpiresInSeconds(),
            ))
        }

        // POST /api/v1/auth/refresh
        post("/refresh") {
            val request = call.receive<RefreshTokenRequest>()
            val row = RefreshTokenRepository.findByToken(request.refreshToken)
                ?: throw AuthenticationException()

            val userId = row[ru.yasno.api.model.RefreshTokens.userId]
            val expiresAt = row[ru.yasno.api.model.RefreshTokens.expiresAt]

            if (expiresAt.isBefore(Instant.now())) {
                RefreshTokenRepository.deleteByToken(request.refreshToken)
                throw AuthenticationException()
            }

            val user = UserRepository.findById(userId)
                ?: throw AuthenticationException()

            // Rotate refresh token
            RefreshTokenRepository.deleteByToken(request.refreshToken)
            val newAccessToken = jwtConfig.generateAccessToken(user.id, user.role)
            val newRefreshToken = jwtConfig.generateRefreshToken(user.id)
            saveRefreshToken(user.id, newRefreshToken, Instant.now().plusSeconds(30L * 24 * 3600))

            call.respond(TokenResponse(
                accessToken = newAccessToken,
                refreshToken = newRefreshToken,
                expiresIn = jwtConfig.getExpiresInSeconds(),
            ))
        }

        // POST /api/v1/auth/password/change (authenticated)
        authenticate("auth-jwt") {
            post("/password/change") {
                val principal = call.principal<JWTPrincipal>()!!
                val userId = principal.userId
                val request = call.receive<ChangePasswordRequest>()
                require(request.newPassword.length >= 8) { "Password must be at least 8 characters" }

                val row = UserRepository.findByEmail(
                    UserRepository.findById(userId)?.email ?: throw AuthenticationException(),
                ) ?: throw AuthenticationException()

                if (!UserRepository.verifyPassword(row, request.currentPassword)) {
                    throw AuthenticationException()
                }

                val newHash = BCrypt.withDefaults().hashToString(12, request.newPassword.toCharArray())
                UserRepository.updatePasswordHash(userId, newHash)

                call.respond(HttpStatusCode.OK)
            }
        }

        // POST /api/v1/auth/password/reset
        post("/password/reset") {
            val request = call.receive<PasswordResetRequest>()
            passwordResetService.requestReset(
                email = request.email,
                requestedIp = call.request.local.remoteHost,
                requestedUserAgent = call.request.headers["User-Agent"],
            )
            call.respond(HttpStatusCode.Accepted)
        }

        // GET /api/v1/auth/password/reset/validate
        get("/password/reset/validate") {
            val token = call.request.queryParameters["token"]
                ?: throw IllegalArgumentException("Missing token")

            when (passwordResetService.validateToken(token)) {
                PasswordResetValidationResult.Valid -> call.respond(HttpStatusCode.OK)
                PasswordResetValidationResult.InvalidToken ->
                    throw IllegalArgumentException("Invalid password reset token")
                PasswordResetValidationResult.ExpiredOrUsed ->
                    throw GoneException("Password reset link expired or already used")
            }
        }

        // POST /api/v1/auth/password/reset/confirm
        post("/password/reset/confirm") {
            val request = call.receive<PasswordResetConfirmRequest>()
            when (val result = passwordResetService.confirmReset(request.token, request.newPassword)) {
                PasswordResetConfirmResult.Success -> call.respond(HttpStatusCode.NoContent)
                PasswordResetConfirmResult.InvalidToken ->
                    throw IllegalArgumentException("Invalid password reset token")
                PasswordResetConfirmResult.ExpiredOrUsed ->
                    throw GoneException("Password reset link expired or already used")
                is PasswordResetConfirmResult.PasswordPolicyFailed ->
                    throw IllegalArgumentException(result.message)
            }
        }

        // POST /api/v1/auth/logout (authenticated)
        authenticate("auth-jwt") {
            post("/logout") {
                val principal = call.principal<JWTPrincipal>()!!
                RefreshTokenRepository.deleteAllForUser(principal.userId)
                call.respond(HttpStatusCode.OK)
            }
        }
    }
}
