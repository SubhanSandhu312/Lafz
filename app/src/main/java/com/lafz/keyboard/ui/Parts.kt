@file:OptIn(ExperimentalLayoutApi::class)

package com.lafz.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Volume2
import com.lafz.keyboard.ui.theme.Amber
import com.lafz.keyboard.ui.theme.Coral
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.theme.SmartText
import com.lafz.keyboard.ui.theme.Teal
import com.lafz.keyboard.ui.theme.Violet
import com.lafz.keyboard.ui.theme.ink
import com.lafz.keyboard.ui.theme.smartStyle

private val type @Composable get() = MaterialTheme.typography

/** Navy with the overlapping circles from the report cover. */
fun Modifier.cover() = drawBehind {
    drawRect(Navy)
    val w = size.width
    drawCircle(Teal.copy(alpha = 0.32f), w * 0.36f, Offset(w * 0.94f, w * 0.06f))
    drawCircle(Violet.copy(alpha = 0.45f), w * 0.17f, Offset(w * 0.86f, w * 0.40f))
    drawCircle(Coral.copy(alpha = 0.22f), w * 0.20f, Offset(w * 0.02f, w * 0.62f))
    drawCircle(Amber.copy(alpha = 0.30f), w * 0.05f, Offset(w * 0.61f, w * 0.055f))
}

@Composable
fun Page(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(ink.bg).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Lucide.ArrowLeft, "Back", onBack)
            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, style = type.titleLarge, maxLines = 1)
            action?.invoke()
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 6.dp), Arrangement.spacedBy(16.dp)) {
            content()
            Spacer(Modifier.height(20.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = ink.text) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(21.dp), tint)
    }
}

@Composable
fun Lead(text: String) = Text(text, color = ink.soft, style = type.bodyLarge)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = type.titleLarge)

/** A rounded group of rows. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink.surface), content = content)

@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val fill by animateColorAsState(if (!enabled) ink.sunken else if (danger) ink.danger else if (ink.dark) Teal else Navy, label = "fill")
    val tint = if (!enabled) ink.soft else if (ink.dark) Navy else Color.White
    Row(
        modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).background(fill).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.padding(end = 10.dp).size(19.dp), tint) }
        Text(label, color = tint, style = type.labelLarge)
    }
}

@Composable
fun SoftButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color = ink.text, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(ink.sunken).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.padding(end = 8.dp).size(17.dp), tint) }
        Text(label, color = tint, style = type.labelLarge, maxLines = 1)
    }
}

@Composable
fun <T> Picks(items: List<T>, chosen: T?, label: (T) -> String, hue: Color = ink.teal, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val on = item == chosen
            val fill by animateColorAsState(if (on) hue else ink.surface, label = "pick")
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(13.dp)).background(fill).border(1.dp, if (on) hue else ink.line, RoundedCornerShape(13.dp))
                    .clickable(role = Role.RadioButton) { onPick(item) }.semantics { selected = on }.padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(item), color = if (on) (if (ink.dark) Navy else Color.White) else ink.text, style = type.labelLarge) }
        }
    }
}

@Composable
fun Field(value: String, onValue: (String) -> Unit, hint: String, modifier: Modifier = Modifier, label: String? = null, minHeight: Dp = 54.dp, single: Boolean = false, code: Boolean = false, content: (@Composable RowScope.() -> Unit)? = null) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        label?.let { Text(it, style = type.labelMedium, color = ink.soft) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ink.surface).border(1.dp, ink.line, RoundedCornerShape(18.dp))) {
            BasicTextField(
                value, onValue, Modifier.fillMaxWidth().semantics { contentDescription = label ?: hint },
                textStyle = if (code) type.bodyMedium.copy(color = ink.text, fontFamily = FontFamily.Monospace) else smartStyle(value, type.bodyLarge.copy(color = ink.text)), cursorBrush = SolidColor(ink.teal), singleLine = single,
                keyboardOptions = if (code) KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false) else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { inner ->
                    // Full width, so that Urdu starts from the right edge.
                    Box(Modifier.fillMaxWidth().heightIn(min = minHeight).padding(horizontal = 16.dp, vertical = 14.dp)) {
                        if (value.isEmpty()) Text(hint, color = ink.soft, style = type.bodyLarge)
                        Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { inner() }
                    }
                },
            )
            content?.let { Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, content = it) }
        }
    }
}

@Composable
fun Tile(icon: ImageVector, hue: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(ink.wash(hue)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * 0.48f), hue) }
}

@Composable
fun RowItem(icon: ImageVector?, title: String, about: String? = null, hue: Color = ink.teal, end: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        icon?.let { Tile(it, hue) }
        Column(Modifier.weight(1f)) {
            Text(title, style = type.titleMedium)
            about?.let { Text(it, color = ink.soft, style = type.bodyMedium) }
        }
        if (end != null) end() else Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), ink.soft)
    }
}

@Composable
fun ToggleRow(title: String, about: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }.semantics(mergeDescendants = true) { toggleableState = ToggleableState(on) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type.titleMedium)
            about?.let { Text(it, color = ink.soft, style = type.bodyMedium) }
        }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = ink.teal, checkedThumbColor = if (ink.dark) Navy else Color.White, uncheckedTrackColor = ink.sunken, uncheckedBorderColor = ink.soft, uncheckedThumbColor = ink.soft))
    }
}

/** An AI answer with copy, share and read aloud. */
@Composable
fun Answer(text: String, label: String? = null, speak: ((String) -> Unit)? = null, use: (() -> Unit)? = null, extra: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    Group {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp)) {
            label?.let { Text(it, Modifier.padding(bottom = 4.dp), color = ink.teal, style = type.labelMedium) }
            SmartText(text, Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Lucide.Copy, "Copy", { copy(context, text) }, ink.soft)
            IconBtn(Lucide.Share2, "Share", { share(context, text) }, ink.soft)
            speak?.let { IconBtn(Lucide.Volume2, "Read aloud", { it(text) }, ink.soft) }
            extra?.invoke()
            Spacer(Modifier.weight(1f))
            use?.let { Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = it).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text("Use this", color = ink.teal, style = type.labelLarge) } }
        }
    }
}

/** Code keeps its own lines: a long one scrolls sideways instead of wrapping. */
@Composable
fun CodeAnswer(text: String) {
    val context = LocalContext.current
    Group {
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(18.dp)) {
            SelectionContainer { Text(text, style = type.bodyMedium.copy(fontFamily = FontFamily.Monospace), softWrap = false) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            IconBtn(Lucide.Copy, "Copy", { copy(context, text) }, ink.soft)
            IconBtn(Lucide.Share2, "Share", { share(context, text) }, ink.soft)
        }
    }
}

@Composable
fun Note(text: String, tone: Color = ink.teal, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ink.wash(tone)).padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).padding(vertical = 7.dp), style = type.bodyMedium)
        action?.let { Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(it, color = tone, style = type.labelLarge) } }
    }
}

@Composable
fun Blank(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Tile(icon, ink.teal, 56.dp)
        Text(text, Modifier.widthIn(max = 280.dp), color = ink.soft, style = type.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Lafz", text))
}

fun share(context: Context, text: String) {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
