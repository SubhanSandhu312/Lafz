package com.lafz.keyboard.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.lafz.keyboard.Graph
import com.lafz.keyboard.ui.Field
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.cover
import com.lafz.keyboard.ui.theme.Fonts
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.theme.Teal
import com.lafz.keyboard.ui.theme.ink

data class KeyboardStatus(val enabled: Boolean, val chosen: Boolean) {
    val ready get() = enabled && chosen

    companion object {
        fun of(context: Context): KeyboardStatus {
            val manager = context.getSystemService(InputMethodManager::class.java)
            val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
            return KeyboardStatus(manager.enabledInputMethodList.any { it.packageName == context.packageName }, current.startsWith(context.packageName + "/"))
        }
    }
}

internal val pale = Color(0xFFB9C9DC)
internal val onTeal = Color(0xFF04211F)

private enum class Leaf { Welcome, Account, Keyboard, Permissions, Ai }

@Composable
fun Onboarding(graph: Graph, status: KeyboardStatus, start: Int = 0) {
    val user by graph.account.user.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(start) }
    var granted by remember { mutableStateOf(false) }
    // Without a server there is no account page, and a logged-in user is past it.
    var leaf = Leaf.entries[page]
    if (leaf == Leaf.Account && (user != null || !graph.account.available)) leaf = Leaf.Keyboard
    fun next() { page = leaf.ordinal + 1 }
    fun finish(consent: Boolean) = graph.settings.update { it.copy(onboarded = true, aiConsent = consent) }

    Column(Modifier.fillMaxSize().cover().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 26.dp)) {
        AnimatedContent(leaf, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn() + slideInHorizontally { it / 5 } togetherWith fadeOut() }, label = "page") { p ->
            when (p) {
                Leaf.Welcome -> Welcome()
                Leaf.Account -> AccountForm(graph, Modifier.fillMaxSize())
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 20.dp), Arrangement.spacedBy(18.dp)) {
                    when (p) {
                        Leaf.Keyboard -> {
                            Text("Turn it on", color = Color.White, style = MaterialTheme.typography.displaySmall)
                            Text("Android asks you to confirm twice. It shows a standard warning for every keyboard that is not built in.", color = pale, style = MaterialTheme.typography.bodyLarge)
                            SetupSteps(status, dark = true)
                        }
                        Leaf.Permissions -> {
                            Text("Let Lafz help you", color = Color.White, style = MaterialTheme.typography.displaySmall)
                            Text("Each one turns on a feature. Typing works without them, and you can change them later under You.", color = pale, style = MaterialTheme.typography.bodyLarge)
                            PermissionSteps(dark = true, ask = true) { granted = it.all }
                        }
                        else -> {
                            Text("You decide what the AI sees", color = Color.White, style = MaterialTheme.typography.displaySmall)
                            listOf(
                                "Nothing is sent while you type. Text goes out only when you tap an AI button.",
                                "It is processed by Google Gemini, or by OpenRouter when Gemini is busy. Free AI services may keep requests to improve their models, so leave out secrets.",
                                "Password, card and banking fields switch the AI off by themselves.",
                                "History and people are encrypted on this phone. One tap deletes them all.",
                            ).forEach {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Lucide.Check, null, Modifier.padding(top = 3.dp).size(18.dp), Color(0xFF4FD8CC))
                                    Text(it, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
        // The account page has its own buttons.
        if (leaf != Leaf.Account) Column(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(6.dp)) {
            when (leaf) {
                Leaf.Welcome -> CoverButton("Get started", true, onClick = ::next)
                Leaf.Keyboard -> CoverButton(if (status.ready) "Continue" else "Do this later", status.ready, onClick = ::next)
                Leaf.Permissions -> CoverButton(if (granted) "Continue" else "Continue without the rest", granted, onClick = ::next)
                else -> {
                    CoverButton("Allow AI help", true) { finish(true) }
                    CoverButton("Use Lafz without AI", false) { finish(false) }
                }
            }
        }
    }
}

/** The report cover, brought to life: the word, three bubbles and the keys. It fills tall phones and scrolls on short ones. */
@Composable
private fun Welcome() = BoxWithConstraints(Modifier.fillMaxSize()) {
    Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(top = 12.dp, bottom = 22.dp), Arrangement.SpaceBetween) {
        Text("لفظ", color = Color.White, fontFamily = Fonts.nastaliq, fontWeight = FontWeight(700), fontSize = 76.sp, lineHeight = 170.sp)
        Column(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(12.dp)) {
            Text("A keyboard that knows who you are writing to.", color = Color.White, style = MaterialTheme.typography.displaySmall)
            Text("It fixes grammar, softens harsh messages and moves between Roman Urdu, Urdu and English, in every app.", color = pale, style = MaterialTheme.typography.bodyLarge)
        }
        LiveDemo()
        GhostKeys()
    }
}

@Composable
internal fun CoverButton(label: String, main: Boolean, dark: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(if (main) Teal else if (dark) Color(0x1FFFFFFF) else ink.sunken).clickable(role = Role.Button, onClick = onClick).padding(12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (main) onTeal else if (dark) Color.White else ink.text, style = MaterialTheme.typography.titleMedium)
    }
}

/** The faded key rows at the foot of the report cover, with the teal AI key. */
@Composable
private fun GhostKeys() {
    Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
        listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM").forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = if (r == 1) 14.dp else 0.dp), Arrangement.spacedBy(6.dp)) {
                if (r == 2) Spacer(Modifier.weight(0.6f))
                row.forEach { Key("$it", false, Modifier.weight(1f)) }
                if (r == 2) Key("AI", true, Modifier.weight(1.7f))
            }
        }
    }
}

@Composable
private fun Key(label: String, main: Boolean, modifier: Modifier) = Box(modifier.height(42.dp).clip(RoundedCornerShape(8.dp)).background(if (main) Teal else Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
    Text(label, color = if (main) onTeal else Color(0x80FFFFFF), fontWeight = FontWeight(if (main) 700 else 500), fontSize = 15.sp)
}

@Composable
fun SetupSteps(status: KeyboardStatus, dark: Boolean) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Step(1, "Enable Lafz", "Switch it on in the keyboard list", status.enabled, true, dark) { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        Step(2, "Choose Lafz", "Make it the keyboard you type with", status.chosen, status.enabled, dark) { context.getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
    }
}

@Composable
internal fun Step(number: Int, title: String, about: String, done: Boolean, open: Boolean, dark: Boolean, onClick: () -> Unit) {
    val text = if (dark) Color.White else ink.text
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (dark) Color(0x1FFFFFFF) else ink.surface).clickable(open, role = Role.Button, onClick = onClick).padding(18.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (done) Teal else if (dark) Color(0x29FFFFFF) else ink.sunken), contentAlignment = Alignment.Center) {
            if (done) Icon(Lucide.Check, "Done", Modifier.size(20.dp), onTeal) else Text("$number", color = text, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = text, style = MaterialTheme.typography.titleMedium)
            Text(if (done) "Done" else about, color = if (dark) pale else ink.soft, style = MaterialTheme.typography.bodyMedium)
        }
        if (!done && open) Box(Modifier.clip(RoundedCornerShape(11.dp)).background(if (dark || ink.dark) Teal else Navy).padding(horizontal = 14.dp, vertical = 9.dp)) { Text("Open", color = if (dark || ink.dark) onTeal else Color.White, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
fun SetupScreen(status: KeyboardStatus, nav: Nav) {
    var test by remember { mutableStateOf("") }
    Page("Keyboard setup", nav::back) {
        Lead(if (status.ready) "Lafz is your keyboard. Try it here." else "Two quick steps, then Lafz works in every app.")
        SetupSteps(status, dark = false)
        Heading("Permissions")
        PermissionSteps(dark = false)
        Field(test, { test = it }, "Tap here and type: kal 5 km to miles", label = "Practice", minHeight = 110.dp)
    }
}
