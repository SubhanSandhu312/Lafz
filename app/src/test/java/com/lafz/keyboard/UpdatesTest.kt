package com.lafz.keyboard

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import com.lafz.keyboard.data.Updates
import kotlinx.coroutines.runBlocking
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
    private fun updates(installed: Int = 4) = Updates(app, settings, "https://lafz.test/", installed, { url -> asked += url; if (!up) throw IOException(); if (url.endsWith(".apk")) file.inputStream() else json().byteInputStream() }, { now })
    private val day = Updates.AGAIN

    @Before fun fresh() = listOf("Found", "Checked", "Refused", "Quiet", "Shown").forEach { settings.putString("update$it", "") }

    @Test fun aNewerVersionIsFoundAndRememberedAndTheServerIsLeftInPeace() = runBlocking {
        val u = updates()
        assertTrue(u.check())
        assertEquals("5.0", u.state.value.release?.name)
        u.check(); assertEquals(1, asked.size)
        now += Updates.CHECK_EVERY; u.check(); assertEquals(2, asked.size)
        up = false
        assertFalse(u.check(now = true))
        assertEquals("5.0", updates().state.value.release?.name)
        assertNull("already installed", updates(installed = 5).state.value.release)
    }

    @Test fun threeTimesNoAndItIsOnlyShownInTheApp() = runBlocking {
        val u = updates()
        u.check()
        repeat(3) { i ->
            assertTrue("asks again after a day, time ${i + 1}", u.asks)
            u.later()
            assertFalse("not right away", u.asks)
            now += day
        }
        assertFalse(u.asks)
        now += 30 * day
        assertFalse(updates().asks)
        assertNotNull("still offered inside the app", updates().state.value.release)
        code = 6
        val next = updates(); next.check()
        assertTrue("a newer one may ask again", next.asks)
    }

    @Test fun theQuestionIsANotificationOrABanner() = runBlocking {
        val manager = app.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(false)
        var banners = 0
        val u = updates()
        u.tick { banners++; true }; u.tick { banners++; true }
        assertEquals("one question at a time", 1, banners)
        shadowOf(manager).setNotificationsEnabled(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        now += day
        u.tick { banners++; true }
        assertEquals(1, banners)
        val note = shadowOf(manager).allNotifications.single()
        assertEquals(listOf("Yes, update", "Not now"), note.actions.map { it.title })
        u.later()
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test fun onlyTheRightFileIsOfferedForInstalling() = runBlocking {
        val u = updates()
        u.check()
        file = "something else".toByteArray()
        u.fetch()
        assertNull(u.state.value.file); assertNotNull(u.state.value.error)
        file = apk
        u.fetch()
        assertEquals("a new version", u.state.value.file!!.readText()); assertNull(u.state.value.error)
        up = false; u.fetch()
        assertNotNull("not downloaded twice", u.state.value.file)
    }

    @Test fun brokenAnswersAreIgnored() {
        listOf("", "{}", json().replace("https://", "http://"), json().replace(sha, "abc")).forEach { assertNull(it, Updates.parse(it)) }
        assertNotNull(Updates.parse(json()))
    }
}
