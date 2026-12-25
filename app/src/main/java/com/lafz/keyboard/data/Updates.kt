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
import com.lafz.keyboard.net.ApiService
import com.lafz.keyboard.net.RetrofitClient
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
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
    val available: Boolean = BuildConfig.SERVER_URL.isNotBlank(),
    private val installed: Int = BuildConfig.VERSION_CODE,
    private val api: ApiService = RetrofitClient.api,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var state = UpdateState(remembered())
        private set
    val listeners = Listeners()

    private fun set(next: UpdateState) {
        state = next
        listeners.tell()
    }

    /** The version found last time, unless it is installed by now. */
    private fun remembered(): Release? {
        val release = parse(settings.string(FOUND) ?: "") ?: return null
        return if (release.code > installed) release else null
    }

    /** Reads the last answer again. */
    fun reload() = set(UpdateState(remembered()))

    /** Asks the server, at most every six hours unless [now]. [onDone] gets false when it could not be reached. */
    fun check(now: Boolean = false, onDone: (Boolean) -> Unit = {}) {
        if (!available) { onDone(false); return }
        if (!now && clock() - number(CHECKED) < CHECK_EVERY) { onDone(true); return }
        set(state.copy(checking = now))
        api.version().enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                val text = response.body()?.string() ?: ""
                val found = parse(text)
                if (found == null) {
                    set(state.copy(checking = false))
                    onDone(false)
                    return
                }
                settings.putString(CHECKED, "${clock()}")
                settings.putString(FOUND, text)
                if (found.code <= installed) set(UpdateState())
                else if (found.code == state.release?.code) set(state.copy(release = found, checking = false))
                else set(UpdateState(found))
                onDone(true)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                set(state.copy(checking = false))
                onDone(false)
            }
        })
    }

    private val refusals get() = settings.string(REFUSED)?.split(":")?.takeIf { it.first() == "${state.release?.code}" }?.getOrNull(1)?.toIntOrNull() ?: 0

    /** The question may be asked: fewer than three times no, and the last no was a while ago. */
    val asks get() = state.release != null && refusals < MOST_NO && clock() >= number(QUIET)

    /** The user said no, or swiped the question away. */
    fun later() {
        val release = state.release ?: return
        settings.putString(REFUSED, "${release.code}:${refusals + 1}")
        settings.putString(QUIET, "${clock() + AGAIN}")
        NotificationManagerCompat.from(app).cancel(ID)
    }

    /** Runs when the keyboard opens. Asks with a notification, or through [banner] when notifications are off. */
    fun tick(banner: (Release) -> Boolean) = check {
        val release = state.release
        // One question at a time: it waits for an answer for a day before it is shown again.
        if (release != null && asks && clock() - number(SHOWN) >= AGAIN) {
            if (notify(release) || banner(release)) settings.putString(SHOWN, "${clock()}")
        }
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

    private var busy = false

    /** Downloads the file, compares its fingerprint, and leaves it ready to install. */
    fun fetch(onDone: () -> Unit) {
        val release = state.release ?: return
        if (state.file?.exists() == true) { onDone(); return }
        if (busy) return
        busy = true
        NotificationManagerCompat.from(app).cancel(ID)
        set(state.copy(progress = 0f, error = null))
        Worker.run {
            val file = download(release)
            Worker.onMain {
                busy = false
                if (file == null) {
                    set(state.copy(progress = null, error = "The download did not finish. Check your internet and try again."))
                } else {
                    set(state.copy(progress = null, file = file))
                    onDone()
                }
            }
        }
    }

    /** Runs on the second thread. Returns null when the file did not arrive complete. */
    private fun download(release: Release): File? {
        val folder = File(app.cacheDir, "updates")
        folder.mkdirs()
        val file = File(folder, "Lafz-${release.code}.apk")
        for (old in folder.listFiles() ?: emptyArray()) if (old != file) old.delete()
        if (file.exists() && fingerprint(file) == release.sha) return file
        try {
            val body = api.download(release.apk).execute().body() ?: return null
            val from = body.byteStream()
            val to = file.outputStream()
            val part = ByteArray(64 * 1024)
            var done = 0L
            var told = 0
            while (true) {
                val count = from.read(part)
                if (count < 0) break
                to.write(part, 0, count)
                done += count
                if (done > MOST_BYTES) break
                val percent = if (release.size > 0) (done * 100 / release.size).toInt().coerceAtMost(100) else 0
                if (percent > told) {
                    told = percent
                    Worker.onMain { if (busy) set(state.copy(progress = percent / 100f)) }
                }
            }
            to.close()
            from.close()
        } catch (e: IOException) {
            return null
        }
        if (fingerprint(file) == release.sha) return file
        file.delete()
        return null
    }

    /** Hands the file to Android, which shows its own question and only accepts a file signed with the same key as this app. */
    fun install(from: Context) {
        val file = state.file?.takeIf { it.exists() } ?: return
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
    }
}

/** "Not now" on the notification, or a swipe. */
class UpdateAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.graph.updates.later()
}
