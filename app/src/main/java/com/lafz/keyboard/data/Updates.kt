package com.lafz.keyboard.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.MainActivity
import com.lafz.keyboard.R
import com.lafz.keyboard.graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A newer Lafz that can be installed. [sha] is the fingerprint of the file, so a damaged download is never opened. */
data class Release(val code: Int, val name: String, val date: String, val notes: List<String>, val apk: String, val sha: String, val size: Long)

/** [progress] runs from 0 to 1 while downloading. [file] is complete and checked. */
data class UpdateState(val release: Release? = null, val progress: Float? = null, val file: File? = null, val error: String? = null, val checking: Boolean = false)

/**
 * Looks for a newer version, asks politely, and installs it after a yes.
 * A no is asked again after a day. After three times no, the new version is only mentioned inside the app.
 */
class Updates(
    private val app: Context,
    private val settings: Settings,
    base: String = BuildConfig.SERVER_URL,
    private val installed: Int = BuildConfig.VERSION_CODE,
    private val open: (String) -> InputStream = ::download,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val base = base.trimEnd('/')
    val available = base.isNotBlank()
    private val _state = MutableStateFlow(UpdateState(settings.string(FOUND)?.let(::parse)?.takeIf { it.code > installed }))
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private val one = Mutex()

    /** Reads the last answer again. */
    fun reload() { _state.value = UpdateState(settings.string(FOUND)?.let(::parse)?.takeIf { it.code > installed }) }

    /** Asks the server, at most every six hours unless [now]. Returns false when it could not be reached. */
    suspend fun check(now: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!available) return@withContext false
        if (!now && clock() - number(CHECKED) < CHECK_EVERY) return@withContext true
        _state.update { it.copy(checking = now) }
        val body = try { open("$base/api/version").bufferedReader().use { it.readText() } } catch (_: IOException) { null }
        val found = body?.let(::parse)
        if (found != null) {
            settings.putString(CHECKED, "${clock()}")
            settings.putString(FOUND, body)
        }
        _state.update { s ->
            if (found == null) s.copy(checking = false)
            else if (found.code <= installed) UpdateState()
            else if (found.code == s.release?.code) s.copy(release = found, checking = false)
            else UpdateState(found)
        }
        found != null
    }

    private val refusals get() = settings.string(REFUSED)?.split(":")?.takeIf { it.first() == "${_state.value.release?.code}" }?.getOrNull(1)?.toIntOrNull() ?: 0

    /** The question may be asked: fewer than three times no, and the last no was a while ago. */
    val asks get() = _state.value.release != null && refusals < MOST_NO && clock() >= number(QUIET)

    /** The user said no, or swiped the question away. */
    fun later() {
        val release = _state.value.release ?: return
        settings.putString(REFUSED, "${release.code}:${refusals + 1}")
        settings.putString(QUIET, "${clock() + AGAIN}")
        NotificationManagerCompat.from(app).cancel(ID)
    }

    /** Runs when the keyboard opens. Asks with a notification, or through [banner] when notifications are off. */
    suspend fun tick(banner: (Release) -> Boolean) {
        check()
        val release = _state.value.release ?: return
        // One question at a time: it waits for an answer for a day before it is shown again.
        if (!asks || clock() - number(SHOWN) < AGAIN) return
        if (notify(release) || banner(release)) settings.putString(SHOWN, "${clock()}")
    }

    private fun notify(release: Release): Boolean {
        val manager = NotificationManagerCompat.from(app)
        if (!manager.areNotificationsEnabled()) return false
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "New versions", NotificationManager.IMPORTANCE_DEFAULT))
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun page(route: String, code: Int) = PendingIntent.getActivity(app, code, Intent(app, MainActivity::class.java).putExtra(MainActivity.ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val no = PendingIntent.getBroadcast(app, 11, Intent(app, UpdateAnswer::class.java), flags)
        val text = release.notes.joinToString("\n") { "• $it" }
        val note = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle("Lafz ${release.name} is ready. Update now?")
            .setContentText(release.notes.firstOrNull() ?: "Tap to see what is new.").setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(page("update", 12)).setDeleteIntent(no).setAutoCancel(true)
            .addAction(0, "Yes, update", page("update/now", 13)).addAction(0, "Not now", no).build()
        return try { manager.notify(ID, note); true } catch (_: SecurityException) { false }
    }

    /** Downloads the file, compares its fingerprint, and leaves it ready to install. */
    suspend fun fetch() {
        val release = _state.value.release ?: return
        if (_state.value.file?.exists() == true || !one.tryLock()) return
        try {
            NotificationManagerCompat.from(app).cancel(ID)
            _state.update { it.copy(progress = 0f, error = null) }
            withContext(Dispatchers.IO) {
                val folder = File(app.cacheDir, "updates").apply { mkdirs() }
                val file = File(folder, "Lafz-${release.code}.apk")
                folder.listFiles()?.forEach { if (it != file) it.delete() }
                if (!file.exists() || fingerprint(file) != release.sha) {
                    open(release.apk).use { from ->
                        file.outputStream().use { to ->
                            val part = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                ensureActive()
                                val n = from.read(part)
                                if (n < 0) break
                                to.write(part, 0, n)
                                done += n
                                if (done > MOST_BYTES) throw IOException("too large")
                                if (release.size > 0) _state.update { it.copy(progress = (done / release.size.toFloat()).coerceAtMost(1f)) }
                            }
                        }
                    }
                    if (fingerprint(file) != release.sha) { file.delete(); throw IOException("different file") }
                }
                _state.update { it.copy(progress = null, file = file) }
            }
        } catch (e: CancellationException) {
            _state.update { it.copy(progress = null) }
            throw e
        } catch (_: IOException) {
            _state.update { it.copy(progress = null, error = "The download did not finish. Check your internet and try again.") }
        } finally {
            one.unlock()
        }
    }

    /** Hands the file to Android, which shows its own question and only accepts a file signed with the same key as this app. */
    fun install(from: Context) {
        val file = _state.value.file?.takeIf { it.exists() } ?: return
        if (!app.packageManager.canRequestPackageInstalls()) {
            from.startActivity(Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        from.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    val mayInstall get() = app.packageManager.canRequestPackageInstalls()

    private fun number(key: String) = settings.string(key)?.toLongOrNull() ?: 0

    companion object {
        private const val FOUND = "updateFound"
        private const val CHECKED = "updateChecked"
        private const val REFUSED = "updateRefused"
        private const val QUIET = "updateQuiet"
        private const val SHOWN = "updateShown"
        private const val CHANNEL = "updates"
        private const val ID = 9
        const val MOST_NO = 3
        private const val HOUR = 3_600_000L
        const val CHECK_EVERY = 6 * HOUR
        const val AGAIN = 24 * HOUR
        private const val MOST_BYTES = 200L * 1024 * 1024

        /** Null for anything that is not a complete, safe description of a version. */
        fun parse(body: String): Release? = runCatching {
            val o = JSONObject(body)
            val notes = o.optJSONArray("notes")
            Release(
                o.getInt("code"), o.getString("name").take(20), o.optString("date").take(20),
                (0 until minOf(notes?.length() ?: 0, 8)).map { notes!!.getString(it).take(160) },
                o.getString("apk").also { require(it.startsWith("https://")) }, o.getString("sha256").lowercase().also { require(it.length == 64) }, o.optLong("size"),
            )
        }.getOrNull()

        fun fingerprint(file: File): String {
            val sum = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { s -> val part = ByteArray(64 * 1024); while (true) { val n = s.read(part); if (n < 0) break; sum.update(part, 0, n) } }
            return sum.digest().joinToString("") { "%02x".format(it) }
        }

        private fun download(url: String): InputStream {
            val http = URL(url).openConnection() as HttpURLConnection
            http.connectTimeout = 10_000
            http.readTimeout = 30_000
            if (http.responseCode != 200) { http.disconnect(); throw IOException("answer ${http.responseCode}") }
            return http.inputStream
        }
    }
}

/** "Not now" on the notification, or a swipe. */
class UpdateAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.graph.updates.later()
}
