package com.lafz.keyboard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.lafz.keyboard.Graph
import com.lafz.keyboard.data.AccountException
import com.lafz.keyboard.ui.Heading
import com.lafz.keyboard.ui.Lead
import com.lafz.keyboard.ui.MainButton
import com.lafz.keyboard.ui.Nav
import com.lafz.keyboard.ui.Note
import com.lafz.keyboard.ui.Page
import com.lafz.keyboard.ui.SoftButton
import com.lafz.keyboard.ui.cover
import com.lafz.keyboard.ui.theme.ink
import kotlinx.coroutines.launch

/** The whole screen when Lafz is set up but nobody is logged in. */
@Composable
fun SignInScreen(graph: Graph) = Column(Modifier.fillMaxSize().cover().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 26.dp)) { AccountForm(graph, Modifier.weight(1f)) }

/** Sign up or log in. The person moves on by themselves once the account is there. */
@Composable
fun AccountForm(graph: Graph, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var newcomer by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf(graph.settings.now.name) }
    var email by rememberSaveable { mutableStateOf("") }
    // A password is never written to the saved screen state.
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go() {
        if (busy) return
        error = when {
            newcomer && name.isBlank() -> "Enter your name."
            !Regex("""[^\s@]+@[^\s@]+\.[^\s@]{2,}""").matches(email.trim()) -> "Enter a valid email address."
            password.length < 8 && newcomer -> "Use at least 8 characters for the password."
            password.isEmpty() -> "Enter your password."
            else -> null
        }
        if (error != null) return
        busy = true
        focus.clearFocus()
        scope.launch {
            try {
                if (newcomer) graph.account.signUp(name, email, password) else graph.account.logIn(email, password)
            } catch (e: AccountException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 18.dp), Arrangement.spacedBy(16.dp)) {
        Text(if (newcomer) "Make your account" else "Welcome back", color = Color.White, style = MaterialTheme.typography.displaySmall)
        Text(if (newcomer) "Your keyboard look and name come with you to any phone." else "Log in with your email and password.", color = pale, style = MaterialTheme.typography.bodyLarge)
        val move = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { go() })
        if (newcomer) CoverField("Name", name, { name = it.take(60) }, KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), move, ContentType.PersonFullName)
        CoverField("Email", email, { email = it.take(254) }, KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), move, ContentType.EmailAddress)
        CoverField("Password", password, { password = it.take(200) }, KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), move, if (newcomer) ContentType.NewPassword else ContentType.Password, secret = true, note = if (newcomer) "At least 8 characters" else null)
        error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color(0xFFFFB4AE), style = MaterialTheme.typography.bodyLarge) }
        CoverButton(if (busy) "One moment…" else if (newcomer) "Sign up" else "Log in", true, onClick = ::go)
        CoverButton(if (newcomer) "I already have an account" else "I am new here", false) { newcomer = !newcomer; error = null }
        Text(
            if (newcomer) "The Lafz team can see your name, email, phone model, chosen look and how often you use the app. Your messages, history and people are never saved there."
            else "Forgot your password? Ask the Lafz team for a new one.",
            color = pale, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun CoverField(label: String, value: String, onValue: (String) -> Unit, keys: KeyboardOptions, actions: KeyboardActions, kind: ContentType, secret: Boolean = false, note: String? = null) {
    var shown by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = pale, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().clip(shape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x5CFFFFFF), shape), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value, onValue, Modifier.weight(1f).semantics { contentDescription = label; contentType = kind },
                singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White), cursorBrush = SolidColor(Color.White),
                keyboardOptions = keys, keyboardActions = actions,
                visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
                decorationBox = { inner -> Box(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp), Alignment.CenterStart) { inner() } },
            )
            if (secret) Box(Modifier.size(54.dp).clip(shape).clickable(role = Role.Button) { shown = !shown }, Alignment.Center) {
                Icon(if (shown) Lucide.EyeOff else Lucide.Eye, if (shown) "Hide password" else "Show password", Modifier.size(20.dp), Color.White)
            }
        }
        note?.let { Text(it, color = pale, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun AccountScreen(graph: Graph, nav: Nav) {
    val user by graph.account.user.collectAsState()
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun run(done: String?, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            said = try { block(); done?.let { it to true } } catch (e: AccountException) { e.message!! to false }
            busy = false
        }
    }
    Page("Account", nav::back) {
        user?.let { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Heading(it.name); Lead(it.email) } }
        Lead("The Lafz team can see your name, email, phone model, chosen look and how often you use the app. Your messages, history and people are never saved with your account.")
        said?.let { (text, good) -> Note(text, if (good) ink.teal else ink.danger) }
        Heading("Change password")
        SecretField(current, { current = it }, "Current password")
        SecretField(next, { next = it }, "New password, at least 8 characters")
        MainButton(if (busy) "One moment…" else "Change password", Modifier.fillMaxWidth(), enabled = !busy && current.isNotEmpty() && next.length >= 8) {
            run("Your password is changed. Other phones have to log in again.") { graph.account.changePassword(current, next); current = ""; next = "" }
        }
        SoftButton("Log out", Modifier.fillMaxWidth(), Lucide.LogOut) { run(null) { graph.account.logOut() } }
        SoftButton("Delete my account", Modifier.fillMaxWidth(), tint = ink.danger) { deleting = true }
    }
    if (deleting) AlertDialog(
        { deleting = false }, containerColor = ink.surface,
        title = { Text("Delete your account?", style = MaterialTheme.typography.titleLarge) },
        text = { Text("Your name, email and look are removed from the Lafz server. It cannot be undone. History and people on this phone stay until you delete them in Privacy.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton({ deleting = false; run(null) { graph.account.delete() } }) { Text("Delete account", color = ink.danger, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Keep it", color = ink.text, style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
private fun SecretField(value: String, onValue: (String) -> Unit, label: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val shape = RoundedCornerShape(18.dp)
    Text(label, color = ink.soft, style = MaterialTheme.typography.labelMedium)
    BasicTextField(
        value, { onValue(it.take(200)) }, Modifier.fillMaxWidth().clip(shape).background(ink.surface).border(1.dp, ink.line, shape).semantics { contentDescription = label },
        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink.text), cursorBrush = SolidColor(ink.teal),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(),
        decorationBox = { inner -> Box(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp), Alignment.CenterStart) { inner() } },
    )
}
