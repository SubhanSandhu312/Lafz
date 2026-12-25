package com.lafz.keyboard

import com.lafz.keyboard.net.ApiService
import com.lafz.keyboard.net.RetrofitClient
import okhttp3.Headers
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Stands in for the internet: [answer] gets the address, the headers and the body, and returns the status and the text. */
class FakeServer(private val answer: (url: String, headers: Headers, body: String) -> Pair<Int, String>) {
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val sent = Buffer()
        request.body()?.writeTo(sent)
        val (code, text) = answer(request.url().toString(), request.headers(), sent.readUtf8())
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("-").body(ResponseBody.create(MediaType.get("application/json"), text)).build()
    }.build()

    val api: ApiService = RetrofitClient.create("https://lafz.test/", client)

    /** Waits until every request that was sent has been answered. */
    fun rest() {
        waitUntil { client.dispatcher().runningCallsCount() == 0 }
        ShadowLooper.idleMainLooper()
    }
}

/** Answers come back on the main thread, which only runs here while a test waits. */
fun waitUntil(seconds: Int = 15, done: () -> Boolean) {
    val start = System.currentTimeMillis()
    var last = start
    while (true) {
        val now = System.currentTimeMillis()
        ShadowLooper.idleMainLooper(now - last, TimeUnit.MILLISECONDS)
        last = now
        if (done()) return
        if (now - start > seconds * 1000) throw AssertionError("It took longer than $seconds seconds")
        Thread.sleep(5)
    }
}

/** Runs a function of the app that answers later, and waits for the answer. */
fun <T> answerOf(seconds: Int = 15, ask: (onFail: (String) -> Unit, onDone: (T) -> Unit) -> Unit): T {
    var answer: T? = null
    var error: String? = null
    ask({ error = it }, { answer = it })
    waitUntil(seconds) { answer != null || error != null }
    return answer ?: throw AssertionError("It failed: $error")
}

/** The same for functions that only say "done". */
fun finish(ask: (onFail: (String) -> Unit, onDone: () -> Unit) -> Unit) {
    answerOf<Boolean> { onFail, onDone -> ask(onFail) { onDone(true) } }
}

/** Waits for the message of something that has to fail. */
fun failureOf(ask: (onFail: (String) -> Unit, onDone: () -> Unit) -> Unit): String {
    var error: String? = null
    var done = false
    ask({ error = it }, { done = true })
    waitUntil { done || error != null }
    return error ?: throw AssertionError("It should have failed")
}
