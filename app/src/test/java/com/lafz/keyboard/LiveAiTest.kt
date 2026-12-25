package com.lafz.keyboard

import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.ai.LafzAi
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.engine.AppMode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Talks to the real services. Runs only with: gradlew testDebugUnitTest -Plive=1 --tests "*LiveAiTest" */
@RunWith(RobolectricTestRunner::class)
class LiveAiTest {
    private val graph = RuntimeEnvironment.getApplication().graph
    private val out = File("build/live.txt")

    @Test fun everyFeatureAnswers() = runBlocking {
        assumeTrue(System.getProperty("lafz.live") == "1")
        out.parentFile!!.mkdirs()
        val boss = WritingContext(AppMode.Email, Contact(name = "Sir Ahmed", relation = Relation.Boss))
        val ai = graph.ai
        val jobs = linkedMapOf<String, suspend () -> Any>(
            "rewrite" to { ai.versions("sir i am not come tomorrow tabiyat theek nai", boss) },
            "compose english" to { ai.compose("i want to send this person a message that i cant come to the trip because my mother is ill", WritingContext(AppMode.Chat, Contact(name = "Ali", relation = Relation.entries.first { it != Relation.Boss }))) },
            "compose roman" to { ai.compose("ammi ko bolo main aaj late aaunga khana mat banana", WritingContext(AppMode.Chat)) },
            "compose email" to { ai.compose("write an email to my teacher asking for 2 more days for the lab project", WritingContext(AppMode.Email)) },
            "compose vague" to { ai.compose("write a message to this person about the meeting", WritingContext(AppMode.Chat)) },
            "fix" to { ai.correct("He didn't went to school becuase he was ill") },
            "soften" to { ai.soften("why are you so late you idiot", WritingContext()) },
            "urdu" to { ai.convert("kal meeting hai pls time pe aa jana", Lang.Urdu) },
            "pashto" to { ai.convert("How are you my friend", Lang.Pashto) },
            "roman" to { ai.fixMixed("mjhe nai pta tha k assignmnt kal submitt krni hy") },
            "voice" to { ai.polishVoice("um so like I wanted to say uh that matlab I will be late late today", WritingContext()) },
            "replies" to { ai.replies("Kal cricket khelne chalo ge?", WritingContext(AppMode.Chat)) },
            "scam" to { ai.scam("You won BISP 25000, send OTP") },
            "explain" to { ai.explain("Osmosis is the net movement of water across a semipermeable membrane.") },
        )
        Tools.all.forEach { t -> jobs["tool ${t.id}"] = { ai.tool(t, t.sample, t.choices.map { it.options.first() }) } }
        val results = jobs.map { (name, job) -> async { name to runCatching { job() }.fold({ "$it" }, { "FAILED ${it.message}" }) } }.awaitAll()
        out.writeText(results.joinToString("\n\n") { (n, r) -> "## $n\n$r" } + "\n\n${graph.client.state.value}")
        assertEquals(emptyList<String>(), results.filter { it.second.startsWith("FAILED") }.map { it.first })
    }

    /** Several requests, three times each, to read for invented facts. */
    @Test fun writesFromAnIdea() = runBlocking {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val friend = Contact(name = "Ali", relation = Relation.Friend)
        val asks = listOf(
            "abbu ko batao ke bijli ka bill jama kar diya hai" to WritingContext(AppMode.Chat),
            "tell sir i will be late today because of traffic" to WritingContext(AppMode.Chat),
            "i want to send this person a message that i cant come to the trip because my mother is ill" to WritingContext(AppMode.Chat, friend),
            "write an email to my teacher asking for 2 more days for the lab project" to WritingContext(AppMode.Email),
            "behan ko bolo main kal nahi aa sakti" to WritingContext(AppMode.Chat),
        )
        val got = asks.flatMap { (ask, ctx) -> List(3) { async { ask to runCatching { graph.ai.compose(ask, ctx) }.fold({ "S: ${it.short}\nM: ${it.medium}\nD: ${it.detailed}" }, { "FAILED ${it.message}" }) } } }.awaitAll()
        val chosen = listOf("tell sir i will be late today because of traffic", "ammi ko bolo main kal aaunga").flatMap { ask ->
            com.lafz.keyboard.ime.Belt.writeLanguages.map { l -> async { "$ask -> ${l.label}" to runCatching { graph.ai.compose(ask, WritingContext(AppMode.Chat, friend), l) }.fold({ "S: ${it.short}\nM: ${it.medium}\nD: ${it.detailed}" }, { "FAILED ${it.message}" }) } }
        }.awaitAll()
        File("build/live_languages.txt").writeText(chosen.joinToString("\n\n") { (a, r) -> "## $a\n$r" })
        assertTrue("Urdu must come in Urdu letters", chosen.filter { "-> Urdu" in it.first }.flatMap { it.second.lines() }.all { l -> com.lafz.keyboard.ui.theme.isArabicScript(l.drop(3)) })
        assertEquals(emptyList<String>(), chosen.map { it.second }.filter { it.startsWith("FAILED") })
        File("build/live_compose.txt").writeText(got.joinToString("\n\n") { (a, r) -> "## $a\n$r" })
        assertEquals(emptyList<String>(), got.map { it.second }.filter { it.startsWith("FAILED") })
    }

    @Test fun backupAnswersAlone() = runBlocking {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val backup = LafzAi(AiClient(keys = emptyList()), graph.settings)
        File("build/live_backup.txt").writeText(backup.versions("send me file fast", WritingContext()).toString())
    }

    /** Code comes back as code only, and the mistakes are really gone. */
    @Test fun codeTools() = runBlocking {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val broken = Tools.find("codefix").sample
        val jobs = listOf(
            async { "fix python" to graph.ai.fixCode(broken, "Auto").let { it.code + "\n--\n" + it.notes } },
            async { "fix java" to graph.ai.fixCode("public class Main {\n    public static void main(String[] args) {\n        int[] a = {3, 1, 2};\n        int max = 0;\n        for (int i = 0; i <= a.length; i++) {\n            if (a[i] > max) max = a[i]\n        }\n        System.out.println(\"Max: \" + max);\n    }\n}", "Java").let { it.code + "\n--\n" + it.notes } },
            async { "write" to graph.ai.writeCode("python function that checks if a word is a palindrome", "Auto").code },
            async { "write roman" to graph.ai.writeCode("c++ mein program jo do numbers ka sum kare", "Auto").code },
            async { "write html" to graph.ai.writeCode("login form with email and password", "HTML and CSS").code },
        ).awaitAll()
        File("build/live-code.txt").writeText(jobs.joinToString("\n\n") { (n, r) -> "## $n\n$r" })
        jobs.forEach { (n, r) -> assertTrue(n, "```" !in r && !r.startsWith("Here") && !r.startsWith("Sure")) }
        assertTrue(jobs[0].second, "def average(numbers):" in jobs[0].second && ("+=" in jobs[0].second || "sum(" in jobs[0].second) && "len(numbers)" in jobs[0].second)
        assertTrue(jobs[1].second, "i < a.length" in jobs[1].second && "max = a[i];" in jobs[1].second)
    }

    /** Reads pictures this project draws itself, so the right answer is known. */
    @Test fun readsAKeyboardFromAPicture() = runBlocking {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val seen = listOf("k01_idle", "k33_arranged", "k09_daylight").map { name -> async {
            val all = android.graphics.BitmapFactory.decodeFile("build/shots/$name.png")
            val b = android.graphics.Bitmap.createBitmap(all, 0, all.height / 2, all.width, all.height / 2)
            val bytes = java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
            val (spots, round) = graph.ai.findKeys(com.lafz.keyboard.ai.AiImage("image/jpeg", java.util.Base64.getEncoder().encodeToString(bytes)), b.height / b.width.toFloat())
            name to com.lafz.keyboard.ime.OldKeyboard.measure(spots, 408, round).let { "$it\n${it?.board()}" }
        } }.awaitAll()
        File("build/live-keys.txt").writeText(seen.joinToString("\n\n") { "${it.first}\n${it.second}" })
        assertTrue(seen.toString(), seen.none { it.second.startsWith("null") })
    }
}
