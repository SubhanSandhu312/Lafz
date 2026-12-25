package com.lafz.keyboard.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.lafz.keyboard.AssistActivity
import com.lafz.keyboard.R
import kotlin.math.abs

/** A draggable bubble over other apps. Tapping it opens the assistant with whatever was copied. */
class BubbleService : Service() {
    private lateinit var windows: WindowManager
    private var bubble: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Floating bubble", NotificationManager.IMPORTANCE_LOW))
        val off = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val note = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle("Lafz bubble is on")
            .setContentText("Tap the bubble over any app for writing help").addAction(0, "Turn off", off).setOngoing(true).build()
        ServiceCompat.startForeground(this, 7, note, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (intent?.action == STOP || !Settings.canDrawOverlays(this)) stopSelf() else if (bubble == null) show()
        return START_NOT_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        running = true
        windows = getSystemService(WindowManager::class.java)
        val density = resources.displayMetrics.density
        val size = (58 * density).toInt()
        val params = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (260 * density).toInt()
        }
        val view = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = "Lafz assistant"
            elevation = 8 * density
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) = outline.setOval(0, 0, v.width, v.height)
            }
            clipToOutline = true
            setOnClickListener { startActivity(Intent(this@BubbleService, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        var startX = 0; var startY = 0; var downX = 0f; var downY = 0f; var dragged = false
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { startX = params.x; startY = params.y; downX = e.rawX; downY = e.rawY; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) + abs(dy) > 12 * density) dragged = true
                    if (dragged) { params.x = startX + dx.toInt(); params.y = startY + dy.toInt(); windows.updateViewLayout(v, params) }
                }
                MotionEvent.ACTION_UP -> if (!dragged) v.performClick() else {
                    val wide = resources.displayMetrics.widthPixels
                    val side = if (params.x + size / 2 < wide / 2) 0 else wide - size
                    ValueAnimator.ofInt(params.x, side).apply {
                        duration = 320
                        interpolator = OvershootInterpolator(1.2f)
                        addUpdateListener { params.x = it.animatedValue as Int; if (v.isAttachedToWindow) windows.updateViewLayout(v, params) }
                    }.start()
                }
            }
            true
        }
        windows.addView(view, params)
        bubble = view
        live = this
    }

    override fun onDestroy() {
        live = null
        bubble?.let { windows.removeView(it) }
        bubble = null
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "bubble"
        private const val STOP = "stop"
        var running = false
            private set

        @SuppressLint("StaticFieldLeak") // Cleared in onDestroy.
        private var live: BubbleService? = null

        /** Steps aside while the assistant is open, so the bubble never sits on its buttons. */
        fun cover(on: Boolean) { live?.bubble?.visibility = if (on) View.GONE else View.VISIBLE }

        fun start(context: Context) { context.startForegroundService(Intent(context, BubbleService::class.java)) }
        fun stop(context: Context) { context.stopService(Intent(context, BubbleService::class.java)) }
    }
}
