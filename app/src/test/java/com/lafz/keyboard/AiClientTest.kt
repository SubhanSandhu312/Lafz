package com.lafz.keyboard

import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.ai.AiException
import com.lafz.keyboard.ai.LafzAi
import com.lafz.keyboard.data.Lang
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
class AiClientTest {
    private val calls = mutableListOf<String>()
    private var now = 0L
    private val gemini = """{"candidates":[{"content":{"parts":[{"text":"hello"}]}}]}"""
    private val router = """{"choices":[{"message":{"content":"from backup"}}]}"""

    private fun client(answer: (String) -> Pair<Int, String>) = AiClient(
        listOf("k1", "k2", "k3", "k4"), "backup", "openrouter/free", "https://openrouter.ai/api/v1",
        { url, headers, _, _ -> (headers["x-goog-api-key"] ?: "router").let { calls += it; if ("openrouter" in url) 200 to router else answer(it) } }, { now },
    )

    @Test fun limitedKeyIsSkippedAndRests() = runBlocking {
        val c = client { if (it == "k1") 429 to "" else 200 to gemini }
        assertEquals("hello", c.ask("s", "u"))
        assertEquals(listOf("k1", "k2"), calls)
        repeat(4) { c.ask("s", "u") }
        assertEquals(1, calls.count { it == "k1" })
        now += 61_000
        repeat(4) { c.ask("s", "u") }
        assertEquals(2, calls.count { it == "k1" })
    }

    @Test fun openRouterAnswersWhenEveryKeyIsLimited() = runBlocking {
        val c = client { 429 to "" }
        assertEquals("from backup", c.ask("s", "u"))
        assertEquals(listOf("k1", "k2", "k3", "k4", "router"), calls)
        assertEquals(1, c.state.value.backupCalls)
    }

    @Test fun overloadIsRetriedOncePerModelThenAgainBeforeTheBackup() = runBlocking {
        val c = client { 503 to "" }
        assertEquals("from backup", c.ask("s", "u"))
        assertEquals(3, calls.count { it != "router" })
        assertEquals("router", calls.last())
    }

    @Test fun slowModelIsOvertakenByTheOther() = runBlocking {
        val c = AiClient(listOf("k1", "k2"), "b", "m", "https://x", { url, _, _, _ ->
            if ("flash-lite-latest" in url) Thread.sleep(9_000)
            200 to if ("flash-lite-latest" in url) gemini.replace("hello", "slow") else gemini
        })
        val from = System.currentTimeMillis()
        assertEquals("hello", c.ask("s", "u"))
        assertTrue(System.currentTimeMillis() - from < 5_000)
    }

    @Test fun offlineIsReportedPlainly() {
        val c = AiClient(listOf("k"), "b", "m", "https://x", { _, _, _, _ -> throw UnknownHostException() }, { 0 })
        val error = runCatching { runBlocking { c.ask("s", "u") } }.exceptionOrNull()
        assertTrue(error is AiException && "offline" in error.message!!)
    }

    @Test fun jsonIsFoundInsideProse() {
        assertEquals("x", LafzAi.parseObject("Sure!\n```json\n{\"a\":\"x\"}\n```")!!.getString("a"))
    }

    @Test fun noticesHalfConvertedAnswers() {
        assertTrue(LafzAi.mixesLatin("kal meeting hai", "سبا غaba mīṭing da", Lang.Pashto))
        assertEquals(false, LafzAi.mixesLatin("kal meeting hai", "کل meeting ہے", Lang.Urdu))
        assertEquals(false, LafzAi.mixesLatin("how are you", "kaise ho", Lang.RomanUrdu))
    }
}
