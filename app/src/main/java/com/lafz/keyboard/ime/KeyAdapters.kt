package com.lafz.keyboard.ime

import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.Mistake
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.showSmart
import com.lafz.keyboard.ui.theme.BackdropView
import com.lafz.keyboard.ui.theme.Skin

// The lists on the pages of the keyboard. All of them take their colours from the look.

/** A small button with a word: [on] is the chosen one, [quiet] has the colour of the side keys, [title] is only text. */
data class KeyChip(
    val label: String, val on: Boolean = false, val icon: Int = 0, val quiet: Boolean = false, val title: Boolean = false,
    val more: Boolean = false, val say: String = label, val onPick: () -> Unit,
)

/** Fills layout/item_key_chip.xml, in a list or alone on a page. */
fun View.showChip(chip: KeyChip, skin: Skin) {
    val imgChip: ImageView = findViewById(R.id.imgChip)
    val tvChip: TextView = findViewById(R.id.tvChip)
    val imgMore: ImageView = findViewById(R.id.imgMore)
    val color = if (chip.on) skin.onAccent else skin.text
    fill(if (chip.title) Color.TRANSPARENT else if (chip.on) skin.accent else if (chip.quiet) skin.fnKey else skin.key)
    val side = if (chip.label.isEmpty()) 10.5f else if (chip.title) 6f else if (chip.icon != 0) 12f else 13f
    val pad = (side * resources.displayMetrics.density).toInt()
    setPadding(pad, 0, if (chip.more) 8.dp else pad, 0)
    imgChip.showIf(chip.icon != 0)
    if (chip.icon != 0) imgChip.setImageResource(chip.icon)
    tvChip.paint.isFakeBoldText = chip.title
    imgChip.setColorFilter(if (chip.title) skin.word else color)
    tvChip.showIf(chip.label.isNotEmpty())
    tvChip.setPadding(if (chip.icon != 0) 7.dp else 0, 0, 0, 0)
    tvChip.setTextColor(color)
    tvChip.showSmart(chip.label)
    imgMore.showIf(chip.more)
    imgMore.setColorFilter(skin.soft)
    contentDescription = chip.say
    isSelected = chip.on
    setOnClickListener { chip.onPick() }
}

class KeyChipAdapter : RecyclerView.Adapter<KeyChipAdapter.ViewHolder>() {
    private var items: List<KeyChip> = emptyList()
    private lateinit var skin: Skin

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view)

    fun show(newItems: List<KeyChip>, newSkin: Skin) {
        items = newItems
        skin = newSkin
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_key_chip, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.itemView.showChip(items[position], skin)

    override fun getItemCount() = items.size
}

/** A tool on the AI page. [place] is its number among the favourites, or 0. */
data class ToolTile(val tool: KeyTool, val main: Boolean, val place: Int = 0)

class KeyToolAdapter(private val onItemClick: (KeyTool) -> Unit) : RecyclerView.Adapter<KeyToolAdapter.ViewHolder>() {
    private var items: List<ToolTile> = emptyList()
    private var skin: Skin? = null

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imgTool: ImageView = view.findViewById(R.id.imgTool)
        val tvTool: TextView = view.findViewById(R.id.tvTool)
        val tvToolAbout: TextView = view.findViewById(R.id.tvToolAbout)
        val tvPlace: TextView = view.findViewById(R.id.tvPlace)
    }

    fun show(newItems: List<ToolTile>, newSkin: Skin) {
        if (newItems == items && newSkin == skin) return
        items = newItems
        skin = newSkin
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_key_tool, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val skin = skin ?: return
        holder.itemView.fill(if (item.main) skin.accent else skin.key)
        holder.itemView.isSelected = item.place > 0
        holder.imgTool.setImageResource(item.tool.icon)
        holder.imgTool.setColorFilter(if (item.main) skin.onAccent else skin.word)
        holder.tvTool.text = item.tool.name
        holder.tvTool.setTextColor(if (item.main) skin.onAccent else skin.text)
        holder.tvToolAbout.text = item.tool.about
        holder.tvToolAbout.setTextColor(if (item.main) skin.onAccent else skin.soft)
        holder.tvPlace.showOrHide(if (item.place > 0) "${item.place}" else null)
        holder.tvPlace.setTextColor(skin.onAccent)
        holder.itemView.setOnClickListener { onItemClick(item.tool) }
    }

    override fun getItemCount() = items.size
}

/** One word on a key. [big] ones choose the keyboard, the small ones convert the text. */
data class KeyTile(val label: String, val big: Boolean, val on: Boolean = false, val say: String = label, val onPick: () -> Unit)

class KeyTileAdapter(private val items: List<KeyTile>, private val skin: Skin) : RecyclerView.Adapter<KeyTileAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTile: TextView = view as TextView
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_key_tile, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTile.text = item.label
        holder.tvTile.contentDescription = item.say
        holder.tvTile.textSize = if (item.big) 16f else 14f
        holder.tvTile.layoutParams.height = if (item.big) 48.dp else 42.dp
        holder.tvTile.fill(if (item.on) skin.accent else if (item.big) skin.key else skin.fnKey)
        holder.tvTile.setTextColor(if (item.on) skin.onAccent else skin.text)
        holder.tvTile.isSelected = item.on
        holder.itemView.setOnClickListener { item.onPick() }
    }

    override fun getItemCount() = items.size
}

/** A text with a small line above it. */
data class KeyLine(val top: String, val text: String)

/** Fonts, templates and the answers of the AI. Answers can be read aloud, so only they pass [onListen]. */
class KeyLineAdapter(
    private val items: List<KeyLine>,
    private val skin: Skin,
    private val topColor: Int,
    private val maxLines: Int,
    private val onListen: ((String) -> Unit)? = null,
    private val onItemClick: (Int) -> Unit,
) : RecyclerView.Adapter<KeyLineAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTop: TextView = view.findViewById(R.id.tvTop)
        val tvText: TextView = view.findViewById(R.id.tvText)
        val btnListen: ImageButton = view.findViewById(R.id.btnListen)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_key_text, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.itemView.fill(skin.key)
        holder.tvTop.text = item.top
        holder.tvTop.setTextColor(topColor)
        holder.tvText.maxLines = maxLines
        holder.tvText.setTextColor(skin.text)
        holder.tvText.showSmart(item.text)
        holder.btnListen.showIf(onListen != null)
        holder.btnListen.setColorFilter(skin.soft)
        holder.btnListen.setOnClickListener { onListen?.invoke(item.text) }
        holder.itemView.setOnClickListener { onItemClick(position) }
    }

    override fun getItemCount() = items.size
}

/** What was wrong, what is right, and why. */
class KeyMistakeAdapter(private val items: List<Mistake>, private val skin: Skin) : RecyclerView.Adapter<KeyMistakeAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvWrong: TextView = view.findViewById(R.id.tvWrong)
        val tvRight: TextView = view.findViewById(R.id.tvRight)
        val tvWhy: TextView = view.findViewById(R.id.tvWhy)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_key_mistake, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val mistake = items[position]
        holder.tvWrong.paintFlags = holder.tvWrong.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        holder.tvWrong.setTextColor(skin.soft)
        holder.tvWrong.showSmart(mistake.wrong)
        holder.tvRight.setTextColor(skin.word)
        holder.tvRight.showSmart(mistake.right)
        holder.tvWhy.setTextColor(skin.text)
        holder.tvWhy.text = mistake.why
    }

    override fun getItemCount() = items.size
}

/** Recent copies with three things to do with them. */
class ClipAdapter(private val items: List<String>, private val skin: Skin, private val c: KeyboardController) : RecyclerView.Adapter<ClipAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvClip: TextView = view.findViewById(R.id.tvClip)
        val btnClipReply: TextView = view.findViewById(R.id.btnClipReply)
        val btnClipSummarise: TextView = view.findViewById(R.id.btnClipSummarise)
        val btnClipTranslate: TextView = view.findViewById(R.id.btnClipTranslate)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_clip, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val clip = items[position]
        holder.itemView.fill(skin.key)
        holder.tvClip.setTextColor(skin.text)
        holder.tvClip.showSmart(clip)
        for (button in listOf(holder.btnClipReply, holder.btnClipSummarise, holder.btnClipTranslate)) button.setTextColor(skin.word)
        holder.tvClip.setOnClickListener {
            c.panel = Panel.Keys
            c.type(clip)
        }
        holder.btnClipReply.setOnClickListener { c.replyTo(clip) }
        holder.btnClipSummarise.setOnClickListener { c.summarise(clip) }
        holder.btnClipTranslate.setOnClickListener { c.translateCopied(clip) }
    }

    override fun getItemCount() = items.size
}

/** Every look as a small working picture. The pictures stand still, so a page of them stays quick. */
class LookAdapter(private val items: List<Skin>, private val big: Boolean, private val onItemClick: (Skin) -> Unit) : RecyclerView.Adapter<LookAdapter.ViewHolder>() {
    private var chosen = ""
    private var frameColor = 0

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val backdrop: BackdropView = view.findViewById(R.id.backdrop)
        val keys = listOf<View>(view.findViewById(R.id.vKey1), view.findViewById(R.id.vKey2), view.findViewById(R.id.vKey3), view.findViewById(R.id.vKey4))
        val boxName: View = view.findViewById(R.id.boxName)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val imgMoving: ImageView = view.findViewById(R.id.imgMoving)
        val imgOn: ImageView = view.findViewById(R.id.imgOn)
        val vFrame: View = view.findViewById(R.id.vFrame)
    }

    /** Marks the look that is used now. */
    fun show(id: String, color: Int) {
        if (id == chosen && color == frameColor) return
        chosen = id
        frameColor = color
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_look, parent, false)
        if (big) {
            view.layoutParams.height = 104.dp
            (view.layoutParams as ViewGroup.MarginLayoutParams).setMargins(6.dp, 8.dp, 6.dp, 8.dp)
        }
        view.clipToOutline = true
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val look = items[position]
        val on = look.id == chosen
        holder.backdrop.moving = false
        holder.backdrop.skin = look
        val colors = listOf(look.key, look.key, look.fnKey, look.accent)
        for ((i, key) in holder.keys.withIndex()) key.fill(colors[i])
        holder.boxName.fill(look.key)
        holder.tvName.text = look.name
        holder.tvName.setTextColor(look.text)
        holder.imgMoving.showIf(look.scene.moves)
        holder.imgMoving.setColorFilter(look.text)
        holder.imgOn.showIf(on)
        holder.imgOn.setColorFilter(look.text)
        val frame = GradientDrawable()
        frame.cornerRadius = 14.dp.toFloat()
        frame.setStroke(if (on) 3.dp else 1.dp, if (on) frameColor else Color.parseColor("#33808080"))
        holder.vFrame.background = frame
        holder.itemView.contentDescription = look.name
        holder.itemView.isSelected = on
        holder.itemView.setOnClickListener { onItemClick(look) }
    }

    override fun getItemCount() = items.size
}
