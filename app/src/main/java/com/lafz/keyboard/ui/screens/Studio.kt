package com.lafz.keyboard.ui.screens

import android.graphics.Paint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.Mistake
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Tone
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.ToneGuard
import com.lafz.keyboard.ime.Belt
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.BigField
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.showChoices
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.showSmart

class StudioFragment : PageFragment(R.layout.fragment_studio, "Writing studio") {
    private lateinit var studio: Studio

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        studio = Studio(view, graph, main.speaker::say, main.voice, { main.askMic() })
        watch(graph.store.listeners) { studio.showPeople() }
    }

    override fun onDestroyView() {
        studio.close()
        super.onDestroyView()
    }
}

/** Works layout/studio.xml. The screen above uses it, and so does AssistActivity, which passes [onUse] to put an answer into the other app. */
class Studio(
    private val view: View,
    private val graph: Graph,
    private val listen: (String) -> Unit,
    private val voice: Voice?,
    private val askMic: () -> Unit,
    private val onUse: ((String) -> Unit)? = null,
    private val app: AppMode = AppMode.General,
) {
    /** What one press on a button brought: a remark, the texts and the corrected mistakes. */
    private class Outcome(val note: String?, val answers: List<Answer>, val mistakes: List<Mistake> = emptyList())

    private val work = Working<Outcome>(graph) { showWork() }
    private var person: Contact? = null
    private var tone = Tone.Auto

    private val btnRewrite: Button = view.findViewById(R.id.btnRewrite)
    private val btnMic: ImageButton = view.findViewById(R.id.btnMic)
    private val btnListen: ImageButton = view.findViewById(R.id.btnListen)
    private val boxLanguages: View = view.findViewById(R.id.boxLanguages)
    private val tvLanguages: TextView = view.findViewById(R.id.tvLanguages)
    private val cgLanguages: ChipGroup = view.findViewById(R.id.cgLanguages)
    private val example = "sir i am not come tomorrow in class becuase my tabiyat is not good, kindly give me leave"
    private var field: BigField? = null

    private val text get() = field?.text ?: ""

    init {
        field = BigField(view, "Write or paste anything. Roman Urdu, اردو or English.", example) { showText(it) }
        showText(text)
        val btnIdea: Button = view.findViewById(R.id.btnIdea)
        val btnFix: Button = view.findViewById(R.id.btnFix)
        val btnSoften: Button = view.findViewById(R.id.btnSoften)
        val btnConvert: Button = view.findViewById(R.id.btnConvert)
        val btnTidy: Button = view.findViewById(R.id.btnTidy)
        val btnExplain: Button = view.findViewById(R.id.btnExplain)
        btnRewrite.setOnClickListener { rewrite() }
        btnFix.setOnClickListener { fix() }
        btnSoften.setOnClickListener { soften() }
        btnTidy.setOnClickListener { tidy() }
        btnExplain.setOnClickListener { explain() }
        btnIdea.setOnClickListener { askLanguage("Write it in", Belt.writeLanguages) { writeFromIdea(it) } }
        btnConvert.setOnClickListener { askLanguage("Convert to", Lang.entries) { convert(it) } }

        btnListen.setOnClickListener { listen(text) }
        btnMic.showIf(voice != null)
        btnMic.setOnClickListener { speak() }
        voice?.onChange = { showVoice() }

        boxLanguages.showIf(false)
        showVoice()
        showPeople()
        showWork()
    }

    fun setText(newText: String) = field?.etText?.setText(newText)

    fun close() {
        work.cancel()
        voice?.onChange = {}
        voice?.release()
    }

    private fun showText(text: String) {
        btnListen.showIf(text.isNotBlank())
        btnRewrite.isEnabled = text.isNotBlank() && !work.busy
        // The answers are only drawn again when they go away. Doing it for every letter made typing on this page slow.
        if (text.isEmpty()) {
            work.value = null
            showWork()
        }
        val warning = ToneGuard.check(text)
        val noteTone: View = view.findViewById(R.id.noteTone)
        noteTone.showNote(if (warning == null) null else warning.reason + ".", good = false, action = "Soften") { soften() }
    }

    private fun speak() {
        val voice = voice ?: return
        if (!voice.allowed) askMic()
        else if (voice.listening) voice.stop()
        else voice.start("en-US") { said -> setText((text.trim() + " " + said).trim()) }
    }

    private fun showVoice() {
        val tvVoice: TextView = view.findViewById(R.id.tvVoice)
        val on = voice != null && voice.listening
        btnMic.setImageResource(if (on) R.drawable.ic_square else R.drawable.ic_mic)
        btnMic.imageTintList = ContextCompat.getColorStateList(view.context, if (on) R.color.danger else R.color.teal)
        btnMic.contentDescription = if (on) "Stop" else "Speak"
        tvVoice.showOrHide(voice?.error ?: if (on) voice?.heard else null)
    }

    /** "Writing to" is only there when the user has saved people. */
    fun showPeople() {
        val people = graph.store.contacts
        val boxPeople: View = view.findViewById(R.id.boxPeople)
        val cgPeople: ChipGroup = view.findViewById(R.id.cgPeople)
        boxPeople.showIf(people.isNotEmpty())
        val names = listOf("Anyone") + people.map { "${it.relation.emoji} ${it.name}" }
        cgPeople.showChoices(names, people.indexOf(person) + 1) {
            person = if (it == 0) null else people[it - 1]
            tone = Tone.Auto
            showTones()
        }
        showTones()
    }

    private fun showTones() {
        val cgTone: ChipGroup = view.findViewById(R.id.cgTone)
        val auto = person?.let { "Auto: ${it.tone.label}" } ?: "Auto"
        cgTone.showChoices(Tone.entries.map { if (it == Tone.Auto) auto else it.label }, tone.ordinal) { tone = Tone.entries[it] }
    }

    /** Opens the row of languages. The same button closes it again. */
    private fun askLanguage(title: String, languages: List<Lang>, onPick: (Lang) -> Unit) {
        val close = boxLanguages.visibility == View.VISIBLE && tvLanguages.text == title
        boxLanguages.showIf(!close)
        tvLanguages.text = title
        cgLanguages.showChoices(languages.map { it.native }, -1) { if (text.isNotBlank()) onPick(languages[it]) }
    }

    // The buttons. Each one asks the AI and turns the answer into an Outcome.

    private val ctx get() = WritingContext(app, person, tone)

    private fun go(action: String, ask: (String, (String) -> Unit, (Outcome) -> Unit) -> Unit) {
        val input = text
        if (input.isBlank()) return
        boxLanguages.showIf(false)
        work.start(input) { onFail, onDone ->
            ask(input, onFail) { outcome ->
                graph.store.record(action, input, outcome.answers.first().text, "Lafz")
                onDone(outcome)
            }
        }
    }

    private fun three(versions: Versions) = Outcome(null, listOf(Answer(versions.short, "Short"), Answer(versions.medium, "Medium"), Answer(versions.detailed, "Detailed")))

    private fun rewrite() = go("Rewrite") { input, onFail, onDone -> graph.ai.versions(input, ctx, onFail) { onDone(three(it)) } }

    private fun writeFromIdea(language: Lang) = go("Write for me") { input, onFail, onDone -> graph.ai.compose(input, ctx, language, onFail) { onDone(three(it)) } }

    private fun fix() = go("Fix") { input, onFail, onDone ->
        graph.ai.correct(input, onFail) { onDone(Outcome(if (it.mistakes.isEmpty()) "No mistakes found." else null, listOf(Answer(it.text, "Corrected")), it.mistakes)) }
    }

    private fun soften() = go("Soften") { input, onFail, onDone ->
        graph.ai.soften(input, ctx, onFail) { onDone(Outcome(if (it.rude) it.reason else "This already sounds fine. ${it.reason}", listOf(Answer(it.softer, "Kinder version")))) }
    }

    private fun tidy() = go("Roman Urdu") { input, onFail, onDone -> graph.ai.fixMixed(input, onFail) { onDone(Outcome(null, listOf(Answer(it, "Cleaned up")))) } }

    private fun explain() = go("Explain") { input, onFail, onDone -> graph.ai.explain(input, onFail) { onDone(Outcome(null, listOf(Answer(it, "In simple words")))) } }

    private fun convert(language: Lang) = go("Convert") { input, onFail, onDone -> graph.ai.convert(input, language, onFail) { onDone(Outcome(null, listOf(Answer(it, language.label)))) } }

    private fun showWork() {
        if (field == null) return // The page is still being set up.
        val noteError: View = view.findViewById(R.id.noteError)
        val noteResult: View = view.findViewById(R.id.noteResult)
        val rvAnswers: RecyclerView = view.findViewById(R.id.rvAnswers)
        val tvMistakes: TextView = view.findViewById(R.id.tvMistakes)
        val rvMistakes: RecyclerView = view.findViewById(R.id.rvMistakes)
        val outcome = work.value

        btnRewrite.isEnabled = text.isNotBlank() && !work.busy
        btnRewrite.text = if (work.busy) "Writing…" else "Rewrite in three versions"
        noteError.showNote(work.error, good = false)
        noteResult.showNote(outcome?.note)
        rvAnswers.showIf(outcome != null)
        val mistakes = outcome?.mistakes ?: emptyList()
        tvMistakes.showIf(mistakes.isNotEmpty())
        rvMistakes.showIf(mistakes.isNotEmpty())
        rvAnswers.adapter = AnswerAdapter(outcome?.answers ?: emptyList(), listen, onUse = onUse)
        rvMistakes.adapter = MistakeAdapter(mistakes)
    }
}

/** What was wrong, what is right, and why. */
class MistakeAdapter(private val items: List<Mistake>) : RecyclerView.Adapter<MistakeAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvWrong: TextView = view.findViewById(R.id.tvWrong)
        val tvRight: TextView = view.findViewById(R.id.tvRight)
        val tvWhy: TextView = view.findViewById(R.id.tvWhy)
        val vLine: View = view.findViewById(R.id.vLine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_mistake, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val mistake = items[position]
        holder.tvWrong.showSmart(mistake.wrong)
        holder.tvWrong.paintFlags = holder.tvWrong.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        holder.tvRight.showSmart(mistake.right)
        holder.tvWhy.text = mistake.why
        holder.vLine.showIf(position < items.size - 1)
    }

    override fun getItemCount() = items.size
}
