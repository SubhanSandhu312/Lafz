package com.lafz.keyboard.data

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** The main thread draws the screen, so slow work such as the database runs on a second thread. */
object Worker {
    private val second = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** Runs [work] on the second thread, one job after the other. */
    fun run(work: () -> Unit) {
        second.execute {
            try { work() } catch (e: Exception) { android.util.Log.e("Lafz", "Background work failed", e) }
        }
    }

    /** Runs [work] on the main thread. Only there may views and shared values be changed. */
    fun onMain(work: () -> Unit) {
        main.post { work() }
    }
}

/** Functions that want to know when something changed, for example the open screen. */
class Listeners {
    private val all = ArrayList<() -> Unit>()

    fun add(listener: () -> Unit) { all.add(listener) }
    fun remove(listener: () -> Unit) { all.remove(listener) }

    fun tell() {
        for (listener in all.toList()) listener()
    }
}
