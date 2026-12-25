package com.lafz.keyboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.lafz.keyboard.data.Boards
import com.lafz.keyboard.data.Prefs
import com.lafz.keyboard.engine.SlipLearner
import com.lafz.keyboard.engine.Tap
import com.lafz.keyboard.ime.Board
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.OldKeyboard
import com.lafz.keyboard.ime.Preset
import com.lafz.keyboard.ime.Side
import com.lafz.keyboard.ime.Spot
import com.lafz.keyboard.ime.depth
import com.lafz.keyboard.ime.place
import com.lafz.keyboard.ime.sideOf
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class BoardTest {
    private val settings = RuntimeEnvironment.getApplication().graph.settings
    private var now = 1_800_000_000_000L
    private fun boards() = Boards(settings) { now }

    @Before fun fresh() { boards().clear(); listOf("learnQuiet", "boardOwner").forEach { settings.putString(it, "") }; settings.update { Prefs(onboarded = true) } }

    private fun ids(b: Board, l: Layout = Layout.English) = b.arrange(l.keys(false, "")).map { row -> row.map { it.id } }

    // region arranging

    @Test fun everyPageNamesItsKeysOnce() = Layout.entries.forEach { l ->
        listOf(l.keys(true, ""), Layout.symbolKeys(l, false, ""), Layout.symbolKeys(l, true, "")).forEach { page ->
            val all = page.flatten().map { it.id }
            assertEquals("$l", all.distinct(), all)
        }
    }

    @Test fun swappedKeysTradePlacesAndNoKeyIsLost() {
        val b = Board().swap("q", "@Emoji").swap("@Delete", "m")
        val rows = ids(b)
        assertEquals("@Emoji", rows[0][0])
        assertEquals("@Delete", rows[2][7])
        assertEquals(ids(Board()).flatten().toSet(), rows.flatten().toSet())
        // Urdu has no Q, so only the other swap could apply there, and it has no M either.
        Layout.entries.forEach { l -> assertEquals(ids(Board(), l).flatten().sorted(), ids(b, l).flatten().sorted()) }
    }

    @Test fun puttingKeysBackLeavesNothingBehind() {
        assertEquals(Board(), Board().swap("a", "b").swap("a", "b"))
        val chain = Board().swap("a", "b").swap("b", "c").swap("c", "d")
        assertEquals(ids(chain), ids(Board(swaps = listOf("a" to "b", "b" to "c", "c" to "d"))))
        var b = chain
        listOf("a", "b", "c", "d").forEach { b = b.reset(it) }
        assertEquals(Board(), b)
        assertEquals("a", ids(chain.reset("a"))[1][0])
        assertFalse(Board().widen("@Space", 0.1f).reset("@Space").changed("@Space"))
    }

    @Test fun widthsStayInRangeAndNormalIsNotStored() {
        var b = Board(); repeat(40) { b = b.widen("@Space", 0.1f) }
        assertEquals(2.2f, b.widths["@Space"])
        repeat(12) { b = b.widen("@Space", -0.1f) }
        assertEquals(Board(), b)
    }

    @Test fun aBoardSurvivesSavingAndDamage() {
        Preset.entries.forEach { p -> val b = p.change(Board()).swap("q", "p").copy(reach = mapOf("r>t" to 0.1f)); assertEquals(b, Board.of(JSONObject(b.toJson().toString()))) }
        assertEquals(Board(), Board.of(JSONObject("""{"scale":"x","widths":4,"swaps":[["a"],7],"reach":{"a>b":"no"}}""")))
        val wild = Board.of(JSONObject("""{"scale":99,"left":-5,"gap":900,"widths":{"a":50}}"""))
        assertEquals(1.4f, wild.scale); assertEquals(0, wild.left); assertEquals(5f, wild.gap); assertEquals(2.2f, wild.widths["a"])
    }
    // endregion

    // region copying another keyboard

    @Test fun wellKnownKeyboardsKeepEveryKey() = OldKeyboard.Known.entries.forEach { k ->
        val b = k.shape.board()
        assertEquals(k.label, ids(Board()).flatten().toSet(), ids(b).flatten().toSet())
        assertEquals(k.label, k.shape.bottom.map { it.first }, ids(b).last().filter { id -> k.shape.bottom.any { it.first == id } })
        assertEquals(b, Board.of(JSONObject(b.toJson().toString())))
    }

    /** Boxes as they would be read from a picture of [board]. */
    private fun picture(board: Board, wide: Float = 408f, rowHigh: Float = 54f): Map<String, Spot> {
        val names = OldKeyboard.names.entries.associate { (k, v) -> v to k }
        val room = wide - board.left - board.right
        return place(board.arrange(Layout.English.keys(false, "")), room, rowHigh * board.scale).associate { p ->
            (names[p.key.id] ?: p.key.id) to Spot((board.left + p.rect.left + board.gap) / wide, (p.rect.top + 4) / wide + 0.4f, (board.left + p.rect.right - board.gap) / wide, (p.rect.bottom - 4) / wide + 0.4f)
        }
    }

    @Test fun aMeasuredPictureGivesTheSameKeyboard() {
        val normal = OldKeyboard.measure(picture(Board()), 408)!!.board()
        assertEquals(Board(round = normal.round), normal)
        val mine = Board(scale = 1.2f, gap = 4f, left = 60).swap("@Emoji", ",").swap("y", "z").widen("@Space", 0.2f)
        val copy = OldKeyboard.measure(picture(mine), 408)!!.board()
        assertEquals(ids(mine), ids(copy))
        assertEquals(1.2f, copy.scale, 0.051f); assertEquals(4f, copy.gap, 0.6f); assertEquals(60f, copy.left.toFloat(), 5f)
        val space = place(copy.arrange(Layout.English.keys(false, "")), 348f, 54f).first { it.key.id == "@Space" }.rect.width
        assertEquals(place(mine.arrange(Layout.English.keys(false, "")), 348f, 54f).first { it.key.id == "@Space" }.rect.width, space, 12f)
    }

    @Test fun halfAKeyboardIsNotTrusted() {
        assertNull(OldKeyboard.measure(emptyMap(), 408))
        assertNull(OldKeyboard.measure(picture(Board()).filterKeys { it !in "qwertyuiop" }, 408))
        assertNull(OldKeyboard.measure(picture(Board()) - "space", 408))
        // One letter was missed: sizes are still used, letters stay as they are.
        assertEquals(emptyList<Pair<String, String>>(), OldKeyboard.measure(picture(Board().swap("y", "z")) - "k", 408)!!.board().swaps)
    }
    // endregion

    // region slips

    private val r = Rect(300f, 0f, 400f, 150f)
    private val t = Rect(400f, 0f, 500f, 150f)
    private val f = Rect(350f, 150f, 450f, 300f)

    @Test fun neighboursAndDepth() {
        assertEquals(Side.Right, sideOf(r, t)); assertEquals(Side.Left, sideOf(t, r)); assertEquals(Side.Down, sideOf(r, f)); assertEquals(Side.Up, sideOf(f, t))
        assertNull(sideOf(r, Rect(500f, 0f, 600f, 150f)))
        assertEquals(0.05f, depth(Offset(395f, 70f), r, t, Side.Right), 0.001f)
        assertEquals(0, Tap.step(0.049f)); assertEquals(1, Tap.step(0.051f)); assertEquals(-1, Tap.step(-0.01f)); assertEquals(Tap.DEEP, Tap.step(0.6f))
    }

    private fun SlipLearner.good(n: Int) = repeat(n) { tap(Tap(if (it % 2 == 0) "r" else "t", mapOf((if (it % 2 == 0) "t" else "r") to Tap.DEEP))) }
    /** Hits R close to T, deletes it and types T. */
    private fun SlipLearner.slip(step: Int = 1) { tap(Tap("r", mapOf("t" to step))); back('r'); tap(Tap("t", mapOf("r" to Tap.DEEP))) }

    @Test fun repeatedSlipsMoveTheBorderALittle() {
        val l = SlipLearner()
        l.good(240)
        assertNull("too little to go by", l.propose(Board()))
        repeat(6) { l.slip(); l.good(6) }
        val p = l.propose(Board())!!
        assertEquals(mapOf("r>t" to 0.1f), p.board.reach)
        assertEquals(6, p.slips)
        assertTrue(p.reasons.single(), "T reaches a little into R" in p.reasons.single())
        assertNull("already done", l.propose(p.board))
        assertEquals(p, SlipLearner(l.save()).propose(Board()))
    }

    @Test fun goodTouchesAtTheSamePlaceStopTheChange() {
        val l = SlipLearner()
        repeat(6) { l.slip() }
        repeat(150) { l.tap(Tap("r", mapOf("t" to 1))); l.tap(Tap("t", mapOf("r" to Tap.DEEP))) }
        assertNull(l.propose(Board()))
    }

    @Test fun changingOnesMindIsNotASlip() {
        val l = SlipLearner()
        l.good(260)
        repeat(6) {
            l.tap(Tap("r", mapOf("t" to 1))); l.back('r'); l.tap(Tap("p", emptyMap())) // another word
            l.tap(Tap("r", mapOf("t" to 1))); l.back('x'); l.tap(Tap("t", emptyMap())) // the cursor was elsewhere
            l.tap(Tap("r", mapOf("t" to 1))); l.back('r'); l.tap(Tap("r", mapOf("t" to 1))) // the same letter again
        }
        assertEquals(0, l.slips)
    }

    @Test fun autocorrectShowsSlipsToo() {
        val l = SlipLearner()
        "rhe".forEach { l.tap(Tap("$it", if (it == 'r') mapOf("t" to 0) else emptyMap())) }
        l.tap(Tap("@Space"))
        l.fixed("rhe", "the")
        assertEquals(1, l.slips)
        l.fixed("rhe", "thee")
        assertEquals(1, l.slips)
    }

    @Test fun aBorderThatWentTooFarComesBack() {
        val l = SlipLearner()
        l.good(260)
        // T now takes touches on R. Three of them were meant as R.
        repeat(3) { l.tap(Tap("t", mapOf("r" to -1))); l.back('t'); l.tap(Tap("r", mapOf("t" to Tap.DEEP))) }
        assertEquals(0.05f, l.propose(Board(reach = mapOf("r>t" to 0.1f)))!!.board.reach["r>t"])
    }

    @Test fun whatIsKeptHoldsNoWords() {
        val l = SlipLearner()
        "secret".forEach { l.tap(Tap("$it")) }
        assertFalse("secret" in l.save() || "s" in JSONObject(l.save()).getJSONObject("edges").keys().asSequence().toList())
    }
    // endregion

    // region trying, keeping, versions

    private fun Boards.offerOne() { learner.good(260); repeat(6) { learner.slip() }; look() }

    @Test fun anOfferIsTriedThenKeptWithItsResult() {
        val b = boards()
        b.offerOne()
        assertTrue(b.asks)
        assertEquals("nothing changes before a yes", Board(), settings.now.board)
        b.tryOffer()
        assertEquals(0.1f, settings.now.board.reach["r>t"])
        assertFalse(b.judges)
        b.learner.good(400)
        now += Boards.DAY + 1
        assertTrue(b.judges)
        val again = boards() // after a restart
        assertNotNull(again.state.value.trial)
        b.keepTrial()
        val v = b.state.value.versions.single()
        assertTrue(v.learned); assertTrue(v.before!! > 0f); assertEquals(0f, v.after)
        assertNull(b.state.value.trial)
        assertEquals(0.1f, settings.now.board.reach["r>t"])
    }

    @Test fun goingBackOnlyTakesTheTrialAway() {
        val b = boards()
        b.offerOne(); b.tryOffer()
        b.use(settings.now.board.swap("q", "p"))
        b.endTrial()
        assertEquals(Board().swap("q", "p"), settings.now.board)
        assertFalse("quiet for a while", b.asks)
    }

    @Test fun aNoIsRespectedForDays() {
        val b = boards()
        b.offerOne(); b.declineOffer()
        b.offerOne(); assertFalse(b.asks)
        now += 4 * Boards.DAY
        b.look(); assertTrue(b.asks)
        settings.update { it.copy(learnTyping = false) }
        b.declineOffer(); now += 9 * Boards.DAY; b.offerOne(); assertFalse(b.asks)
    }

    @Test fun versionsAreKeptAndCanComeBack() {
        val b = boards()
        b.use(Board().swap("q", "p")); b.save("Arranged by you")
        now += 3_600_000
        b.use(Board(scale = 1.2f)); b.save("Arranged by you")
        assertEquals(2, b.state.value.versions.size)
        b.restore(b.state.value.versions.last())
        assertEquals(Board().swap("q", "p"), settings.now.board)
        b.normal()
        assertEquals(Board(), settings.now.board)
        repeat(30) { now += 3_600_000; b.use(Board(left = it + 1)); b.save("x") }
        assertEquals(15, boards().state.value.versions.size)
    }

    @Test fun anotherPhoneGetsTheSameKeyboard() {
        val b = boards()
        settings.update { it.copy(autocorrect = false, keyPopup = false) }
        b.use(Board().swap("q", "p").widen("@Space", 0.3f)); b.save("Arranged by you")
        val text = b.export(); val at = b.state.value.at
        val mine = settings.now
        b.clear(); settings.update { Prefs(onboarded = true) }
        val other = boards()
        other.import(text, at)
        assertEquals(mine.board, settings.now.board)
        assertFalse(settings.now.autocorrect || settings.now.keyPopup)
        assertEquals(1, other.state.value.versions.size)
        assertEquals(at, other.state.value.at)
        other.import("rubbish", at + 5)
        assertEquals(mine.board, settings.now.board)
    }
    // endregion
}
