package com.lafz.keyboard.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.BuildConfig
import com.lafz.keyboard.R
import com.lafz.keyboard.service.BubbleService
import com.lafz.keyboard.ui.PageFragment
import com.lafz.keyboard.ui.Row
import com.lafz.keyboard.ui.RowAdapter
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.theme.skin

/** The fourth tab: the user's name and the way to every setting. */
class YouFragment : PageFragment(R.layout.fragment_you) {
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        show()
        if (allowed) { if (!listens()) openListener() }
        // Android no longer shows the question, so only its settings page can turn this on.
        else if (Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotes()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.padForBars(top = true, bottom = false)
        val etName: EditText = view.findViewById(R.id.etName)
        etName.setText(graph.settings.now.name)
        etName.doAfterTextChanged { text -> graph.settings.update { it.copy(name = text.toString()) } }
        watch(graph.settings.listeners) { show() }
        watch(graph.account.listeners) { show() }
        watch(graph.updates.listeners) { show() }
    }

    /** The user may come back from the settings of Android, where the permissions are changed. */
    override fun onResume() {
        super.onResume()
        show()
    }

    // Replies need two permissions: reading chat notifications, and showing the offer.
    private fun listens() = requireContext().packageName in NotificationManagerCompat.getEnabledListenerPackages(requireContext())
    private fun shows() = NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()
    private fun openListener() = startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    private fun openNotes() = startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName))

    private fun show() {
        val view = view ?: return
        val rvKeyboard: RecyclerView = view.findViewById(R.id.rvKeyboard)
        val rvHelpers: RecyclerView = view.findViewById(R.id.rvHelpers)
        val rvApp: RecyclerView = view.findViewById(R.id.rvApp)
        val prefs = graph.settings.now
        val user = graph.account.user
        val release = graph.updates.state.release

        rvKeyboard.adapter = RowAdapter(listOf(
            Row(R.drawable.ic_palette, "Keyboard look", skin(prefs.theme).name, 2, "look"),
            Row(R.drawable.ic_scaling, "My keyboard", "Move keys, change sizes, earlier versions", 6, "board"),
            Row(R.drawable.ic_accessibility, "Accessibility", "Bigger keys, easier font, voice first", 1, "access"),
            Row(R.drawable.ic_keyboard, "Typing", "Autocorrect, key pop-up, vibration, warnings", 0, "typing"),
            Row(R.drawable.ic_square_slash, "Templates and marketplace", "Shortcuts like /email", 4, "templates"),
            Row(R.drawable.ic_feather, "My writing style", if (prefs.styleNote.isBlank()) "Teach Lafz to sound like you" else "Learned from your messages", 3, "style"),
        )) { main.open(it.route) }

        val bubble = if (BubbleService.running) "On. Tap it over any app" else "Help over any app, with any keyboard"
        val replies = if (!listens()) "Needs notification access" else if (!shows()) "Tap to let Lafz show its offers" else "On"
        rvHelpers.adapter = RowAdapter(listOf(
            Row(R.drawable.ic_picture_in_picture_2, "Floating bubble", bubble, 7, "bubble"),
            Row(R.drawable.ic_bell_ring, "Replies from notifications", replies, 6, "replies"),
        )) { if (it.route == "bubble") switchBubble() else switchReplies() }

        val rows = ArrayList<Row>()
        if (user != null) rows.add(Row(R.drawable.ic_user_round, "Account", user.email, 5, "account"))
        rows.add(Row(R.drawable.ic_shield_check, "Privacy", "What is sent, what stays, delete everything", 5, "privacy"))
        rows.add(Row(R.drawable.ic_history, "History", "Only on this phone, encrypted", 5, "history"))
        rows.add(Row(R.drawable.ic_cpu, "AI engine", "Gemini, with OpenRouter as backup", 5, "engine"))
        rows.add(Row(R.drawable.ic_keyboard, "Keyboard setup", "Turn on Lafz and its permissions", 5, "setup"))
        rows.add(
            if (release != null) Row(R.drawable.ic_download, "Updates", "Lafz ${release.name} is ready to install", 0, "update")
            else Row(R.drawable.ic_download, "Updates", "You have version ${BuildConfig.VERSION_NAME}", 5, "update"),
        )
        rvApp.adapter = RowAdapter(rows) { main.open(it.route) }
    }

    private fun switchBubble() {
        val context = requireContext()
        if (BubbleService.running) BubbleService.stop(context)
        else if (!Settings.canDrawOverlays(context)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        else BubbleService.start(context)
        // The service needs a moment to start or stop.
        view?.postDelayed({ if (isAdded) show() }, 300)
    }

    private fun switchReplies() {
        if (shows()) openListener()
        else if (Build.VERSION.SDK_INT >= 33) askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openNotes()
    }
}
