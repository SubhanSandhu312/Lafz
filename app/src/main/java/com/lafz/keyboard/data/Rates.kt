package com.lafz.keyboard.data

import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.net.RetrofitClient
import okhttp3.ResponseBody
import org.json.JSONException
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.time.LocalDate

/** Daily exchange rates from a free service without a key. No user text is ever part of the request. */
class Rates(private val settings: Settings) {
    init {
        val saved = settings.string("rates")
        if (saved != null) use(saved)
    }

    fun refresh() {
        val today = LocalDate.now().toString()
        if (settings.string("ratesDay") == today) return
        RetrofitClient.api.rates().enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                val text = response.body()?.string() ?: return
                if (use(text)) {
                    settings.putString("rates", text)
                    settings.putString("ratesDay", today)
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                // Without internet the rates of the last day stay in use.
            }
        })
    }

    private fun use(text: String): Boolean {
        try {
            val json = JSONObject(text)
            val table = json.getJSONObject("rates")
            val rates = HashMap<String, Double>()
            for (currency in table.keys()) {
                val rate = table.getDouble(currency)
                if (rate > 0) rates[currency] = rate
            }
            Quick.rates = rates
            Quick.ratesDate = json.optString("time_last_update_utc").split(" ").drop(1).take(3).joinToString(" ")
            return true
        } catch (e: JSONException) {
            return false
        }
    }
}
