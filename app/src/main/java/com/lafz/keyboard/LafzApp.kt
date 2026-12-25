package com.lafz.keyboard

import android.app.Application
import android.content.Context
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

/** Android creates this class first, before any screen, keyboard or service of Lafz. */
open class LafzApp : Application() {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
    }
}

/** Everything shared by the keyboard, the screens and the services. There is only one of it. */
class Graph(private val app: Context) {
    val settings = Settings(app)
    val store = Store(app, settings)
    val boards = Boards(settings)
    val account = Account(settings, boards)
    val updates = Updates(app, settings)
    val client = AiClient(account = if (account.available) account else null)
    val ai = LafzAi(client, settings)
    val rates = Rates(settings)

    // "lazy" means: read the file when the word list is needed for the first time.
    val roman by lazy { RomanUrdu(lines("roman").asSequence()) }
    val predictor by lazy { Predictor(lines("en"), lines("ur"), roman) { store.words } }

    /** Latest message sender per app, kept in memory only and used to pick the right tone. */
    val lastSender = HashMap<String, String>()

    init {
        // The word lists are big, so they are read on a thread of their own before the first key is pressed.
        Thread { predictor }.start()
        settings.listeners.add { boards.notice() }
    }

    /** The contact this conversation most likely belongs to. */
    fun contactFor(pkg: String): Contact? {
        val sender = lastSender[pkg]?.lowercase()
        if (sender != null) {
            for (person in store.contacts) if (person.name.isNotBlank() && person.name.lowercase() in sender) return person
        }
        return store.contacts.find { it.id == settings.lastContact(pkg) }
    }

    private fun lines(name: String) = app.assets.open("dict/$name.txt").bufferedReader().readLines().filter { it.isNotBlank() }
}

/** Lets every screen and service write graph.settings, graph.ai and so on. */
val Context.graph: Graph get() = (applicationContext as LafzApp).graph
