package com.lafz.keyboard.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.AtSign
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.Braces
import com.composables.icons.lucide.Bug
import com.composables.icons.lucide.CodeXml
import com.composables.icons.lucide.Calculator
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Feather
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Laugh
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Linkedin
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.ListTree
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Quote
import com.composables.icons.lucide.ScanText
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Type
import com.lafz.keyboard.Graph
import com.lafz.keyboard.R
import com.lafz.keyboard.ai.AiImage
import com.lafz.keyboard.ai.Area
import com.lafz.keyboard.ai.ScamCheck
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.engine.Fancy
import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.ui.Answer
import com.lafz.keyboard.ui.Blank
import com.lafz.keyboard.ui.Field
import com.lafz.keyboard.ui.CodeAnswer
import com.lafz.keyboard.ui.Group
import com.lafz.keyboard.ui.IconBtn
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.Picks
import com.lafz.keyboard.ui.RowItem
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.Tile
import com.lafz.keyboard.ui.copy
import com.lafz.keyboard.ui.rememberWorking
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

fun toolIcon(id: String): ImageVector = when (id) {
    "explain" -> Lucide.BookOpen; "simplify" -> Lucide.Feather; "assignment" -> Lucide.ListTree; "math" -> Lucide.Calculator
    "cv" -> Lucide.BriefcaseBusiness; "linkedin" -> Lucide.Linkedin; "subject" -> Lucide.Mail; "meeting" -> Lucide.ListChecks
    "shayari" -> Lucide.Quote; "occasion" -> Lucide.Gift; "translate" -> Lucide.Languages
    "caption" -> Lucide.Hash; "bio" -> Lucide.AtSign; "emoji" -> Lucide.Laugh
    "codefix" -> Lucide.Bug; "codewrite" -> Lucide.CodeXml; "codeexplain" -> Lucide.Braces
    else -> Lucide.PenLine
}

private class Entry(val icon: ImageVector, val title: String, val about: String, val route: String)

@Composable
fun ToolsScreen(nav: Nav) {
    val extra = mapOf(
        Area.Writing to listOf(
            Entry(Lucide.PenLine, "Writing studio", "Rewrite, fix, soften and convert", "studio"),
            Entry(Lucide.ScanText, "Screenshot to text", "Read a photo, then reply to it", "scan"),
            Entry(Lucide.ShieldAlert, "Scam check", "Inspect a link or message", "scam"),
        ),
        Area.Students to listOf(Entry(Lucide.Coins, "Unit and currency converter", "Works without internet", "convert")),
        Area.Social to listOf(Entry(Lucide.Type, "Fancy fonts", "Fifteen styles for your bio", "fonts")),
    )
    Column(Modifier.fillMaxSize().background(ink.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(26.dp)) {
        Column(Modifier.padding(top = 22.dp), Arrangement.spacedBy(6.dp)) {
            Text("Tools", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Lead("These also work right where you type. Tap AI on your keyboard, pick a tool, type in the chat and press Go.")
        }
        Area.entries.forEach { area ->
            val hue = ink.hues[area.hue]
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(area.label, Modifier.semantics { heading() }, color = hue, style = MaterialTheme.typography.titleLarge)
                Group {
                    val entries = extra[area].orEmpty().filter { area == Area.Writing } +
                        Tools.all.filter { it.area == area }.map { Entry(toolIcon(it.id), it.title, it.about, "tool/${it.id}") } +
                        extra[area].orEmpty().filter { area != Area.Writing }
                    entries.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = ink.line)
                        RowItem(e.icon, e.title, e.about, hue) { nav.open(e.route) }
                    }
                }
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
fun ToolScreen(id: String, graph: Graph, nav: Nav, speak: (String) -> Unit) {
    val tool = remember(id) { Tools.find(id) }
    val hue = ink.hues[tool.area.hue]
    val context = LocalContext.current
    var input by rememberSaveable(id) { mutableStateOf("") }
    val chosen = remember(id) { mutableStateListOf(*tool.choices.map { it.options.first() }.toTypedArray()) }
    val work = rememberWorking<List<String>>(graph)
    Page(tool.title, nav::back) {
        Lead(tool.about + ".")
        tool.choices.forEachIndexed { i, choice ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(choice.label, color = ink.soft, style = MaterialTheme.typography.labelMedium)
                Picks(choice.options, chosen[i], { it }, hue) { chosen[i] = it }
            }
        }
        Field(input, { input = it }, tool.hint, minHeight = if (tool.inputOptional) 60.dp else 120.dp, code = id == "codefix" || id == "codeexplain") {
            if (input.isEmpty()) TextAction("Try an example") { input = tool.sample } else TextAction("Clear") { input = ""; work.value = null }
        }
        MainButton(if (work.busy) (if (id == "codefix") "Checking…" else "Writing…") else if (work.value != null) "Try again" else if (id == "codefix") "Fix it" else if (id == "codeexplain") "Explain it" else "Write it", Modifier.fillMaxWidth(), toolIcon(id), enabled = !work.busy && (tool.inputOptional || input.isNotBlank())) {
            val picks = chosen.toList()
            work.start(input) { graph.ai.tool(tool, input, picks).also { graph.store.record(tool.title, input, it.first(), "Lafz") } }
        }
        work.error?.let { Note(it, ink.danger) }
        if (id == "codefix" || id == "codewrite") work.value?.let { made ->
            CodeAnswer(made.first())
            made.getOrNull(1)?.let { notes -> Group { SmartText(notes, Modifier.padding(18.dp)) } }
        } else work.value?.forEachIndexed { i, text ->
            Answer(text, if (tool.results > 1) "Option ${i + 1}" else null, speak, extra = if (id != "shayari") null else {
                { IconBtn(Lucide.Image, "Share as a picture", { shareCard(context, text) }, ink.soft) }
            })
        }
        if (id == "shayari" && work.value != null) Text("New couplets written by AI, not quotes from a poet.", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun TextAction(label: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = ink.teal, style = MaterialTheme.typography.labelLarge)
    }
}

/** Draws a couplet on the navy cover as a square picture and opens the share sheet. */
private fun shareCard(context: Context, text: String) {
    val size = 1080
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(0xFF0B2545.toInt())
    listOf(floatArrayOf(1000f, 60f, 360f) to 0x5914A89D, floatArrayOf(930f, 420f, 170f) to 0x736C5CE7, floatArrayOf(30f, 960f, 260f) to 0x40FF6B6B, floatArrayOf(560f, 150f, 48f) to 0x4DF4B942).forEach { (c, color) ->
        paint.color = color
        canvas.drawCircle(c[0], c[1], c[2], paint)
    }
    val urdu = com.lafz.keyboard.ui.theme.isArabicScript(text)
    paint.color = android.graphics.Color.WHITE
    paint.typeface = ResourcesCompat.getFont(context, if (urdu) R.font.nastaliq else R.font.bricolage)
    paint.textSize = if (urdu) 60f else 56f
    val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, size - 200)
        .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, if (urdu) 1.1f else 1.35f).build()
    canvas.save()
    canvas.translate(100f, (size - layout.height) / 2f)
    layout.draw(canvas)
    canvas.restore()
    paint.typeface = ResourcesCompat.getFont(context, R.font.figtree)
    paint.textSize = 30f
    paint.color = 0xFFB9C9DC.toInt()
    canvas.drawText("Written with Lafz", 100f, size - 80f, paint)
    val file = File(context.cacheDir, "gifs/card.png").apply { parentFile?.mkdirs() }
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null))
}

// region scan

/** Shrinks a picture before upload so it is quick on mobile data. */
/** [lower] keeps only that share of the picture, from the bottom, so nothing else is sent. */
suspend fun loadImage(context: Context, uri: Uri, lower: Float = 1f): Pair<Bitmap, AiImage>? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val sample = Integer.highestOneBit(maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 1400))
        val bitmap = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
            .let { b -> val h = (b.height * lower).toInt(); if (h == b.height) b else Bitmap.createBitmap(b, 0, b.height - h, b.width, h) }
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        bitmap to AiImage("image/jpeg", Base64.encodeToString(bytes, Base64.NO_WRAP))
    }.getOrNull()
}

@Composable
fun ScanScreen(graph: Graph, nav: Nav, speak: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    val read = rememberWorking<String>(graph)
    val next = rememberWorking<List<String>>(graph)
    val target = remember { File(context.cacheDir, "gifs/scan.jpg") }

    fun use(uri: Uri) {
        next.value = null
        scope.launch {
            val loaded = loadImage(context, uri)
            if (loaded == null) { read.error = "That picture could not be opened."; return@launch }
            picture = loaded.first
            read.start("") { graph.ai.readImage(loaded.second) }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::use) }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) use(Uri.fromFile(target)) }

    Page("Screenshot to text", nav::back) {
        val shown = picture
        if (shown == null) Blank(Lucide.ScanText, "Pick a screenshot or take a photo of a notice, a page or a chat. Lafz copies the words out.")
        else Image(shown.asImageBitmap(), "Your picture", Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            MainButton("Choose picture", Modifier.weight(1f), Lucide.Image) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            SoftButton("Camera", Modifier.height(54.dp), Lucide.Camera) {
                target.parentFile?.mkdirs()
                shoot.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", target))
            }
        }
        if (read.busy) Lead("Reading the picture…")
        read.error?.let { Note(it, ink.danger) }
        read.value?.let { text ->
            if (text.isBlank()) Note("No readable text in this picture.") else {
                Answer(text, "Text in the picture", speak)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    SoftButton("Reply", Modifier.weight(1f)) { next.start(text) { graph.ai.replies(text, com.lafz.keyboard.ai.WritingContext()) } }
                    SoftButton("Summarise", Modifier.weight(1f)) { next.start(text) { listOf(graph.ai.summarise(text)) } }
                    SoftButton("Explain", Modifier.weight(1f)) { next.start(text) { listOf(graph.ai.explain(text)) } }
                }
            }
        }
        if (next.busy) Lead("Writing…")
        next.error?.let { Note(it, ink.danger) }
        next.value?.forEach { Answer(it, null, speak) }
    }
}
// endregion

@Composable
fun ScamScreen(graph: Graph, nav: Nav, first: String = "") {
    var text by rememberSaveable { mutableStateOf(first) }
    val work = rememberWorking<ScamCheck>(graph)
    val report = remember(text) { ScamGuard.check(text) }
    Page("Scam check", nav::back) {
        Lead("Paste a message or link. The first check happens on your phone, before anything is sent.")
        Field(text, { text = it; work.value = null }, "Paste the suspicious message", minHeight = 120.dp) {
            if (text.isEmpty()) TextAction("Try an example") { text = "Congratulations! You won Rs 25000 from BISP. Send your OTP code now or visit http://bisp-gift.xyz to claim." } else TextAction("Clear") { text = ""; work.value = null }
        }
        if (text.isNotBlank()) {
            val (hue, icon, title) = when (report.level) {
                ScamGuard.Level.Danger -> Triple(ink.danger, Lucide.ShieldAlert, "Very likely a scam")
                ScamGuard.Level.Careful -> Triple(ink.hues[7], Lucide.ShieldAlert, "Be careful with this")
                ScamGuard.Level.Safe -> Triple(ink.hues[6], Lucide.ShieldCheck, "No warning signs found")
            }
            Group {
                Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
                    Tile(icon, hue)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(title, color = hue, style = MaterialTheme.typography.titleLarge)
                        if (report.reasons.isEmpty()) Text("That does not prove it is safe. Never share a code or PIN with anyone.", style = MaterialTheme.typography.bodyMedium)
                        report.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
            SoftButton(if (work.busy) "Looking closer…" else "Ask AI for a second opinion", Modifier.fillMaxWidth()) { work.start(text) { graph.ai.scam(text) } }
        }
        work.error?.let { Note(it, ink.danger) }
        work.value?.let { r ->
            val label = when (r.verdict) { "scam" -> "AI says: scam"; "safe" -> "AI says: looks safe"; else -> "AI says: suspicious" }
            Answer("${r.reason}\n${r.advice}".trim(), label)
        }
    }
}

@Composable
fun FontsScreen(nav: Nav) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("Lafz keyboard") }
    var copied by remember { mutableStateOf("") }
    Page("Fancy fonts", nav::back) {
        Field(text, { text = it }, "Type your name or bio", single = true)
        Group {
            Fancy.styles.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = ink.line)
                val styled = remember(text) { s.apply(text.ifBlank { "Lafz" }) }
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Copy") { copy(context, styled); copied = s.name }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = ink.soft, style = MaterialTheme.typography.labelMedium)
                        Text(styled, fontSize = 19.sp, lineHeight = 26.sp)
                    }
                    Text(if (copied == s.name) "Copied" else "Copy", color = ink.teal, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun ConvertScreen(nav: Nav) {
    val kinds = remember { listOf("currency") + Quick.unitKinds.keys }
    var kind by rememberSaveable { mutableStateOf("currency") }
    val units = remember(kind) {
        if (kind == "currency") listOf("PKR", "USD", "EUR", "GBP", "SAR", "AED", "INR", "CAD", "AUD", "TRY", "CNY").map { it.lowercase() to it } else Quick.unitKinds.getValue(kind)
    }
    var from by remember(kind) { mutableStateOf(units[if (kind == "currency") 1 else 0]) }
    var to by remember(kind) { mutableStateOf(units[if (kind == "currency") 0 else 1]) }
    var amount by rememberSaveable { mutableStateOf("100") }
    val value = Quick.evaluate(amount)
    val result = value?.let { Quick.convert(it, from.first, to.first) }
    Page("Converter", nav::back) {
        Picks(kinds, kind, { it.replaceFirstChar(Char::uppercase) }) { kind = it }
        Group {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(4.dp)) {
                Text("$amount ${from.second} is", color = ink.soft, style = MaterialTheme.typography.bodyLarge)
                Text(result?.let { "${Quick.format(it.first)} ${it.second}" } ?: "Enter a number", style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 0.sp))
                if (kind == "currency") Text("Rate: ${Quick.ratesDate}", color = ink.soft, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Field(amount, { amount = it.take(30) }, "Amount", label = "Amount (sums work too, like 12*3)", single = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("From", Modifier.weight(1f), color = ink.soft, style = MaterialTheme.typography.labelMedium)
            SoftButton("Swap", icon = Lucide.ArrowLeftRight) { val x = from; from = to; to = x }
        }
        Picks(units, from, { it.second }) { from = it }
        Text("To", color = ink.soft, style = MaterialTheme.typography.labelMedium)
        Picks(units, to, { it.second }) { to = it }
        Lead("On the keyboard, just type 100 usd to pkr or 25*4= and tap the answer.")
    }
}
