package com.lafz.keyboard.data

import com.lafz.keyboard.engine.Quick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Daily exchange rates from a free, key-less service. No user text is ever part of the request. */
class Rates(private val settings: Settings) {
    init {
        settings.string("rates")?.let(::apply)
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toString()
        if (settings.string("ratesDay") == today) return@withContext
        runCatching {
            val http = URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection
            http.connectTimeout = 8000
            http.readTimeout = 8000
            http.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()?.let { body ->
            if (apply(body)) {
                settings.putString("rates", body)
                settings.putString("ratesDay", today)
            }
        }
    }

    private fun apply(body: String): Boolean = runCatching {
        val json = JSONObject(body)
        val table = json.getJSONObject("rates")
        Quick.rates = table.keys().asSequence().associateWith { table.getDouble(it) }.filterValues { it > 0 }
        Quick.ratesDate = json.optString("time_last_update_utc").split(" ").drop(1).take(3).joinToString(" ")
    }.isSuccess
}
