package com.lafz.keyboard.data

import android.content.Context

/** What is in the database, ready to use. Changes are written on a second thread, and [listeners] run when they are done. */
class Store(context: Context, private val settings: Settings) {
    private val db = DBHelper(context)

    var contacts: List<Contact> = emptyList()
        private set
    var shortcuts: List<Shortcut> = emptyList()
        private set
    var history: List<HistoryItem> = emptyList()
        private set
    var stats = Stats()
        private set

    /** Words the user types often that the built-in dictionary does not know. */
    var words: Map<String, Int> = emptyMap()
        private set

    val listeners = Listeners()

    init {
        Worker.run {
            val words = db.getWords()
            Worker.onMain { this.words = words }
        }
        change { }
    }

    fun save(contact: Contact) = change { db.saveContact(contact) }
    fun delete(contact: Contact) = change { db.delete("contacts", contact.id) }
    fun save(shortcut: Shortcut) = change { db.saveShortcut(shortcut) }
    fun delete(shortcut: Shortcut) = change { db.delete("shortcuts", shortcut.id) }
    fun install(items: List<Shortcut>) = change { db.addShortcuts(items) }
    fun uninstall(pack: String) = change { db.deletePack(pack) }
    fun delete(item: HistoryItem) = change { db.delete("history", item.id) }

    /** Counts polished words for the streak and, if the user allows it, keeps the text on this phone. */
    fun record(action: String, before: String, after: String, app: String) {
        val keep = settings.now.saveHistory
        change {
            db.countToday(after.split(Regex("\\s+")).count { it.isNotBlank() })
            if (keep) db.addHistory(HistoryItem(time = System.currentTimeMillis(), action = action, before = before, after = after, app = app))
        }
    }

    fun learnWord(word: String) {
        val more = words + (word to (words[word] ?: 0) + 1)
        words = more
        Worker.run { db.saveWords(more) }
    }

    /** The one-tap "delete everything". */
    fun deleteEverything() {
        settings.wipe()
        words = emptyMap()
        change { db.deleteEverything() }
    }

    /** Writes on the second thread, reads all lists again and hands them to the main thread. */
    private fun change(write: () -> Unit) {
        Worker.run {
            write()
            val newContacts = db.getContacts()
            val newShortcuts = db.getShortcuts()
            val newHistory = db.getHistory()
            val newStats = db.getStats()
            Worker.onMain {
                contacts = newContacts
                shortcuts = newShortcuts
                history = newHistory
                stats = newStats
                listeners.tell()
            }
        }
    }
}
