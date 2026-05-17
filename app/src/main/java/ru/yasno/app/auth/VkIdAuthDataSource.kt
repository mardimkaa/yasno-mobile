package ru.yasno.app.auth

import com.vk.id.AccessToken
import com.vk.id.VKID
import com.vk.id.VKIDAuthFail
import com.vk.id.auth.AuthCodeData
import com.vk.id.auth.VKIDAuthCallback
import com.vk.id.auth.VKIDAuthParams
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VkAuthCode(
    val code: String,
    val deviceId: String,
)

interface VkIdAuthDataSource {
    suspend fun authorize(codeChallenge: String): VkAuthCode
}

class VkSignInCancelledException : RuntimeException("VK ID sign-in was cancelled")

class VkIdAuthException(
    message: String = "Не удалось выполнить вход через VK ID",
    cause: Throwable? = null,
) : RuntimeException(message, cause)

@Singleton
class RealVkIdAuthDataSource
    @Inject
    constructor() : VkIdAuthDataSource {
        override suspend fun authorize(codeChallenge: String): VkAuthCode =
            coroutineScope {
                suspendCancellableCoroutine { continuation ->
                    val callback =
                        object : VKIDAuthCallback {
                            override fun onAuth(accessToken: AccessToken) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(VkIdAuthException())
                                }
                            }

                            override fun onAuthCode(
                                data: AuthCodeData,
                                isCompletion: Boolean,
                            ) {
                                if (!continuation.isActive) return
                                if (data.code.isBlank()) {
                                    continuation.resumeWithException(VkIdAuthException())
                                } else {
                                    continuation.resume(
                                        VkAuthCode(
                                            code = data.code,
                                            deviceId = data.deviceId,
                                        ),
                                    )
                                }
                            }

                            override fun onFail(fail: VKIDAuthFail) {
                                if (!continuation.isActive) return
                                when (fail) {
                                    is VKIDAuthFail.Canceled ->
                                        continuation.resumeWithException(VkSignInCancelledException())
                                    else ->
                                        continuation.resumeWithException(
                                            VkIdAuthException(fail.description),
                                        )
                                }
                            }
                        }

                    val authorizeJob =
                        launch {
                            runCatching {
                                VKID.instance.authorize(
                                    callback = callback,
                                    params =
                                        VKIDAuthParams {
                                            this.codeChallenge = codeChallenge
                                            scopes = setOf("email", "vkid.personal_info")
                                        },
                                )
                            }.onFailure { error ->
                                if (continuation.isActive) {
                                    continuation.resumeWithException(
                                        VkIdAuthException(cause = error),
                                    )
                                }
                            }
                        }
                    continuation.invokeOnCancellation { authorizeJob.cancel() }
                }
            }
    }
