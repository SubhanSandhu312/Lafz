package com.lafz.keyboard

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import com.lafz.keyboard.data.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class UpdatesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val settings = app.graph.settings
    private var now = 1_800_000_000_000L
    private val apk = "a new version".toByteArray()
    private val sha = File.createTempFile("lafz", ".bin").run { writeBytes(apk); Updates.fingerprint(this) }
    private var code = 5
    private var up = true
    private var file = apk
    private val asked = mutableListOf<String>()
    private fun json() = """{"code":$code,"name":"$code.0","date":"2026-01-01","notes":["Faster","Nicer"],"apk":"https://github.com/x/Lafz.apk","sha256":"$sha","size":${apk.size}}"""
    private val server = FakeServer { url, _, _ -> asked += url; if (!up) throw IOException(); 200 to if (url.endsWith(".apk")) file.decodeToString() else json() }
    private fun updates(installed: Int = 4) = Updates(app, settings, true, installed, server.api, { now })
    private fun Updates.checkNow(now: Boolean = false) = answerOf<Boolean> { _, onDone -> check(now, onDone) }
    private fun Updates.tickNow(banner: () -> Boolean) { tick { banner() }; server.rest() }
    private fun Updates.fetchNow() { fetch {}; waitUntil { state.progress == null } }
    private val day = Updates.AGAIN

    @Before fun fresh() = listOf("Found", "Checked", "Refused", "Quiet", "Shown").forEach { settings.putString("update$it", "") }

    @Test fun aNewerVersionIsFoundAndRememberedAndTheServerIsLeftInPeace() {
        val u = updates()
        assertTrue(u.checkNow())
        assertEquals("5.0", u.state.release?.name)
        u.checkNow(); assertEquals(1, asked.size)
        now += Updates.CHECK_EVERY; u.checkNow(); assertEquals(2, asked.size)
        up = false
        assertFalse(u.checkNow(now = true))
        assertEquals("5.0", updates().state.release?.name)
        assertNull("already installed", updates(installed = 5).state.release)
    }

    @Test fun threeTimesNoAndItIsOnlyShownInTheApp() {
        val u = updates()
        u.checkNow()
        repeat(3) { i ->
            assertTrue("asks again after a day, time ${i + 1}", u.asks)
            u.later()
            assertFalse("not right away", u.asks)
            now += day
        }
        assertFalse(u.asks)
        now += 30 * day
        assertFalse(updates().asks)
        assertNotNull("still offered inside the app", updates().state.release)
        code = 6
        val next = updates(); next.checkNow()
        assertTrue("a newer one may ask again", next.asks)
    }

    @Test fun theQuestionIsANotificationOrABanner() {
        val manager = app.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(false)
        var banners = 0
        val u = updates()
        u.tickNow { banners++; true }; u.tickNow { banners++; true }
        assertEquals("one question at a time", 1, banners)
        shadowOf(manager).setNotificationsEnabled(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        now += day
        u.tickNow { banners++; true }
        assertEquals(1, banners)
        val note = shadowOf(manager).allNotifications.single()
        assertEquals(listOf("Yes, update", "Not now"), note.actions.map { it.title })
        u.later()
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test fun onlyTheRightFileIsOfferedForInstalling() {
        val u = updates()
        u.checkNow()
        file = "something else".toByteArray()
        u.fetchNow()
        assertNull(u.state.file); assertNotNull(u.state.error)
        file = apk
        u.fetchNow()
        assertEquals("a new version", u.state.file!!.readText()); assertNull(u.state.error)
        up = false; u.fetchNow()
        assertNotNull("not downloaded twice", u.state.file)
    }

    @Test fun brokenAnswersAreIgnored() {
        listOf("", "{}", json().replace("https://", "http://"), json().replace(sha, "abc")).forEach { assertNull(it, Updates.parse(it)) }
        assertNotNull(Updates.parse(json()))
    }
}
