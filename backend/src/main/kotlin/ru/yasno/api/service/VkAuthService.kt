package ru.yasno.api.service

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.ResultRow
import ru.yasno.api.model.UserDto
import ru.yasno.api.model.Users
import ru.yasno.api.model.VkAuthRequest
import ru.yasno.api.plugins.AuthFlowException
import ru.yasno.api.plugins.AuthenticationException
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ServiceUnavailableException
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.repository.toUserDto
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.Base64

class VkAuthService(
    private val verifier: VkIdentityVerifier?,
    private val userStore: VkAuthUserStore = ExposedVkAuthUserStore,
) {
    /**
     * Verifies a VK ID payload and returns the authenticated user. See
     * [GoogleAuthService.authenticate] for mode semantics — they match exactly.
     */
    suspend fun authenticate(
        request: VkAuthRequest,
        mode: OAuthFlowMode = OAuthFlowMode.LOGIN,
    ): OAuthAuthenticationOutcome {
        val account = verifyAccount(request)

        userStore.findByVkSub(account.subject)?.let { record ->
            if (!record.user.isActive) throw AuthorizationException()
            return OAuthAuthenticationOutcome(user = record.user, isNewUser = false)
        }

        val email = account.email
            ?: throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_EMAIL_REQUIRED,
                statusCode = HttpStatusCode.Conflict,
                message = "VK ID email is required",
            )

        val existingByEmail = userStore.findByEmail(email)
        if (existingByEmail != null) {
            if (!existingByEmail.user.isActive) throw AuthorizationException()
            throw AuthFlowException(
                errorCode = AuthErrorCodes.EXISTING_EMAIL_REQUIRES_PASSWORD_LOGIN,
                statusCode = HttpStatusCode.Conflict,
                message = "Email is already registered. Sign in with password and link VK in settings.",
            )
        }

        if (mode == OAuthFlowMode.LOGIN) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.ACCOUNT_NOT_FOUND_REGISTER_REQUIRED,
                statusCode = HttpStatusCode.NotFound,
                message = "No account found for this VK identity. Register first.",
            )
        }

        val created = userStore.createVkUser(account.copy(email = email)).user
        return OAuthAuthenticationOutcome(user = created, isNewUser = true)
    }

    /**
     * Links a verified VK identity to an authenticated user.
     * The route layer is responsible for returning the refreshed link state to the caller.
     */
    suspend fun linkToCurrentUser(userId: String, request: VkAuthRequest) {
        val normalizedUserId = userId.trim()
        require(normalizedUserId.isNotEmpty()) { "User ID is required" }

        val currentUser = userStore.findByUserId(normalizedUserId)
            ?: throw AuthenticationException()
        if (!currentUser.user.isActive) throw AuthorizationException()

        val account = verifyAccount(request)

        currentUser.vkSub?.let { existingSub ->
            if (existingSub == account.subject) {
                throw AuthFlowException(
                    errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED,
                    statusCode = HttpStatusCode.Conflict,
                    message = "VK is already linked to this account",
                )
            }
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                statusCode = HttpStatusCode.Conflict,
                message = "This account is already linked to a different VK identity",
            )
        }

        userStore.findByVkSub(account.subject)?.let { existingByVk ->
            if (existingByVk.user.id != currentUser.user.id) {
                throw AuthFlowException(
                    errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                    statusCode = HttpStatusCode.Conflict,
                    message = "This VK identity is already linked to another account",
                )
            }
        }

        if (account.email != null && !account.email.equals(currentUser.user.email, ignoreCase = true)) {
            throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_EMAIL_MISMATCH,
                statusCode = HttpStatusCode.Conflict,
                message = "VK email does not match the current account",
            )
        }

        userStore.linkVkSub(currentUser.user.id, account.subject)
            ?: throw AuthFlowException(
                errorCode = AuthErrorCodes.PROVIDER_ALREADY_LINKED_TO_ANOTHER_ACCOUNT,
                statusCode = HttpStatusCode.Conflict,
                message = "Unable to link VK identity",
            )
    }

    private suspend fun verifyAccount(request: VkAuthRequest): VerifiedVkAccount {
        val authCode = request.toAuthorizationCode()
        val configuredVerifier = verifier
            ?: throw ServiceUnavailableException("VK auth is not configured")

        return configuredVerifier.verify(authCode)
            ?.takeIf { it.subject.isNotBlank() }
            ?.let {
                it.copy(
                    subject = it.subject.trim(),
                    email = it.email?.trim()?.lowercase()?.takeIf { value -> value.isNotBlank() },
                )
            }
            ?: throw AuthenticationException()
    }

    companion object {
        fun default(environment: ApplicationEnvironment? = null): VkAuthService {
            val clientId = System.getenv("VK_CLIENT_ID")
                ?: environment?.config?.propertyOrNull("vk.auth.clientId")?.getString()
                ?: ""
            val clientSecret = System.getenv("VK_CLIENT_SECRET")
                ?: environment?.config?.propertyOrNull("vk.auth.clientSecret")?.getString()
                ?: ""
            val redirectUri = System.getenv("VK_REDIRECT_URI")
                ?: environment?.config?.propertyOrNull("vk.auth.redirectUri")?.getString()
                ?: clientId.takeIf { it.isNotBlank() }?.let { "vk$it://vk.ru/blank.html" }
                ?: ""

            val verifier = if (clientId.isBlank() || clientSecret.isBlank()) {
                null
            } else {
                VkApiIdentityVerifier(
                    config = VkApiConfig(
                        clientId = clientId,
                        clientSecret = clientSecret,
                        redirectUri = redirectUri,
                    ),
                )
            }
            return VkAuthService(verifier)
        }
    }
}

interface VkIdentityVerifier {
    suspend fun verify(authorizationCode: VkAuthorizationCode): VerifiedVkAccount?
}

data class VkAuthorizationCode(
    val code: String,
    val deviceId: String,
    val codeVerifier: String,
)

data class VerifiedVkAccount(
    val subject: String,
    val email: String?,
    val firstName: String? = null,
    val lastName: String? = null,
    val avatarUrl: String? = null,
)

data class VkAuthUserRecord(
    val user: UserDto,
    val vkSub: String?,
)

interface VkAuthUserStore {
    fun findByUserId(userId: String): VkAuthUserRecord?
    fun findByVkSub(vkSub: String): VkAuthUserRecord?
    fun findByEmail(email: String): VkAuthUserRecord?
    fun linkVkSub(userId: String, vkSub: String): VkAuthUserRecord?
    fun createVkUser(account: VerifiedVkAccount): VkAuthUserRecord
}

private data class VkApiConfig(
    val clientId: String,
    val clientSecret: String,
    val redirectUri: String,
)

private class VkApiIdentityVerifier(
    private val config: VkApiConfig,
    private val httpClient: HttpClient = HttpClient.newHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) : VkIdentityVerifier {
    override suspend fun verify(authorizationCode: VkAuthorizationCode): VerifiedVkAccount? = withContext(Dispatchers.IO) {
        val token = exchangeAuthorizationCode(authorizationCode) ?: return@withContext null
        val userInfo = token.accessToken
            ?.takeIf { it.isNotBlank() }
            ?.let(::loadUserInfo)

        val idTokenPayload = token.idToken?.decodeJwtPayload(json)
        val subject = userInfo?.user?.subject
            ?: token.userId?.stringValue()
            ?: idTokenPayload?.stringClaim("sub")
            ?: idTokenPayload?.stringClaim("user_id")
            ?: return@withContext null

        VerifiedVkAccount(
            subject = subject,
            email = userInfo?.user?.email ?: idTokenPayload?.stringClaim("email") ?: token.email,
            firstName = userInfo?.user?.firstName ?: idTokenPayload?.stringClaim("first_name"),
            lastName = userInfo?.user?.lastName ?: idTokenPayload?.stringClaim("last_name"),
            avatarUrl = userInfo?.user?.avatar ?: userInfo?.user?.avatarUrl ?: idTokenPayload?.stringClaim("avatar"),
        )
    }

    private fun exchangeAuthorizationCode(authorizationCode: VkAuthorizationCode): VkTokenExchangeResponse? {
        val form = formBody(
            "grant_type" to "authorization_code",
            "code" to authorizationCode.code,
            "device_id" to authorizationCode.deviceId,
            "code_verifier" to authorizationCode.codeVerifier,
            "client_id" to config.clientId,
            "client_secret" to config.clientSecret,
            "redirect_uri" to config.redirectUri,
        )
        val request = HttpRequest.newBuilder(URI.create(VK_TOKEN_ENDPOINT))
            .header("Content-Type", FORM_CONTENT_TYPE)
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val response = runCatching {
            httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        }.getOrNull() ?: return null
        if (response.statusCode() !in 200..299) return null
        val decoded = runCatching {
            json.decodeFromString<VkTokenExchangeResponse>(response.body())
        }.getOrNull() ?: return null
        return decoded.takeUnless { it.error?.isNotBlank() == true }
    }

    private fun loadUserInfo(accessToken: String): VkUserInfoResponse? {
        val form = formBody(
            "access_token" to accessToken,
            "client_id" to config.clientId,
        )
        val request = HttpRequest.newBuilder(URI.create(VK_USER_INFO_ENDPOINT))
            .header("Content-Type", FORM_CONTENT_TYPE)
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val response = runCatching {
            httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        }.getOrNull() ?: return null
        if (response.statusCode() !in 200..299) return null
        val decoded = runCatching {
            json.decodeFromString<VkUserInfoResponse>(response.body())
        }.getOrNull() ?: return null
        return decoded.takeUnless { it.error?.isNotBlank() == true }
    }

    private companion object {
        const val VK_TOKEN_ENDPOINT = "https://id.vk.com/oauth2/auth"
        const val VK_USER_INFO_ENDPOINT = "https://id.vk.com/oauth2/user_info"
        const val FORM_CONTENT_TYPE = "application/x-www-form-urlencoded"
    }
}

@Serializable
private data class VkTokenExchangeResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("id_token") val idToken: String? = null,
    @SerialName("user_id") val userId: JsonElement? = null,
    val email: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)

@Serializable
private data class VkUserInfoResponse(
    val user: VkUserInfo? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)

@Serializable
private data class VkUserInfo(
    @SerialName("user_id") val userId: JsonElement? = null,
    val id: JsonElement? = null,
    val email: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val avatar: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
) {
    val subject: String?
        get() = userId?.stringValue() ?: id?.stringValue()
}

private object ExposedVkAuthUserStore : VkAuthUserStore {
    override fun findByUserId(userId: String): VkAuthUserRecord? =
        UserRepository.findByIdRow(userId)?.toVkAuthUserRecord()

    override fun findByVkSub(vkSub: String): VkAuthUserRecord? =
        UserRepository.findByVkSub(vkSub)?.toVkAuthUserRecord()

    override fun findByEmail(email: String): VkAuthUserRecord? =
        UserRepository.findByEmail(email)?.toVkAuthUserRecord()

    override fun linkVkSub(userId: String, vkSub: String): VkAuthUserRecord? {
        UserRepository.linkVkSub(userId, vkSub) ?: return null
        return UserRepository.findByVkSub(vkSub)?.toVkAuthUserRecord()
    }

    override fun createVkUser(account: VerifiedVkAccount): VkAuthUserRecord {
        val name = account.toUserName()
        val user = UserRepository.createVkUser(
            email = requireNotNull(account.email),
            vkSub = account.subject,
            firstName = name.firstName,
            lastName = name.lastName,
            middleName = null,
            profileImageUrl = account.avatarUrl?.takeIf { it.isNotBlank() },
        )
        return VkAuthUserRecord(user = user, vkSub = account.subject)
    }
}

private data class VkUserName(
    val firstName: String,
    val lastName: String,
)

private fun VkAuthRequest.toAuthorizationCode(): VkAuthorizationCode {
    val normalizedCode = code.trim()
    val normalizedDeviceId = deviceId.trim()
    val normalizedCodeVerifier = codeVerifier.trim()
    require(normalizedCode.isNotEmpty()) { "VK auth code is required" }
    require(normalizedDeviceId.isNotEmpty()) { "VK device id is required" }
    require(normalizedCodeVerifier.isNotEmpty()) { "VK code verifier is required" }
    return VkAuthorizationCode(
        code = normalizedCode,
        deviceId = normalizedDeviceId,
        codeVerifier = normalizedCodeVerifier,
    )
}

private fun VerifiedVkAccount.toUserName(): VkUserName {
    val fallbackFirst = email?.substringBefore("@")?.trim()?.takeIf { it.isNotBlank() } ?: "VK"
    return VkUserName(
        firstName = firstName?.trim()?.takeIf { it.isNotBlank() }?.take(100) ?: fallbackFirst.take(100),
        lastName = lastName?.trim()?.takeIf { it.isNotBlank() }?.take(100) ?: "ID",
    )
}

private fun ResultRow.toVkAuthUserRecord(): VkAuthUserRecord =
    VkAuthUserRecord(
        user = toUserDto(),
        vkSub = this[Users.vkSub],
    )

private fun formBody(vararg values: Pair<String, String>): String =
    values
        .filter { (_, value) -> value.isNotBlank() }
        .joinToString("&") { (key, value) ->
            "${key.urlEncode()}=${value.urlEncode()}"
        }

private fun String.urlEncode(): String = URLEncoder.encode(this, StandardCharsets.UTF_8)

private fun String.decodeJwtPayload(json: Json): JsonObject? {
    val payload = split(".").getOrNull(1) ?: return null
    return runCatching {
        val decoded = Base64.getUrlDecoder().decode(payload)
        json.decodeFromString<JsonObject>(String(decoded, StandardCharsets.UTF_8))
    }.getOrNull()
}

private fun JsonObject.stringClaim(name: String): String? =
    this[name]
        ?.jsonPrimitive
        ?.contentOrNull
        ?.takeIf { it.isNotBlank() }

private fun JsonElement.stringValue(): String? =
    jsonPrimitive
        .contentOrNull
        ?.takeIf { it.isNotBlank() }
