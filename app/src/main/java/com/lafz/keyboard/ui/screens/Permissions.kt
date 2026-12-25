package com.lafz.keyboard.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lafz.keyboard.ui.theme.ink

data class Permissions(val mic: Boolean, val notes: Boolean, val overlay: Boolean, val reads: Boolean) {
    val all get() = mic && notes && overlay && reads

    companion object {
        fun of(context: Context) = Permissions(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PERMISSION_GRANTED,
            NotificationManagerCompat.from(context).areNotificationsEnabled(),
            Settings.canDrawOverlays(context),
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
        )
    }
}

/**
 * Everything Lafz can use, one step each. With [ask] the two plain questions are asked straight away.
 * The other two are switches in Android's settings, which only the user can turn on.
 */
@Composable
fun PermissionSteps(dark: Boolean, ask: Boolean = false, onChange: (Permissions) -> Unit = {}) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Permissions.of(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    // Set when a settings switch was opened but is still off afterwards.
    var tried by rememberSaveable { mutableStateOf(false) }
    fun look() { now = Permissions.of(context); onChange(now) }
    LifecycleResumeEffect(Unit) { look(); onPauseOrDispose { } }

    fun page(action: String, ours: Boolean = true) = context.startActivity(if (ours) Intent(action, Uri.parse("package:${context.packageName}")) else Intent(action))
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        look()
        // After two refusals Android stops showing the question, and only the app's settings page is left.
        if (answers.size == 1 && answers.values.none { it } && (context as? Activity)?.shouldShowRequestPermissionRationale(answers.keys.first()) == false) page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
    val notes = Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }
    LaunchedEffect(ask) {
        if (!ask || asked) return@LaunchedEffect
        asked = true
        listOfNotNull(Manifest.permission.RECORD_AUDIO.takeIf { !now.mic }, notes.takeIf { !now.notes }).takeIf { it.isNotEmpty() }?.let { launcher.launch(it.toTypedArray()) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Step(1, "Microphone", "To type with your voice", now.mic, true, dark) { launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }
        Step(2, "Notifications", "To show you reply suggestions", now.notes, true, dark) {
            if (notes != null) launcher.launch(arrayOf(notes)) else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        Step(3, "Show over other apps", "For the floating bubble", now.overlay, true, dark) { tried = true; page(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
        Step(4, "Read notifications", "To suggest replies to new messages", now.reads, true, dark) { tried = true; page(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, ours = false) }
        if (tried && Build.VERSION.SDK_INT >= 33 && !(now.overlay && now.reads)) {
            Text(
                "Is a switch grey, or does Android say “Restricted setting”? Open the Lafz app info, tap the three dots at the top, choose “Allow restricted settings”, then try again.",
                color = if (dark) Color.White else ink.text, style = MaterialTheme.typography.bodyMedium,
            )
            CoverButton("Open app info", false, dark) { page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }
        }
    }
}
