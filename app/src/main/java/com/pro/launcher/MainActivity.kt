package com.pro.launcher

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.*

data class AppInfo(
    val originalLabel: String,
    val packageName: String,
    val icon: Drawable,
    var displayLabel: String = originalLabel
)

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var rootLayout: LinearLayout
    private lateinit var headerLayout: LinearLayout
    private lateinit var clockText: TextView
    private lateinit var dateBatteryText: TextView
    private lateinit var searchInput: EditText
    private lateinit var calcResultText: TextView
    private lateinit var appsContainer: ScrollView
    private lateinit var gridLayout: GridLayout
    private lateinit var listLayout: LinearLayout
    private lateinit var dockLayout: LinearLayout
    private lateinit var gestureDetector: GestureDetector

    private var allApps = mutableListOf<AppInfo>()
    private var isDarkMode = true
    private var isGridMode = true
    private var showLabels = true
    private var gridColumns = 4
    private var iconSizeDp = 52
    private var focusMode = false
    private var showHidden = false
    private var iconShape = "Default"
    private var labelSizeSp = 11
    private var labelStyle = "Normal"

    private val handler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            updateClockAndBattery()
            handler.postDelayed(this, 10000)
        }
    }

    private val distractionKeywords = listOf("instagram", "facebook", "youtube", "snapchat", "tiktok", "game", "freefire", "bgmi", "pubg")
    private val shapeOptions = arrayOf("Default", "Circle", "Squircle", "Rounded", "Square")
    private val fontOptions = arrayOf("Normal", "Bold", "Monospace", "Serif")

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("ProLauncherPrefs", Context.MODE_PRIVATE)
        loadSettings()

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val diffY = e2.y - e1.y
                if (Math.abs(diffY) > 120 && Math.abs(velocityY) > 200) {
                    if (diffY > 0) {
                        expandNotificationShade()
                    } else {
                        searchInput.requestFocus()
                        rootLayout.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                rootLayout.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(this@MainActivity, "Double Tap: Screen lock needs Device Admin / Accessibility", Toast.LENGTH_SHORT).show()
                return true
            }
        })

        buildUI()
        loadInstalledApps()
        renderApps()
        renderDock()
        handler.post(timeRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
    }

    private fun loadSettings() {
        isDarkMode = prefs.getBoolean("dark_mode", true)
        isGridMode = prefs.getBoolean("grid_mode", true)
        showLabels = prefs.getBoolean("show_labels", true)
        gridColumns = prefs.getInt("grid_columns", 4)
        iconSizeDp = prefs.getInt("icon_size", 52)
        focusMode = prefs.getBoolean("focus_mode", false)
        showHidden = prefs.getBoolean("show_hidden", false)
        iconShape = prefs.getString("icon_shape", "Default") ?: "Default"
        labelSizeSp = prefs.getInt("label_size", 11)
        labelStyle = prefs.getString("label_style", "Normal") ?: "Normal"
    }

    private fun saveSettings() {
        prefs.edit().apply {
            putBoolean("dark_mode", isDarkMode)
            putBoolean("grid_mode", isGridMode)
            putBoolean("show_labels", showLabels)
            putInt("grid_columns", gridColumns)
            putInt("icon_size", iconSizeDp)
            putBoolean("focus_mode", focusMode)
            putBoolean("show_hidden", showHidden)
            putString("icon_shape", iconShape)
            putInt("label_size", labelSizeSp)
            putString("label_style", labelStyle)
            apply()
        }
    }

    private fun getHiddenSet(): MutableSet<String> {
        return prefs.getStringSet("hidden_apps", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
    }

    private fun getCustomName(pkg: String, default: String): String {
        return prefs.getString("rename_$pkg", default) ?: default
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()
    }

    private fun getLabelTypeface(): Typeface {
        return when (labelStyle) {
            "Bold" -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            "Monospace" -> Typeface.MONOSPACE
            "Serif" -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
    }

    private fun applyIconShape(drawable: Drawable, sizePx: Int): Drawable {
        if (iconShape == "Default") return drawable

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val path = Path()

        when (iconShape) {
            "Circle" -> path.addOval(rect, Path.Direction.CW)
            "Squircle" -> path.addRoundRect(rect, sizePx * 0.32f, sizePx * 0.32f, Path.Direction.CW)
            "Rounded" -> path.addRoundRect(rect, sizePx * 0.18f, sizePx * 0.18f, Path.Direction.CW)
            "Square" -> path.addRect(rect, Path.Direction.CW)
        }

        paint.color = if (isDarkMode) Color.parseColor("#242424") else Color.parseColor("#E8E8E8")
        canvas.drawPath(path, paint)

        canvas.save()
        canvas.clipPath(path)
        val padding = (sizePx * 0.08f).toInt()
        drawable.setBounds(padding, padding, sizePx - padding, sizePx - padding)
        drawable.draw(canvas)
        canvas.restore()

        return BitmapDrawable(resources, bitmap)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildUI() {
        val bgColor = if (isDarkMode) Color.BLACK else Color.parseColor("#F5F5F5")
        val textColor = if (isDarkMode) Color.WHITE else Color.BLACK
        val subTextColor = if (isDarkMode) Color.parseColor("#AAAAAA") else Color.parseColor("#555555")
        val cardColor = if (isDarkMode) Color.parseColor("#1A1A1A") else Color.parseColor("#E0
