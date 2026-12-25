package com.lafz.keyboard.ime

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.showSmart
import com.lafz.keyboard.ui.theme.Skin

val Coral = Color.parseColor("#FF6B6B")
val OnCoral = Color.parseColor("#3B0A0A")

/** Gives a white shape from XML the colour of the look. */
fun View.fill(color: Int) {
    backgroundTintList = ColorStateList.valueOf(color)
    clipToOutline = true // The ripple of a touch stays inside the round corners.
}

/** Works layout/keyboard_strip.xml: suggestions while typing, tools when idle, warnings when they matter. */
class KeyboardStrip(private val view: View, private val c: KeyboardController) {
    private val rowSecret: View = view.findViewById(R.id.rowSecret)
    private val rowTitle: View = view.findViewById(R.id.rowTitle)
    private val rowMarked: View = view.findViewById(R.id.rowMarked)
    private val rowBanner: View = view.findViewById(R.id.rowBanner)
    private val rowHints: View = view.findViewById(R.id.rowHints)
    private val rows = listOf(rowSecret, rowTitle, rowMarked, rowBanner, rowHints)

    private val tvSecret: TextView = view.findViewById(R.id.tvSecret)
    private val tvTitle: TextView = view.findViewById(R.id.tvTitle)
    private val btnFirst: TextView = view.findViewById(R.id.btnFirst)
    private val btnSecond: TextView = view.findViewById(R.id.btnSecond)
    private val btnThird: TextView = view.findViewById(R.id.btnThird)
    private val tvMarked: TextView = view.findViewById(R.id.tvMarked)
    private val tvMarkedHelp: TextView = view.findViewById(R.id.tvMarkedHelp)

    private val imgBanner: ImageView = view.findViewById(R.id.imgBanner)
    private val tvBanner: TextView = view.findViewById(R.id.tvBanner)
    private val boxCopied: View = view.findViewById(R.id.boxCopied)
    private val tvCopied: TextView = view.findViewById(R.id.tvCopied)
    private val btnReply: TextView = view.findViewById(R.id.btnReply)
    private val btnSummarise: TextView = view.findViewById(R.id.btnSummarise)
    private val btnTranslate: TextView = view.findViewById(R.id.btnTranslate)
    private val imgUndo: ImageView = view.findViewById(R.id.imgUndo)
    private val btnBannerNo: TextView = view.findViewById(R.id.btnBannerNo)
    private val btnBannerYes: TextView = view.findViewById(R.id.btnBannerYes)
    private val btnDismiss: ImageButton = view.findViewById(R.id.btnDismiss)

    private val btnAi: TextView = view.findViewById(R.id.btnAi)
    private val btnTools: ImageButton = view.findViewById(R.id.btnTools)
    private val rvHints: RecyclerView = view.findViewById(R.id.rvHints)
    private val tvToolHint: TextView = view.findViewById(R.id.tvToolHint)
    private val boxIdle: View = view.findViewById(R.id.boxIdle)
    private val btnPerson: View = view.findViewById(R.id.btnPerson)
    private val imgPerson: ImageView = view.findViewById(R.id.imgPerson)
    private val tvPerson: TextView = view.findViewById(R.id.tvPerson)
    private val btnMic: ImageButton = view.findViewById(R.id.btnMic)
    private val btnHide: ImageButton = view.findViewById(R.id.btnHide)

    private val hintAdapter = HintAdapter(c::use)
    private lateinit var skin: Skin

    init {
        rvHints.adapter = hintAdapter
        btnAi.setOnClickListener { c.show(Panel.Ai) }
        btnTools.setOnClickListener { c.toggleTools() }
        btnPerson.setOnClickListener { c.showPeople() }
        btnMic.setOnClickListener { c.show(Panel.Voice) }
        btnHide.setOnClickListener { c.hide() }
        btnDismiss.setOnClickListener { c.dismissBanner() }
        icon(R.id.btnHideSecret).setOnClickListener { c.hide() }
        icon(R.id.btnBack).setOnClickListener { c.back() }
        icon(R.id.btnClipboard).setOnClickListener { c.show(Panel.Clipboard) }
        icon(R.id.btnTemplates).setOnClickListener { c.show(Panel.Templates) }
        icon(R.id.btnFonts).setOnClickListener { c.show(Panel.Fonts) }
        icon(R.id.btnResize).setOnClickListener { c.show(Panel.Resize) }
        icon(R.id.btnResizeNarrow).setOnClickListener { c.show(Panel.Resize) }
    }

    private fun icon(id: Int): ImageButton = view.findViewById(id)

    fun show(skin: Skin, narrow: Boolean) {
        this.skin = skin
        view.setBackgroundColor(skin.veil)
        for (id in listOf(R.id.btnHideSecret, R.id.btnBack, R.id.btnClipboard, R.id.btnTemplates, R.id.btnFonts, R.id.btnResize, R.id.btnResizeNarrow, R.id.btnMic, R.id.btnHide)) icon(id).setColorFilter(skin.text)

        val banner = c.banner
        if (c.sensitive != null) showSecret()
        else if (c.panel != Panel.Keys) showTitle()
        else if (c.marked > 0) showMarked()
        else if (banner != null) showBanner(banner)
        else showHints(narrow)
    }

    private fun showRow(row: View) {
        for (one in rows) one.showIf(one === row)
    }

    private fun showSecret() {
        showRow(rowSecret)
        val imgSecret: ImageView = view.findViewById(R.id.imgSecret)
        imgSecret.setColorFilter(skin.soft)
        tvSecret.setTextColor(skin.text)
        tvSecret.text = c.sensitive?.message
    }

    /** A word that works as a button. Without a word it is hidden. */
    private fun word(button: TextView, label: String?, color: Int = skin.text, onClick: () -> Unit = {}) {
        button.showOrHide(label)
        button.setTextColor(color)
        button.setOnClickListener { onClick() }
    }

    private fun showTitle() {
        showRow(rowTitle)
        tvTitle.setTextColor(skin.text)
        tvTitle.text = when (c.panel) {
            Panel.Ai -> "Your tools"
            Panel.Tools -> if (c.editing) "Tap to add or remove" else "All tools"
            Panel.Emoji -> "Emoji and GIFs"
            Panel.Clipboard -> "Copied, kept on this phone only"
            Panel.Voice -> "Speak freely, I will tidy it up"
            Panel.Languages -> "Type or convert in seven languages"
            Panel.Fonts -> "Tap a style to apply it"
            Panel.Templates -> "Your shortcuts"
            Panel.Looks -> "Choose your look"
            Panel.Result -> c.busy ?: "Tap one to use it"
            Panel.Resize -> "Keyboard size"
            Panel.Keys -> ""
        }
        for (button in listOf(btnFirst, btnSecond, btnThird)) word(button, null)
        if (c.panel == Panel.Resize) {
            word(btnFirst, "Move keys") { c.open("board") }
            word(btnSecond, "Reset") { c.resetSize() }
            word(btnThird, "Done", skin.word) { c.back() }
        } else if (c.panel == Panel.Ai) {
            word(btnSecond, "Edit") { c.editFavourites() }
            word(btnThird, "All tools", skin.word) { c.show(Panel.Tools) }
        } else if (c.panel == Panel.Tools && c.editing) {
            word(btnSecond, "Reset") { c.resetFavourites() }
            word(btnThird, "Done", skin.word) { c.show(Panel.Ai) }
        } else if (c.panel == Panel.Result && c.canRepeat) {
            word(btnThird, "Again", skin.word) { c.go() }
        }
    }

    private fun showMarked() {
        showRow(rowMarked)
        tvMarked.setTextColor(skin.text)
        tvMarked.text = if (c.marked == 1) "1 word selected" else "${c.marked} words selected"
        tvMarkedHelp.setTextColor(skin.soft)
    }

    private fun showBanner(banner: Banner) {
        showRow(rowBanner)
        val alarm = banner is Banner.Rude || banner is Banner.Scam
        val tint = if (alarm) OnCoral else skin.text
        rowBanner.fill(if (alarm) Coral else skin.panel)
        imgBanner.showIf(banner is Banner.Scam)
        imgBanner.setColorFilter(tint)
        imgUndo.showIf(banner is Banner.Undo)
        imgUndo.setColorFilter(skin.word)
        boxCopied.showIf(banner is Banner.Copied)
        tvBanner.showIf(banner !is Banner.Copied)
        tvBanner.setTextColor(tint)
        btnDismiss.setColorFilter(tint)
        word(btnBannerNo, null)
        word(btnBannerYes, null)
        when (banner) {
            is Banner.Rude -> {
                tvBanner.text = banner.warning.reason
                word(btnBannerYes, "Soften", tint) { c.soften() }
            }
            is Banner.Scam -> {
                val lead = if (banner.report.level == ScamGuard.Level.Danger) "Likely scam. " else "Be careful. "
                tvBanner.text = lead + (banner.report.reasons.firstOrNull() ?: "")
                word(btnBannerYes, "Why?", tint) { c.open("scam") }
            }
            is Banner.Copied -> {
                tvCopied.setTextColor(skin.soft)
                word(btnReply, "Reply") { c.replyTo(banner.text) }
                word(btnSummarise, "Summarise") { c.summarise(banner.text) }
                word(btnTranslate, "Translate") { c.translateCopied(banner.text) }
            }
            is Banner.Undo -> {
                tvBanner.text = banner.label
                word(btnBannerYes, "Undo", skin.word) { c.undo(banner.previous, banner.reach) }
            }
            is Banner.Offer -> {
                tvBanner.text = "I noticed your slips. Try a tiny fix?"
                word(btnBannerNo, "See") { c.open("board") }
                word(btnBannerYes, "Try it", skin.word) { c.tryOffer() }
            }
            is Banner.Judge -> {
                tvBanner.text = "Is typing easier with my small fix?"
                word(btnBannerNo, "No") { c.endTrial() }
                word(btnBannerYes, "Keep it", skin.word) { c.keepTrial() }
            }
            is Banner.Update -> {
                tvBanner.text = "Lafz ${banner.name} is ready. Update now?"
                word(btnBannerNo, "No") { c.dismissBanner() }
                word(btnBannerYes, "Yes", skin.word) { c.update() }
            }
            is Banner.Info -> {
                tvBanner.text = banner.text
                val route = banner.route
                if (route != null) word(btnBannerYes, "Open", skin.word) { c.open(route) }
            }
        }
    }

    private fun showHints(narrow: Boolean) {
        showRow(rowHints)
        val waiting = c.armed
        // The waiting tool has its own Go button.
        val hints = if (waiting == null) c.hints else c.hints - Hint.Write
        val suggests = c.typing && hints.isNotEmpty()

        btnAi.fill(skin.accent)
        btnAi.setTextColor(skin.onAccent)
        btnTools.showIf(suggests)
        btnTools.fill(if (c.tools) skin.fnKey else Color.TRANSPARENT)
        btnTools.setColorFilter(if (c.tools) skin.word else skin.text)
        btnTools.contentDescription = if (c.tools) "Show suggestions" else "Show tools"
        btnHide.showIf(!c.typing)

        val showsHints = suggests && !c.tools
        val showsToolHint = !showsHints && waiting != null && !c.typing
        rvHints.showIf(showsHints)
        tvToolHint.showIf(showsToolHint)
        boxIdle.showIf(!showsHints && !showsToolHint)
        if (showsHints) {
            hintAdapter.show(hints, skin)
        } else if (showsToolHint) {
            tvToolHint.text = waiting?.tool?.hint
            tvToolHint.setTextColor(skin.soft)
        } else {
            // A narrow line scrolls, and the way back to full size must stay in sight.
            icon(R.id.btnResizeNarrow).showIf(narrow)
            icon(R.id.btnResize).showIf(!narrow)
            val person = c.contact
            btnPerson.fill(skin.fnKey)
            imgPerson.showIf(person == null)
            imgPerson.setColorFilter(skin.soft)
            tvPerson.setTextColor(skin.text)
            tvPerson.text = if (person == null) "Anyone" else "${person.relation.emoji} ${person.name}"
        }
    }
}

/** The suggestions: words, emoji, answers to sums and so on. */
class HintAdapter(private val onItemClick: (Hint) -> Unit) : RecyclerView.Adapter<HintAdapter.ViewHolder>() {
    private var items: List<Hint> = emptyList()
    private var skin: Skin? = null

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgHint: ImageView = view.findViewById(R.id.imgHint)
        val tvHintLabel: TextView = view.findViewById(R.id.tvHintLabel)
        val tvHint: TextView = view.findViewById(R.id.tvHint)
    }

    fun show(newItems: List<Hint>, newSkin: Skin) {
        if (newItems == items && newSkin == skin) return
        items = newItems
        skin = newSkin
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_hint, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val hint = items[position]
        val skin = skin ?: return
        val special = hint !is Hint.Word && hint !is Hint.Emoji
        val pad = ((if (hint is Hint.Emoji) 8 else 12) * holder.itemView.resources.displayMetrics.density).toInt()
        holder.itemView.setPadding(pad, 0, pad, 0)
        holder.itemView.fill(if (special) skin.fnKey else Color.TRANSPARENT)
        holder.imgHint.showIf(hint is Hint.Write)
        holder.imgHint.setColorFilter(skin.word)
        holder.tvHintLabel.showOrHide(if (hint is Hint.Answer) hint.answer.label else null)
        holder.tvHintLabel.setTextColor(skin.soft)
        holder.tvHint.textSize = if (hint is Hint.Emoji) 20f else 16f
        // The first suggestion is the best one, so it stands out.
        holder.tvHint.paint.isFakeBoldText = position == 0 || special
        holder.tvHint.setTextColor(if (hint is Hint.Answer) skin.word else skin.text)
        holder.tvHint.showSmart(
            when (hint) {
                is Hint.Word -> hint.text
                is Hint.Emoji -> hint.text
                is Hint.Gif -> "GIF"
                is Hint.Answer -> hint.answer.value
                is Hint.Template -> hint.shortcut.trigger
                is Hint.Write -> "Write it for me"
            },
        )
        holder.itemView.setOnClickListener { onItemClick(hint) }
    }

    override fun getItemCount() = items.size
}
