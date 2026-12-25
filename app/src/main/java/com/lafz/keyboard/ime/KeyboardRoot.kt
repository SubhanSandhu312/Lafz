package com.lafz.keyboard.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ClipboardList
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Delete
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Scaling
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.SquareSlash
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.UserRound
import com.composables.icons.lucide.X
import com.lafz.keyboard.Graph
import com.lafz.keyboard.data.Prefs
import com.lafz.keyboard.engine.Quick
import com.lafz.keyboard.engine.ScamGuard
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.theme.Backdrop
import com.lafz.keyboard.ui.theme.Coral
import com.lafz.keyboard.ui.theme.LafzTheme
import com.lafz.keyboard.ui.theme.LocalBodyFont
import com.lafz.keyboard.ui.theme.LocalSkin
import com.lafz.keyboard.ui.theme.Skin
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.skin
import androidx.compose.ui.text.TextStyle

@Composable
fun KeyboardRoot(c: KeyboardController, graph: Graph, voice: Voice) {
    val prefs by graph.settings.prefs.collectAsState()
    // With gesture navigation the system draws its own hide and switch buttons under a keyboard, taller than the inset it reports.
    val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var draft by remember { mutableStateOf<KeyboardSize?>(null) }
    val size = draft ?: prefs.board.size
    KeyboardSurface(skin(prefs.theme), prefs, if (bar > 0.dp) bar.coerceAtLeast(46.dp) else 0.dp, size.left.dp, size.right.dp) {
        // Always leave the app above at least two fifths of the screen, also in landscape.
        val room = LocalConfiguration.current.screenHeightDp.dp * 0.6f - 50.dp
        val rowHeight = (rowHeight(prefs) * size.scale).coerceAtMost(room / (if (prefs.numberRow) 5 else 4))
        val rows = remember(c.layout, c.symbols, prefs.numberRow, c.enterLabel, prefs.board) {
            prefs.board.arrange(if (c.symbols > 0) Layout.symbolKeys(c.layout, c.symbols == 2, c.enterLabel) else c.layout.keys(prefs.numberRow, c.enterLabel))
        }
        val body = rowHeight * (if (prefs.numberRow) 5 else 4)
        val armed = c.armed
        if (armed != null && c.panel == Panel.Keys) ToolBar(c, graph, armed)
        Strip(c, narrow = size.left + size.right > 30)
        // Keys draw outside this box on purpose: the pop-up of the top row covers the strip.
        if (c.panel == Panel.Keys || c.panel == Panel.Resize) {
            Box(Modifier.fillMaxWidth().height(body), contentAlignment = Alignment.BottomCenter) {
                KeyGrid(
                    rows, c.shift, c.layout.upper && c.symbols == 0, if (rows.size == 5) rowHeight else body / 4,
                    onKey = c::press, onText = c::type, onCursor = c::moveCursor, onTap = c::tap,
                    onHold = c::startWipe, onMark = c::selectWords, onWipeEnd = c::endWipe,
                    board = prefs.board, popups = prefs.keyPopup, onTouch = c::touched,
                )
                if (c.panel == Panel.Resize) ResizeFrame(
                    size, rowHeight(prefs) * (if (prefs.numberRow) 5 else 4), Modifier.matchParentSize(), onChange = { draft = it },
                    onDone = {
                        draft?.let(c::resize)
                        draft = null
                    },
                )
            }
        } else {
            AnimatedContent(
                c.panel, Modifier.fillMaxWidth().height(body.coerceAtLeast(minOf(200.dp, room))).clipToBounds().background(LocalSkin.current.veil),
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(80)) }, label = "panel",
            ) { panel ->
                when (panel) {
                    Panel.Ai -> AiPanel(c, graph)
                    Panel.Tools -> ToolsPanel(c, graph)
                    Panel.Emoji -> EmojiPanel(c)
                    Panel.Clipboard -> ClipboardPanel(c)
                    Panel.Voice -> VoicePanel(c, voice)
                    Panel.Languages -> LanguagePanel(c)
                    Panel.Fonts -> FontsPanel(c)
                    Panel.Templates -> TemplatesPanel(c, graph)
                    Panel.Looks -> LooksPanel(graph)
                    Panel.Result -> ResultPanel(c)
                    Panel.Keys, Panel.Resize -> Unit
                }
            }
        }
    }
}

fun rowHeight(prefs: Prefs): Dp = if (prefs.largeKeys) 66.dp else 54.dp

/** Backdrop and colours shared by the real keyboard and the previews in the app. */
@Composable
fun KeyboardSurface(skin: Skin, prefs: Prefs, bottom: Dp = 0.dp, left: Dp = 0.dp, right: Dp = 0.dp, moving: Boolean = true, content: @Composable () -> Unit) {
    LafzTheme(dark = skin.dark, easyFont = prefs.dyslexiaFont) {
        CompositionLocalProvider(LocalSkin provides skin) {
            Box(Modifier.fillMaxWidth()) {
                Backdrop(skin, Modifier.matchParentSize(), moving)
                // Not clipped: key pop-ups are allowed to rise above the backdrop.
                Column(Modifier.fillMaxWidth().padding(start = left, end = right, bottom = bottom + 4.dp)) { content() }
            }
        }
    }
}

/** The line above the keys: suggestions while typing, tools when idle, warnings when they matter. */
@Composable
fun Strip(c: KeyboardController, narrow: Boolean = false) {
    val skin = LocalSkin.current
    val banner = c.banner
    Row(Modifier.fillMaxWidth().background(skin.veil).height(50.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (c.sensitive != null) {
            Icon(Lucide.LockKeyhole, null, Modifier.padding(horizontal = 10.dp).size(18.dp), skin.soft)
            StripText(c.sensitive!!.message, Modifier.weight(1f), skin.text)
            StripIcon(Lucide.ChevronDown, "Hide keyboard", onClick = c::hide)
            return@Row
        }
        if (c.panel != Panel.Keys) {
            StripIcon(Lucide.ChevronLeft, "Back to keys", onClick = c::back)
            StripText(title(c), Modifier.weight(1f).padding(start = 4.dp), skin.text, 600)
            if (c.panel == Panel.Resize) {
                BannerAction("Move keys", skin.text) { c.open("board") }
                BannerAction("Reset", skin.text, c::resetSize)
                BannerAction("Done", skin.accentText(), c::back)
            }
            if (c.panel == Panel.Ai) {
                BannerAction("Edit", skin.text, c::editFavourites)
                BannerAction("All tools", skin.accentText()) { c.show(Panel.Tools) }
            }
            if (c.panel == Panel.Tools && c.editing) {
                BannerAction("Reset", skin.text, c::resetFavourites)
                BannerAction("Done", skin.accentText()) { c.show(Panel.Ai) }
            }
            if (c.panel == Panel.Result && c.canRepeat) BannerAction("Again", skin.accentText(), c::go)
            return@Row
        }
        if (c.marked > 0) {
            Icon(Lucide.Delete, null, Modifier.padding(horizontal = 10.dp).size(18.dp), Coral)
            StripText(if (c.marked == 1) "1 word selected" else "${c.marked} words selected", Modifier.weight(1f), skin.text, 600)
            StripText("Lift to delete, slide right to keep", Modifier.padding(end = 10.dp), skin.soft)
            return@Row
        }
        if (banner != null) {
            BannerRow(c, banner)
            return@Row
        }
        AiKey { c.show(Panel.Ai) }
        Spacer(Modifier.width(4.dp))
        val waiting = c.armed
        // The waiting tool has its own Go button.
        val hints = if (waiting == null) c.hints else c.hints - Hint.Write
        val suggests = c.typing && hints.isNotEmpty()
        if (suggests) StripIcon(Lucide.LayoutGrid, if (c.tools) "Show suggestions" else "Show tools", c.tools, c::toggleTools)
        if (suggests && !c.tools) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                hints.forEachIndexed { i, hint -> HintChip(hint, i == 0) { c.use(hint) } }
            }
        } else if (waiting != null && !c.typing) {
            StripText(waiting.tool.hint, Modifier.weight(1f).padding(horizontal = 6.dp), skin.soft)
        } else {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                // A narrow strip scrolls, and the way back to full size must stay in sight.
                if (narrow) StripIcon(Lucide.Scaling, "Resize keyboard") { c.show(Panel.Resize) }
                PersonChip(c)
                StripIcon(Lucide.ClipboardList, "Clipboard") { c.show(Panel.Clipboard) }
                StripIcon(Lucide.SquareSlash, "Templates") { c.show(Panel.Templates) }
                StripIcon(Lucide.Type, "Fancy fonts") { c.show(Panel.Fonts) }
                if (!narrow) StripIcon(Lucide.Scaling, "Resize keyboard") { c.show(Panel.Resize) }
            }
        }
        StripIcon(Lucide.Mic, "Voice typing") { c.show(Panel.Voice) }
        if (!c.typing) StripIcon(Lucide.ChevronDown, "Hide keyboard", onClick = c::hide)
    }
}

private fun title(c: KeyboardController) = when (c.panel) {
    Panel.Ai -> "Your tools"
    Panel.Tools -> if (c.editing) "Tap to add or remove" else "All tools"
    Panel.Emoji -> "Emoji and GIFs"
    Panel.Clipboard -> "Copied, kept on this phone only"
    Panel.Voice -> "Speak freely, I will tidy it up"
    Panel.Languages -> "Type or convert in seven languages"
    Panel.Fonts -> "Tap a style to apply it"
    Panel.Templates -> "Your shortcuts"
    Panel.Looks -> "Choose your look"
    Panel.Result -> c.busy ?: "Tap one to use it"
    Panel.Resize -> "Keyboard size"
    Panel.Keys -> ""
}

/** The teal AI key from the report cover. */
@Composable
fun AiKey(onClick: () -> Unit) {
    val skin = LocalSkin.current
    Box(
        Modifier.size(48.dp, 38.dp).clip(RoundedCornerShape(10.dp)).background(skin.accent)
            .clickable(role = Role.Button, onClickLabel = "Open AI tools", onClick = onClick)
            .semantics { contentDescription = "AI" },
        contentAlignment = Alignment.Center,
    ) {
        Text("AI", color = skin.onAccent, fontSize = 17.sp, fontWeight = FontWeight(700), fontFamily = LocalBodyFont.current)
    }
}

@Composable
private fun PersonChip(c: KeyboardController) {
    val skin = LocalSkin.current
    val person = c.contact
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(skin.fnKey).clickable(role = Role.Button, onClick = c::showPeople).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (person == null) Icon(Lucide.UserRound, null, Modifier.size(16.dp), skin.soft) else Text(person.relation.emoji, fontSize = 14.sp)
        Text(person?.name ?: "Anyone", color = skin.text, fontSize = 14.sp, fontWeight = FontWeight(500), fontFamily = LocalBodyFont.current, maxLines = 1)
    }
}

@Composable
private fun HintChip(hint: Hint, first: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val label = when (hint) {
        is Hint.Word -> hint.text
        is Hint.Emoji -> hint.text
        is Hint.Gif -> "GIF"
        is Hint.Answer -> hint.answer.value
        is Hint.Template -> hint.shortcut.trigger
        is Hint.Write -> "Write it for me"
    }
    val special = hint is Hint.Answer || hint is Hint.Gif || hint is Hint.Template || hint is Hint.Write
    Row(
        Modifier.height(38.dp).padding(horizontal = 1.dp).clip(RoundedCornerShape(10.dp))
            .background(if (special) skin.fnKey else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = if (hint is Hint.Emoji) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hint is Hint.Write) Icon(Lucide.Sparkles, null, Modifier.padding(end = 6.dp).size(16.dp), skin.accentText())
        if (hint is Hint.Answer) Text(hint.answer.label + "  ", color = skin.soft, fontSize = 12.sp, fontFamily = LocalBodyFont.current)
        SmartText(
            label, style = TextStyle(fontFamily = LocalBodyFont.current, fontSize = if (hint is Hint.Emoji) 20.sp else 16.sp, fontWeight = FontWeight(if (first || special) 600 else 500)),
            color = if (hint is Hint.Answer) skin.accentText() else skin.text, maxLines = 1,
        )
    }
}

/** Accent that stays readable as text on the keyboard background. */
fun Skin.accentText() = word

@Composable
fun StripIcon(icon: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    val skin = LocalSkin.current
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(if (on) skin.fnKey else Color.Transparent).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), if (on) skin.accentText() else skin.text) }
}

@Composable
private fun StripText(text: String, modifier: Modifier, color: Color, weight: Int = 500) {
    Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight(weight), fontFamily = LocalBodyFont.current, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun RowScope.BannerRow(c: KeyboardController, banner: Banner) {
    val skin = LocalSkin.current
    val alarm = banner is Banner.Rude || banner is Banner.Scam
    val fill = if (alarm) Coral else skin.panel
    val tint = if (alarm) Color(0xFF3B0A0A) else skin.text
    Row(
        Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(11.dp)).background(fill).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (banner) {
            is Banner.Rude -> {
                StripText(banner.warning.reason, Modifier.weight(1f), tint, 600)
                BannerAction("Soften", tint, c::soften)
            }
            is Banner.Scam -> {
                Icon(Lucide.ShieldAlert, null, Modifier.size(18.dp), tint)
                Spacer(Modifier.width(8.dp))
                val lead = if (banner.report.level == ScamGuard.Level.Danger) "Likely scam. " else "Be careful. "
                StripText(lead + banner.report.reasons.firstOrNull().orEmpty(), Modifier.weight(1f), tint, 600)
                BannerAction("Why?", tint) { c.open("scam") }
            }
            is Banner.Copied -> {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    StripText("Copied", Modifier, skin.soft)
                    BannerAction("Reply", tint) { c.replyTo(banner.text) }
                    BannerAction("Summarise", tint) { c.summarise(banner.text) }
                    BannerAction("Translate", tint) { c.translateCopied(banner.text) }
                }
            }
            is Banner.Undo -> {
                StripText(banner.label, Modifier.weight(1f), tint)
                Icon(Lucide.Undo2, null, Modifier.size(16.dp), skin.accentText())
                BannerAction("Undo", skin.accentText()) { c.undo(banner.previous, banner.reach) }
            }
            is Banner.Offer -> {
                StripText("I noticed your slips. Try a tiny fix?", Modifier.weight(1f), tint, 600)
                BannerAction("See", tint) { c.open("board") }
                BannerAction("Try it", skin.accentText(), c::tryOffer)
            }
            is Banner.Judge -> {
                StripText("Is typing easier with my small fix?", Modifier.weight(1f), tint, 600)
                BannerAction("No", tint, c::endTrial)
                BannerAction("Keep it", skin.accentText(), c::keepTrial)
            }
            is Banner.Update -> {
                StripText("Lafz ${banner.name} is ready. Update now?", Modifier.weight(1f), tint, 600)
                BannerAction("No", tint, c::dismissBanner)
                BannerAction("Yes", skin.accentText(), c::update)
            }
            is Banner.Info -> {
                StripText(banner.text, Modifier.weight(1f), tint)
                banner.route?.let { BannerAction("Open", skin.accentText()) { c.open(it) } }
            }
        }
        Box(Modifier.fillMaxHeight().width(40.dp).clickable(role = Role.Button, onClickLabel = "Dismiss", onClick = c::dismissBanner).semantics { contentDescription = "Dismiss" }, contentAlignment = Alignment.Center) {
            Icon(Lucide.X, null, Modifier.size(17.dp), tint)
        }
    }
}

@Composable
private fun BannerAction(label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight(700), fontFamily = LocalBodyFont.current, maxLines = 1)
    }
}
