package com.lafz.keyboard

import com.lafz.keyboard.data.DayStat
import com.lafz.keyboard.data.Stats
import com.lafz.keyboard.engine.Fancy
import com.lafz.keyboard.engine.Mood
import com.lafz.keyboard.engine.Predictor
import com.lafz.keyboard.engine.Predictor.Script
import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.engine.RomanUrdu
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.engine.SensitiveGuard
import com.lafz.keyboard.engine.ToneGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class EngineTest {
    private fun lines(name: String) = File("src/main/assets/dict/$name.txt").readLines().filter { it.isNotBlank() }
    private val roman = RomanUrdu(lines("roman").asSequence())
    private val predictor = Predictor(lines("en"), lines("ur"), roman)

    @Test fun maths() {
        assertEquals("100", Quick.answer("25*4=")?.value)
        assertEquals("14", Quick.answer("that is 2+3*4=")?.value)
        assertEquals("480", Quick.answer("20% of 2400")?.value)
        assertEquals(1024.0, Quick.evaluate("2^10")!!, 0.0)
        assertEquals(9.0, Quick.evaluate("(1+2)*3")!!, 0.0)
        assertNull(Quick.evaluate("1/0"))
        assertNull(Quick.evaluate("2+"))
        assertNull(Quick.answer("hello ="))
        assertNull(Quick.answer("see you at 5"))
    }

    @Test fun conversions() {
        assertEquals("3.1069 miles", Quick.answer("5 km to miles")?.value)
        assertEquals("98.6 °F", Quick.answer("37 c to f")?.value)
        assertEquals("28,100 PKR", Quick.answer("100 usd to pkr")?.value)
        assertEquals("28,100 PKR", Quick.answer("$100 to rupees")?.value)
        assertEquals("20 marla", Quick.answer("1 kanal to marla")?.value)
        assertNull(Quick.answer("i want 2 go to school"))
        assertNull(Quick.answer("5 km to kg"))
    }

    @Test fun dates() {
        val today = LocalDate.of(2026, 12, 24)
        assertEquals("Sun 3 Jan 2027", Quick.answer("today + 10 days", today)?.value)
        assertEquals("1 day", Quick.answer("days until 25 december", today)?.value)
        assertEquals("9 days", Quick.answer("days till 2 january", today)?.value)
    }

    @Test fun rudeness() {
        assertNotNull(ToneGuard.check("you are so stupid"))
        assertNotNull(ToneGuard.check("tum bilkul bewakoof ho"))
        assertNotNull(ToneGuard.check("Why haven't you replied"))
        assertNotNull(ToneGuard.check("WHERE ARE YOU NOW"))
        assertNull(ToneGuard.check("Hello, hope you are well"))
        assertNull(ToneGuard.check("I will send the PDF by TCS"))
    }

    @Test fun scams() {
        fun level(s: String) = ScamGuard.check(s).level
        assertEquals(ScamGuard.Level.Danger, level("Congratulations! You won Rs 25000 from BISP. Send your OTP code now"))
        assertEquals(ScamGuard.Level.Danger, level("Your account is blocked. Verify at http://hbl-verify.xyz/login"))
        assertEquals(ScamGuard.Level.Careful, level("look at this bit.ly/3xyz"))
        assertEquals(ScamGuard.Level.Safe, level("https://www.hbl.com/personal"))
        assertEquals(ScamGuard.Level.Safe, level("https://docs.google.com/document/d/abc"))
        assertEquals(ScamGuard.Level.Safe, level("Lets meet at 5 in the library"))
        assertEquals(ScamGuard.Level.Safe, level("Please share the code for lab 4 on GitHub"))
        assertTrue(ScamGuard.check("http://paypa1.com").reasons.any { "Paypal" in it })
    }

    @Test fun cardNumbers() {
        assertTrue(SensitiveGuard.hasCardNumber("my card is 4242 4242 4242 4242"))
        assertFalse(SensitiveGuard.hasCardNumber("call me on 0300 1234567"))
        listOf("482913", "G-482913", "482 913", "Your OTP is 4829. Do not share it.").forEach { assertTrue(it, SensitiveGuard.isSecret(it)) }
        listOf("Meet me at 5", "0300 1234567", "Room 204, block 12", "What is the lab code?").forEach { assertFalse(it, SensitiveGuard.isSecret(it)) }
    }

    @Test fun romanUrdu() {
        assertTrue(roman.looksRoman("kesy ho yaar"))
        assertFalse(roman.looksRoman("see you in the main hall"))
        assertEquals("mujhe nahi pata", roman.tidy("mjhe nai pta"))
        assertEquals("the meeting is on", roman.tidy("the meeting is on"))
        assertEquals("آپ کیسے ہیں؟", roman.toUrduScript("ap kese hain?"))
    }

    @Test fun suggestions() {
        assertTrue(predictor.suggest("I am going to the univ", Script.Latin).any { it.startsWith("univers") })
        assertTrue(predictor.suggest("kya haal h", Script.Latin).isNotEmpty())
        assertEquals("Hello", predictor.suggest("Hell", Script.Latin).first { it == "Hello" })
        assertTrue(predictor.suggest("میں ٹھ", Script.Urdu).contains("ٹھیک"))
        assertEquals("don't", predictor.autocorrect("dont", "I "))
        assertEquals("because", predictor.autocorrect("becuase", "I left "))
        assertNull(predictor.autocorrect("kaise", ""))
        assertNull(predictor.autocorrect("acha", "theek hai "))
        assertNull(predictor.autocorrect("Khadija", "I met "))
    }

    @Test fun fancyFontsCoverTheAlphabet() {
        val all = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        Fancy.styles.forEach { s -> assertTrue(s.name, s.apply(all).codePoints().allMatch { Character.isDefined(it) }) }
        assertEquals("𝗟𝗮𝗳𝘇 𝟭", Fancy.styles[0].apply("Lafz 1"))
    }

    @Test fun moods() {
        assertEquals("eid", Mood.gif("eid mubarak ho sab ko"))
        assertTrue(Mood.emojis("shukriya bhai").contains("🙏"))
        assertTrue(Mood.emojis("the table").isEmpty())
    }

    @Test fun streaks() {
        val s = Stats(listOf(DayStat(97, 5, 1), DayStat(98, 10, 1), DayStat(99, 20, 2), DayStat(90, 9, 1)), 100)
        assertEquals(3, s.streak)
        assertEquals(35, s.wordsThisWeek)
        assertEquals(7, s.week.size)
    }
}
