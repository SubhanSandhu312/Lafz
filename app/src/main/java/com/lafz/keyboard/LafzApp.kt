package com.lafz.keyboard

import android.app.Application
import android.content.Context
import android.util.Log
import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.ai.LafzAi
import com.lafz.keyboard.data.Account
import com.lafz.keyboard.data.Boards
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Rates
import com.lafz.keyboard.data.Settings
import com.lafz.keyboard.data.Store
import com.lafz.keyboard.data.Updates
import com.lafz.keyboard.engine.Predictor
import com.lafz.keyboard.engine.RomanUrdu
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

open class LafzApp : Application() {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
    }
}

/** Everything shared by the keyboard, the app and the services. Built once per process. */
class Graph(private val app: Context) {
    /** A storage failure is logged instead of taking the user's keyboard down with it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.e("Lafz", "Background work failed", e) })
    val settings = Settings(app)
    val store = Store(app, settings, scope)
    val boards = Boards(settings)
    val account = Account(settings, boards)
    val updates = Updates(app, settings)
    val client = AiClient(account = account.takeIf { it.available })
    val ai = LafzAi(client, settings)
    val rates = Rates(settings)

    val roman by lazy { RomanUrdu(lines("roman").asSequence()) }
    val predictor by lazy { Predictor(lines("en"), lines("ur"), roman) { store.words.value } }

    /** Latest message sender per app, kept in memory only and used to pick the right tone. */
    val lastSender = ConcurrentHashMap<String, String>()

    init {
        scope.launch { predictor }
        scope.launch { settings.prefs.collect { boards.notice() } }
        account.follow(scope)
    }

    /** The contact this conversation most likely belongs to. */
    fun contactFor(pkg: String): Contact? {
        val people = store.contacts.value
        val sender = lastSender[pkg]?.lowercase()
        return people.find { sender != null && it.name.isNotBlank() && it.name.lowercase() in sender }
            ?: people.find { it.id == settings.lastContact(pkg) }
    }

    private fun lines(name: String) = app.assets.open("dict/$name.txt").bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
}

val Context.graph: Graph get() = (applicationContext as LafzApp).graph
