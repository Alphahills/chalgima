package uz.chalgima.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Asosiy boshqaruv oynasi:
 * 1. Boshqa ilovalar ustida ko'rsatish (Overlay) ruxsatini so'raydi
 * 2. Oraliq vaqt (standart 10 daqiqa) va eslatma matnini saqlaydi
 * 3. Fon xizmatini ishga tushiradi / to'xtatadi / test qiladi
 */
class MainActivity : AppCompatActivity() {

    private val prefsName = "chalgima_prefs"
    private lateinit var statusLabel: TextView
    private lateinit var permStatusLabel: TextView
    private lateinit var permBtn: Button
    private lateinit var intervalInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var toggleServiceBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val savedInterval = prefs.getInt("interval", 10)
        val savedMessage = prefs.getString("message", "Asosiy maqsadingga qayt!") ?: "Asosiy maqsadingga qayt!"

        val dp = resources.displayMetrics.density
        val p16 = (16 * dp).toInt()
        val p12 = (12 * dp).toInt()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p16, (28 * dp).toInt(), p16, (36 * dp).toInt())
        }

        // Sarlavha
        val heading = TextView(this).apply {
            text = "⏰ Chalg'ima!"
            setTextColor(Color.WHITE)
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
        }

        val subtitle = TextView(this).apply {
            text = "Boshqa ilovalar ustidan avtomatik diqqat eslatmasi"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 14f
            setPadding(0, (4 * dp).toInt(), 0, p16)
        }

        statusLabel = TextView(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(p12, p12, p12, p12)
            gravity = Gravity.CENTER
        }

        // Ruxsatlar kartasi
        val permCard = makeCard(dp)
        permStatusLabel = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, 0, 0, p12)
        }

        permBtn = makeButton("1. Ekran ustida ko'rsatish ruxsatini berish", "#F59E0B", "#0F172A", dp).apply {
            setOnClickListener {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }
        permCard.addView(permStatusLabel)
        permCard.addView(permBtn)

        // Sozlamalar kartasi
        val settingsCard = makeCard(dp)

        val intervalTitle = TextView(this).apply {
            text = "Eslatma oralig'i (daqiqada):"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        }

        intervalInput = makeInput(dp).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(savedInterval.toString())
        }

        // Tezkor vaqt tugmalari (1, 5, 10, 15, 30)
        val presetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (8 * dp).toInt(), 0, p16)
        }
        listOf(1, 5, 10, 15, 30).forEach { min ->
            val chip = makeButton("${min}d", "#1E293B", "#F8FAFC", dp).apply {
                textSize = 13f
                setOnClickListener { intervalInput.setText(min.toString()) }
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
            }
            presetsRow.addView(chip, lp)
        }

        val msgTitle = TextView(this).apply {
            text = "Chiqadigan eslatma matni:"
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        }

        messageInput = makeInput(dp).apply {
            setText(savedMessage)
        }

        settingsCard.addView(intervalTitle)
        settingsCard.addView(intervalInput)
        settingsCard.addView(presetsRow)
        settingsCard.addView(msgTitle)
        settingsCard.addView(messageInput)

        // Asosiy tugmalar
        toggleServiceBtn = makeButton("Xizmatni Boshlash", "#2563EB", "#FFFFFF", dp).apply {
            setOnClickListener {
                if (FocusOverlayService.isServiceRunning) {
                    stopFocusService()
                } else {
                    startFocusService()
                }
            }
        }

        val testBtn = makeButton("Hozir sinab ko'rish (Test Overlay)", "#1E293B", "#FFFFFF", dp).apply {
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Avval ekran ustida ko'rsatish ruxsatini bering!", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val (mins, msg) = saveAndReadInputs()
                val intent = Intent(this@MainActivity, FocusOverlayService::class.java).apply {
                    action = FocusOverlayService.ACTION_TEST
                    putExtra(FocusOverlayService.EXTRA_INTERVAL_MIN, mins)
                    putExtra(FocusOverlayService.EXTRA_MESSAGE, msg)
                }
                ContextCompat.startForegroundService(this@MainActivity, intent)
            }
        }

        val batteryBtn = makeButton("Batareya cheklovini o'chirish (Xiaomi/Samsung)", "#0F172A", "#94A3B8", dp).apply {
            textSize = 13f
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Sozlamalardan batareya cheklovini o'chiring", Toast.LENGTH_SHORT).show()
                }
            }
        }

        root.addView(heading)
        root.addView(subtitle)
        root.addView(statusLabel, marginParams(dp, 14))
        root.addView(permCard, marginParams(dp, 14))
        root.addView(settingsCard, marginParams(dp, 16))
        root.addView(toggleServiceBtn, marginParams(dp, 10))
        root.addView(testBtn, marginParams(dp, 10))
        root.addView(batteryBtn, marginParams(dp, 10))

        scroll.addView(root)
        setContentView(scroll)

        // Android 13+ uchun bildirishnoma ruxsati
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun saveAndReadInputs(): Pair<Int, String> {
        val mins = (intervalInput.text.toString().toIntOrNull() ?: 10).coerceIn(1, 120)
        val msg = messageInput.text.toString().trim().ifEmpty { "Asosiy maqsadingga qayt!" }
        intervalInput.setText(mins.toString())

        getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
            .putInt("interval", mins)
            .putString("message", msg)
            .apply()

        return Pair(mins, msg)
    }

    private fun startFocusService() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Avval 'Ekran ustida ko'rsatish' ruxsatini yoqing!", Toast.LENGTH_LONG).show()
            return
        }
        val (mins, msg) = saveAndReadInputs()
        val intent = Intent(this, FocusOverlayService::class.java).apply {
            action = FocusOverlayService.ACTION_START
            putExtra(FocusOverlayService.EXTRA_INTERVAL_MIN, mins)
            putExtra(FocusOverlayService.EXTRA_MESSAGE, msg)
        }
        ContextCompat.startForegroundService(this, intent)
        FocusOverlayService.isServiceRunning = true
        refreshUi()
        Toast.makeText(this, "Faol! Har $mins daqiqada avtomatik chiqadi.", Toast.LENGTH_LONG).show()
    }

    private fun stopFocusService() {
        val intent = Intent(this, FocusOverlayService::class.java).apply {
            action = FocusOverlayService.ACTION_STOP
        }
        startService(intent)
        FocusOverlayService.isServiceRunning = false
        refreshUi()
        Toast.makeText(this, "Eslatma to'xtatildi", Toast.LENGTH_SHORT).show()
    }

    private fun refreshUi() {
        val dp = resources.displayMetrics.density
        val canOverlay = Settings.canDrawOverlays(this)

        if (canOverlay) {
            permStatusLabel.text = "✅ Ekran ustida ko'rsatish ruxsati: BERILGAN"
            permStatusLabel.setTextColor(Color.parseColor("#34D399"))
            permBtn.visibility = android.view.View.GONE
        } else {
            permStatusLabel.text = "⚠️ Boshqa ilovalar ustidan chiqishi uchun quyidagi ruxsatni yoqing:"
            permStatusLabel.setTextColor(Color.parseColor("#FBBF24"))
            permBtn.visibility = android.view.View.VISIBLE
        }

        val statusBg = GradientDrawable().apply {
            cornerRadius = 14f * dp
            if (FocusOverlayService.isServiceRunning) {
                setColor(Color.parseColor("#064E3B"))
            } else {
                setColor(Color.parseColor("#1E293B"))
            }
        }
        statusLabel.background = statusBg

        if (FocusOverlayService.isServiceRunning) {
            statusLabel.text = "● XIZMAT FAOL — Fon rejimida ishlamoqda"
            statusLabel.setTextColor(Color.parseColor("#34D399"))
            toggleServiceBtn.text = "Xizmatni To'xtatish"
            (toggleServiceBtn.background as? GradientDrawable)?.setColor(Color.parseColor("#DC2626"))
        } else {
            statusLabel.text = "⏸ Xizmat to'xtatilgan"
            statusLabel.setTextColor(Color.parseColor("#94A3B8"))
            toggleServiceBtn.text = "Xizmatni Boshlash (Avtomat)"
            (toggleServiceBtn.background as? GradientDrawable)?.setColor(Color.parseColor("#2563EB"))
        }
    }

    private fun makeCard(dp: Float): LinearLayout {
        val pad = (16 * dp).toInt()
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#111827"))
            cornerRadius = 18f * dp
            setStroke((1 * dp).toInt(), Color.parseColor("#1F2937"))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(pad, pad, pad, pad)
        }
    }

    private fun makeInput(dp: Float): EditText {
        val pad = (12 * dp).toInt()
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#0F172A"))
            cornerRadius = 12f * dp
            setStroke((1 * dp).toInt(), Color.parseColor("#334155"))
        }
        return EditText(this).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            textSize = 15f
            background = bg
            setPadding(pad, pad, pad, pad)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * dp).toInt() }
            layoutParams = lp
        }
    }

    private fun makeButton(label: String, bgHex: String, textHex: String, dp: Float): Button {
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = 14f * dp
        }
        return Button(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            background = bg
            setPadding((14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt())
        }
    }

    private fun marginParams(dp: Float, bottomDp: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = (bottomDp * dp).toInt()
        }
    }
}
