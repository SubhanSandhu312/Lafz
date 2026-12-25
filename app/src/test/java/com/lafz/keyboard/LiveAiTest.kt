package com.lafz.keyboard

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.lafz.keyboard.ai.AiClient
import com.lafz.keyboard.ai.AiImage
import com.lafz.keyboard.ai.LafzAi
import com.lafz.keyboard.ai.Tools
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.ai.WritingContext
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Lang
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.ime.Belt
import com.lafz.keyboard.ime.OldKeyboard
import com.lafz.keyboard.ui.isArabicScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

/** Talks to the real services. Runs only with: gradlew testDebugUnitTest -Plive=1 --tests "*LiveAiTest" */
@RunWith(RobolectricTestRunner::class)
class LiveAiTest {
    private val graph = RuntimeEnvironment.getApplication().graph
    private val out = File("build/live.txt")

    /** One question: a name, and a function that asks it. */
    private class Job(val name: String, val ask: (onFail: (String) -> Unit, onDone: (Any) -> Unit) -> Unit)

    /** Asks everything at once and waits for all answers. */
    private fun run(jobs: List<Job>): List<Pair<String, String>> {
        val answers = arrayOfNulls<String>(jobs.size)
        jobs.forEachIndexed { i, job -> job.ask({ answers[i] = "FAILED $it" }, { answers[i] = "$it" }) }
        waitUntil(150) { answers.all { it != null } }
        return jobs.mapIndexed { i, job -> job.name to answers[i]!! }
    }

    private fun failed(results: List<Pair<String, String>>) = results.filter { it.second.startsWith("FAILED") }.map { it.first + it.second }
    private fun lines(v: Versions) = "S: ${v.short}\nM: ${v.medium}\nD: ${v.detailed}"

    @Test fun everyFeatureAnswers() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        out.parentFile!!.mkdirs()
        val boss = WritingContext(AppMode.Email, Contact(name = "Sir Ahmed", relation = Relation.Boss))
        val ali = WritingContext(AppMode.Chat, Contact(name = "Ali", relation = Relation.Friend))
        val chat = WritingContext(AppMode.Chat)
        val ai = graph.ai
        val jobs = arrayListOf(
            Job("rewrite") { fail, done -> ai.versions("sir i am not come tomorrow tabiyat theek nai", boss, fail, done) },
            Job("compose english") { fail, done -> ai.compose("i want to send this person a message that i cant come to the trip because my mother is ill", ali, null, fail, done) },
            Job("compose roman") { fail, done -> ai.compose("ammi ko bolo main aaj late aaunga khana mat banana", chat, null, fail, done) },
            Job("compose email") { fail, done -> ai.compose("write an email to my teacher asking for 2 more days for the lab project", WritingContext(AppMode.Email), null, fail, done) },
            Job("compose vague") { fail, done -> ai.compose("write a message to this person about the meeting", chat, null, fail, done) },
            Job("fix") { fail, done -> ai.correct("He didn't went to school becuase he was ill", fail, done) },
            Job("soften") { fail, done -> ai.soften("why are you so late you idiot", WritingContext(), fail, done) },
            Job("urdu") { fail, done -> ai.convert("kal meeting hai pls time pe aa jana", Lang.Urdu, fail, done) },
            Job("pashto") { fail, done -> ai.convert("How are you my friend", Lang.Pashto, fail, done) },
            Job("roman") { fail, done -> ai.fixMixed("mjhe nai pta tha k assignmnt kal submitt krni hy", fail, done) },
            Job("voice") { fail, done -> ai.polishVoice("um so like I wanted to say uh that matlab I will be late late today", WritingContext(), fail, done) },
            Job("replies") { fail, done -> ai.replies("Kal cricket khelne chalo ge?", chat, fail, done) },
            Job("scam") { fail, done -> ai.scam("You won BISP 25000, send OTP", fail, done) },
            Job("explain") { fail, done -> ai.explain("Osmosis is the net movement of water across a semipermeable membrane.", fail, done) },
        )
        for (tool in Tools.all) jobs.add(Job("tool ${tool.id}") { fail, done -> ai.tool(tool, tool.sample, tool.choices.map { it.options.first() }, fail, done) })
        val results = run(jobs)
        out.writeText(results.joinToString("\n\n") { (n, r) -> "## $n\n$r" } + "\n\n${graph.client.state}")
        assertEquals(emptyList<String>(), failed(results))
    }

    /** Several requests, three times each, to read for invented facts. */
    @Test fun writesFromAnIdea() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val friend = WritingContext(AppMode.Chat, Contact(name = "Ali", relation = Relation.Friend))
        val asks = listOf(
            "abbu ko batao ke bijli ka bill jama kar diya hai" to WritingContext(AppMode.Chat),
            "tell sir i will be late today because of traffic" to WritingContext(AppMode.Chat),
            "i want to send this person a message that i cant come to the trip because my mother is ill" to friend,
            "write an email to my teacher asking for 2 more days for the lab project" to WritingContext(AppMode.Email),
            "behan ko bolo main kal nahi aa sakti" to WritingContext(AppMode.Chat),
        )
        val got = run(asks.flatMap { (ask, context) -> List(3) { Job(ask) { fail, done -> graph.ai.compose(ask, context, null, fail) { done(lines(it)) } } } })
        val chosen = run(listOf("tell sir i will be late today because of traffic", "ammi ko bolo main kal aaunga").flatMap { ask ->
            Belt.writeLanguages.map { lang -> Job("$ask -> ${lang.label}") { fail, done -> graph.ai.compose(ask, friend, lang, fail) { done(lines(it)) } } }
        })
        File("build/live_languages.txt").writeText(chosen.joinToString("\n\n") { (a, r) -> "## $a\n$r" })
        File("build/live_compose.txt").writeText(got.joinToString("\n\n") { (a, r) -> "## $a\n$r" })
        assertEquals(emptyList<String>(), failed(chosen))
        assertEquals(emptyList<String>(), failed(got))
        assertTrue("Urdu must come in Urdu letters", chosen.filter { "-> Urdu" in it.first }.flatMap { it.second.lines() }.all { isArabicScript(it.drop(3)) })
    }

    @Test fun backupAnswersAlone() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val backup = LafzAi(AiClient(keys = emptyList()), graph.settings)
        val answer = answerOf<Versions>(100) { onFail, onDone -> backup.versions("send me file fast", WritingContext(), onFail, onDone) }
        File("build/live_backup.txt").writeText("$answer")
    }

    /** Code comes back as code only, and the mistakes are really gone. */
    @Test fun codeTools() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val ai = graph.ai
        val java = "public class Main {\n    public static void main(String[] args) {\n        int[] a = {3, 1, 2};\n        int max = 0;\n        for (int i = 0; i <= a.length; i++) {\n            if (a[i] > max) max = a[i]\n        }\n        System.out.println(\"Max: \" + max);\n    }\n}"
        val jobs = run(listOf(
            Job("fix python") { fail, done -> ai.fixCode(Tools.find("codefix").sample, "Auto", fail) { done(it.code + "\n--\n" + it.notes) } },
            Job("fix java") { fail, done -> ai.fixCode(java, "Java", fail) { done(it.code + "\n--\n" + it.notes) } },
            Job("write") { fail, done -> ai.writeCode("python function that checks if a word is a palindrome", "Auto", fail) { done(it.code) } },
            Job("write roman") { fail, done -> ai.writeCode("c++ mein program jo do numbers ka sum kare", "Auto", fail) { done(it.code) } },
            Job("write html") { fail, done -> ai.writeCode("login form with email and password", "HTML and CSS", fail) { done(it.code) } },
        ))
        File("build/live-code.txt").writeText(jobs.joinToString("\n\n") { (n, r) -> "## $n\n$r" })
        assertEquals(emptyList<String>(), failed(jobs))
        jobs.forEach { (n, r) -> assertTrue(n, "```" !in r && !r.startsWith("Here") && !r.startsWith("Sure")) }
        assertTrue(jobs[0].second, "def average(numbers):" in jobs[0].second && ("+=" in jobs[0].second || "sum(" in jobs[0].second) && "len(numbers)" in jobs[0].second)
        assertTrue(jobs[1].second, "i < a.length" in jobs[1].second && "max = a[i];" in jobs[1].second)
    }

    /** Reads pictures this project draws itself, so the right answer is known. */
    @Test fun readsAKeyboardFromAPicture() {
        assumeTrue(System.getProperty("lafz.live") == "1")
        val seen = run(listOf("k01_idle", "k33_arranged", "k09_daylight").map { name -> Job(name) { fail, done ->
            val all = BitmapFactory.decodeFile("build/shots/$name.png")
            val half = Bitmap.createBitmap(all, 0, all.height / 2, all.width, all.height / 2)
            val bytes = ByteArrayOutputStream()
            half.compress(Bitmap.CompressFormat.JPEG, 82, bytes)
            val image = AiImage("image/jpeg", Base64.getEncoder().encodeToString(bytes.toByteArray()))
            graph.ai.findKeys(image, half.height / half.width.toFloat(), fail) { spots, round ->
                val old = OldKeyboard.measure(spots, 408, round)
                if (old == null) fail("no keyboard found in $spots") else done("$old\n${old.board()}")
            }
        } })
        File("build/live-keys.txt").writeText(seen.joinToString("\n\n") { "${it.first}\n${it.second}" })
        assertEquals(emptyList<String>(), failed(seen))
    }
}
