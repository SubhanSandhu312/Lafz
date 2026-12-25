package com.lafz.keyboard.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Storage layer: one SQLite file on the device, with every personal column encrypted. */
class Store(context: Context, private val settings: Settings, private val scope: CoroutineScope) {

    private val helper = object : SQLiteOpenHelper(context, "lafz.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE contacts(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, relation TEXT, tone TEXT, lang TEXT, notes TEXT)")
            db.execSQL("CREATE TABLE shortcuts(id INTEGER PRIMARY KEY AUTOINCREMENT, trig TEXT UNIQUE, body TEXT, pack TEXT)")
            db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, action TEXT, before TEXT, after TEXT, app TEXT)")
            db.execSQL("CREATE TABLE stats(day INTEGER PRIMARY KEY, words INTEGER, actions INTEGER)")
            db.execSQL("CREATE TABLE words(word TEXT PRIMARY KEY, uses INTEGER)")
            Starter.shortcuts.forEach { db.insert("shortcuts", null, it.values()) }
        }

        override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit
    }

    private val lock = Mutex()
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    private val _shortcuts = MutableStateFlow<List<Shortcut>>(emptyList())
    private val _history = MutableStateFlow<List<HistoryItem>>(emptyList())
    private val _stats = MutableStateFlow(Stats(today = today()))
    private val _words = MutableStateFlow<Map<String, Int>>(emptyMap())
    val contacts: StateFlow<List<Contact>> = _contacts
    val shortcuts: StateFlow<List<Shortcut>> = _shortcuts
    val history: StateFlow<List<HistoryItem>> = _history
    val stats: StateFlow<Stats> = _stats
    /** Words the user types often that the built-in dictionary does not know. */
    val words: StateFlow<Map<String, Int>> = _words

    init {
        write { }
    }

    fun save(contact: Contact) = write { it.upsert("contacts", contact.id, contact.values()) }
    fun delete(contact: Contact) = write { it.delete("contacts", "id=?", arrayOf("${contact.id}")) }
    fun save(shortcut: Shortcut) = write { it.upsert("shortcuts", shortcut.id, shortcut.values()) }
    fun delete(shortcut: Shortcut) = write { it.delete("shortcuts", "id=?", arrayOf("${shortcut.id}")) }
    fun install(items: List<Shortcut>) = write { db ->
        items.forEach { db.insertWithOnConflict("shortcuts", null, it.values(), SQLiteDatabase.CONFLICT_IGNORE) }
    }
    fun uninstall(pack: String) = write { it.delete("shortcuts", "pack=?", arrayOf(pack)) }
    fun delete(item: HistoryItem) = write { it.delete("history", "id=?", arrayOf("${item.id}")) }

    /** Counts polished words for the streak and, if the user allows it, keeps the text on this device. */
    fun record(action: String, before: String, after: String, app: String) = write { db ->
        val words = after.split(Regex("\\s+")).count { it.isNotBlank() }
        db.execSQL("INSERT OR IGNORE INTO stats VALUES(?,0,0)", arrayOf(today()))
        db.execSQL("UPDATE stats SET words=words+?, actions=actions+1 WHERE day=?", arrayOf<Any>(words, today()))
        if (settings.now.saveHistory) {
            db.insert("history", null, ContentValues().apply {
                put("time", System.currentTimeMillis())
                put("action", action)
                put("before", Crypto.seal(before))
                put("after", Crypto.seal(after))
                put("app", app)
            })
            db.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT 200)")
        }
    }

    fun learnWord(word: String) = write { db ->
        val sealed = _words.value + (word to (_words.value[word] ?: 0) + 1)
        _words.value = sealed
        // Words are personal too, so the whole map is stored as one sealed value.
        db.delete("words", null, null)
        db.insert("words", null, ContentValues().apply {
            put("word", Crypto.seal(sealed.entries.sortedByDescending { it.value }.take(600).joinToString("\n") { "${it.key}\t${it.value}" }))
            put("uses", 0)
        })
    }

    /** The one-tap "delete everything" from the report. */
    fun deleteEverything() {
        settings.wipe()
        write { db ->
            listOf("contacts", "history", "stats", "words", "shortcuts").forEach { db.delete(it, null, null) }
            db.execSQL("VACUUM")
        }
    }

    private fun write(block: (SQLiteDatabase) -> Unit) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                val db = helper.writableDatabase
                block(db)
                refresh(db)
            }
        }
    }

    private fun refresh(db: SQLiteDatabase) {
        _contacts.value = db.rows("SELECT * FROM contacts ORDER BY id") {
            Contact(
                getLong(0), Crypto.open(getString(1)),
                Relation.entries.find { r -> r.name == getString(2) } ?: Relation.Friend,
                Tone.entries.find { t -> t.name == getString(3) } ?: Tone.Auto,
                Lang.entries.find { l -> l.name == getString(4) },
                Crypto.open(getString(5)),
            )
        }
        _shortcuts.value = db.rows("SELECT * FROM shortcuts ORDER BY pack, trig") {
            Shortcut(getLong(0), getString(1), Crypto.open(getString(2)), getString(3))
        }
        _history.value = db.rows("SELECT * FROM history ORDER BY id DESC") {
            HistoryItem(getLong(0), getLong(1), getString(2), Crypto.open(getString(3)), Crypto.open(getString(4)), getString(5))
        }
        _stats.value = Stats(db.rows("SELECT * FROM stats") { DayStat(getLong(0), getInt(1), getInt(2)) }, today())
        _words.value = db.rows("SELECT word FROM words") { Crypto.open(getString(0)) }
            .flatMap { it.split("\n") }.mapNotNull { line ->
                line.split("\t").takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 1) }
            }.toMap()
    }

    private fun today() = LocalDate.now().toEpochDay()

    private fun Contact.values() = ContentValues().apply {
        put("name", Crypto.seal(name)); put("relation", relation.name); put("tone", tone.name)
        put("lang", language?.name); put("notes", Crypto.seal(notes))
    }

    private fun SQLiteDatabase.upsert(table: String, id: Long, values: ContentValues) {
        if (id > 0) updateWithOnConflict(table, values, "id=?", arrayOf("$id"), SQLiteDatabase.CONFLICT_REPLACE)
        else insertWithOnConflict(table, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun <T> SQLiteDatabase.rows(sql: String, map: Cursor.() -> T): List<T> =
        rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(c.map()) } }
}

private fun Shortcut.values() = ContentValues().apply {
    put("trig", trigger); put("body", Crypto.seal(body)); put("pack", pack)
}
