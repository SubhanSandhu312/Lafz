package com.lafz.keyboard.ime

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.core.view.doOnLayout
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.Area
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.engine.Fancy
import com.lafz.keyboard.engine.WriteRequest
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.copy
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.showSmart
import com.lafz.keyboard.ui.theme.Skin
import com.lafz.keyboard.ui.theme.alpha
import com.lafz.keyboard.ui.theme.skins

/** A page that opens in the place of the keys. It is made new every time, and [show] runs after every change. */
abstract class PanelPage(parent: ViewGroup, layout: Int) {
    val view: View = LayoutInflater.from(parent.context).inflate(layout, parent, false)
    abstract fun show(skin: Skin)
    open fun close() {}
}

/** The favourite tools, and for whom and in which tone they write. */
class AiPage(parent: ViewGroup, private val graph: Graph, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_ai) {
    private val rvTools: RecyclerView = view.findViewById(R.id.rvTools)
    private val rvPeople: RecyclerView = view.findViewById(R.id.rvPeople)
    private val rvTones: RecyclerView = view.findViewById(R.id.rvTones)
    private val tvFor: TextView = view.findViewById(R.id.tvFor)
    private val tvTone: TextView = view.findViewById(R.id.tvTone)
    private val tools = KeyToolAdapter(c::pick)
    private val people = KeyChipAdapter()
    private val tones = KeyChipAdapter()

    /** Whichever tool fits the typed text best is highlighted. */
    private val best = if (WriteRequest.matches(c.fieldText())) "write" else "rewrite"

    init {
        rvTools.adapter = tools
        rvPeople.adapter = people
        rvTones.adapter = tones
        // The people are at the end. The page can only scroll there once its rows have a size.
        if (c.peopleFirst) view.doOnLayout { it.scrollTo(0, (it as NestedScrollView).getChildAt(0).height) }
    }

    override fun show(skin: Skin) {
        tvFor.setTextColor(skin.soft)
        tvTone.setTextColor(skin.soft)
        tools.show(c.favourites.map { ToolTile(it, main = it.id == best) }, skin)

        val everyone = ArrayList<KeyChip>()
        everyone.add(KeyChip("Anyone", on = c.contact == null) { c.choose(person = null) })
        for (person in graph.store.contacts) everyone.add(KeyChip("${person.relation.emoji} ${person.name}", on = c.contact?.id == person.id) { c.choose(person) })
        everyone.add(KeyChip("", icon = R.drawable.ic_plus, quiet = true, say = "Add a person") { c.open("people") })
        people.show(everyone, skin)

        val contact = c.contact
        tones.show(Tone.entries.map { tone ->
            val label = if (tone == Tone.Auto && contact != null) "Auto: ${contact.tone.label}" else tone.label
            KeyChip(label, on = c.tone == tone) { c.tone = tone }
        }, skin)
    }
}

/** Every tool by subject. While editing, a tap adds a favourite or takes it away, and the number shows its place. */
class ToolsPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_scroll) {
    private val boxParts: LinearLayout = view.findViewById(R.id.boxParts)
    private val adapters = ArrayList<KeyToolAdapter>()

    init {
        for (area in Area.entries) {
            val part = LayoutInflater.from(parent.context).inflate(R.layout.item_key_area, boxParts, false)
            val tvArea: TextView = part.findViewById(R.id.tvArea)
            val rvAreaTools: RecyclerView = part.findViewById(R.id.rvAreaTools)
            val adapter = KeyToolAdapter { if (c.editing) c.toggleFavourite(it) else c.pick(it) }
            tvArea.text = area.label
            rvAreaTools.adapter = adapter
            adapters.add(adapter)
            boxParts.addView(part)
        }
    }

    override fun show(skin: Skin) {
        val chosen = if (c.editing) c.favourites.map { it.id } else emptyList()
        for ((i, area) in Area.entries.withIndex()) {
            val tvArea: TextView = boxParts.getChildAt(i).findViewById(R.id.tvArea)
            tvArea.setTextColor(skin.soft)
            adapters[i].show(Belt.all.filter { it.area == area }.map { ToolTile(it, main = it.id in chosen, place = chosen.indexOf(it.id) + 1) }, skin)
        }
    }
}

class LanguagesPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_languages) {
    private val tvKeyboards: TextView = view.findViewById(R.id.tvKeyboards)
    private val tvConvert: TextView = view.findViewById(R.id.tvConvert)
    private val boxConvert: View = view.findViewById(R.id.boxConvert)
    private val rvKeyboards: RecyclerView = view.findViewById(R.id.rvKeyboards)
    private val rvConvert: RecyclerView = view.findViewById(R.id.rvConvert)

    override fun show(skin: Skin) {
        tvKeyboards.setTextColor(skin.soft)
        tvConvert.setTextColor(skin.soft)
        boxConvert.showIf(c.sensitive == null)
        rvKeyboards.adapter = KeyTileAdapter(Layout.entries.map { KeyTile(if (it == Layout.English) "English" else it.label, big = true, on = c.layout == it) { c.choose(it) } }, skin)
        rvConvert.adapter = KeyTileAdapter(Lang.entries.map { KeyTile(it.native, big = false, say = "Convert to ${it.label}") { c.convert(it) } }, skin)
    }
}

class FontsPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_list) {
    private val rvPanel: RecyclerView = view.findViewById(R.id.rvPanel)
    private val typed = c.fieldText()

    override fun show(skin: Skin) {
        if (rvPanel.adapter != null) return
        val lines = Fancy.styles.map { KeyLine(it.name, it.apply(typed.ifBlank { "Lafz keyboard" })) }
        rvPanel.adapter = KeyLineAdapter(lines, skin, topColor = skin.soft, maxLines = 2) { i ->
            if (typed.isNotBlank()) c.replaceField(lines[i].text)
            else {
                c.panel = Panel.Keys
                c.banner = Banner.Info("Type your bio first, then pick a style.")
            }
        }
    }
}

class TemplatesPage(parent: ViewGroup, private val graph: Graph, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_templates) {
    private val rvPanel: RecyclerView = view.findViewById(R.id.rvPanel)
    private val btnMoreTemplates: View = view.findViewById(R.id.btnMoreTemplates)

    override fun show(skin: Skin) {
        val shortcuts = graph.store.shortcuts
        rvPanel.adapter = KeyLineAdapter(shortcuts.map { KeyLine(it.trigger, it.body.replace("\n", " ")) }, skin, topColor = skin.word, maxLines = 2) { i -> c.expand(shortcuts[i]) }
        btnMoreTemplates.showChip(KeyChip("Add or download templates", icon = R.drawable.ic_plus, quiet = true) { c.open("templates") }, skin)
    }
}

/** A tap changes the whole keyboard at once. */
class LooksPage(parent: ViewGroup, private val graph: Graph) : PanelPage(parent, R.layout.panel_grid) {
    private val rvPanel: RecyclerView = view.findViewById(R.id.rvPanel)
    private val looks = LookAdapter(skins, big = false) { look -> graph.settings.update { it.copy(theme = look.id) } }

    init {
        rvPanel.adapter = looks
    }

    override fun show(skin: Skin) = looks.show(skin.id, skin.accent)
}

class ClipboardPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_clipboard) {
    private val rvPanel: RecyclerView = view.findViewById(R.id.rvPanel)
    private val boxEmpty: View = view.findViewById(R.id.boxEmpty)
    private val imgEmpty: ImageView = view.findViewById(R.id.imgEmpty)
    private val tvEmpty: TextView = view.findViewById(R.id.tvEmpty)

    override fun show(skin: Skin) {
        boxEmpty.showIf(c.clips.isEmpty())
        imgEmpty.setColorFilter(skin.soft)
        tvEmpty.setTextColor(skin.text)
        rvPanel.adapter = ClipAdapter(c.clips, skin, c)
    }
}

class EmojiPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_emoji) {
    private val rvTabs: RecyclerView = view.findViewById(R.id.rvTabs)
    private val rvPanel: RecyclerView = view.findViewById(R.id.rvPanel)
    private val tabs = KeyChipAdapter()
    private val wide = if (parent.width > 0) parent.width else parent.resources.displayMetrics.widthPixels
    private var tab = 0
    private var shownTab = -1

    init {
        rvTabs.adapter = tabs
    }

    override fun show(skin: Skin) {
        val names = Emojis.groups.map { it.first } + "GIF"
        tabs.show(names.mapIndexed { i, name ->
            KeyChip(name, on = i == tab) {
                tab = i
                show(skin)
            }
        }, skin)
        if (shownTab == tab) return
        shownTab = tab
        val gifs = tab == Emojis.groups.size
        // As many next to each other as fit.
        val columns = maxOf(1, (wide - 12.dp) / (if (gifs) 112 else 44).dp)
        rvPanel.layoutManager = GridLayoutManager(view.context, columns)
        rvPanel.adapter = if (gifs) GifAdapter(wide / columns, skin, c::sendGif) else EmojiAdapter(Emojis.shown[tab]) {
            c.tap()
            c.type(it)
        }
    }
}

class EmojiAdapter(private val items: List<String>, private val onItemClick: (String) -> Unit) : RecyclerView.Adapter<EmojiAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvEmoji: TextView = view as TextView
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_emoji, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.tvEmoji.text = items[position]
        holder.itemView.setOnClickListener { onItemClick(items[position]) }
    }

    override fun getItemCount() = items.size
}

/** The first picture of each GIF in assets/gifs. */
class GifAdapter(private val width: Int, private val skin: Skin, private val onItemClick: (String) -> Unit) : RecyclerView.Adapter<GifAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgGif: ImageView = view as ImageView
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_gif, parent, false)
        view.layoutParams.height = (width / 1.6f).toInt()
        view.fill(skin.key)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val (name, label) = Emojis.gifs[position]
        val file = holder.itemView.context.assets.open("gifs/$name.gif")
        holder.imgGif.setImageBitmap(BitmapFactory.decodeStream(file))
        file.close()
        holder.imgGif.contentDescription = "Send $label"
        holder.itemView.setOnClickListener { onItemClick(name) }
    }

    override fun getItemCount() = Emojis.gifs.size
}

class VoicePage(parent: ViewGroup, private val c: KeyboardController, private val voice: Voice) : PanelPage(parent, R.layout.panel_voice) {
    private val rvVoices: RecyclerView = view.findViewById(R.id.rvVoices)
    private val tvVoice: TextView = view.findViewById(R.id.tvVoice)
    private val btnListenNow: ImageButton = view.findViewById(R.id.btnListenNow)
    private val languages = KeyChipAdapter()
    private var urdu = c.layout == Layout.Urdu
    private var skin: Skin? = null

    /** How much each bar moves with the voice. The ones next to the button move most. */
    private val shares = listOf(0.9f, 0.65f, 1f, 0.5f, 0.75f, 0.35f, 0.2f)
    private val bars = ArrayList<View>()

    init {
        rvVoices.adapter = languages
        addBars(view.findViewById(R.id.boxBarsLeft), shares.reversed())
        addBars(view.findViewById(R.id.boxBarsRight), shares)
        voice.onChange = { showVoice() }
        btnListenNow.setOnClickListener { if (voice.listening) voice.stop() else listen() }
        if (voice.allowed && !voice.listening) listen()
    }

    private fun addBars(box: LinearLayout, shares: List<Float>) {
        for (share in shares) {
            val bar = LayoutInflater.from(box.context).inflate(R.layout.item_bar, box, false)
            bar.tag = share
            box.addView(bar)
            bars.add(bar)
        }
    }

    private fun listen() {
        if (!voice.allowed) c.open("mic") else voice.start(if (urdu) "ur-PK" else "en-US") { c.spoken(it) }
    }

    override fun show(skin: Skin) {
        this.skin = skin
        languages.show(listOf(
            KeyChip("English", on = !urdu) { urdu = false; show(skin); listen() },
            KeyChip("اردو", on = urdu) { urdu = true; show(skin); listen() },
        ), skin)
        showVoice()
    }

    private fun showVoice() {
        val skin = skin ?: return
        val message = voice.error ?: voice.heard.ifBlank {
            if (voice.listening) "Listening. Ramble as much as you like."
            else if (!voice.allowed) "Lafz needs the microphone once. Tap the button to allow it."
            else "Tap the mic and start talking."
        }
        tvVoice.setTextColor(if (voice.heard.isBlank() || voice.error != null) skin.soft else skin.text)
        tvVoice.showSmart(message)
        btnListenNow.fill(if (voice.listening) Coral else skin.accent)
        btnListenNow.setImageResource(if (voice.listening) R.drawable.ic_square else R.drawable.ic_mic)
        btnListenNow.setColorFilter(if (voice.listening) OnCoral else skin.onAccent)
        btnListenNow.contentDescription = if (voice.listening) "Stop listening" else "Start listening"
        for (bar in bars) {
            val share = bar.tag as Float
            bar.fill(skin.word.alpha(0.4f + 0.6f * share))
            // A bar is 44 dp high. In silence only 6 dp of it are left.
            bar.animate().scaleY((6 + 38 * share * voice.level) / 44).setDuration(90).start()
        }
    }

    override fun close() {
        voice.onChange = {}
        voice.release()
    }
}

/** What the AI wrote, or three keys pressing themselves while it is working. */
class ResultPage(parent: ViewGroup, private val c: KeyboardController) : PanelPage(parent, R.layout.panel_result) {
    private val boxThinking: View = view.findViewById(R.id.boxThinking)
    private val boxLetters: LinearLayout = view.findViewById(R.id.boxLetters)
    private val tvThinking: TextView = view.findViewById(R.id.tvThinking)
    private val svResult: View = view.findViewById(R.id.svResult)
    private val tvReason: TextView = view.findViewById(R.id.tvReason)
    private val rvOffers: RecyclerView = view.findViewById(R.id.rvOffers)
    private val rvMistakes: RecyclerView = view.findViewById(R.id.rvMistakes)
    private val boxReading: View = view.findViewById(R.id.boxReading)
    private val boxCode: View = view.findViewById(R.id.boxCode)
    private val boxFailed: View = view.findViewById(R.id.boxFailed)
    private val moves = ArrayList<ObjectAnimator>()
    private var shown: Result? = null

    init {
        for (i in 0 until boxLetters.childCount) {
            val move = ObjectAnimator.ofFloat(boxLetters.getChildAt(i), "translationY", 0f, -10f * view.resources.displayMetrics.density)
            move.duration = 520
            move.startDelay = i * 130L
            move.repeatCount = ValueAnimator.INFINITE
            move.repeatMode = ValueAnimator.REVERSE
            moves.add(move)
        }
    }

    override fun show(skin: Skin) {
        val result = c.result
        boxThinking.showIf(result == null)
        svResult.showIf(result != null)
        if (result == null) {
            shown = null
            showThinking(skin)
            return
        }
        stopMoving()
        if (result === shown) return
        shown = result
        for (part in listOf(tvReason, rvOffers, rvMistakes, boxReading, boxCode, boxFailed)) part.showIf(false)
        when (result) {
            is Result.Rewrites -> showOffers(result.versions.all.map { (name, text) -> KeyLine(name, text) }, skin)
            is Result.Options -> showOffers(result.options.mapIndexed { i, text ->
                KeyLine(result.labels.getOrNull(i) ?: if (result.options.size > 1) "${result.title} ${i + 1}" else result.title, text)
            }, skin)
            is Result.Softer -> showSofter(result, skin)
            is Result.Fixes -> {
                showOffers(listOf(KeyLine(if (result.correction.mistakes.isEmpty()) "No mistakes found" else "Corrected", result.correction.text)), skin)
                rvMistakes.showIf(true)
                rvMistakes.adapter = KeyMistakeAdapter(result.correction.mistakes, skin)
            }
            is Result.Reading -> showReading(result, skin)
            is Result.Code -> showCode(result, skin)
            is Result.Failed -> showFailed(result, skin)
        }
    }

    private fun showThinking(skin: Skin) {
        tvThinking.text = "${c.busy ?: "Working"}…"
        tvThinking.setTextColor(skin.soft)
        for (i in 0 until boxLetters.childCount) {
            val tvLetter = boxLetters.getChildAt(i) as TextView
            tvLetter.fill(if (i == 1) skin.accent else skin.key)
            tvLetter.setTextColor(if (i == 1) skin.onAccent else skin.text)
        }
        for (move in moves) if (!move.isStarted) move.start()
    }

    private fun stopMoving() {
        for (move in moves) move.cancel()
    }

    override fun close() = stopMoving()

    private fun showOffers(offers: List<KeyLine>, skin: Skin) {
        rvOffers.showIf(true)
        rvOffers.adapter = KeyLineAdapter(offers, skin, topColor = skin.word, maxLines = 200, onListen = c::speak) { i -> c.accept(offers[i].text) }
    }

    private fun showSofter(result: Result.Softer, skin: Skin) {
        val check = result.check
        tvReason.showIf(true)
        tvReason.text = if (check.rude) check.reason else "This already sounds fine. " + check.reason
        val red = if (skin.dark) 0xFFFFA3A3.toInt() else 0xFFB32D2D.toInt()
        tvReason.setTextColor(if (check.rude) red else skin.text)
        showOffers(listOf(KeyLine("Kinder version", check.softer)), skin)
    }

    private fun showReading(result: Result.Reading, skin: Skin) {
        val tvReadingTitle: TextView = view.findViewById(R.id.tvReadingTitle)
        val btnReadAloud: ImageButton = view.findViewById(R.id.btnReadAloud)
        val tvReading: TextView = view.findViewById(R.id.tvReading)
        val btnPut: View = view.findViewById(R.id.btnPut)
        boxReading.showIf(true)
        tvReadingTitle.text = result.title
        tvReadingTitle.setTextColor(skin.soft)
        btnReadAloud.fill(skin.fnKey)
        btnReadAloud.setColorFilter(skin.text)
        btnReadAloud.setOnClickListener { c.speak(result.body) }
        tvReading.setTextColor(skin.text)
        tvReading.showSmart(result.body)
        btnPut.showIf(result.insert)
        btnPut.showChip(KeyChip("Put it in the message", icon = R.drawable.ic_pen_line, quiet = true) { c.accept(result.body) }, skin)
    }

    private fun showCode(result: Result.Code, skin: Skin) {
        val btnUseCode: View = view.findViewById(R.id.btnUseCode)
        val btnCopyCode: View = view.findViewById(R.id.btnCopyCode)
        val tvCodeTitle: TextView = view.findViewById(R.id.tvCodeTitle)
        val boxCodeLines: View = view.findViewById(R.id.boxCodeLines)
        val tvCode: TextView = view.findViewById(R.id.tvCode)
        val tvCodeNotes: TextView = view.findViewById(R.id.tvCodeNotes)
        boxCode.showIf(true)
        btnUseCode.showChip(KeyChip("Use it", icon = R.drawable.ic_check, quiet = true) { c.accept(result.code) }, skin)
        btnCopyCode.showChip(KeyChip("Copy", icon = R.drawable.ic_copy, quiet = true) {
            c.tap()
            copy(view.context, result.code)
        }, skin)
        tvCodeTitle.text = result.title
        tvCodeTitle.setTextColor(skin.soft)
        boxCodeLines.fill(skin.key)
        tvCode.text = result.code
        tvCode.setTextColor(skin.text)
        tvCodeNotes.showOrHide(result.notes)
        tvCodeNotes.setTextColor(skin.text)
    }

    private fun showFailed(result: Result.Failed, skin: Skin) {
        val tvFailed: TextView = view.findViewById(R.id.tvFailed)
        val btnBackToAi: View = view.findViewById(R.id.btnBackToAi)
        boxFailed.showIf(true)
        tvFailed.text = result.message
        tvFailed.setTextColor(skin.text)
        btnBackToAi.showChip(KeyChip("Back to AI tools", icon = R.drawable.ic_wand_sparkles, quiet = true) { c.show(Panel.Ai) }, skin)
    }
}
