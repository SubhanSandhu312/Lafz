package com.lafz.keyboard.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/** The database file on the phone. Every personal column is encrypted with [Crypto] before it is written. */
class DBHelper(context: Context) : SQLiteOpenHelper(context, "lafz.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE contacts(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, relation TEXT, tone TEXT, lang TEXT, notes TEXT)")
        db.execSQL("CREATE TABLE shortcuts(id INTEGER PRIMARY KEY AUTOINCREMENT, trig TEXT UNIQUE, body TEXT, pack TEXT)")
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, action TEXT, before TEXT, after TEXT, app TEXT)")
        db.execSQL("CREATE TABLE stats(day INTEGER PRIMARY KEY, words INTEGER, actions INTEGER)")
        db.execSQL("CREATE TABLE words(word TEXT PRIMARY KEY, uses INTEGER)")
        for (shortcut in Starter.shortcuts) db.insert("shortcuts", null, values(shortcut))
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // There is only version 1 so far.
    }

    // Contacts

    fun saveContact(contact: Contact) {
        val values = ContentValues()
        values.put("name", Crypto.seal(contact.name))
        values.put("relation", contact.relation.name)
        values.put("tone", contact.tone.name)
        values.put("lang", contact.language?.name)
        values.put("notes", Crypto.seal(contact.notes))
        if (contact.id > 0) writableDatabase.update("contacts", values, "id = ?", arrayOf(contact.id.toString()))
        else writableDatabase.insert("contacts", null, values)
    }

    fun getContacts(): List<Contact> {
        val list = ArrayList<Contact>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM contacts ORDER BY id", null)
        while (cursor.moveToNext()) {
            val relation = cursor.getString(2)
            val tone = cursor.getString(3)
            val language = cursor.getString(4)
            list.add(
                Contact(
                    id = cursor.getLong(0),
                    name = Crypto.open(cursor.getString(1)),
                    relation = Relation.entries.find { it.name == relation } ?: Relation.Friend,
                    tone = Tone.entries.find { it.name == tone } ?: Tone.Auto,
                    language = Lang.entries.find { it.name == language },
                    notes = Crypto.open(cursor.getString(5)),
                )
            )
        }
        cursor.close()
        return list
    }

    // Shortcuts

    private fun values(shortcut: Shortcut): ContentValues {
        val values = ContentValues()
        values.put("trig", shortcut.trigger)
        values.put("body", Crypto.seal(shortcut.body))
        values.put("pack", shortcut.pack)
        return values
    }

    /** Two shortcuts cannot share one trigger, so the newer one replaces the older. */
    fun saveShortcut(shortcut: Shortcut) {
        if (shortcut.id > 0) writableDatabase.updateWithOnConflict("shortcuts", values(shortcut), "id = ?", arrayOf(shortcut.id.toString()), SQLiteDatabase.CONFLICT_REPLACE)
        else writableDatabase.insertWithOnConflict("shortcuts", null, values(shortcut), SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Adds a pack and keeps the user's own shortcuts where a trigger is taken. */
    fun addShortcuts(items: List<Shortcut>) {
        for (item in items) writableDatabase.insertWithOnConflict("shortcuts", null, values(item), SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getShortcuts(): List<Shortcut> {
        val list = ArrayList<Shortcut>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM shortcuts ORDER BY pack, trig", null)
        while (cursor.moveToNext()) {
            list.add(Shortcut(cursor.getLong(0), cursor.getString(1), Crypto.open(cursor.getString(2)), cursor.getString(3)))
        }
        cursor.close()
        return list
    }

    // History

    /** Only the newest 200 are kept. */
    fun addHistory(item: HistoryItem) {
        val values = ContentValues()
        values.put("time", item.time)
        values.put("action", item.action)
        values.put("before", Crypto.seal(item.before))
        values.put("after", Crypto.seal(item.after))
        values.put("app", item.app)
        writableDatabase.insert("history", null, values)
        writableDatabase.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT 200)")
    }

    fun getHistory(): List<HistoryItem> {
        val list = ArrayList<HistoryItem>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM history ORDER BY id DESC", null)
        while (cursor.moveToNext()) {
            list.add(HistoryItem(cursor.getLong(0), cursor.getLong(1), cursor.getString(2), Crypto.open(cursor.getString(3)), Crypto.open(cursor.getString(4)), cursor.getString(5)))
        }
        cursor.close()
        return list
    }

    // Numbers for the home screen

    fun countToday(words: Int) {
        val day = today()
        writableDatabase.execSQL("INSERT OR IGNORE INTO stats VALUES(?, 0, 0)", arrayOf<Any>(day))
        writableDatabase.execSQL("UPDATE stats SET words = words + ?, actions = actions + 1 WHERE day = ?", arrayOf<Any>(words, day))
    }

    fun getStats(): Stats {
        val days = ArrayList<DayStat>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM stats", null)
        while (cursor.moveToNext()) days.add(DayStat(cursor.getLong(0), cursor.getInt(1), cursor.getInt(2)))
        cursor.close()
        return Stats(days, today())
    }

    private fun today() = LocalDate.now().toEpochDay()

    // Learned words. They are personal too, so the whole list is stored as one encrypted value.

    fun saveWords(words: Map<String, Int>) {
        val lines = words.entries.sortedByDescending { it.value }.take(600).joinToString("\n") { "${it.key}\t${it.value}" }
        val values = ContentValues()
        values.put("word", Crypto.seal(lines))
        values.put("uses", 0)
        writableDatabase.delete("words", null, null)
        writableDatabase.insert("words", null, values)
    }

    fun getWords(): Map<String, Int> {
        val words = HashMap<String, Int>()
        val cursor = readableDatabase.rawQuery("SELECT word FROM words", null)
        while (cursor.moveToNext()) {
            for (line in Crypto.open(cursor.getString(0)).split("\n")) {
                val parts = line.split("\t")
                if (parts.size == 2) words[parts[0]] = parts[1].toIntOrNull() ?: 1
            }
        }
        cursor.close()
        return words
    }

    // For all tables

    fun delete(table: String, id: Long) {
        writableDatabase.delete(table, "id = ?", arrayOf(id.toString()))
    }

    fun deletePack(pack: String) {
        writableDatabase.delete("shortcuts", "pack = ?", arrayOf(pack))
    }

    fun deleteEverything() {
        for (table in listOf("contacts", "history", "stats", "words", "shortcuts")) writableDatabase.delete(table, null, null)
        writableDatabase.execSQL("VACUUM")
    }
}
