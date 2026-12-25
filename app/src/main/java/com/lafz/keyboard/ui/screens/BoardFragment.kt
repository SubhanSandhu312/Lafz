package com.lafz.keyboard.ui.screens

import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.lafz.keyboard.R
import com.lafz.keyboard.data.Trial
import com.lafz.keyboard.engine.Proposal
import com.lafz.keyboard.engine.SlipLearner
import com.lafz.keyboard.ime.Act
import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.Key
import com.lafz.keyboard.ime.KeyArrangerView
import com.lafz.keyboard.ime.KeyLook
import com.lafz.keyboard.ime.KeyboardSize
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.OldKeyboard
import com.lafz.keyboard.ime.Preset
import com.lafz.keyboard.ime.rowHeight
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Toggle
import com.lafz.keyboard.ui.ToggleAdapter
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.plainSpace
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showOrHide
import com.lafz.keyboard.ui.theme.BackdropView
import com.lafz.keyboard.ui.theme.skin
import kotlin.math.roundToInt

/**
 * The user's own keyboard: drag keys to other places, change their width and the whole shape, and go back to any earlier version.
 * All changes happen in [draft]. Only "Save" makes it the real keyboard.
 */
class BoardFragment : PageFragment(R.layout.fragment_board, "My keyboard") {
    /** What the page looked like before a change, for the undo button. */
    private class Step(val board: Board, val numbers: Boolean)

    private var draft = Board()
    private var saved = Board()
    private var numbers = false
    private val steps = ArrayList<Step>()
    private var chosen: String? = null

    private val changed get() = draft != saved || numbers != graph.settings.now.numberRow

    private val copying by lazy { Working<OldKeyboard>(graph) { showCopying() } }
    private val pick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) measure(uri) }

    private val learnToggle = ToggleAdapter(emptyList())
    private val slides = SlideAdapter(slideList()) { slide, value -> change(slide.write(draft, value)) }

    /** Asks before unsaved changes are lost. */
    private val askFirst = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = askToSave()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        draft = graph.settings.now.board
        saved = draft
        numbers = graph.settings.now.numberRow
        graph.boards.look()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, askFirst)

        val btnUndo: ImageButton = view.findViewById(R.id.btnUndo)
        val btnSaveTop: TextView = view.findViewById(R.id.btnSaveTop)
        val btnSave: Button = view.findViewById(R.id.btnSave)
        val btnNormal: Button = view.findViewById(R.id.btnNormal)
        btnUndo.setOnClickListener { undo() }
        btnSaveTop.setOnClickListener { save() }
        btnSave.setOnClickListener { save() }
        btnNormal.setOnClickListener {
            chosen = null
            change(Board())
        }

        val arranger: KeyArrangerView = view.findViewById(R.id.arranger)
        arranger.onChoose = { key ->
            chosen = if (chosen == key) null else key
            showDraft()
        }
        arranger.onSwap = { from, to ->
            chosen = from
            change(draft.swap(from, to))
        }
        val btnKeyReset: ImageButton = view.findViewById(R.id.btnKeyReset)
        val btnNarrower: ImageButton = view.findViewById(R.id.btnNarrower)
        val btnWider: ImageButton = view.findViewById(R.id.btnWider)
        btnKeyReset.setOnClickListener { chosen?.let { change(draft.reset(it)) } }
        btnNarrower.setOnClickListener { chosen?.let { change(draft.widen(it, -0.1f)) } }
        btnWider.setOnClickListener { chosen?.let { change(draft.widen(it, 0.1f)) } }

        val rvLearn: RecyclerView = view.findViewById(R.id.rvLearn)
        val rvPresets: RecyclerView = view.findViewById(R.id.rvPresets)
        val rvSlides: RecyclerView = view.findViewById(R.id.rvSlides)
        rvLearn.adapter = learnToggle
        rvPresets.adapter = ButtonAdapter(Preset.entries.map { it.label }) { change(Preset.entries[it].change(draft)) }
        rvSlides.adapter = slides

        showKnown(view)
        showCopying()
        watch(graph.settings.listeners) { follow() }
        watch(graph.boards.listeners) {
            showLearned()
            showVersions()
        }
    }

    // Changing and saving

    private fun change(board: Board, row: Boolean = numbers) {
        if (board == draft && row == numbers) return
        steps.add(Step(draft, numbers))
        if (steps.size > 40) steps.removeAt(0)
        draft = board
        numbers = row
        showDraft()
    }

    private fun undo() {
        val last = steps.removeLastOrNull() ?: return
        draft = last.board
        numbers = last.numbers
        showDraft()
    }

    private fun save() {
        saved = draft
        val row = numbers
        graph.settings.update { it.copy(numberRow = row) }
        graph.boards.use(draft)
        graph.boards.save(if (draft == Board()) "Back to normal" else "Arranged by you")
        steps.clear()
        showDraft()
    }

    private fun askToSave() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Save your keyboard?")
            .setMessage("You changed something. Save it to type on it from now on.")
            .setPositiveButton("Save") { _, _ ->
                save()
                leave()
            }
            .setNegativeButton("Discard") { _, _ -> leave() }
            .show()
    }

    private fun leave() {
        askFirst.isEnabled = false
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }

    /** A trial that starts or ends on this page changes the real keyboard, and the drawing follows. */
    private fun follow() {
        val real = graph.settings.now.board
        if (saved != real) {
            saved = real
            draft = real
        }
        showDraft()
        showLearned()
        showVersions()
    }

    // Drawing the page

    private fun showDraft() {
        val view = view ?: return
        val prefs = graph.settings.now
        val skin = skin(prefs.theme)
        val rows = draft.arrange(plainSpace(Layout.English.keys(numbers, "")))

        val backdrop: BackdropView = view.findViewById(R.id.backdrop)
        val arranger: KeyArrangerView = view.findViewById(R.id.arranger)
        backdrop.skin = skin
        arranger.setPadding(draft.left.dp, 0, draft.right.dp, 0)
        arranger.show(rows, (rowHeight(prefs) * draft.scale).roundToInt().dp, KeyLook(skin, draft, upper = true))
        arranger.chosen = chosen

        val btnUndo: ImageButton = view.findViewById(R.id.btnUndo)
        val btnSaveTop: TextView = view.findViewById(R.id.btnSaveTop)
        val btnSave: Button = view.findViewById(R.id.btnSave)
        val btnNormal: Button = view.findViewById(R.id.btnNormal)
        btnUndo.showIf(steps.isNotEmpty())
        btnSaveTop.showIf(changed)
        btnSave.showIf(changed)
        btnNormal.showIf(draft != Board())
        askFirst.isEnabled = changed

        showKey(view, rows.flatten().find { it.id == chosen })
        slides.show(draft)
    }

    /** The card for the chosen key, or the hint when no key is chosen. */
    private fun showKey(view: View, key: Key?) {
        val boxHint: View = view.findViewById(R.id.boxHint)
        val boxKey: View = view.findViewById(R.id.boxKey)
        boxHint.showIf(key == null)
        boxKey.showIf(key != null)
        if (key == null) return
        val tvKeyName: TextView = view.findViewById(R.id.tvKeyName)
        val tvKeyWidth: TextView = view.findViewById(R.id.tvKeyWidth)
        val btnKeyReset: ImageButton = view.findViewById(R.id.btnKeyReset)
        tvKeyName.text = when (key.act) {
            null -> "“${key.text.uppercase()}”"
            Act.Space -> "Space bar"
            Act.Symbols, Act.Letters, Act.MoreSymbols -> "Numbers key"
            Act.Language -> "Language key"
            else -> "${key.act.name} key"
        }
        tvKeyWidth.text = "Width ${(key.grow * 100).roundToInt()}%"
        btnKeyReset.showIf(draft.changed(key.id))
    }

    private fun slideList() = listOf(
        Slide("Key height", KeyboardSize.SCALES.start, KeyboardSize.SCALES.endInclusive, { it.scale }, { "${(it.scale * 100).roundToInt()}%" }) { board, value ->
            board.copy(scale = (value * 20).roundToInt() / 20f)
        },
        Slide("Letter size", Board.LETTERS.start, Board.LETTERS.endInclusive, { it.letters }, { "${(it.letters * 100).roundToInt()}%" }) { board, value ->
            board.copy(letters = (value * 20).roundToInt() / 20f)
        },
        Slide("Space between keys", Board.GAPS.start, Board.GAPS.endInclusive, { it.gap }, { if (it.gap <= 1f) "Tight" else if (it.gap < 3.5f) "Normal" else "Wide" }) { board, value ->
            board.copy(gap = (value * 2).roundToInt() / 2f)
        },
        Slide("Round corners", Board.ROUNDS.first.toFloat(), Board.ROUNDS.last.toFloat(), { it.round.toFloat() }, { if (it.round == 0) "Square" else "${it.round}" }) { board, value ->
            board.copy(round = value.roundToInt())
        },
        Slide("Space on the left", 0f, 110f, { it.left.toFloat() }, { "${it.left}" }) { board, value -> board.copy(left = value.roundToInt() / 2 * 2) },
        Slide("Space on the right", 0f, 110f, { it.right.toFloat() }, { "${it.right}" }) { board, value -> board.copy(right = value.roundToInt() / 2 * 2) },
    )

    private fun showVersions() {
        val view = view ?: return
        val tvVersions: TextView = view.findViewById(R.id.tvVersions)
        val tvNoVersions: TextView = view.findViewById(R.id.tvNoVersions)
        val rvVersions: RecyclerView = view.findViewById(R.id.rvVersions)
        val versions = graph.boards.state.versions
        tvVersions.text = if (graph.account.available) "Your keyboard and its versions are saved with your account, so they come back on any phone you log in to." else "Every version you save is kept here."
        tvNoVersions.showIf(versions.isEmpty())
        rvVersions.showIf(versions.isNotEmpty())
        rvVersions.adapter = VersionAdapter(versions, graph.settings.now.board, { version ->
            graph.boards.restore(version)
            steps.clear()
            showDraft()
        }, { graph.boards.remove(it) })
    }

    // Learning from slips: collecting, offering a change, or trying one

    private fun showLearned() {
        val view = view ?: return
        val learns = graph.settings.now.learnTyping
        learnToggle.show(listOf(Toggle("Notice my typing slips", "When you go back and fix a letter, Lafz counts which key you hit instead. Only counts are kept, never words", learns) { on ->
            graph.settings.update { it.copy(learnTyping = on) }
            graph.boards.look()
        }))
        val trial = graph.boards.state.trial
        val offer = graph.boards.state.offer
        val boxLearn: View = view.findViewById(R.id.boxLearn)
        boxLearn.showIf(learns || trial != null)
        if (trial != null) showTrial(view, trial)
        else if (offer != null) showOffer(view, offer)
        else showProgress(view)
    }

    private fun showTrial(view: View, trial: Trial) {
        val (letters, rate) = graph.boards.trialSoFar()
        val text = if (letters < 100) "Type a bit more to compare. $letters letters so far."
        else "Slips in 100 letters: ${tenth(trial.rate)} before, ${tenth(rate)} now, after $letters letters."
        fillLearn(view, "On trial since ${DateUtils.getRelativeTimeSpanString(trial.since)}", trial.reasons, text, "Go back", "Keep it")
        val btnLearnNo: Button = view.findViewById(R.id.btnLearnNo)
        val btnLearnYes: Button = view.findViewById(R.id.btnLearnYes)
        btnLearnNo.setOnClickListener { graph.boards.endTrial() }
        btnLearnYes.setOnClickListener { graph.boards.keepTrial() }
    }

    private fun showOffer(view: View, offer: Proposal) {
        val text = "The keys look the same. Only the invisible border between them moves a little."
        fillLearn(view, "I found a small change that should help", offer.reasons, text, "No thanks", "Try it")
        val btnLearnNo: Button = view.findViewById(R.id.btnLearnNo)
        val btnLearnYes: Button = view.findViewById(R.id.btnLearnYes)
        btnLearnNo.setOnClickListener { graph.boards.declineOffer() }
        btnLearnYes.setOnClickListener { graph.boards.tryOffer() }
    }

    private fun showProgress(view: View) {
        val learner = graph.boards.learner
        val done = learner.letters >= SlipLearner.ENOUGH_LETTERS
        val slips = if (learner.slips == 1) "1 slip" else "${learner.slips} slips"
        val text = if (done) "$slips in ${learner.letters} letters. No change needed right now."
        else "Getting to know your fingers: ${learner.letters} of ${SlipLearner.ENOUGH_LETTERS} letters."
        fillLearn(view, null, emptyList(), text, null, null)
        val progressLearn: LinearProgressIndicator = view.findViewById(R.id.progressLearn)
        progressLearn.progress = (100 * learner.letters / SlipLearner.ENOUGH_LETTERS).coerceAtMost(100)
    }

    /** With a title it is a question with two buttons, without one it is the progress bar. */
    private fun fillLearn(view: View, title: String?, reasons: List<String>, text: String, no: String?, yes: String?) {
        val tvLearnTitle: TextView = view.findViewById(R.id.tvLearnTitle)
        val tvReasons: TextView = view.findViewById(R.id.tvReasons)
        val tvLearnText: TextView = view.findViewById(R.id.tvLearnText)
        val progressLearn: View = view.findViewById(R.id.progressLearn)
        val boxLearnButtons: View = view.findViewById(R.id.boxLearnButtons)
        val btnLearnNo: Button = view.findViewById(R.id.btnLearnNo)
        val btnLearnYes: Button = view.findViewById(R.id.btnLearnYes)
        val lines = ArrayList<String>()
        for (reason in reasons.take(4)) lines.add("• " + reason.replaceFirstChar { it.uppercase() } + ".")
        if (reasons.size > 4) lines.add("and ${reasons.size - 4} more")
        tvLearnTitle.showOrHide(title)
        tvReasons.showOrHide(lines.joinToString("\n"))
        tvLearnText.text = text
        progressLearn.showIf(title == null)
        boxLearnButtons.showIf(title != null)
        btnLearnNo.text = no
        btnLearnYes.text = yes
    }

    // Copying the keyboard used before

    private fun showKnown(view: View) {
        val tvKnown: TextView = view.findViewById(R.id.tvKnown)
        val rvKnown: RecyclerView = view.findViewById(R.id.rvKnown)
        val btnScreenshot: Button = view.findViewById(R.id.btnScreenshot)
        val manager = requireContext().getSystemService(InputMethodManager::class.java)
        val packages = manager.enabledInputMethodList.map { it.packageName }
        // The keyboards on this phone come first.
        val here = OldKeyboard.Known.entries.filter { known -> known.packages.any { it in packages } }
        val all = (here + OldKeyboard.Known.entries).distinct()
        val also = if (here.isEmpty()) "" else "You also have ${here.joinToString(" and ") { it.label }} on this phone. "
        tvKnown.text = also + "Start with the shape your fingers already know."
        rvKnown.adapter = ButtonAdapter(all.map { "Like ${it.label}" }) { use(all[it].shape) }
        btnScreenshot.setOnClickListener {
            if (!copying.busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    private fun use(old: OldKeyboard) {
        chosen = null
        change(old.board(), old.numberRow)
    }

    private fun measure(uri: android.net.Uri) = copying.start("") { onFail, onDone ->
        // Only the lower half is read: the messages above the keyboard are nobody's business.
        loadImage(requireContext(), uri, 0.5f) { bitmap, image ->
            if (bitmap == null || image == null) onFail("This picture could not be opened.")
            else graph.ai.findKeys(image, bitmap.height / bitmap.width.toFloat(), onFail) { spots, round ->
                val old = OldKeyboard.measure(spots, resources.configuration.screenWidthDp, round)
                if (old == null) onFail("I could not find a whole keyboard. Use a full screenshot with all letters showing.")
                else {
                    onDone(old)
                    use(old)
                }
            }
        }
    }

    private fun showCopying() {
        val view = view ?: return
        val btnScreenshot: Button = view.findViewById(R.id.btnScreenshot)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val tvScreenshot: TextView = view.findViewById(R.id.tvScreenshot)
        btnScreenshot.text = if (copying.busy) "Measuring the keys…" else "Copy it from a screenshot"
        if (copying.value != null) boxNote.showNote("Copied. Look at the keys above, then save.") else boxNote.showNote(copying.error, good = false)
        tvScreenshot.showIf(copying.value == null)
    }

    override fun onDestroyView() {
        copying.cancel()
        super.onDestroyView()
    }
}
