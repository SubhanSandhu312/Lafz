package com.lafz.keyboard.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.lafz.keyboard.R
import com.lafz.keyboard.ui.showIf

/** Is Lafz switched on in Android's list of keyboards, and is it the one in use? */
data class KeyboardStatus(val enabled: Boolean, val chosen: Boolean) {
    val ready get() = enabled && chosen

    companion object {
        fun of(context: Context): KeyboardStatus {
            val manager = context.getSystemService(InputMethodManager::class.java)
            val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
            val enabled = manager.enabledInputMethodList.any { it.packageName == context.packageName }
            return KeyboardStatus(enabled, current.startsWith(context.packageName + "/"))
        }
    }
}

data class Permissions(val mic: Boolean, val notes: Boolean, val overlay: Boolean, val reads: Boolean) {
    val all get() = mic && notes && overlay && reads

    companion object {
        fun of(context: Context) = Permissions(
            mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            notes = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            overlay = Settings.canDrawOverlays(context),
            reads = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
        )
    }
}

/** One thing the user has to do. [open] is false while an earlier step is missing. */
data class Step(val title: String, val about: String, val done: Boolean, val open: Boolean, val onClick: () -> Unit)

class StepAdapter(private val items: List<Step>, private val onCover: Boolean) : RecyclerView.Adapter<StepAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvNumber: TextView = view.findViewById(R.id.tvNumber)
        val imgDone: ImageView = view.findViewById(R.id.imgDone)
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvAbout: TextView = view.findViewById(R.id.tvAbout)
        val tvOpen: TextView = view.findViewById(R.id.tvOpen)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val layout = if (onCover) R.layout.item_step_cover else R.layout.item_step
        return ViewHolder(LayoutInflater.from(parent.context).inflate(layout, parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val step = items[position]
        holder.tvTitle.text = step.title
        holder.tvAbout.text = if (step.done) "Done" else step.about
        holder.tvNumber.text = "${position + 1}"
        holder.tvNumber.showIf(!step.done)
        holder.imgDone.showIf(step.done)
        holder.tvOpen.showIf(!step.done && step.open)
        holder.itemView.isEnabled = step.open
        holder.itemView.setOnClickListener { step.onClick() }
    }

    override fun getItemCount() = items.size
}

/** The two steps that make Lafz the keyboard of the phone. */
fun setupSteps(context: Context): List<Step> {
    val status = KeyboardStatus.of(context)
    return listOf(
        Step("Enable Lafz", "Switch it on in the keyboard list", status.enabled, true) {
            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        },
        Step("Choose Lafz", "Make it the keyboard you type with", status.chosen, status.enabled) {
            context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
        },
    )
}

/**
 * Everything Lafz can use, one step each. The microphone and the notifications are plain questions.
 * The other two are switches in Android's settings, which only the user can turn on.
 * It is made together with the fragment, because Android wants to know early who will get the answer.
 */
class PermissionSteps(private val fragment: Fragment, private val onCover: Boolean, private val onChange: (Permissions) -> Unit = {}) {
    private var asked = false

    /** Set when a settings switch was opened but may still be off afterwards. */
    private var tried = false

    private val launcher = fragment.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        show()
        // After two refusals Android stops showing the question, and only the app's settings page is left.
        val activity: Activity = fragment.requireActivity()
        if (answers.size == 1 && answers.values.none { it } && !activity.shouldShowRequestPermissionRationale(answers.keys.first())) {
            openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }
    }

    private fun openSettings(action: String) {
        val context = fragment.requireContext()
        context.startActivity(Intent(action, Uri.parse("package:${context.packageName}")))
    }

    /** Asks the two plain questions without waiting for a tap. */
    fun askOnce() {
        if (asked) return
        asked = true
        val now = Permissions.of(fragment.requireContext())
        val missing = ArrayList<String>()
        if (!now.mic) missing.add(Manifest.permission.RECORD_AUDIO)
        if (!now.notes && Build.VERSION.SDK_INT >= 33) missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
    }

    /** Call it in onResume, because the user comes back from the settings with a new answer. */
    fun show() {
        val view = fragment.view ?: return
        val context = fragment.requireContext()
        val now = Permissions.of(context)
        val rvPermissions: RecyclerView = view.findViewById(R.id.rvPermissions)
        val tvRestricted: TextView = view.findViewById(R.id.tvRestricted)
        val btnAppInfo: Button = view.findViewById(R.id.btnAppInfo)

        rvPermissions.adapter = StepAdapter(listOf(
            Step("Microphone", "To type with your voice", now.mic, true) { launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
            Step("Notifications", "To show you reply suggestions", now.notes, true) {
                if (Build.VERSION.SDK_INT >= 33) launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            },
            Step("Show over other apps", "For the floating bubble", now.overlay, true) {
                tried = true
                openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            },
            Step("Read notifications", "To suggest replies to new messages", now.reads, true) {
                tried = true
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
        ), onCover)

        val stuck = tried && Build.VERSION.SDK_INT >= 33 && !(now.overlay && now.reads)
        tvRestricted.showIf(stuck)
        btnAppInfo.showIf(stuck)
        btnAppInfo.setOnClickListener { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }
        onChange(now)
    }
}
