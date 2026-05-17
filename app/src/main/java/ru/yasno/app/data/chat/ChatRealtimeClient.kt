package ru.yasno.app.data.chat

import com.squareup.moshi.Moshi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import ru.yasno.app.BuildConfig
import ru.yasno.app.auth.TokenStorage
import ru.yasno.app.data.remote.AUTHORIZATION_HEADER
import ru.yasno.app.data.remote.ChatEventResponse
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatRealtimeClient
    @Inject
    constructor(
        private val okHttpClient: OkHttpClient,
        private val moshi: Moshi,
        private val tokenStorage: TokenStorage,
    ) {
        private val adapter by lazy { moshi.adapter(ChatEventResponse::class.java) }

        fun observe(cursor: String? = null): Flow<ChatEventResponse> =
            callbackFlow {
                val token = tokenStorage.getAccessToken()
                if (token.isNullOrBlank()) {
                    close(IllegalStateException("No access token"))
                    return@callbackFlow
                }

                val urlBuilder = websocketEndpoint().newBuilder()
                cursor?.takeIf { it.isNotBlank() }?.let { urlBuilder.addQueryParameter("cursor", it) }
                val request =
                    Request.Builder()
                        .url(urlBuilder.build())
                        .header(AUTHORIZATION_HEADER, "Bearer $token")
                        .build()

                val socket =
                    okHttpClient.newWebSocket(
                        request,
                        object : WebSocketListener() {
                            override fun onMessage(
                                webSocket: WebSocket,
                                text: String,
                            ) {
                                runCatching { adapter.fromJson(text) }
                                    .onSuccess { event -> event?.let { trySend(it) } }
                                    .onFailure { Timber.w(it, "Failed to parse chat event") }
                            }

                            override fun onFailure(
                                webSocket: WebSocket,
                                t: Throwable,
                                response: Response?,
                            ) {
                                close(t)
                            }

                            override fun onClosed(
                                webSocket: WebSocket,
                                code: Int,
                                reason: String,
                            ) {
                                close()
                            }
                        },
                    )

                awaitClose {
                    socket.close(1000, "closed")
                }
            }

        private fun websocketEndpoint() =
            BuildConfig.API_BASE_URL
                .trimEnd('/')
                .replaceFirst("https://", "wss://")
                .replaceFirst("http://", "ws://")
                .plus("/api/v1/chats/ws")
                .toHttpUrl()
    }
