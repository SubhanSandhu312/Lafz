package com.lafz.keyboard

import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.data.Account
import com.lafz.keyboard.data.User
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private val server = FakeServer { url, headers, body -> sent += Triple(url, headers["Authorization"], JSONObject(body)); answer(url) }
    private var clock = { 1_800_000_000_000L }

    private fun account() = Account(settings, app.graph.boards, true, server.api, { clock() })
    private fun Account.signUpNow() = finish { onFail, onDone -> signUp(" Hania ", " h@example.com ", "a long password", onFail, onDone) }
    private fun Account.logInNow(email: String = "h@example.com") = finish { onFail, onDone -> logIn(email, "a long password", onFail, onDone) }
    private fun Account.reportNow(opened: Boolean = false) { report(opened); server.rest() }
    private fun Account.catchUpNow() { catchUp(); server.rest() }
    private fun AiClient.askNow(json: Boolean = false) = answerOf<String> { onFail, onDone -> ask("sys", "words", json, onFail = onFail, onDone = onDone) }
    private fun AiClient.failNow() = failureOf { onFail, onDone -> ask("s", "u", onFail = onFail) { onDone() } }
    private fun signUpFails() = failureOf { onFail, onDone -> account().signUp("H", "h@example.com", "a long password", onFail, onDone) }

    @Before fun fresh() { settings.wipe(); settings.putString(Account.KEY, ""); settings.update { it.copy(theme = "midnight", name = "") } }

    @Test fun signingUpKeepsTheChosenLookAndSurvivesARestart() {
        settings.update { it.copy(theme = "ajrak") }
        account().signUpNow()
        assertEquals("https://lafz.test/api/signup", sent[0].first)
        assertEquals("ajrak", sent[0].third.getString("look"))
        assertEquals("h@example.com", sent[0].third.getString("email"))
        assertEquals("ajrak", settings.now.theme)
        assertEquals("Hania", settings.now.name)
        assertEquals(User("Hania", "h@example.com"), account().user)
    }

    @Test fun loggingInBringsTheLookOfTheAccount() {
        account().logInNow()
        assertEquals("stars", settings.now.theme)
        answer = { 200 to """{"token":"t1","user":{"name":"Hania","email":"h@example.com","look":"from-a-newer-app"}}""" }
        account().logInNow()
        assertEquals("stars", settings.now.theme)
    }

    @Test fun nothingReadableIsStoredOnThePhone() {
        account().logInNow()
        val raw = app.getSharedPreferences("lafz", 0).all.toString()
        assertFalse("t1\"" in raw || "h@example.com" in raw || "a long password" in raw)
    }

    @Test fun theServersReasonIsShown() {
        answer = { 409 to """{"error":"This email already has an account. Log in instead."}""" }
        assertEquals("This email already has an account. Log in instead.", signUpFails())
        answer = { 502 to "<html>bad gateway</html>" }
        assertTrue("not answering" in signUpFails())
        answer = { throw IOException() }
        assertTrue("internet" in signUpFails())
    }

    @Test fun beingOfflineNeverLogsOutButAnEndedSessionDoes() {
        val a = account()
        a.logInNow()
        answer = { throw IOException() }
        a.reportNow(opened = true)
        assertEquals("Hania", a.user?.name)
        answer = { 401 to """{"error":"Please log in again."}""" }
        a.reportNow()
        assertNull(a.user)
        assertNull(account().user)
    }

    @Test fun deletingTheAccountMustReachTheServer() {
        val a = account()
        a.logInNow()
        answer = { throw IOException() }
        assertTrue("server" in failureOf { onFail, onDone -> a.delete(onFail, onDone) })
        assertEquals("Hania", a.user?.name)
        answer = { 200 to """{"ok":true}""" }
        finish { onFail, onDone -> a.delete(onFail, onDone) }
        assertNull(a.user)
        assertEquals("Bearer t1", sent.last().second)
    }

    @Test fun withoutTheServerOnlyAPersonalBuildStillAnswers() {
        val a = account()
        a.logInNow()
        answer = { throw IOException() }
        val gemini = FakeServer { _, _, _ -> 200 to """{"candidates":[{"content":{"parts":[{"text":"from the key"}]}}]}""" }
        assertEquals("from the key", AiClient(keys = listOf("k"), api = gemini.api, account = a).askNow())
        assertTrue("server" in AiClient(keys = emptyList(), account = a).failNow())
    }

    @Test fun clearingLocalDataKeepsTheLogin() {
        account().logInNow()
        settings.wipe()
        assertEquals("h@example.com", account().user?.email)
    }

    @Test fun aiGoesThroughTheServerOnlyWhenLoggedIn() {
        val a = account()
        var direct = 0
        val client = AiClient(keys = listOf("unused"), api = FakeServer { _, _, _ -> direct++; 200 to "{}" }.api, account = a)
        assertTrue("log in" in client.failNow())
        a.logInNow()
        answer = { 200 to """{"text":"done","engine":"Gemini"}""" }
        assertEquals("done", client.askNow(json = true))
        assertEquals("https://lafz.test/api/ai", sent.last().first)
        assertTrue(sent.last().third.getBoolean("json"))
        answer = { 429 to """{"error":"You have used today's AI help."}""" }
        assertEquals("You have used today's AI help.", client.failNow())
        assertEquals("the keys must not be used", 0, direct)
    }

    @Test fun aKeyboardSavedWithoutInternetIsSentLater() {
        val boards = app.graph.boards
        boards.clear(); boards.owner = null
        var now = 1_800_000_000_000L
        clock = { now }
        val a = account()
        a.logInNow()
        boards.use(com.lafz.keyboard.ime.Board().swap("q", "p"))
        answer = { throw java.io.IOException("offline") }
        a.reportNow(); sent.clear()
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"user":{"name":"Hania","email":"h@example.com","look":"","boardAt":0}}""" }
        a.catchUpNow()
        assertTrue("not at every key press", sent.isEmpty())
        now += 6 * 60_000; a.catchUpNow()
        assertEquals("https://lafz.test/api/board", sent.last().first)
        val calls = sent.size
        now += 6 * 60_000; a.catchUpNow()
        assertEquals("sent once is enough", calls, sent.size)
        boards.clear()
    }

    @Test fun theArrangedKeyboardComesBackWithTheAccount() {
        val boards = app.graph.boards
        boards.clear(); boards.owner = null
        val a = account()
        a.logInNow()
        assertFalse("nothing arranged, nothing sent", sent.any { "/board" in it.first })
        boards.use(com.lafz.keyboard.ime.Board().swap("q", "p"))
        val at = boards.state.at; val saved = boards.export()
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"token":"t1","user":{"name":"Hania","email":"h@example.com","look":"","boardAt":0}}""" }
        a.reportNow()
        assertEquals("https://lafz.test/api/board", sent.last().first)
        assertEquals(at, sent.last().third.getLong("at"))
        // Another person on the same phone starts with a normal keyboard.
        answer = { url -> if (url.endsWith("/board")) 200 to """{"ok":true}""" else 200 to """{"token":"t2","user":{"name":"Bilal","email":"b@example.com","look":"","boardAt":0}}""" }
        account().logInNow("b@example.com")
        assertEquals(com.lafz.keyboard.ime.Board(), settings.now.board)
        // And the first one gets theirs back.
        answer = { 200 to JSONObject().put("token", "t3").put("user", JSONObject().put("name", "Hania").put("email", "h@example.com").put("board", saved).put("boardAt", at)).toString() }
        account().logInNow()
        assertEquals(com.lafz.keyboard.ime.Board().swap("q", "p"), settings.now.board)
    }
}
