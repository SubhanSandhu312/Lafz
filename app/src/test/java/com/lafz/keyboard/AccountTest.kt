package com.lafz.keyboard

import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.ai.AiException
import com.lafz.keyboard.data.Account
import com.lafz.keyboard.data.AccountException
import com.lafz.keyboard.data.User
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class AccountTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val settings get() = app.graph.settings
    private val sent = mutableListOf<Triple<String, String?, JSONObject>>()
    private var answer: (String) -> Pair<Int, String> = { 200 to """{"token":"t1","user":{"name":"Hania","email":"h@example.com","look":"stars"}}""" }

    private fun account() = Account(settings, app.graph.boards, "https://lafz.test/", { url, headers, body, _ -> sent += Triple(url, headers["Authorization"], JSONObject(body)); answer(url) })
    private fun failure(block: suspend () -> Unit): Exception = runBlocking { try { block(); null } catch (e: Exception) { e } } ?: throw AssertionError("It should have failed")

    @Before fun fresh() { settings.wipe(); settings.putString(Account.KEY, ""); settings.update { it.copy(theme = "midnight", name = "") } }

    @Test fun signingUpKeepsTheChosenLookAndSurvivesARestart() = runBlocking {
        settings.update { it.copy(theme = "ajrak") }
        account().signUp(" Hania ", " h@example.com ", "a long password")
        assertEquals("https://lafz.test/api/signup", sent[0].first)
        assertEquals("ajrak", sent[0].third.getString("look"))
        assertEquals("h@example.com", sent[0].third.getString("email"))
        assertEquals("ajrak", settings.now.theme)
        assertEquals("Hania", settings.now.name)
        assertEquals(User("Hania", "h@example.com"), account().user.value)
    }

    @Test fun loggingInBringsTheLookOfTheAccount() = runBlocking {
        account().logIn("h@example.com", "a long password")
        assertEquals("stars", settings.now.theme)
        answer = { 200 to """{"token":"t1","user":{"name":"Hania","email":"h@example.com","look":"from-a-newer-app"}}""" }
        account().logIn("h@example.com", "a long password")
        assertEquals("stars", settings.now.theme)
    }

    @Test fun nothingReadableIsStoredOnThePhone() = runBlocking {
        account().logIn("h@example.com", "a long password")
        val raw = app.getSharedPreferences("lafz", 0).all.toString()
        assertFalse("t1\"" in raw || "h@example.com" in raw || "a long password" in raw)
    }

    @Test fun theServersReasonIsShown() {
        answer = { 409 to """{"error":"This email already has an account. Log in instead."}""" }
        assertEquals("This email already has an account. Log in instead.", failure { account().signUp("H", "h@example.com", "a long password") }.message)
        answer = { 502 to "<html>bad gateway</html>" }
        assertTrue("not answering" in failure { account().signUp("H", "h@example.com", "a long password") }.message!!)
        answer = { throw IOException() }
        assertTrue("internet" in failure { account().signUp("H", "h@example.com", "a long password") }.message!!)
    }

    @Test fun beingOfflineNeverLogsOutButAnEndedSessionDoes() = runBlocking {
        val a = account()
        a.logIn("h@example.com", "a long password")
        answer = { throw IOException() }
        a.report(opened = true)
        assertEquals("Hania", a.user.value?.name)
        answer = { 401 to """{"error":"Please log in again."}""" }
        a.report()
        assertNull(a.user.value)
        assertNull(account().user.value)
    }

    @Test fun deletingTheAccountMustReachTheServer() = runBlocking {
        val a = account()
        a.logIn("h@example.com", "a long password")
        answer = { throw IOException() }
        assertTrue(failure { a.delete() } is AccountException)
        assertEquals("Hania", a.user.value?.name)
        answer = { 200 to """{"ok":true}""" }
        a.delete()
        assertNull(a.user.value)
        assertEquals("Bearer t1", sent.last().second)
    }

    @Test fun withoutTheServerOnlyAPersonalBuildStillAnswers() = runBlocking {
        val a = account()
        a.logIn("h@example.com", "a long password")
        answer = { throw IOException() }
        val gemini = """{"candidates":[{"content":{"parts":[{"text":"from the key"}]}}]}"""
        assertEquals("from the key", AiClient(keys = listOf("k"), transport = { _, _, _, _ -> 200 to gemini }, account = a).ask("s", "u"))
        assertTrue("server" in failure { AiClient(keys = emptyList(), account = a).ask("s", "u") }.message!!)
    }

    @Test fun clearingLocalDataKeepsTheLogin() = runBlocking {
        account().logIn("h@example.com", "a long password")
        settings.wipe()
        assertEquals("h@example.com", account().user.value?.email)
    }

    @Test fun aiGoesThroughTheServerOnlyWhenLoggedIn() = runBlocking {
        val a = account()
        val client = AiClient(keys = listOf("unused"), transport = { _, _, _, _ -> fail("The keys must not be used"); 0 to "" }, account = a)
        assertTrue("log in" in failure { client.ask("s", "u") }.message!!)
        a.logIn("h@example.com", "a long password")
        answer = { 200 to """{"text":"done","engine":"Gemini"}""" }
        assertEquals("done", client.ask("sys", "words", json = true))
        assertEquals("https://lafz.test/api/ai", sent.last().first)
        assertTrue(sent.last().third.getBoolean("json"))
        answer = { 429 to """{"error":"You have used today's AI help."}""" }
        assertEquals("You have used today's AI help.", (failure { client.ask("s", "u") } as AiException).message)
    }

    @Test fun aKeyboardSavedWithoutInternetIsSentLater() = runBlocking {
        val boards = app.graph.boards
        boards.clear(); boards.owner = null
        var now = 1_800_000_000_000L
        val a = Account(settings, boards, "https://lafz.test/", { url, _, body, _ -> sent += Triple(url, "", JSONObject(body)); answer(url) }) { now }
        a.logIn("h@example.com", "a long password")
        boards.use(com.lafz.keyboard.ime.Board().swap("q", "p"))
        answer = { throw java.io.IOException("offline") }
        a.report(); sent.clear()
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"user":{"name":"Hania","email":"h@example.com","look":"","boardAt":0}}""" }
        a.catchUp()
        assertTrue("not at every key press", sent.isEmpty())
        now += 6 * 60_000; a.catchUp()
        assertEquals("https://lafz.test/api/board", sent.last().first)
        val calls = sent.size
        now += 6 * 60_000; a.catchUp()
        assertEquals("sent once is enough", calls, sent.size)
        boards.clear()
    }

    @Test fun theArrangedKeyboardComesBackWithTheAccount() = runBlocking {
        val boards = app.graph.boards
        boards.clear(); boards.owner = null
        val a = account()
        a.logIn("h@example.com", "a long password")
        assertFalse("nothing arranged, nothing sent", sent.any { "/board" in it.first })
        boards.use(com.lafz.keyboard.ime.Board().swap("q", "p"))
        val at = boards.state.value.at; val saved = boards.export()
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"token":"t1","user":{"name":"Hania","email":"h@example.com","look":"","boardAt":0}}""" }
        a.report()
        assertEquals("https://lafz.test/api/board", sent.last().first)
        assertEquals(at, sent.last().third.getLong("at"))
        // Another person on the same phone starts with a normal keyboard.
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"token":"t2","user":{"name":"Bilal","email":"b@example.com","look":"","boardAt":0}}""" }
        account().logIn("b@example.com", "a long password")
        assertEquals(com.lafz.keyboard.ime.Board(), settings.now.board)
        // And the first one gets theirs back.
        answer = { 200 to JSONObject().put("token", "t3").put("user", JSONObject().put("name", "Hania").put("email", "h@example.com").put("board", saved).put("boardAt", at)).toString() }
        account().logIn("h@example.com", "a long password")
        assertEquals(com.lafz.keyboard.ime.Board().swap("q", "p"), settings.now.board)
    }
}
