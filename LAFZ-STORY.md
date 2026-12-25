# The story of Lafz, from the first step to the last

**Lafz** (لفظ, "word") is an Android keyboard with AI built in. It types English, Roman Urdu, Urdu and four more
scripts, rewrites a message for the person it goes to, warns about rude or dangerous messages, and learns where your
fingers really land. Around the app there is a server, a website, an admin site and a way to send updates to every phone.

This file tells how all of it was made: every step in order, what went wrong, how it was fixed, and the code that does
the work. The code shown here is copied from the project. Longer parts are cut with `…`.
The screens were first written with Jetpack Compose and later rebuilt with XML layouts (step 24). The code in this file is always the newest one.

- Website and download: https://lafz-keyboard.vercel.app
- Code: https://github.com/SubhanSandhu312/Lafz

## Contents

1. [The idea and the plan](#1-the-idea-and-the-plan)
2. [The first project files](#2-the-first-project-files)
3. [Making Android accept a keyboard](#3-making-android-accept-a-keyboard)
4. [Drawing the keys and catching fingers](#4-drawing-the-keys-and-catching-fingers)
5. [Suggestions and autocorrect without internet](#5-suggestions-and-autocorrect-without-internet)
6. [Roman Urdu, sums, tone and scams on the phone](#6-roman-urdu-sums-tone-and-scams-on-the-phone)
7. [The AI: four keys, two models and a backup](#7-the-ai-four-keys-two-models-and-a-backup)
8. [Prompts, and how they were corrected](#8-prompts-and-how-they-were-corrected)
9. [Keeping private things private](#9-keeping-private-things-private)
10. [Testing without a phone, then with one](#10-testing-without-a-phone-then-with-one)
11. [Improvement 1: slide to delete, and resizing](#11-improvement-1-slide-to-delete-and-resizing)
12. [Improvement 2: tools inside the box you type in](#12-improvement-2-tools-inside-the-box-you-type-in)
13. [Improvement 3: smooth typing](#13-improvement-3-smooth-typing)
14. [Improvement 4: 28 looks, drawn in code](#14-improvement-4-28-looks-drawn-in-code)
15. [Improvement 5: accounts and the server](#15-improvement-5-accounts-and-the-server)
16. [Improvement 6: the admin site and going online](#16-improvement-6-the-admin-site-and-going-online)
17. [Improvement 7: switches for autocorrect and the pop-up letter](#17-improvement-7-switches-for-autocorrect-and-the-pop-up-letter)
18. [Improvement 8: everyone arranges their own keyboard](#18-improvement-8-everyone-arranges-their-own-keyboard)
19. [Improvement 9: copying the keyboard you had before](#19-improvement-9-copying-the-keyboard-you-had-before)
20. [Improvement 10: learning from slips](#20-improvement-10-learning-from-slips)
21. [Improvement 11: coding tools](#21-improvement-11-coding-tools)
22. [Improvement 12: the website](#22-improvement-12-the-website)
23. [Improvement 13: updates that ask politely](#23-improvement-13-updates-that-ask-politely)
24. [Improvement 14: the same app with XML layouts](#24-improvement-14-the-same-app-with-xml-layouts)
25. [How to publish the next version](#25-how-to-publish-the-next-version)
26. [Everything that went wrong, in one table](#26-everything-that-went-wrong-in-one-table)
27. [Where everything is](#27-where-everything-is)
28. [What is not proven yet](#28-what-is-not-proven-yet)

---

## 1. The idea and the plan

It began with a report for a Mobile Development lab: an "AI-Powered Smart Keyboard" with about forty features. A tone for
each person, a warning before a rude message, three rewritten versions with undo, Roman Urdu to Urdu and back, scam
alerts, a floating bubble, replies from notifications, voice typing, and storage that stays on the phone.

A keyboard is a good place for AI, because it is already open in every app. Nobody has to copy a message into another
app and back. That one thought decided most of the later choices.

| Question | Choice | Why |
|---|---|---|
| Language | Kotlin | The normal language for Android today |
| Screens | XML layouts and views (at first Jetpack Compose, see step 24) | What the course teaches, and every line can be explained |
| Oldest Android | 8.0 (API 26) | Covers nearly every phone in use |
| Local storage | Android's own SQLite plus encryption | No extra library, and full control over what is encrypted |
| Network | Retrofit with Gson (at first `HttpURLConnection`) | The requests are only described, the library does the rest |
| AI | Google Gemini first, OpenRouter as backup | Fast and free to start, with a second way out |
| Colours | Navy, teal, violet, coral, amber | Taken from the cover of the report |

The name came last: short, easy in both scripts, and it means exactly what a keyboard makes.

## 2. The first project files

The keys for the AI must never be in the code. They live in `local.properties`, which git ignores, and Gradle puts them
into the app while building:

`app/build.gradle.kts`

```kotlin
// API keys live only in local.properties, which git ignores.
val secrets = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
```


The project was then built from the inside out: data and storage, the engines that work without internet, the AI client,
the keyboard, and only then the screens of the app. Every layer could be tested before the next one stood on it.

All parts meet in one small object, the `Graph`. The keyboard, the bubble and the app all use the same one, so a setting
changed in the app is in the keyboard at once:

`app/src/main/java/com/lafz/keyboard/LafzApp.kt`

```kotlin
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
```


## 3. Making Android accept a keyboard

A keyboard is not a normal app. It is a service of the kind `InputMethodService`, which Android starts when a text box
gets the cursor. The manifest says so, and only the system may connect to it (`BIND_INPUT_METHOD`):

`app/src/main/AndroidManifest.xml`

```xml
<service
    android:name=".ime.LafzIme"
    android:exported="true"
    android:label="@string/ime_label"
    android:permission="android.permission.BIND_INPUT_METHOD">
    <intent-filter>
        <action android:name="android.view.InputMethod" />
    </intent-filter>
    <meta-data
        android:name="android.view.im"
        android:resource="@xml/method" />
</service>
```


The service makes one controller, which holds everything the keyboard knows:

`app/src/main/java/com/lafz/keyboard/ime/LafzIme.kt`

```kotlin
override fun onCreate() {
    super.onCreate()
    controller = KeyboardController(graph, this)
    voice = Voice(this)
    clipboard.addPrimaryClipChangedListener(clipListener)
}
```

`app/src/main/java/com/lafz/keyboard/ime/LafzIme.kt`

```kotlin
override fun onCreateInputView(): View {
    screen?.close()
    val next = KeyboardScreen(this, graph, controller, voice)
    screen = next
    return next.view
}

// ime/KeyboardScreen.kt
private val themed = ContextThemeWrapper(context, if (easyFont) R.style.Theme_Lafz_Easy else R.style.Theme_Lafz)
```


The rest of the keyboard never touches Android's text connection directly. It talks to a small interface called
`Editor`, and `LafzIme` is the real one. Tests use a pretend editor that is only a string, which is why hundreds of
typing situations can be checked in seconds:

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
/** What the keyboard needs from the app it types into. The real one wraps an InputConnection. */
interface Editor {
    fun before(count: Int): String
    fun after(count: Int): String
    fun selected(): String
    fun commit(text: String)
    fun delete(count: Int)
    fun deleteKey()
    fun enter()
    fun moveCursor(by: Int)
    /** Where the cursor, or the end of the selection, is in the whole text. -1 when the app does not say. */
    fun cursor(): Int
    fun select(from: Int, to: Int)
    /** Deletes this many characters before [end], whatever is highlighted now. */
    fun wipe(end: Int, count: Int)
    /** Replaces the selection, or the whole field when nothing is selected. [reach] is how far it looks on each side of the cursor. */
    fun replace(text: String, reach: Int = NEAR)
    fun sendGif(name: String): Boolean
    fun tap(heavy: Boolean = false)
    fun open(route: String)
    fun hide()
    fun speak(text: String)
    /** Stops reading aloud. */
    fun hush()
}
```


`KeyboardController` is the brain between the two. Every key ends up here:

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
fun press(key: Key) {
    when (key.act) {
        null -> type(key.text)
        Act.Shift -> shift = when (shift) { Shift.Off -> Shift.Once; Shift.Once -> Shift.Lock; Shift.Lock -> Shift.Off }
        Act.Delete -> backspace()
        Act.Enter -> if (armed != null && fieldEnter.isNotEmpty()) go() else { endWord(); editor.enter(); refresh() }
        Act.Space -> space()
        Act.Symbols -> symbols = 1
        Act.MoreSymbols -> symbols = 2
        Act.Letters -> symbols = 0
        Act.Emoji -> show(Panel.Emoji)
        Act.Language -> show(Panel.Languages)
        Act.Ai -> show(Panel.Ai)
    }
}
```


An activity gets its colours and fonts from a theme in the manifest. A service has no theme, so the layout `keyboard.xml` is
inflated with a `ContextThemeWrapper`, which adds it.

## 4. Drawing the keys and catching fingers

A layout is three strings and a table of long-press letters. This is all it takes to add a language:

`app/src/main/java/com/lafz/keyboard/ime/Layouts.kt`

```kotlin
Urdu("اردو", "اردو", Script.Urdu, false, listOf("قوعرتےءیہپ", "اسدفگحجکلھ", "زشچطخبنمں"),
    mapOf('و' to "ؤ", 'ر' to "ڑ", 'ت' to "ٹةۃ", 'ے' to "ۓ", 'ی' to "ئ", 'ہ' to "ۂهة", 'پ' to "ُ", 'ا' to "آأ", 'س' to "ص", 'د' to "ڈ", 'ف' to "ّ", 'گ' to "غ", 'ج' to "ض", 'ز' to "ذژظ",
        'چ' to "ث", 'ش' to "ؒ", 'ط' to "ظ", 'ء' to "ئؤ", 'ع' to "غ", 'ق' to "ْ", 'م' to "ًٰ", 'ب' to "ِ", 'ل' to "ﷲ", 'ن' to "ں", 'ح' to "ھ", 'خ' to "َ")),
```


The easy way would be one button per key. It feels bad: fast typists put the second finger down before the first is up,
and buttons lose such touches. So the whole grid is **one** touch area. It remembers every finger by its number, finds
the key under it, and types when the finger lifts, or as soon as the next finger lands.

Where the keys are is worked out once per layout:

`app/src/main/java/com/lafz/keyboard/ime/Places.kt`

```kotlin
fun place(rows: List<List<Key>>, width: Float, height: Float): List<Placed> {
    val spots = ArrayList<Placed>()
    for ((r, row) in rows.withIndex()) {
        var normal = 0f
        var grown = 0f
        for (key in row) {
            normal += key.width
            grown += key.width * key.grow
        }
        // The row keeps its length when keys grow or shrink: the others make room.
        val span = width * minOf(normal / 10f, 1f)
        val unit = span / grown
        var x = (width - span) / 2
        for (key in row) {
            val w = key.width * key.grow * unit
            spots.add(Placed(spots.size, key, RectF(x, r * height, x + w, (r + 1) * height)))
            x += w
        }
    }
    return spots
}
```


A finger between two keys goes to the nearest one, so there are no dead gaps:

`app/src/main/java/com/lafz/keyboard/ime/Places.kt`

```kotlin
fun nearest(spots: List<Placed>, at: PointF): Placed? {
    var row = spots.filter { at.y >= it.rect.top && at.y < it.rect.bottom }
    if (row.isEmpty() && at.y < 0) row = spots.filter { it.rect.top == 0f }
    return row.minByOrNull { if (at.x < it.rect.left) it.rect.left - at.x else if (at.x > it.rect.right) at.x - it.rect.right else 0f }
}
```


## 5. Suggestions and autocorrect without internet

Suggestions must appear in a few thousandths of a second, on a bus with no signal. So this part has no AI service in it.
`Predictor` keeps three word lists (English, Urdu, Roman Urdu), sorted so that all words with the same beginning stand
together, and it learns the words you use.

`app/src/main/java/com/lafz/keyboard/engine/Predictor.kt`

```kotlin
fun suggest(before: String, script: Script): List<String> {
    val current = before.takeLastWhile { isWordChar(it) }
    val context = before.dropLast(current.length).trimEnd()
    if (current.isEmpty()) return next(context, script)
    val key = current.lowercase()
    val list = LinkedHashSet<String>()
    if (script == Script.Urdu) {
        list += ur.prefix(key, 5)
    } else if (script == Script.Latin) {
        learned().filter { it.key.startsWith(key) && it.key != key && it.value > 1 }.entries.sortedByDescending { it.value }.take(1).forEach { list += it.key }
        val romanFirst = roman.looksRoman(context.takeLast(60))
        roman.canonical(key)?.takeIf { romanFirst || key !in en.rank }?.let { list += it }
        fixed[key]?.let { list += it }
        val a = if (romanFirst) ro.prefix(key, 3) else en.prefix(key, 3)
        val b = if (romanFirst) en.prefix(key, 2) else ro.prefix(key, 1)
        list += a; list += b
        if (list.count { it != key } < 2 && key.length > 2) list += near(key).take(2)
    }
    list -= key
    val shape: (String) -> String = when {
        current.length > 1 && current.all { it.isUpperCase() } -> { s -> s.uppercase() }
        current.first().isUpperCase() -> { s -> s.replaceFirstChar(Char::uppercase) }
        else -> { s -> if (s == "i" || s.startsWith("i'")) s.replaceFirstChar(Char::uppercase) else s }
    }
    return list.map(shape).distinct().take(3)
}
```


Autocorrect tries every word that is one slip away: a letter missing, a letter too many, two letters swapped, or one
letter wrong. It changes nothing when the word is known, and Roman Urdu words count as known. That is the difference
between a helpful keyboard and one that turns "yaar" into "year":

`app/src/main/java/com/lafz/keyboard/engine/Predictor.kt`

```kotlin
/** Returns a replacement only when it is very likely a slip, and never inside Roman Urdu. */
fun autocorrect(word: String, context: String): String? {
    val key = word.lowercase()
    fixed[key]?.let { return match(word, it) }
    if (key.length < 4 || known(key) || word.drop(1).any { it.isUpperCase() } || !key.all { it in 'a'..'z' }) return null
    if (roman.looksRoman(context.takeLast(60))) return null
    val best = near(key).firstOrNull() ?: return null
    return if (en.rank.getValue(best) < 4000) match(word, best) else null
}
```

`app/src/main/java/com/lafz/keyboard/engine/Predictor.kt`

```kotlin
/** Dictionary words one edit away. Swapped letters and neighbouring keys rank first. */
private fun near(word: String): List<String> {
    val found = HashMap<String, Int>()
    fun offer(w: String, cost: Int) { en.rank[w]?.let { r -> found.merge(w, r * cost) { a, b -> minOf(a, b) } } }
    for (i in 0..word.length) {
        if (i < word.length) offer(word.removeRange(i, i + 1), 2)
        if (i + 1 < word.length) offer(word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2), 1)
        for (c in 'a'..'z') {
            if (i < word.length && c != word[i]) offer(word.substring(0, i) + c + word.substring(i + 1), if (c in neighbours[word[i]].orEmpty()) 1 else 5)
            offer(word.substring(0, i) + c + word.substring(i), 2)
        }
    }
    return found.entries.sortedBy { it.value }.map { it.key }.filter { it.length > 2 }
}
```


## 6. Roman Urdu, sums, tone and scams on the phone

Four small engines run while you type, all on the phone.

**Roman Urdu.** The same word is written in many ways: "nahi", "nahin", "nai". A list brings them together, and words that
are not in the list are changed letter by letter:

`app/src/main/java/com/lafz/keyboard/engine/RomanUrdu.kt`

```kotlin
fun toUrduScript(text: String): String = word.replace(text) { m ->
    val w = m.value.lowercase()
    toUrdu[w] ?: variants[w]?.let(toUrdu::get) ?: byRule(w)
}.replace('?', '؟').replace(',', '،')
```


**Sums and units.** Type "5 km to miles" or "1200*3" and the answer is offered as a suggestion. The maths is a small parser
of our own, so nothing typed is ever run as code.

**Rude messages.** `ToneGuard` looks for words and patterns that sound harsh in English and in Roman Urdu, and offers to soften
them before the message is sent.

**Scams.** Each warning sign has a weight. One sign is only a hint, several together are a warning:

`app/src/main/java/com/lafz/keyboard/engine/Guards.kt`

```kotlin
private class Cue(val weight: Int, val reason: String, pattern: String) { val regex = Regex(pattern, RegexOption.IGNORE_CASE) }
private val cues = listOf(
    Cue(3, "Asks for a secret code or PIN", """(share|send|tell|bata|bhej|forward|provide)\w*[^.]{0,40}\b(otp|m?pin|password|cvv|cnic|(verification|security|login|sms|whatsapp|\d.?digit) code)\b|\b(otp|m?pin|cvv|code)\b[ …
    Cue(2, "Promises a prize or free money", """\b(won|winner|lottery|prize|inaam|inam|jeet|jeeta|mubarak ho aap|free (iphone|gift|cash|recharge)|lucky draw|cash reward|qura andazi)\b"""),
    Cue(2, "Threatens to block an account", """(account|card|sim|number)[^.]{0,40}(block|suspend|band|deactivat|expire|restrict)"""),
    Cue(2, "Uses a known aid-programme trick", """\b(bisp|ehsaas|benazir|jeeto pakistan|imdad|8171)\b[^.]{0,80}(call|click|send|contact|rabta|register|rs|rupees|https?)"""),
    Cue(1, "Pushes you to act fast", """\b(urgent|immediately|within 24 hours|act now|last chance|foran|abhi call|expires today)\b"""),
    Cue(1, "Asks you to verify or log in through a message", """\b(verify|confirm|update)\b[^.]{0,30}\b(account|details|identity|information|payment)\b"""),
    Cue(2, "Asks for money or a fee first", """(processing|registration|delivery|customs|advance) (fee|charges|payment)|send (rs|pkr|money)|easyload"""),
    Cue(1, "Offers easy earnings", """earn (rs|pkr|\$|\d|daily|money)|work from home[^.]{0,40}(rs|pkr|\d)|guaranteed (profit|income|return)|double your"""),
```

`app/src/main/java/com/lafz/keyboard/engine/Guards.kt`

```kotlin
fun check(text: String): Report {
    var score = 0
    val reasons = linkedSetOf<String>()
    fun add(points: Int, why: String) { if (reasons.add(why)) score += points }

    for (link in links(text)) {
        val host = link.lowercase().substringAfter("://").removePrefix("www.").substringBefore('/').substringBefore('?').substringBefore(':')
        val plain = host.replace('0', 'o').replace('1', 'l').replace("rn", "m").replace('3', 'e').replace('5', 's')
        when {
            host.matches(Regex("""\d+(\.\d+){3}""")) -> add(3, "Link goes to a bare number address")
            '@' in link.substringAfter("://").substringBefore('/') -> add(3, "Link hides its real address")
            "xn--" in host -> add(3, "Link uses look-alike letters")
            host in shorteners -> add(2, "Short link hides where it leads")
        }
        brands.forEach { (brand, real) ->
            val official = host == real || host.endsWith(".$real")
            val label = Regex("(^|[.-])$brand(?=[.-]|bank|pk|pay|login|secure|verify|help|gift|$)")
            if (!official && host != brand + "." + host.substringAfterLast('.') && (label.containsMatchIn(host) || label.containsMatchIn(plain))) {
                add(3, "Pretends to be ${brand.replaceFirstChar(Char::uppercase)}")
            } else if (!official && host != plain && plain == real) add(3, "Pretends to be ${brand.replaceFirstChar(Char::uppercase)}")
        }
        if (host.substringAfterLast('.') in riskyEndings) add(2, "Uses a web address ending scammers favour")
        if (link.startsWith("http://", true)) add(1, "Link is not secure")
    }
    cues.forEach { if (it.regex.containsMatchIn(text)) add(it.weight, it.reason) }
    val level = when { score >= 4 -> Level.Danger; score >= 2 -> Level.Careful; else -> Level.Safe }
    return Report(level, reasons.toList())
}
```


An early version warned about "share the code for lab 4", because scammers also ask for codes. The rule now needs words
such as OTP or bank near it.

## 7. The AI: four keys, two models and a backup

The free limits of an AI service are small, and the services are sometimes too busy to answer. A keyboard cannot say
"try again later" every few minutes. So the client is built like a queue with several counters:

1. The four Gemini keys take turns. A key that reaches its limit rests for a minute, a broken key for ten.
2. The first model gets a head start of 2.5 seconds. If it is slow, the second model starts beside it, and the quicker answer wins.
3. If Gemini cannot answer at all, OpenRouter does.

`app/src/main/java/com/lafz/keyboard/ai/AiClient.kt`

```kotlin
private fun askGemini(model: String, first: Int, step: Int) {
    if (step == keys.size) { modelFailed(false); return }
    val slot = (first + step) % keys.size
    if (clock() < restUntil[slot]) { askGemini(model, first, step + 1); return }

    val call = api.gemini(model, keys[slot], geminiBody())
    call.timeout().timeout(seconds, TimeUnit.SECONDS)
    call.enqueue(object : Callback<GeminiAnswer> {
        override fun onResponse(call: Call<GeminiAnswer>, response: Response<GeminiAnswer>) {
            if (response.isSuccessful) {
                val text = textOf(response.body())
                if (text.isEmpty()) modelFailed(false) else done("Gemini, key ${slot + 1}", text, false)
                return
            }
            val code = response.code()
            val badKey = code == 401 || code == 403 || code == 400 && "API" in (response.errorBody()?.string() ?: "")
            if (code == 429) restUntil[slot] = clock() + 60_000
            if (badKey) restUntil[slot] = clock() + 600_000
            // For any other error the model is overloaded or gone, and another key will not help.
            if (code == 429 || badKey) askGemini(model, first, step + 1) else modelFailed(false)
        }

        override fun onFailure(call: Call<GeminiAnswer>, t: Throwable) = modelFailed(t is UnknownHostException)
    })
}
```

`app/src/main/java/com/lafz/keyboard/ai/AiClient.kt`

```kotlin
fun start() {
    if (keys.isEmpty()) {
        if (hasBackup) askBackup(1) else fail("No API keys found. Add them to local.properties and rebuild.")
        return
    }
    tryModel(models[0])
    handler.postDelayed({
        if (!finished && tries == 1) {
            sideBySide = true
            tryModel(models[1])
        }
    }, headStart)
}
```


A 503 answer means the model is overloaded. Then another key does not help, and the code goes to the next model at once
instead of trying all four. Before this rule, a bad moment could take 51 seconds.

Two things found on the way: the address given for OpenRouter ended in `/v11` instead of `/v1`, and the strongest Gemini
model was often overloaded, so the light and fast one became the first choice.

## 8. Prompts, and how they were corrected

All prompts are in `LafzAi.kt`. Each one says exactly what to return, and the answer is checked before it is shown. The
three versions of a message come from this:

`app/src/main/java/com/lafz/keyboard/ai/LafzAi.kt`

```kotlin
    fun versions(text: String, ctx: WritingContext, onFail: (String) -> Unit, onDone: (Versions) -> Unit) {
        threeVersions(
            """Rewrite the user's message so it is clear, correct and natural. Keep the meaning, names, numbers and facts. Never invent details, reasons or promises.
If the message addresses someone (Sir, Ma'am, Janab, Ammi, a name), keep that address in all three versions, the short one too.
The result is sent as it is, so never leave a blank to fill in such as [Your Name] or [Date]. When something is unknown, write the sentence without it, and sign off only with a name you were given.
Write in the same language and script as the message unless the context names another language.
Give three versions: "short" (tight, fewest words), "medium" (natural length), "detailed" (fuller and more considerate, still realistic to send).
Return JSON: {"short":"","medium":"","detailed":""}""", text, ctx, onFail, onDone,
        )
    }
```


The first answers looked good and were wrong in ways that only show when you read them carefully:

| What the AI did | What fixed it |
|---|---|
| Wrote "[Your name]" into messages | A rule against placeholders |
| Invented duties for a CV | Every fact must come from the request |
| Answered an Eid greeting with condolences | Worked examples of short social messages |
| Signed as "Employee" | A rule about signatures |
| Turned "sir" into "teacher" | The address (Sir, Ammi, a name) must stay in every version |
| Gave Urdu in Latin letters | Urdu examples, plus a second pass that converts the answer if the script is wrong |

An example inside the prompt worked better than a long list of rules almost every time.

## 9. Keeping private things private

A keyboard sees everything, so this part came before the pretty screens.

**It switches itself off.** In password, card and one-time-code boxes, and in banking apps, there are no suggestions, no
AI, no history and no learning:

`app/src/main/java/com/lafz/keyboard/engine/Context.kt`

```kotlin
fun check(info: EditorInfo?, blocked: Set<String>): Reason? {
    info ?: return null
    val pkg = info.packageName.orEmpty()
    val type = info.inputType
    val variation = type and InputType.TYPE_MASK_VARIATION
    val isText = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
    val isNumber = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
    val hints = listOfNotNull(info.hintText, info.label, info.fieldName).joinToString(" ")
    return when {
        isText && variation in passwordTypes -> Reason.Password
        isNumber && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD -> Reason.Password
        cardHint.containsMatchIn(hints) -> Reason.Card
        pkg in bankPackages || bankWords.containsMatchIn(pkg) -> Reason.Bank
        pkg in blocked -> Reason.Blocked
        info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 -> Reason.Private
        else -> null
    }
}
```


**The history on the phone is encrypted.** The key is made inside the Android Keystore and cannot be copied out, not even by
this app. AES-GCM also notices when the data was changed:

`app/src/main/java/com/lafz/keyboard/data/Crypto.kt`

```kotlin
fun seal(plain: String): String {
    if (plain.isEmpty()) return ""
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, keyOverride ?: key)
    return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
}
```

`app/src/main/java/com/lafz/keyboard/data/Crypto.kt`

```kotlin
/** Returns an empty string when the value is missing or was sealed with a key that is gone. */
fun open(sealed: String?): String {
    if (sealed.isNullOrEmpty()) return ""
    return runCatching {
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyOverride ?: key, GCMParameterSpec(128, raw, 0, IV))
        String(cipher.doFinal(raw, IV, raw.size - IV))
    }.getOrDefault("")
}
```


**Nothing is sent until you ask.** An AI tool sends the text it works on, only after you press Go.

## 10. Testing without a phone, then with one

At first there was no phone and no emulator. Two tools made it possible to go on: Robolectric runs Android code on a normal PC, and
Roborazzi saves what a screen looks like as a picture. Every screen and every keyboard panel has such a test:

`app/src/test/java/com/lafz/keyboard/KeyboardShots.kt`

```kotlin
@Test fun offer() = keyboard("k29_offer") { it.banner = com.lafz.keyboard.ime.Banner.Offer }
@Test fun judge() = keyboard("k30_judge", theme = "daylight") { it.banner = com.lafz.keyboard.ime.Banner.Judge }
@Test fun newVersion() = keyboard("k31_update", theme = "chai") { it.banner = com.lafz.keyboard.ime.Banner.Update("1.3") }
```


The pictures showed black headings in dark mode, circles running out of their cards and missing emoji, long before
anybody held the app in their hand.

Then came a real phone over USB, a vivo V40. It found what pictures cannot show: an arrow lying over the `?123` key, a long-press
bubble cut off at the edge, and voice typing that failed when it restarted too quickly.

Tests that need the real AI are skipped unless they are asked for:

```
gradlew testDebugUnitTest                                   everything that needs no internet
gradlew testDebugUnitTest -Plive=1 --tests "*LiveAiTest"    every AI feature against the real services
```

## 11. Improvement 1: slide to delete, and resizing

**The wish:** hold the delete key, slide left, and words disappear, faster the further the finger goes. Then a second wish made it
elegant: first *select* the words, and delete them only when the finger lifts.

The distance decides the speed. Sliding back lets words go again:

`app/src/main/java/com/lafz/keyboard/ime/KeyGrid.kt`

```kotlin
/**
 * Words highlighted when the finger is [dp] past the start of a slide. Moving back takes words off again.
 * A small dead zone around each step keeps the highlight still under a trembling finger.
 */
fun slideWords(dp: Float, now: Int): Int {
    val raw = dp / WORD_DP + 1
    return when {
        raw >= now + 1 -> raw.toInt()
        raw < now - 0.35f -> (raw + 0.35f).toInt()
        else -> now
    }.coerceAtLeast(0)
}
```


And the controller only selects until the finger is up:

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
/** A finger slides left from backspace: highlights this many words before the cursor. Nothing is deleted yet. */
override fun selectWords(count: Int) {
    if (wipeFrom == null) startWipe()
    val s = span ?: Span(editor.cursor(), editor.before(4000) + editor.selected()).also { span = it }
    val (words, chars) = wordsBack(s.text, count)
    if (words == marked) return
    s.chars = chars
    marked = words
    if (s.end >= 0) editor.select(s.end - chars, s.end)
    editor.tap()
}
```

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
/** The finger is up, so the highlighted words go. It is easy to take too many, so they can be brought back. */
override fun endWipe() {
    val previous = wipeFrom ?: return
    val s = span
    val words = marked
    dropSelection()
    if (s != null) editor.wipe(s.end, s.chars)
    lastFix = null
    graph.boards.learner.forget()
    if (words > 1 && sensitive == null) {
        val offer = Banner.Undo("$words words deleted", previous, wiped = true)
        banner = offer
        // It covers the AI key, so it does not stay for long.
        handler.postDelayed({ if (banner === offer) banner = null }, 6000)
    }
    refresh()
}
```


**Resizing** came with it: pull the knobs, and the keyboard gets taller, lower or narrower. The first version stopped after the
first movement, because a dark layer above the keyboard swallowed the touch. The side knobs also sat on the edge of the
screen, where Android's own back gesture starts, so they moved inwards.

## 12. Improvement 2: tools inside the box you type in

**The wish:** no copying, no other screen. The tool works on the text where it stands, and only after a button is pressed.

So a tool is first *armed*. It shows its choices above the keys, and nothing happens until Go:

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
/** Runs the waiting tool on whatever is typed in the app. */
fun go() {
    val now = armed ?: return
    editor.tap()
    when (now.tool.id) {
        "write" -> compose(Belt.writeLanguages.first { it.label == now.picks[0] })
        "rewrite" -> rewrite()
        "fix" -> fix()
        "soften" -> soften()
        "roman" -> tidyRoman()
        "scam" -> checkScam()
        "codefix", "codewrite" -> code(now)
        else -> useTool(now)
    }
}
```


The answer is shown first. One tap puts it in place of the old text, and Undo is offered. A tool that was cancelled never shows
its answer later.

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
/** Puts a result into the app and offers a one-tap undo. */
fun accept(text: String) {
    val r = result
    val previous = wholeText(reach)
    editor.tap(heavy = true)
    if ((r as? Result.Options)?.insert == true) {
        editor.commit(text)
    } else {
        editor.replace(text, reach)
        banner = Banner.Undo("$lastAction applied", previous, reach = reach)
        armed = null
    }
    dismissedText = text
    graph.store.record(lastAction, r?.source.orEmpty(), text, mode.label)
    result = null
    panel = Panel.Keys
    refresh()
}
```


At the same time "Write for me" was added (a rough idea becomes a message), suggestions became the normal view of the bar with
a small button for the tools, the favourites became editable, and the read-aloud voice now stops when the page changes.

## 13. Improvement 3: smooth typing

**The complaint:** typing did not feel smooth. Measured on the phone, 49 of 100 pictures came too late. Three causes:

1. The app on the phone was the debug build, which Android does not optimise. The release build is now used for daily typing.
2. Every letter read the text from the other app twice, which is slow. It is now read once, a moment after the last key.
3. Too much was redrawn. A key press now changes only its own key.

Afterwards 1.5 to 6 of 100 pictures were late. The rule that stayed: never put a debug build on a phone to judge its speed.

## 14. Improvement 4: 28 looks, drawn in code

**The wish:** about 25 keyboard looks per user. There are 28: classic ones, plain ones, pictures (Hunza, Thar, Truck Art, Ajrak) and moving
ones (stars, rain, snow, fireflies, aurora, sea, petals).

A look is one line of colours:

`app/src/main/java/com/lafz/keyboard/ui/theme/KeyboardTheme.kt`

```kotlin
Skin("midnight", "Midnight", Navy, 0xFF223B5C.toInt(), 0xFF17304F.toInt(), 0xFFF4F7FB.toInt(), 0xFFA9BAD0.toInt(), Teal, 0xFF04211F.toInt(), 0xFF122E50.toInt(),
    listOf(0x3314A89D.toInt(), 0x4D6C5CE7.toInt(), 0x2EFF6B6B.toInt()), true, word = 0xFF4FD8CC.toInt()),
```


The backgrounds are not image files. They are drawn with shapes, so they are sharp on every screen and add almost nothing to
the download. Moving ones get a new picture about every 50 milliseconds, in a view of their own, so the keys are not redrawn with
them. They stand still when the phone is set to reduce motion.

`app/src/main/java/com/lafz/keyboard/ui/theme/BackdropView.kt`

```kotlin
override fun onDraw(canvas: Canvas) {
    if (width == 0 || height == 0) return
    val now = System.nanoTime()
    // After a pause the scene goes on from where it stopped.
    if (lastFrame != 0L) time += min((now - lastFrame) / 1e9f, 0.1f)
    lastFrame = now

    val ready = picture ?: Picture(skin, width.toFloat(), height.toFloat())
    picture = ready
    canvas.clipRect(0, 0, width, height)
    ready.draw(canvas, time)

    // Slow scenes need only 20 pictures a second.
    if (moving && skin.scene.moves && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(50) else lastFrame = 0
}
```


Beautiful colours can be unreadable, so a test measures the contrast of every look. It refused one of them (2.8 where 4.5 is needed)
until its keys became darker.

## 15. Improvement 5: accounts and the server

**The wish:** people sign up with name, email and password, others can use the app, and their number can be seen.

This changed the shape of the project. Anyone can unpack an app file and read what is inside, so an app for others must not
hold AI keys or a database password. Those moved to a server, and the app only talks to that:

```
phone  ->  server (Node, Express)  ->  MongoDB (accounts)
                     |             ->  Gemini, OpenRouter
        website and admin site
```

**Passwords** are never stored. What is kept is a scrypt hash with random salt. Even for an email that does not exist the same work is done,
so the answer time does not reveal who has an account:

`backend/src/auth.js`

```js
/** Passwords are stored only as salted scrypt hashes. */
export async function hashPassword(password) {
  const salt = randomBytes(16)
  return `${salt.toString('base64')}:${(await derive(password, salt, 32)).toString('base64')}`
}
```

`backend/src/auth.js`

```js
export async function checkPassword(password, stored) {
  // Unknown accounts do the same work, so the answer time does not reveal which emails exist.
  const [salt, hash] = (stored || `${'A'.repeat(22)}==:${'A'.repeat(43)}=`).split(':').map(s => Buffer.from(s, 'base64'))
  return timingSafeEqual(await derive(password, salt, 32), hash) && Boolean(stored)
}
```


**Logins** use a random token. The database keeps only its fingerprint, so a stolen database cannot be used to log in:

`backend/src/auth.js`

```js
/** Tokens are random, and only their hash is kept: a leaked database cannot be used to log in. */
export async function startSession(db, kind, owner, days) {
  const token = randomBytes(32).toString('base64url')
  await db.collection('sessions').insertOne({ _id: sha(token), kind, owner, expires: new Date(Date.now() + days * DAY) })
  return token
}
```


**Limits** stop password guessing and stop one person from using up the AI for all. They are counted in the database, because online the
server runs in several copies that do not share memory:

`backend/src/auth.js`

```js
/** Counts attempts in a time window. Kept in the database, so it holds across several servers. */
export async function allowed(db, key, max, seconds) {
  const window = Math.floor(Date.now() / (seconds * 1000))
  const row = await db.collection('limits').findOneAndUpdate(
    { _id: sha(`${key}|${window}`) },
    { $inc: { count: 1 }, $setOnInsert: { expires: new Date((window + 1) * seconds * 1000 + 60_000) } },
    { upsert: true, returnDocument: 'after' },
  )
  return row.count <= max
}
```


The AI code moved too, with the same rules as in chapter 7. Text passes through and is neither stored nor logged:

`backend/src/ai.js`

```js
async function gemini(model, body, ms) {
  const first = turn++
  for (let step = 0; step < keys.length; step++) {
    const slot = (first + step) % keys.length
    if (Date.now() < rest[slot]) continue
    const { code, text } = await post(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, { 'x-goog-api-key': keys[slot] }, body, ms)
    if (code === 200) return geminiText(text)
    if (code === 429) rest[slot] = Date.now() + 60_000
    else if (code === 401 || code === 403 || (code === 400 && /API.KEY/i.test(text))) rest[slot] = Date.now() + 600_000
    else return null // The model is overloaded: another key will not help.
  }
  return null
}
```


What the database knows about a person: name, email, the password hash, look, keyboard arrangement, phone model, Android and app version,
and counts of logins, openings and AI uses. No typed text.

## 16. Improvement 6: the admin site and going online

The admin site (`/admin/`) shows how many people use Lafz, who joined, what phones they have and which looks they like. The admin
chooses the password with a command on the PC, so it is never in a file. Names typed by users are always shown as text,
never as HTML, so nobody can smuggle a script into the page.

**"If my PC is off, does the app still work?"** With the server on the PC the answer was no. So it went online, to Vercel. It
also moved from the USA to Mumbai, next to the database, which made every request faster.

Two small traps: the PC's own DNS refused the address of the database, so a public one is used while developing, and the
hosting has no fixed address, so the database must accept connections from everywhere and depends on its password.

## 17. Improvement 7: switches for autocorrect and the pop-up letter

Both are in the app under You, Typing. A switch is one line in the settings and one check where it matters. This is where a
finished word is corrected:

`app/src/main/java/com/lafz/keyboard/ime/KeyboardController.kt`

```kotlin
private fun endWord() {
    lastFix = null
    if (!learn) return
    val before = editor.before(80)
    val word = before.takeLastWhile { Predictor.isWordChar(it) }
    if (word.isEmpty() || before.dropLast(word.length).lastOrNull() in listOf('@', '/', '.', '#')) return
    val predictor = graph.predictor
    val fix = if (prefs.autocorrect && layout == Layout.English) predictor.autocorrect(word, before.dropLast(word.length)) else null
    if (fix != null && fix != word) {
        editor.delete(word.length)
        editor.commit(fix)
        lastFix = word to fix
        graph.boards.learner.fixed(word, fix)
    } else if (word.length in 3..20 && !predictor.known(word) || word.lowercase() in graph.store.words) {
        graph.store.learnWord(word.lowercase())
    }
}
```


The enlarged letter above the finger is drawn only when its switch is on. Holding a key still opens its extra letters,
because that is typing and not decoration.

## 18. Improvement 8: everyone arranges their own keyboard

**The wish:** bigger keys, a bigger space bar, other places for buttons, back to normal, and all of it kept with the email.

One small class describes a personal keyboard. It does not list all keys. It only says what is different from normal, so
an empty one *is* the normal keyboard, and "back to normal" needs no code of its own:

`app/src/main/java/com/lafz/keyboard/ime/Board.kt`

```kotlin
/**
 * The shape of one person's own keyboard. Colours are not part of it: those are the look.
 * Keys are named by [Key.id], so one arrangement also fits the other languages and the symbol pages.
 */
data class Board(
    /** Key height compared with normal, and free space beside the keys in dp. */
    val scale: Float = 1f,
    val left: Int = 0,
    val right: Int = 0,
    /** Space around each key in dp, corner size in dp, and letter size compared with normal. */
    val gap: Float = GAP,
    val round: Int = ROUND,
    val letters: Float = 1f,
    /** Keys that are wider or narrower than normal. The rest of the row makes room. */
    val widths: Map<String, Float> = emptyMap(),
    /** Keys that changed places, in the order it happened. */
    val swaps: List<Pair<String, String>> = emptyList(),
    /** Learned from slips: "r>t" to 0.1 means that the tenth of R nearest to T types T. Nothing moves on screen. */
    val reach: Map<String, Float> = emptyMap(),
) {
    val size get() = KeyboardSize(scale, left, right)
    fun with(size: KeyboardSize) = copy(scale = size.scale, left = size.left, right = size.right)
```


Keys change places by swapping. That has a nice effect: a swap can never lose a key. If a page does not have one of the two (Urdu has no
Q), that swap is skipped there:

`app/src/main/java/com/lafz/keyboard/ime/Board.kt`

```kotlin
/** The rows as this person arranged them. A swap needs both keys on the page, so no key can get lost. */
fun arrange(rows: List<List<Key>>): List<List<Key>> {
    if (swaps.isEmpty() && widths.isEmpty()) return rows
    val board = rows.map { it.toMutableList() }
    fun find(id: String): Pair<Int, Int>? {
        board.forEachIndexed { r, row -> row.forEachIndexed { i, key -> if (key.id == id) return r to i } }
        return null
    }
    swaps.forEach { (a, b) ->
        val from = find(a) ?: return@forEach
        val to = find(b) ?: return@forEach
        val key = board[from.first][from.second]
        board[from.first][from.second] = board[to.first][to.second]
        board[to.first][to.second] = key
    }
    return board.map { row -> row.map { key -> widths[key.id]?.let { key.copy(grow = it) } ?: key } }
}
```


Many swaps in a row are reduced to the fewest that give the same result. So moving a key away and back again leaves nothing behind:

`app/src/main/java/com/lafz/keyboard/ime/Board.kt`

```kotlin
/** The same arrangement in the fewest swaps, always written the same way. */
fun tidy(swaps: List<Pair<String, String>>): List<Pair<String, String>> {
    val wanted = seats(swaps).filter { it.key != it.value }.toSortedMap()
    val now = wanted.keys.toMutableList()
    return buildList {
        wanted.values.forEachIndexed { i, key -> if (now[i] != key) { add(now[i] to key); now.trade(now[i], key) } }
    }
}
```


In the editor (You, My keyboard) the keyboard at the top is the real one. Drag a key onto another, tap one to change its width,
use the sliders, undo, save. Every save becomes a version with a small drawing, and any of the last 15 can come back.

**It follows the email.** The app sends the arrangement with the time it was made, and the server keeps the newest. A saved
arrangement that is damaged cannot break typing, because every number is brought back into its range when it is read.

The first version tried to send a saved keyboard once, and again only when a brand new window of the app opened. On the real phone
that hardly ever happens: Android keeps the old window for days. So now it also tries again whenever the keyboard comes up:

`app/src/main/java/com/lafz/keyboard/data/Account.kt`

```kotlin
/**
 * Runs whenever the keyboard or the app comes up. Android keeps both alive for days, so a keyboard that was saved
 * without internet is sent again here, and a change made on another phone arrives.
 */
fun catchUp() {
    val waited = clock() - tried
    if (waited > 6 * HOUR || boards.state.at != synced && waited > HOUR / 12) report()
}
```


## 19. Improvement 9: copying the keyboard you had before

**The wish:** copy the layout of the keyboard used before.

Android keeps keyboards strictly apart, for good reasons, so Lafz cannot look into another one. There are two honest ways around it:

- **From a list.** Gboard, SwiftKey, Samsung and iPhone shapes are built in. Lafz checks which of them is on the phone and offers that one first.
- **From a screenshot.** Take a picture of the old keyboard, choose it, and the AI finds the box of every key.

The AI only *finds* the keys. Turning them into a layout is ordinary maths that can be tested: distances between letters give the
key width, rows give the height, and what is left over is the gap. It answers "I could not find a whole keyboard" instead of guessing:

`app/src/main/java/com/lafz/keyboard/ime/OldKeyboard.kt`

```kotlin
/**
 * Measures the keys found in a screenshot. [spots] uses the names above and single letters, [screen] is the width in dp.
 * Null when too little was found to trust it.
 */
fun measure(spots: Map<String, Spot>, screen: Int, round: Int = Board.ROUND): OldKeyboard? {
    val alphabet = ('a'..'z').map { "$it" }
    val found = spots.filterValues { it.width > 0.02f && it.bottom > it.top }
    val space = found["space"] ?: return null
    // A letter that was moved into the last row says nothing about the letter rows.
    val inRows = found.filterKeys { it in alphabet }.filterValues { it.bottom < space.y }
    val letters = inRows.values.toList()
    if (letters.size < 20) return null
    val lines = letters.map { it.y }.sorted().let { ys -> ys.fold(ArrayList<ArrayList<Float>>()) { all, y -> all.apply { if (isEmpty() || y - last().last() > 0.04f) add(arrayListOf(y)) else last().add(y) } } }.map { it.a …
    if (lines.size != 3) return null
    val top = inRows.values.filter { abs(it.y - lines[0]) < 0.04f }.sortedBy { it.x }
    if (top.size < 8) return null
    val step = (top.last().x - top.first().x) / (top.size - 1)
    val high = (lines[2] - lines[0]) / 2
    if (step <= 0.04f || high !in 0.08f..0.3f) return null
    val gap = (step - letters.map { it.width }.average().toFloat()).coerceAtLeast(0f)
    fun units(s: Spot) = (s.width + gap) / step
    val order = inRows.entries.sortedWith(compareBy({ e -> lines.indices.minBy { abs(lines[it] - e.value.y) } }, { it.value.x })).map { it.key }
    // Letters sit half a gap from the edge. More than that is space the user made, as in one-handed typing.
    fun side(free: Float) = ((free - gap / 2) * screen).toInt().let { if (it > 14) it.coerceAtMost(110) else 0 }
    return OldKeyboard(
        letters = order.takeIf { it.size == 26 }.orEmpty(),
        bottom = found.filter { (k, s) -> k in names && abs(s.y - space.y) < high / 2 }.entries.sortedBy { it.value.x }.map { names.getValue(it.key) to units(it.value) },
        shift = found["shift"]?.let(::units) ?: 1.5f, delete = found["delete"]?.let(::units) ?: 1.5f,
        scale = Math.round(high * screen / 54f * 20) / 20f, gap = Math.round(gap * screen).coerceAtLeast(1) / 2f, round = round,
        left = side(top.first().left), right = side(1f - top.last().right),
        numberRow = found["1"]?.let { lines[0] - it.y > high * 0.6f } == true,
    )
}
```


Only the lower half of the picture is sent, because the messages above the keyboard are nobody's business.

## 20. Improvement 10: learning from slips

**The wish:** the keyboard notices when somebody types, goes back and fixes a letter because the key was in the wrong place, and
repairs that with a tiny change. The person approves it, tries it in daily use, and keeps it or not.

**What is a slip?** A letter that is deleted and replaced by the key *beside* it. Replacing it with a letter from the other side is changing one's mind,
not a slip:

`app/src/main/java/com/lafz/keyboard/engine/SlipLearner.kt`

```kotlin
fun tap(tap: Tap) {
    letters++; totalLetters++
    val old = removed.removeFirstOrNull()
    if (old != null && old.id != tap.id) {
        if (tap.id in old.near) slip(old, tap.id)
        removed.clear()
    }
    recent.addLast(tap)
    // A letter that has stayed for a while was meant.
    while (recent.size > 8) recent.removeFirst().let { t -> t.near.forEach { (n, step) -> if (step in 0 until Tap.STEPS) edge(t.id, n).good[step]++ } }
    if (letters > 6000) fade()
}
```


**What is the change?** Nothing moves on the screen. Between two keys there is an invisible border, and that border moves by a few
hundredths of a key. The learner tries each possible border, counts the slips it would have caught and the good touches it would
have spoiled, and takes the best:

`app/src/main/java/com/lafz/keyboard/engine/SlipLearner.kt`

```kotlin
fun propose(board: Board): Proposal? {
    if (letters < ENOUGH_LETTERS) return null
    val reach = board.reach.toMutableMap()
    val reasons = ArrayList<String>()
    edges.entries.sortedByDescending { it.value.all }.forEach { (pair, edge) ->
        val now = reach[pair] ?: 0f
        val (typed, meant) = pair.split(">")
        if (edge.over >= 3) {
            reach[pair] = now - STEP
            if (reach.getValue(pair) < STEP / 2) reach -= pair
            reasons += "${name(typed)} gets a little back from ${name(meant)}"
            return@forEach
        }
        if (edge.slips.sum() < ENOUGH_SLIPS) return@forEach
        // Try every border up to the limit and keep the one that helps most.
        var gain = 0; var best = 0; var bestGain = 0
        for (i in 0 until (Board.MOST_REACH / STEP).roundToInt()) {
            gain += edge.slips[i] - edge.good[i]
            if (gain > bestGain) { bestGain = gain; best = i + 1 }
        }
        val next = best * STEP
        if (bestGain >= 3 && next > now + STEP / 2) {
            reach[pair] = next
            reasons += "${name(meant)} reaches a little into ${name(typed)}, because you often hit ${name(typed)} when you want ${name(meant)}"
        }
    }
    // Many slips between rows mean the rows are too low for this thumb.
    val upDown = edges.filterKeys { k -> k.split(">").let { (a, b) -> row(a) != row(b) } }.values.sumOf { it.all }
    var taller = board.scale
    if (slips >= 12 && upDown * 2 >= slips && slips / letters.toFloat() >= 0.03f && board.scale <= KeyboardSize.SCALES.endInclusive - 0.1f) {
        taller = ((board.scale + 0.05f) * 100).roundToInt() / 100f
        reasons += "the rows get a little taller, because many slips land one row off"
    }
    if (reasons.isEmpty()) return null
    return Proposal(board.copy(reach = reach.mapValues { (it.value * 100).roundToInt() / 100f }, scale = taller), reasons, slips, letters)
}
```


This is where the learned border is used for the next touch:

`app/src/main/java/com/lafz/keyboard/ime/Places.kt`

```kotlin
fun aimed(spots: List<Placed>, at: PointF, reach: Map<String, Float>): Placed? {
    val hit = nearest(spots, at) ?: return null
    if (reach.isEmpty() || hit.key.act != null && hit.key.act != Act.Space) return hit
    var best = hit
    var most = 0f
    for (other in spots) {
        val far = reach["${hit.key.id}>${other.key.id}"] ?: continue
        val side = sideOf(hit.rect, other.rect) ?: continue
        val inside = far - depth(at, hit.rect, other.rect, side)
        if (inside > most) {
            most = inside
            best = other
        }
    }
    return best
}
```


**The steps for the user**

1. After 250 letters or more, and only if there is something to fix: "I noticed your slips. Try a tiny fix?"
2. Yes starts a trial. After a day and 300 letters (or four days, for people who type little): "Is typing easier with my small fix?"
3. Keep it, and it becomes a version with the numbers before and after. Or go back, and only the learned part is removed.
4. No means three days of quiet.

**It can be switched off** (You, My keyboard, "Notice my typing slips"). It is always off in password boxes.

**What is stored** is a table of counts, such as "R instead of T, six times". No word and no order of letters can be read back. A test checks it.

## 21. Improvement 11: coding tools

Three new tools: **Fix my code**, **Write code** and **Explain code**. The wish was "just code, nothing more", and that is harder
than it sounds, because AI models love to add a friendly sentence. The prompt asks for one code block, and the app takes out only that block:

`app/src/main/java/com/lafz/keyboard/ai/LafzAi.kt`

```kotlin
    fun writeCode(request: String, language: String, onFail: (String) -> Unit, onDone: (Code) -> Unit) {
        askCode(
            """The text describes a program or a piece of code in the user's own words, perhaps in Roman Urdu. Write it.
${if (language == ANY) "Use the language the request names. If it names none, use Python." else "Write it in $language."}
Give complete, correct code that runs as it is, with every import it needs. Prefer the standard library. Keep it as short as the request allows, with a comment only where a reader would otherwise be lost.
Answer with one code block and nothing before or after it. Never explain.""", request, onFail,
        ) { answer ->
            val made = code(answer)
            if (made.isEmpty()) onFail(EMPTY) else onDone(Code(made))
        }
    }
```

`app/src/main/java/com/lafz/keyboard/ai/LafzAi.kt`

```kotlin
/** Only the code of an answer: the longest block, or everything when the model left the fences out. */
fun code(answer: String): String =
    (block.findAll(answer).map { it.groupValues[1] }.maxByOrNull { it.length } ?: answer.replace(Regex("(?m)^```.*$\\n?"), "")).trimEnd().trimStart('\n')
        .ifBlank { throw AiException("The AI sent an empty answer. Please try again.") }
```


Fixing gives two things: the corrected code, which goes into the text box, and a short list of what was wrong, which is only
shown. Code gets the stronger model and more time, because a wrong answer costs more here than a slow one.

A real answer to "c++ mein program jo do numbers ka sum kare":

```cpp
#include <iostream>
using namespace std;

int main() {
    double num1, num2;
    cout << "Enter two numbers: ";
    cin >> num1 >> num2;
    cout << "Sum = " << num1 + num2 << endl;
    return 0;
}
```

## 22. Improvement 12: the website

**The wish:** a very beautiful landing page with "Download for Android".

A keyboard is hard to explain and easy to try. So the page *is* the keyboard: it sits at the bottom of the first screen as on a phone, and it works.
It types a clumsy message by itself, turns it into a polite one, and then hands over to the visitor. Further down a second keyboard can be
rearranged, and tapping one of the 28 looks changes the whole page.

- `frontend/index.html` is the landing page, `frontend/new/` lists what changed in each version, `frontend/help/` has the install steps and says what happens with typed words.
- `scripts/site-assets.py` takes colours and pictures out of the app itself, so the website never shows a look that does not exist.
- There is no framework and nothing from other websites. A strict rule (Content Security Policy) lets the page load only its own files.

This is the part that lets the page wear a look:

`frontend/site.js`

```js
function wear(id) {
  const look = looks.find(l => l.id === id) || looks.find(l => l.id === 'truckart')
  root.dataset.look = look.id
  $('meta[name=theme-color]').content = look.bg
  all('[data-name]').forEach(e => { e.textContent = look.name })
  all('.rack button').forEach(b => b.setAttribute('aria-pressed', b.dataset.id === look.id))
  try { localStorage.look = look.id } catch { /* private window */ }
}
```


## 23. Improvement 13: updates that ask politely

**The wish:** push a new version to GitHub, the website follows, and every phone gets a yes or no question. After three times no within a few
days, only the app itself still shows it.

**One source of truth.** The newest release on GitHub holds two files: the app and `version.json`. The server reads that small
file, and the website and the phones ask the server. Nothing has to be changed in two places:

`backend/src/latest.js`

```js
async function ask() {
  try {
    const r = await send(`${from}/latest/download/version.json`, { signal: AbortSignal.timeout(6000) })
    const next = r.ok ? read(await r.json()) : null
    if (next) known = next
  } catch { /* GitHub is away: the last known version stays. */ }
  at = clock()
  asking = null
  return known
}
```


**On the phone** the rules are short:

`app/src/main/java/com/lafz/keyboard/data/Updates.kt`

```kotlin
/** The question may be asked: fewer than three times no, and the last no was a while ago. */
val asks get() = state.release != null && refusals < MOST_NO && clock() >= number(QUIET)
```

`app/src/main/java/com/lafz/keyboard/data/Updates.kt`

```kotlin
/** The user said no, or swiped the question away. */
fun later() {
    val release = state.release ?: return
    settings.putString(REFUSED, "${release.code}:${refusals + 1}")
    settings.putString(QUIET, "${clock() + AGAIN}")
    NotificationManagerCompat.from(app).cancel(ID)
}
```

`app/src/main/java/com/lafz/keyboard/data/Updates.kt`

```kotlin
/** Runs when the keyboard opens. Asks with a notification, or through [banner] when notifications are off. */
fun tick(banner: (Release) -> Boolean) = check {
    val release = state.release
    // One question at a time: it waits for an answer for a day before it is shown again.
    if (release != null && asks && clock() - number(SHOWN) >= AGAIN) {
        if (notify(release) || banner(release)) settings.putString(SHOWN, "${clock()}")
    }
}
```


| Moment | What happens |
|---|---|
| Keyboard or app opens, last check over 6 hours ago | Asks the server for the newest version |
| There is one | Notification with "Yes, update" and "Not now", or a banner above the keys if notifications are off |
| Not now, or swiped away | Quiet for a day, then asked again |
| Three times no | Never asked again for this version. It stays visible under You, Updates |
| A still newer version | May ask again |
| Yes | Download, check, then Android's own install question |

**Safety.** The download is compared with its fingerprint (SHA-256) before it is offered. And Android itself only accepts a file signed with the
same key as the app on the phone, so nobody else can push an update.

## 24. Improvement 14: the same app with XML layouts

**The wish:** the code should use what the course teaches: XML layouts, activities and fragments, lists with adapters, intents,
SharedPreferences, SQLite and Retrofit. For the user nothing should change.

| Before | Now | Where |
|---|---|---|
| Compose functions | XML layouts with `findViewById` | `res/layout`, 97 files |
| Own navigation | One activity, fragments and the back stack | `MainActivity.kt`, `ui/screens/` |
| Lazy lists | RecyclerView with adapters | `ui/Rows.kt`, `ime/KeyAdapters.kt` |
| Coroutines | One second thread, a `Handler`, callbacks | `data/Worker.kt` |
| State flows | A list of listeners | `data/Worker.kt` |
| `HttpURLConnection` | Retrofit with Gson | `net/` |
| SQL inside `Store` | A `DBHelper` for the tables | `data/DBHelper.kt` |

`app/src/main/java/com/lafz/keyboard/data/Worker.kt`

```kotlin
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
```

The old pictures of all screens were the pattern. After each step the tests drew the new screens, and old and new were laid side
by side until they matched. The rules of the keyboard kept their tests, so a mistake in the change showed at once.

Four things went wrong on the way: the emoji page had one single column, because a view that was never shown has the width 0.
Icons on the keyboard lost their colour, because `app:tint` works only in an activity (`android:tint` works everywhere). Two pages
crashed, because a text field reported a change while the page was still being built. And the app file grew by a fifth, because the
Material library brings its texts in 80 languages. Lafz now keeps only the English ones.

## 25. How to publish the next version

1. Change the code.
2. Add the new version at the top of `versions.json`. The `code` must be higher than before:

   ```json
   { "code": 6, "name": "1.4", "date": "2027-01-10", "notes": ["What is new, in words a user understands"] }
   ```
3. Run one command in the project folder:

   ```
   python scripts/release.py
   ```

It looks for keys and passwords in everything that would become public, builds the app, checks its signature and version, pushes the code, publishes the
release and updates the website. If anything is wrong it stops before publishing. `--check` does everything except publishing.

> **Keep a copy of `~/.android/debug.keystore`.** All updates must be signed with this file. If it is lost, phones refuse
> every further update, and people have to remove Lafz and install it again. Never upload it anywhere public.

## 26. Everything that went wrong, in one table

| Problem | Cause | Fix |
|---|---|---|
| Backup AI gave 404 | Address ended in `/v11` | `/v1` |
| Answers took up to 51 s | All keys tried on an overloaded model | Next model at once, two models side by side |
| Most first tests failed | The PC version of Android's crypto library | `conscryptMode=OFF` for tests |
| "Share the code for lab 4" was called a scam | Rule too wide | Needs OTP or bank words near it |
| Voice typing error 11 | Restarted too soon | Short pause before the restart |
| Reply suggestions never appeared | The notification permission was never asked for | It is asked for in the first steps |
| Resizing stopped at once | A layer above took the touch away | The layer lets touches through |
| Undo vanished in an empty box | It was tied to the text | Undo keeps the old text itself |
| Undo covered the AI button | The banner stayed | It fades after 6 seconds |
| 49% late pictures while typing | Debug build, double reads | Release build, one read after the last key |
| Urdu answers in Latin letters | The model followed the input | Urdu examples and a second pass |
| Exported look pictures showed the look before | Photographed too early | Every picture is taken twice, and the script refuses duplicates |
| The same keyboard counted as changed after saving | Swaps stored in a different order | Swaps are always sorted the same way |
| A quick drag in the editor swapped the wrong keys | The key was taken from where the movement was noticed, not where the finger went down | The first touch is remembered |
| A keyboard saved without internet stayed on the phone | It was only sent again by a new window of the app | It is sent again when the keyboard opens (version 1.2.1) |
| The release script stopped: the app still carried the old version | Gradle remembers its set-up and did not see that `versions.json` had changed | The file is read through `providers`, which Gradle watches |
| Half of the You page was missing in the XML version, found on the phone | Inside a plain `ScrollView` a list is only as tall as the rest of the screen, so later rows were never drawn | `NestedScrollView` gives a list all the room it needs, and the test `noListIsCut` opens every page and counts the rows |
| Typing on the writing page was slow in the XML version | The page built its answer lists again after every letter | They are only built when the answers change |
| Database not reachable from the PC | The DNS server refused the lookup | Another DNS server for development |
| Slow online server | It stood in the USA, the database in India | Moved to Mumbai |

## 27. Where everything is

```
app/src/main/java/com/lafz/keyboard/
  LafzApp.kt, MainActivity.kt   start, pages, one shared Graph
  ime/       the keyboard: layouts, keys, controller, pages, Board (own arrangement), OldKeyboard (copying)
  engine/    works without internet: suggestions, Roman Urdu, sums, tone, scams, SlipLearner
  ai/        the AI client, all prompts, the list of tools
  net/       Retrofit: the requests and the shapes of the answers
  data/      settings, encryption, DBHelper, Worker (second thread), Account, Boards (versions and trials), Updates
  service/   voice, floating bubble, replies from notifications
  ui/        fragments, adapters, the 28 looks and their backgrounds
app/src/main/res/layout/        every screen, row, sheet and keyboard page as XML
app/src/main/res/values/        colours, styles, themes and texts
app/src/test/                   tests and pictures of every screen
backend/src/                    server: accounts, AI, newest version, admin
frontend/                       landing page, What's new, Help, admin/
scripts/release.py              publishes a version
scripts/site-assets.py          takes looks and pictures out of the app for the website
versions.json                   every version and what changed
```

## 28. What is not proven yet

An honest list, so nobody is surprised:

- The version with XML layouts was tried on one phone, a vivo with Android 16. Other phones and older Android versions were not tried by hand.
- Reply suggestions have not been seen working with a real chat message.
- Urdu voice typing, sending GIFs, and text from a screenshot have not been tried by hand on a phone.
- Turning text into Pashto is weak.
- Slip learning is tested with thousands of made-up touches. How much it helps real people will show in the numbers each trial keeps.
- The app is signed with a development key and is not in the Play Store, so Android shows a warning when it is installed.
