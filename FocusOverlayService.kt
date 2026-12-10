package uz.chalgima.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

/**
 * Fon rejimida (Foreground Service) uzluksiz ishlaydi va belgilangan oraliqda
 * boshqa barcha ilovalar ustidan haqiqiy SYSTEM_ALERT_WINDOW oynasini chiqaradi.
 */
class FocusOverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "chalgima_focus_channel"
        const val NOTIF_ID = 1001
        const val ACTION_START = "uz.chalgima.app.START"
        const val ACTION_STOP = "uz.chalgima.app.STOP"
        const val ACTION_TEST = "uz.chalgima.app.TEST"
        const val EXTRA_INTERVAL_MIN = "interval_min"
        const val EXTRA_MESSAGE = "message"

        @Volatile
        var isServiceRunning: Boolean = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    private var intervalMinutes: Int = 10
    private var reminderMessage: String = "Asosiy maqsadingga qayt!"

    private val autoDismissRunnable = Runnable {
        removeOverlay()
    }

    private val reminderRunnable = object : Runnable {
        override fun run() {
            if (!isServiceRunning) return
            showOverlayPopup(isTest = false)
            scheduleNextReminder()
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_TEST -> {
                val msg = intent.getStringExtra(EXTRA_MESSAGE)
                if (!msg.isNullOrBlank()) reminderMessage = msg
                val mins = intent.getIntExtra(EXTRA_INTERVAL_MIN, intervalMinutes)
                intervalMinutes = mins.coerceIn(1, 120)
                if (!isServiceRunning) {
                    startForegroundSafely()
                }
                showOverlayPopup(isTest = true)
                return START_STICKY
            }
            else -> {
                intervalMinutes = intent?.getIntExtra(EXTRA_INTERVAL_MIN, 10)?.coerceIn(1, 120) ?: 10
                reminderMessage = intent?.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() } ?: "Asosiy maqsadingga qayt!"

                isServiceRunning = true
                startForegroundSafely()
                scheduleNextReminder()
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafely() {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FocusOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Chalg'ima! faol")
            .setContentText("Har $intervalMinutes daqiqada boshqa ilovalar ustidan eslatadi")
            .setSmallIcon(R.drawable.ic_focus)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "To'xtatish", stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun scheduleNextReminder() {
        handler.removeCallbacks(reminderRunnable)
        val delayMs = intervalMinutes * 60_000L
        handler.postDelayed(reminderRunnable, delayMs)
    }

    private fun showOverlayPopup(isTest: Boolean) {
        if (!Settings.canDrawOverlays(this)) return

        // Avvalgi oyna ochiq bo'lsa olib tashlaymiz
        removeOverlay()

        val dp = resources.displayMetrics.density
        val pad = (22 * dp).toInt()
        val marginH = (18 * dp).toInt()

        // Tashqi konteyner
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(marginH, marginH, marginH, marginH)
            gravity = Gravity.CENTER
        }

        // Qizil ogohlantirish kartasi
        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#DC2626"))
            cornerRadius = 24f * dp
            setStroke((3 * dp).toInt(), Color.parseColor("#FEF08A"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = cardBg
            setPadding(pad, pad, pad, pad)
            elevation = 16f * dp
        }

        val badgeText = TextView(this).apply {
            text = if (isTest) "SINOV OGOHLANTIRISHI" else "⏰ $intervalMinutes DAQIQA O'TDI"
            setTextColor(Color.parseColor("#FEF08A"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        val titleText = TextView(this).apply {
            text = "⚠️ CHALG'IMA!"
            setTextColor(Color.WHITE)
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }

        val messageText = TextView(this).apply {
            text = reminderMessage
            setTextColor(Color.parseColor("#FEF9C3"))
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (18 * dp).toInt())
        }

        val btnBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = 16f * dp
        }

        val closeBtn = Button(this).apply {
            text = "Diqqatim joyida — Yopish"
            setTextColor(Color.parseColor("#B91C1C"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            background = btnBg
            setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
            setOnClickListener {
                removeOverlay()
                if (!isServiceRunning) {
                    stopSelf()
                }
            }
        }

        card.addView(badgeText)
        card.addView(titleText)
        card.addView(messageText)
        card.addView(
            closeBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        outer.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager?.addView(outer, params)
            overlayView = outer
            triggerVibration()
            playShortTone()

            // 25 soniyadan so'ng tegilmasa avtomatik yopiladi
            handler.removeCallbacks(autoDismissRunnable)
            handler.postDelayed(autoDismissRunnable, 25_000L)
        } catch (_: Exception) {
        }
    }

    private fun removeOverlay() {
        handler.removeCallbacks(autoDismissRunnable)
        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
            overlayView = null
        }
    }

    private fun triggerVibration() {
        try {
            val pattern = longArrayOf(0, 300, 150, 300, 150, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (_: Exception) {
        }
    }

    private fun playShortTone() {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 450)
            handler.postDelayed({ toneGen.release() }, 600)
        } catch (_: Exception) {
        }
    }

    private fun stopServiceCleanly() {
        isServiceRunning = false
        handler.removeCallbacks(reminderRunnable)
        removeOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Chalg'ima! Fon Xizmati",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Diqqat eslatmasini fon rejimida barqaror ushlab turadi"
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        isServiceRunning = false
        handler.removeCallbacks(reminderRunnable)
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
