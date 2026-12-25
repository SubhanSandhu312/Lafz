package com.lafz.keyboard.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.AiImage
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Worker
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.AnswerAdapter
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Working
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showNote
import com.lafz.keyboard.ui.showTile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Opens a picture and makes it small, so it is quick to send on mobile data.
 * [lower] keeps only that share of the picture, from the bottom, so nothing else is sent.
 * [onDone] gets null when the picture could not be opened.
 */
fun loadImage(context: Context, uri: Uri, lower: Float = 1f, onDone: (Bitmap?, AiImage?) -> Unit) = Worker.run {
    val bitmap = openSmall(context, uri, lower)
    if (bitmap == null) {
        Worker.onMain { onDone(null, null) }
    } else {
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, bytes)
        val image = AiImage("image/jpeg", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP))
        Worker.onMain { onDone(bitmap, image) }
    }
}

private fun openSmall(context: Context, uri: Uri, lower: Float): Bitmap? {
    try {
        // The first look reads only the size, the second one reads every second, fourth or eighth pixel.
        val options = BitmapFactory.Options()
        options.inJustDecodeBounds = true
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        options.inJustDecodeBounds = false
        options.inSampleSize = Integer.highestOneBit(maxOf(1, maxOf(options.outWidth, options.outHeight) / 1400))
        val whole = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val height = (whole.height * lower).toInt()
        return if (height == whole.height) whole else Bitmap.createBitmap(whole, 0, whole.height - height, whole.width, height)
    } catch (e: IOException) {
        return null
    } catch (e: SecurityException) {
        return null // The other app did not let Lafz read its picture.
    }
}

/** Turns a screenshot or photo into text, and helps with the next step. */
class ScanFragment : PageFragment(R.layout.fragment_scan, "Screenshot to text") {
    private val read by lazy { Working<String>(graph) { show() } }
    private val next by lazy { Working<List<String>>(graph) { show() } }
    private var picture: Bitmap? = null
    private val photo by lazy { File(requireContext().cacheDir, "gifs/scan.jpg") }

    private val pick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) use(uri) }
    private val shoot = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) use(Uri.fromFile(photo)) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val imgBlank: ImageView = view.findViewById(R.id.imgBlank)
        val tvBlank: TextView = view.findViewById(R.id.tvBlank)
        val imgPicture: ImageView = view.findViewById(R.id.imgPicture)
        val btnChoose: Button = view.findViewById(R.id.btnChoose)
        val btnCamera: Button = view.findViewById(R.id.btnCamera)
        val btnReply: Button = view.findViewById(R.id.btnReply)
        val btnSummarise: Button = view.findViewById(R.id.btnSummarise)
        val btnExplain: Button = view.findViewById(R.id.btnExplain)
        imgBlank.showTile(R.drawable.ic_scan_text, 0)
        tvBlank.text = "Pick a screenshot or take a photo of a notice, a page or a chat. Lafz copies the words out."
        imgPicture.clipToOutline = true // Cuts the picture to the round corners of its background.

        btnChoose.setOnClickListener { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        btnCamera.setOnClickListener {
            photo.parentFile?.mkdirs()
            shoot.launch(FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.files", photo))
        }
        btnReply.setOnClickListener {
            val text = read.value ?: ""
            next.start(text) { onFail, onDone -> graph.ai.replies(text, WritingContext(), onFail, onDone) }
        }
        btnSummarise.setOnClickListener {
            val text = read.value ?: ""
            next.start(text) { onFail, onDone -> graph.ai.summarise(text, onFail) { onDone(listOf(it)) } }
        }
        btnExplain.setOnClickListener {
            val text = read.value ?: ""
            next.start(text) { onFail, onDone -> graph.ai.explain(text, onFail) { onDone(listOf(it)) } }
        }
        show()
    }

    private fun use(uri: Uri) {
        next.value = null
        loadImage(requireContext(), uri) { bitmap, image ->
            if (image == null) {
                read.error = "That picture could not be opened."
                show()
            } else {
                picture = bitmap
                read.start("") { onFail, onDone -> graph.ai.readImage(image, onFail, onDone) }
            }
        }
    }

    private fun show() {
        val view = view ?: return
        val boxBlank: View = view.findViewById(R.id.boxBlank)
        val imgPicture: ImageView = view.findViewById(R.id.imgPicture)
        val tvReading: TextView = view.findViewById(R.id.tvReading)
        val noteRead: View = view.findViewById(R.id.noteRead)
        val rvText: RecyclerView = view.findViewById(R.id.rvText)
        val boxNext: View = view.findViewById(R.id.boxNext)
        val tvWriting: TextView = view.findViewById(R.id.tvWriting)
        val noteNext: View = view.findViewById(R.id.noteNext)
        val rvAnswers: RecyclerView = view.findViewById(R.id.rvAnswers)

        val text = read.value ?: ""
        boxBlank.showIf(picture == null)
        imgPicture.showIf(picture != null)
        imgPicture.setImageBitmap(picture)
        tvReading.showIf(read.busy)
        if (read.value != null && text.isBlank()) noteRead.showNote("No readable text in this picture.")
        else noteRead.showNote(read.error, good = false)
        rvText.showIf(text.isNotBlank())
        rvText.adapter = AnswerAdapter(listOf(Answer(text, "Text in the picture")), main.speaker::say)
        boxNext.showIf(text.isNotBlank())
        tvWriting.showIf(next.busy)
        noteNext.showNote(next.error, good = false)
        val answers = next.value ?: emptyList()
        rvAnswers.showIf(answers.isNotEmpty())
        rvAnswers.adapter = AnswerAdapter(answers.map { Answer(it) }, main.speaker::say)
    }

    override fun onDestroyView() {
        read.cancel()
        next.cancel()
        super.onDestroyView()
    }
}
