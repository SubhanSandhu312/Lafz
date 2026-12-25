package com.lafz.keyboard.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Flame
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PenLine
import com.composables.icons.lucide.Quote
import com.composables.icons.lucide.ScanText
import com.composables.icons.lucide.ShieldAlert
import com.lafz.keyboard.Graph
import com.lafz.keyboard.data.Stats
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Tile
import com.lafz.keyboard.ui.cover
import com.lafz.keyboard.ui.theme.Coral
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.Teal
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(graph: Graph, nav: Nav, keyboardReady: Boolean) {
    val prefs by graph.settings.prefs.collectAsState()
    val stats by graph.store.stats.collectAsState()
    Column(Modifier.fillMaxSize().background(ink.bg).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)).cover().statusBarsPadding().padding(horizontal = 24.dp).padding(top = 18.dp, bottom = 26.dp)) {
            Text(if (prefs.name.isBlank()) "Assalam-o-Alaikum" else "Salam, ${prefs.name}", color = Color(0xFFB9C9DC), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Text("Say it clearly,\nin your own voice.", color = Color.White, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(24.dp))
            LiveDemo()
            Spacer(Modifier.height(22.dp))
            HeroButton(if (keyboardReady) "Open writing studio" else "Turn on the keyboard", if (keyboardReady) Lucide.PenLine else Lucide.Keyboard) { nav.open(if (keyboardReady) "studio" else "setup") }
        }

        Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp), Arrangement.spacedBy(28.dp)) {
            val update by graph.updates.state.collectAsState()
            update.release?.let { r -> Note("Lafz ${r.name} is ready. ${r.notes.firstOrNull().orEmpty()}", action = "Update") { nav.open("update") } }
            Week(stats)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading("Try one now")
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Shortcut(Lucide.Quote, "Shayari", "Couplets for your mood", ink.hues[3], Modifier.weight(1f)) { nav.open("tool/shayari") }
                    Shortcut(Lucide.ScanText, "Scan a photo", "Turn it into text", ink.hues[1], Modifier.weight(1f)) { nav.open("scan") }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Shortcut(Lucide.ShieldAlert, "Is it a scam?", "Check before you tap", ink.hues[7], Modifier.weight(1f)) { nav.open("scam") }
                    Shortcut(Lucide.PenLine, "Studio", "Rewrite, fix, convert", ink.hues[0], Modifier.weight(1f)) { nav.open("studio") }
                }
            }
            Spacer(Modifier.height(90.dp))
        }
    }
}

@Composable
private fun HeroButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(Teal).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), Color(0xFF04211F))
        Text(label, Modifier.weight(1f), color = Color(0xFF04211F), style = MaterialTheme.typography.titleMedium)
        Icon(Lucide.ArrowRight, null, Modifier.size(20.dp), Color(0xFF04211F))
    }
}

private val demos = listOf(
    Triple("Salam sir, kindly review my draft.", "Might sound abrupt. Try a softer version?", "Dear Sir, I would be grateful if you could review my draft."),
    Triple("kal meeting hai time pe ana", "Roman Urdu found. Send it in Urdu?", "کل میٹنگ ہے، براہِ کرم وقت پر آ جائیے گا۔"),
    Triple("why havent you replied yet", "This can sound pushy. Try a softer version?", "Hi! Just checking in. Did you get a chance to see my message?"),
)

/** The three bubbles from the report cover, played as a live conversation. */
@Composable
fun LiveDemo() {
    val still = LocalInspectionMode.current
    var index by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(if (still) 3 else 0) }
    if (!still) LaunchedEffect(Unit) {
        while (true) {
            step = 0; delay(350)
            step = 1; delay(1300)
            step = 2; delay(1500)
            step = 3; delay(4200)
            step = 0; delay(260)
            index = (index + 1) % demos.size
        }
    }
    val (draft, warning, better) = demos[index]
    Column(Modifier.fillMaxWidth().height(176.dp).semantics { contentDescription = "Example. Draft: $draft Lafz suggests: $better" }, Arrangement.spacedBy(9.dp)) {
        Bubble(step >= 1, draft, Color.White, Navy, Alignment.Start)
        Bubble(step >= 2, warning, Coral, Color(0xFF3B0A0A), Alignment.End, 600)
        Bubble(step >= 3, better, Teal, Color(0xFF04211F), Alignment.Start, 500)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Bubble(show: Boolean, text: String, fill: Color, tint: Color, side: Alignment.Horizontal, weight: Int = 500) {
    AnimatedVisibility(show, Modifier.align(side), enter = fadeIn(tween(220)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 2 } + scaleIn(tween(320), 0.94f), exit = androidx.compose.animation.fadeOut(tween(200))) {
        Box(Modifier.widthIn(max = 288.dp).clip(RoundedCornerShape(16.dp)).background(fill).padding(horizontal = 14.dp, vertical = 9.dp)) {
            SmartText(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight(weight), fontSize = 15.sp), color = tint)
        }
    }
}

@Composable
private fun Week(stats: Stats) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("${stats.wordsThisWeek}", style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = 0.sp))
                Text(if (stats.wordsThisWeek == 1) "word polished this week" else "words polished this week", color = ink.soft, style = MaterialTheme.typography.bodyLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Lucide.Flame, null, Modifier.size(20.dp), if (stats.streak > 0) ink.hues[7] else ink.soft)
                Text(if (stats.streak == 0) "Start a streak" else "${stats.streak} day streak", style = MaterialTheme.typography.titleMedium)
            }
        }
        WeekBars(stats)
    }
}

/** One series, one hue. The best day carries its number; tapping any bar shows that day instead. */
@Composable
private fun WeekBars(stats: Stats) {
    val best = stats.week.maxOf { it.words }
    var picked by remember { mutableStateOf<Int?>(null) }
    val grow = remember { Animatable(if (best == 0) 1f else 0f) }
    LaunchedEffect(best) { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val shown = picked ?: stats.week.indexOfLast { it.words == best }
    Row(Modifier.fillMaxWidth().height(132.dp), Arrangement.spacedBy(2.dp)) {
        stats.week.forEachIndexed { i, day ->
            val date = LocalDate.ofEpochDay(day.day)
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { picked = if (picked == i) null else i }
                    .semantics { contentDescription = "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}: ${day.words} words" },
                Arrangement.Bottom, Alignment.CenterHorizontally,
            ) {
                if (i == shown && best > 0) Text("${day.words}", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                val share = if (best == 0) 0f else day.words / best.toFloat()
                Box(
                    Modifier.width(24.dp).height((3 + 78 * share * grow.value).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (day.words == 0) ink.line else if (picked == null || picked == i) ink.teal else ink.teal.copy(alpha = 0.45f)),
                )
                Spacer(Modifier.height(6.dp))
                Text(if (i == 6) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), color = if (i == 6) ink.text else ink.soft, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Shortcut(icon: ImageVector, title: String, about: String, hue: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = 132.dp).clip(RoundedCornerShape(22.dp)).background(ink.surface).clickable(role = Role.Button, onClick = onClick).padding(16.dp)) {
        Tile(icon, hue)
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(about, color = ink.soft, style = MaterialTheme.typography.bodyMedium)
    }
}
