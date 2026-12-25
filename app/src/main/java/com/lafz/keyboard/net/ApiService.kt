package com.lafz.keyboard.net

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming
import retrofit2.http.Url

/** Every request the app can send. Retrofit writes the code behind these functions. */
interface ApiService {
    /** The Lafz server: signup, login, me, board, password, logout, me/delete and ai. */
    @POST("api/{path}")
    fun lafz(@Path("path", encoded = true) path: String, @Header("Authorization") token: String?, @Body body: Map<String, @JvmSuppressWildcards Any>): Call<ServerAnswer>

    @GET("api/version")
    fun version(): Call<ResponseBody>

    /** The new APK. Streaming means it is read piece by piece, because it is too big for the memory. */
    @Streaming
    @GET
    fun download(@Url url: String): Call<ResponseBody>

    @POST("https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent")
    fun gemini(@Path("model") model: String, @Header("x-goog-api-key") key: String, @Body body: Map<String, @JvmSuppressWildcards Any>): Call<GeminiAnswer>

    @POST
    fun openRouter(@Url url: String, @Header("Authorization") key: String, @Body body: Map<String, @JvmSuppressWildcards Any>): Call<RouterAnswer>

    @GET("https://open.er-api.com/v6/latest/USD")
    fun rates(): Call<ResponseBody>
}
