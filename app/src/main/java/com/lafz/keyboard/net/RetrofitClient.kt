package com.lafz.keyboard.net

import com.lafz.keyboard.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** One Retrofit for the whole app. */
object RetrofitClient {
    /** A build without a server still needs some address here. It is then never called. */
    private val BASE_URL = BuildConfig.SERVER_URL.ifBlank { "http://localhost" }.trimEnd('/') + "/"

    val api: ApiService by lazy { create(BASE_URL, OkHttpClient()) }

    fun create(baseUrl: String, client: OkHttpClient): ApiService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ApiService::class.java)
}
