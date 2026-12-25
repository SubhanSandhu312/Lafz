package com.lafz.keyboard.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.BigField
import com.lafz.keyboard.ui.CodeAdapter
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.hues
import com.lafz.keyboard.ui.isArabicScript
import com.lafz.keyboard.ui.showChoices
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.theme.Navy
import java.io.File

/** The page of one ready-made tool, such as "Shayari". What it shows comes from the list in ai/Tools.kt. */
class ToolFragment : PageFragment(R.layout.fragment_tool) {
    private val tool by lazy { Tools.find(requireArguments().getString("tool")!!) }

    /** The chosen answer to each question of the tool. */
    private val chosen by lazy { tool.choices.map { it.options.first() }.toMutableList() }
    private val work by lazy { Working<List<String>>(graph) { showWork() } }
    private lateinit var field: BigField

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val tvPageTitle: TextView = view.findViewById(R.id.tvPageTitle)
        val tvLead: TextView = view.findViewById(R.id.tvLead)
        val btnWrite: MaterialButton = view.findViewById(R.id.btnWrite)
        tvPageTitle.text = tool.title
        tvLead.text = tool.about + "."
        showQuestions(view.findViewById(R.id.boxChoices))

        field = BigField(view, tool.hint, tool.sample) { text ->
            btnWrite.isEnabled = !work.busy && (tool.inputOptional || text.isNotBlank())
            if (text.isEmpty()) {
                work.value = null
                showWork()
            }
        }
        if (tool.inputOptional) field.etText.minimumHeight = 60.dp
        if (tool.inputOptional) field.etText.minHeight = 60.dp
        if (tool.id == "codefix" || tool.id == "codeexplain") {
            field.etText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            field.etText.typeface = Typeface.MONOSPACE
            field.etText.textSize = 14f
        }

        btnWrite.setIconResource(toolIcon(tool.id))
        btnWrite.setOnClickListener {
            val input = field.text
            work.start(input) { onFail, onDone ->
                graph.ai.tool(tool, input, chosen.toList(), onFail) { texts ->
                    graph.store.record(tool.title, input, texts.first(), "Lafz")
                    onDone(texts)
                }
            }
        }
        showWork()
    }

    private fun showQuestions(box: LinearLayout) {
        box.showIf(tool.choices.isNotEmpty())
        for ((i, choice) in tool.choices.withIndex()) {
            val part = layoutInflater.inflate(R.layout.item_choice, box, false)
            val tvChoice: TextView = part.findViewById(R.id.tvChoice)
            val cgChoice: ChipGroup = part.findViewById(R.id.cgChoice)
            tvChoice.text = choice.label
            cgChoice.showChoices(choice.options, choice.options.indexOf(chosen[i]), hues[tool.area.hue]) { chosen[i] = choice.options[it] }
            box.addView(part)
        }
    }

    private fun showWork() {
        val view = view ?: return
        val btnWrite: MaterialButton = view.findViewById(R.id.btnWrite)
        val boxNote: View = view.findViewById(R.id.boxNote)
        val rvAnswers: RecyclerView = view.findViewById(R.id.rvAnswers)
        val tvPoetry: TextView = view.findViewById(R.id.tvPoetry)
        val texts = work.value

        btnWrite.isEnabled = !work.busy && (tool.inputOptional || field.text.isNotBlank())
        btnWrite.text = when {
            work.busy -> if (tool.id == "codefix") "Checking…" else "Writing…"
            texts != null -> "Try again"
            tool.id == "codefix" -> "Fix it"
            tool.id == "codeexplain" -> "Explain it"
            else -> "Write it"
        }
        boxNote.showNote(work.error, good = false)
        tvPoetry.showIf(tool.id == "shayari" && texts != null)
        rvAnswers.showIf(texts != null)
        if (texts == null) return

        val answers = texts.mapIndexed { i, text -> Answer(text, if (tool.results > 1) "Option ${i + 1}" else null) }
        val onPicture: ((String) -> Unit)? = if (tool.id == "shayari") { text -> shareCard(requireContext(), text) } else null
        rvAnswers.adapter =
            if (tool.id == "codefix" || tool.id == "codewrite") ConcatAdapter(CodeAdapter(texts.take(1)), AnswerAdapter(answers.drop(1).map { it.copy(label = null) }, main.speaker::say))
            else AnswerAdapter(answers, main.speaker::say, onPicture)
    }

    override fun onDestroyView() {
        work.cancel()
        super.onDestroyView()
    }

    companion object {
        fun of(id: String): ToolFragment {
            val fragment = ToolFragment()
            fragment.arguments = Bundle().apply { putString("tool", id) }
            return fragment
        }
    }
}

/** Draws a couplet on the navy cover as a square picture and opens the share sheet. */
private fun shareCard(context: Context, text: String) {
    val size = 1080
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(Navy)
    paint.color = 0x5914A89D
    canvas.drawCircle(1000f, 60f, 360f, paint)
    paint.color = 0x736C5CE7
    canvas.drawCircle(930f, 420f, 170f, paint)
    paint.color = 0x40FF6B6B
    canvas.drawCircle(30f, 960f, 260f, paint)
    paint.color = 0x4DF4B942
    canvas.drawCircle(560f, 150f, 48f, paint)

    val urdu = isArabicScript(text)
    paint.color = Color.WHITE
    paint.typeface = ResourcesCompat.getFont(context, if (urdu) R.font.nastaliq else R.font.bricolage)
    paint.textSize = if (urdu) 60f else 56f
    // A StaticLayout breaks a text into lines that fit.
    val lines = StaticLayout.Builder.obtain(text, 0, text.length, paint, size - 200)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, if (urdu) 1.1f else 1.35f)
        .build()
    canvas.save()
    canvas.translate(100f, (size - lines.height) / 2f)
    lines.draw(canvas)
    canvas.restore()

    paint.typeface = ResourcesCompat.getFont(context, R.font.figtree)
    paint.textSize = 30f
    paint.color = 0xFFB9C9DC.toInt()
    canvas.drawText("Written with Lafz", 100f, size - 80f, paint)

    val file = File(context.cacheDir, "gifs/card.png")
    file.parentFile?.mkdirs()
    val stream = file.outputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
    stream.close()

    val intent = Intent(Intent.ACTION_SEND)
    intent.type = "image/png"
    intent.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.files", file))
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}
