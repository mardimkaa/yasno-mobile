package ru.yasno.app.data.remote

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

interface RefreshTokenApi {
    @POST("api/v1/auth/refresh")
    fun refresh(
        @Body body: RefreshTokenRequest,
    ): Call<TokenResponse>
}
