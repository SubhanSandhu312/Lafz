package com.lafz.keyboard.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.lafz.keyboard.AssistActivity
import com.lafz.keyboard.R
import com.lafz.keyboard.engine.AppMode
import com.lafz.keyboard.engine.SensitiveGuard
import com.lafz.keyboard.graph

/** A chat message that can be answered through its own notification. Held in memory only. */
data class PendingReply(val pkg: String, val sender: String, val text: String, private val action: Notification.Action) {
    fun send(context: Context, reply: String): Boolean = runCatching {
        val inputs = action.remoteInputs
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, Bundle().apply { inputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, reply) } })
        action.actionIntent.send(context, 0, intent)
    }.isSuccess
}

/**
 * Notices new chat messages and offers help in one quiet notification.
 * The message is not sent anywhere until the user taps that offer.
 */
class ReplyListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val prefs = graph.settings.now
        val note = sbn.notification
        if (sbn.packageName == packageName || AppMode.of(sbn.packageName) != AppMode.Chat || note.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val sender = note.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = note.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() } ?: return
        graph.lastSender[sbn.packageName] = sender
        val action = note.actions?.find { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true } ?: return
        if (!prefs.smartReplies || !prefs.aiConsent || sbn.packageName in prefs.blockedApps || SensitiveGuard.isSecret(text)) return
        pending = PendingReply(sbn.packageName, sender, text, action)

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Smart replies", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 2, Intent(this, AssistActivity::class.java).setAction(ACTION_REPLY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            ID,
            NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle("Reply to $sender?").setContentText("Tap for three suggestions")
                .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(10 * 60_000).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build(),
        )
    }

    companion object {
        const val ACTION_REPLY = "com.lafz.keyboard.REPLY"
        private const val CHANNEL = "replies"
        private const val ID = 8
        @Volatile var pending: PendingReply? = null
            private set

        fun clear(context: Context) {
            pending = null
            context.getSystemService(NotificationManager::class.java).cancel(ID)
        }
    }
}
