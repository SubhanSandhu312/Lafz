package com.lafz.keyboard

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.composables.icons.lucide.House
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserRound
import com.composables.icons.lucide.UsersRound
import com.lafz.keyboard.service.Speaker
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.screens.AccessScreen
import com.lafz.keyboard.ui.screens.AccountScreen
import com.lafz.keyboard.ui.screens.BoardScreen
import com.lafz.keyboard.ui.screens.ConvertScreen
import com.lafz.keyboard.ui.screens.EngineScreen
import com.lafz.keyboard.ui.screens.FontsScreen
import com.lafz.keyboard.ui.screens.HistoryScreen
import com.lafz.keyboard.ui.screens.HomeScreen
import com.lafz.keyboard.ui.screens.KeyboardStatus
import com.lafz.keyboard.ui.screens.LookScreen
import com.lafz.keyboard.ui.screens.Onboarding
import com.lafz.keyboard.ui.screens.PeopleScreen
import com.lafz.keyboard.ui.screens.PrivacyScreen
import com.lafz.keyboard.ui.screens.ScamScreen
import com.lafz.keyboard.ui.screens.ScanScreen
import com.lafz.keyboard.ui.screens.SetupScreen
import com.lafz.keyboard.ui.screens.SignInScreen
import com.lafz.keyboard.ui.screens.StudioContent
import com.lafz.keyboard.ui.screens.StyleScreen
import com.lafz.keyboard.ui.screens.TemplatesScreen
import com.lafz.keyboard.ui.screens.ToolScreen
import com.lafz.keyboard.ui.screens.ToolsScreen
import com.lafz.keyboard.ui.screens.TypingScreen
import com.lafz.keyboard.ui.screens.UpdateQuestion
import com.lafz.keyboard.ui.screens.UpdateScreen
import com.lafz.keyboard.ui.screens.YouScreen
import com.lafz.keyboard.ui.theme.LafzTheme
import com.lafz.keyboard.ui.theme.Navy
import com.lafz.keyboard.ui.theme.Teal
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val nav = Nav()
    private var status by mutableStateOf(KeyboardStatus(false, false))
    private val speaker by lazy { Speaker(this) }
    private val voice by lazy { Voice(this) }
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) follow(intent)
        lifecycleScope.launch { graph.rates.refresh() }
        if (savedInstanceState == null) lifecycleScope.launch { graph.account.report(opened = true) }
        lifecycleScope.launch { graph.updates.check() }
        setContent {
            val prefs by graph.settings.prefs.collectAsState()
            val user by graph.account.user.collectAsState()
            val signIn = graph.account.available && user == null
            val covered = !prefs.onboarded || signIn
            LafzTheme(easyFont = prefs.dyslexiaFont) {
                val dark = isSystemInDarkTheme()
                val overNavy = covered || nav.current == Nav.HOME
                LaunchedEffect(overNavy, covered, dark) {
                    enableEdgeToEdge(
                        if (overNavy || dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        if (covered || dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    )
                }
                LaunchedEffect(nav.current) { speaker.stop() }
                if (!prefs.onboarded) Onboarding(graph, status)
                else if (signIn) SignInScreen(graph)
                else AppShell(graph, nav, status, speaker::say, voice) { askMic.launch(Manifest.permission.RECORD_AUDIO) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onResume() {
        super.onResume()
        status = KeyboardStatus.of(this)
        lifecycleScope.launch { graph.account.catchUp() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The keyboard picker is a dialog, so focus is the only signal that a choice was made.
        if (hasFocus) status = KeyboardStatus.of(this)
    }

    override fun onPause() {
        speaker.stop()
        super.onPause()
    }

    override fun onDestroy() {
        voice.release()
        speaker.close()
        super.onDestroy()
    }

    private fun follow(intent: Intent?) {
        when (val route = intent?.getStringExtra(ROUTE)) {
            null -> Unit
            "mic" -> askMic.launch(Manifest.permission.RECORD_AUDIO)
            in ROUTES -> nav.open(route!!)
        }
    }

    companion object {
        const val ROUTE = "route"
        /** Only these can be opened from outside, because the launcher activity is exported. */
        private val ROUTES = setOf("tools", "people", "you", "scan", "scam", "templates", "privacy", "setup", "studio", "board", "update", "update/now")
    }
}

@Composable
fun AppShell(graph: Graph, nav: Nav, status: KeyboardStatus, speak: (String) -> Unit, voice: Voice?, askMic: () -> Unit) {
    BackHandler(nav.canGoBack || nav.current != Nav.HOME) { nav.back() }
    Box(Modifier.fillMaxSize().background(ink.bg)) {
        AnimatedContent(
            nav.current, Modifier.fillMaxSize(),
            transitionSpec = {
                val side = if (nav.forward) 1 else -1
                val tabs = targetState in Nav.tabs && initialState in Nav.tabs
                (if (tabs) fadeIn(tween(180)) else fadeIn(tween(200)) + slideInHorizontally(tween(260)) { side * it / 12 }) togetherWith fadeOut(tween(110))
            },
            label = "screen",
        ) { route -> Route(route, graph, nav, status, speak, voice, askMic) }
        if (nav.current in Nav.tabs) TabBar(nav, Modifier.align(Alignment.BottomCenter))
        UpdateQuestion(graph, nav)
    }
}

@Composable
private fun Route(route: String, graph: Graph, nav: Nav, status: KeyboardStatus, speak: (String) -> Unit, voice: Voice?, askMic: () -> Unit) {
    when (route) {
        "tools" -> ToolsScreen(nav)
        "people" -> PeopleScreen(graph)
        "you" -> YouScreen(graph, nav)
        "studio" -> Page("Writing studio", nav::back) { StudioContent(graph, "", speak, voice, askMic) }
        "scan" -> ScanScreen(graph, nav, speak)
        "scam" -> ScamScreen(graph, nav)
        "fonts" -> FontsScreen(nav)
        "convert" -> ConvertScreen(nav)
        "templates" -> TemplatesScreen(graph, nav)
        "look" -> LookScreen(graph, nav)
        "access" -> AccessScreen(graph, nav)
        "typing" -> TypingScreen(graph, nav)
        "style" -> StyleScreen(graph, nav)
        "privacy" -> PrivacyScreen(graph, nav)
        "history" -> HistoryScreen(graph, nav)
        "account" -> AccountScreen(graph, nav)
        "engine" -> EngineScreen(graph, nav)
        "setup" -> SetupScreen(status, nav)
        "board" -> BoardScreen(graph, nav)
        "update", "update/now" -> UpdateScreen(graph, nav, start = route == "update/now")
        else -> if (route.startsWith("tool/")) ToolScreen(route.removePrefix("tool/"), graph, nav, speak) else HomeScreen(graph, nav, status.ready)
    }
}

@Composable
private fun TabBar(nav: Nav, modifier: Modifier) {
    val icons = listOf(Lucide.House to "Home", Lucide.LayoutGrid to "Tools", Lucide.UsersRound to "People", Lucide.UserRound to "You")
    Row(
        modifier.background(Brush.verticalGradient(listOf(ink.bg.copy(alpha = 0f), ink.bg.copy(alpha = 0.92f), ink.bg))).padding(top = 22.dp).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (ink.dark) Color(0xFF16345C) else Navy).height(66.dp).padding(horizontal = 7.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        icons.forEachIndexed { i, (icon, label) ->
            val on = nav.current == Nav.tabs[i]
            Row(
                Modifier.weight(if (on) 1.7f else 1f).height(52.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Teal else Color.Transparent)
                    .clickable(role = Role.Tab, onClickLabel = label) { nav.open(Nav.tabs[i]) }.semantics { selected = on },
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                val tint = if (on) Color(0xFF04211F) else Color(0xFFC6D3E3)
                Icon(icon, label, Modifier.size(21.dp), tint)
                if (on) Text(label, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}
