package com.novi.qingxie

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.io.File

class SettingsActivity : Activity() {
    private val dp get() = resources.displayMetrics.density
    private fun d(v: Int) = (v * dp).toInt()
    private lateinit var root: LinearLayout
    private val accent get() = Th(this).primary

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        render()
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val sv = ScrollView(this)
        sv.setBackgroundColor(Color.BLACK)
        sv.fitsSystemWindows = true
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(18), d(20), d(18), d(40)) }
        sv.addView(root)
        setContentView(sv)

        root.addView(TextView(this).apply { text = "轻写"; textSize = 30f; setTextColor(Color.WHITE); paint.isFakeBoldText = true })
        root.addView(TextView(this).apply { text = "轻量 · 离线 · 无广告"; textSize = 13f; setTextColor(0x99FFFFFF.toInt()); setPadding(0, d(2), 0, d(14)) })

        val imm = getSystemService(InputMethodManager::class.java)
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(packageName) == true
        if (!enabled) root.addView(button("启用轻写") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
        if (enabled && !current) root.addView(button("切换为轻写") { imm.showInputMethodPicker() })

        root.addView(EditText(this).apply {
            hint = "在这里试试"
            setHintTextColor(0x66FFFFFF); setTextColor(Color.WHITE); textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = card(0x1FFFFFFF)
            setPadding(d(16), d(14), d(16), d(14))
            layoutParams = lp(top = 10)
        })

        title("材质")
        seg(listOf("磨砂玻璃", "亚克力"), Prefs.material) { Prefs.material = it }
        title("模式")
        seg(listOf("跟随系统", "白天", "黑夜"), Prefs.mode) { Prefs.mode = it }
        title("双拼")
        seg(Shuang.names, Prefs.shuang) { Prefs.shuang = it }

        title("配色")
        palettes()

        title("键盘背景")
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(chip("选择图片", false) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 7)
        })
        if (Prefs.bg != 0L) row.addView(chip("清除", false) { File(filesDir, "bg.jpg").delete(); Prefs.bg = 0L; Prefs.touch(); render() })
        root.addView(row)

        title("通透")
        slider(0, 100, Prefs.opacity) { Prefs.opacity = it }
        title("模糊")
        slider(4, 60, Prefs.blur) { Prefs.blur = it }
        title("键盘高度")
        slider(80, 130, Prefs.height) { Prefs.height = it }

        title("反馈")
        toggle("按键震动", Prefs.vibrate) { Prefs.vibrate = it }
        toggle("按键音", Prefs.sound) { Prefs.sound = it }

        root.addView(TextView(this).apply {
            text = "拼音引擎来自 AOSP 谷歌拼音（Apache-2.0）。不联网，输入内容只留在本机。"
            textSize = 12f; setTextColor(0x66FFFFFF); setPadding(0, d(28), 0, 0)
        })
    }

    private fun lp(top: Int = 0, w: Int = ViewGroup.LayoutParams.MATCH_PARENT) = LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = d(top) }

    private fun card(color: Int, r: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = r * dp; setStroke(d(1).coerceAtLeast(1), 0x22FFFFFF) }

    private fun title(t: String) {
        root.addView(TextView(this).apply { text = t; textSize = 13f; setTextColor(0x88FFFFFF.toInt()); setPadding(d(2), d(22), 0, d(8)) })
    }

    private fun button(t: String, on: () -> Unit) = TextView(this).apply {
        text = t; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); paint.isFakeBoldText = true
        background = GradientDrawable().apply { setColor(accent); cornerRadius = 16 * dp }
        setPadding(0, d(14), 0, d(14)); layoutParams = lp(top = 8)
        setOnClickListener { on() }
    }

    private fun chip(t: String, sel: Boolean, on: () -> Unit) = TextView(this).apply {
        text = t; textSize = 14f; gravity = Gravity.CENTER
        setTextColor(if (sel) Color.BLACK else Color.WHITE)
        background = card(if (sel) 0xEEFFFFFF.toInt() else 0x1FFFFFFF, 14)
        setPadding(d(16), d(10), d(16), d(10))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = d(8) }
        setOnClickListener { on() }
    }

    private fun seg(items: List<String>, sel: Int, on: (Int) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = card(0x14FFFFFF, 14); setPadding(d(3), d(3), d(3), d(3)) }
        items.forEachIndexed { i, s ->
            box.addView(TextView(this).apply {
                text = s; textSize = 14f; gravity = Gravity.CENTER
                setTextColor(if (i == sel) Color.BLACK else Color.WHITE)
                if (i == sel) background = GradientDrawable().apply { setColor(0xEEFFFFFF.toInt()); cornerRadius = 11 * dp }
                setPadding(0, d(9), 0, d(9))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { on(i); Prefs.touch(); render() }
            })
        }
        root.addView(box)
    }

    private fun palettes() {
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        hs.addView(box)
        val sel = Prefs.palette
        Look.pals.forEachIndexed { i, p ->
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, 0, d(10), 0) }
            val sw = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = card(0, 12).apply { if (i == sel) setStroke(d(2), Color.WHITE) }
                setPadding(d(3), d(3), d(3), d(3))
                clipToOutline = true
            }
            p.c.forEach { c -> sw.addView(View(this).apply { setBackgroundColor(c); layoutParams = LinearLayout.LayoutParams(d(12), d(40)) }) }
            col.addView(sw)
            col.addView(TextView(this).apply { text = p.name; textSize = 11f; setTextColor(if (i == sel) Color.WHITE else 0x99FFFFFF.toInt()); setPadding(0, d(5), 0, 0) })
            col.setOnClickListener { Prefs.palette = i; Prefs.touch(); render() }
            box.addView(col)
        }
        val cu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        val dot = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFF43E06.toInt(), 0xFFFCC307.toInt(), 0xFF1BA784.toInt(), 0xFF1661AB.toInt(), 0xFFAD6598.toInt())).apply {
                cornerRadius = 12 * dp; if (sel < 0) setStroke(d(2), Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(d(66), d(46))
        }
        cu.addView(dot)
        cu.addView(TextView(this).apply { text = "自定义"; textSize = 11f; setTextColor(0x99FFFFFF.toInt()); setPadding(0, d(5), 0, 0) })
        cu.setOnClickListener { Prefs.palette = -1; if (Prefs.custom == 0) Prefs.custom = 0xFF1661AB.toInt(); Prefs.touch(); render() }
        box.addView(cu)
        root.addView(hs)
        if (sel < 0) {
            val hsv = FloatArray(3)
            Color.colorToHSV(Prefs.custom, hsv)
            val prev = View(this).apply { background = card(Prefs.custom, 10); layoutParams = lp(top = 10).apply { height = d(28) } }
            root.addView(prev)
            slider(0, 360, hsv[0].toInt(), false) { v ->
                val c = Color.HSVToColor(floatArrayOf(v.toFloat(), .72f, .78f))
                Prefs.custom = c; (prev.background as GradientDrawable).setColor(c)
            }
        }
    }

    private fun slider(min: Int, max: Int, v: Int, rerender: Boolean = false, on: (Int) -> Unit) {
        root.addView(SeekBar(this).apply {
            this.max = max - min
            progress = v - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) on(p + min) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { Prefs.touch(); if (rerender) render() }
            })
            layoutParams = lp()
        })
    }

    private fun toggle(t: String, v: Boolean, on: (Boolean) -> Unit) {
        root.addView(Switch(this).apply {
            text = t; textSize = 15f; setTextColor(Color.WHITE); isChecked = v
            setPadding(d(4), d(10), d(4), d(10))
            setOnCheckedChangeListener { _, b -> on(b); Prefs.touch() }
            layoutParams = lp()
        })
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri: Uri = data?.data ?: return
        if (requestCode != 7 || resultCode != RESULT_OK) return
        try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / s > 1600 || o.outHeight / s > 1600) s *= 2
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: return
            File(filesDir, "bg.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            Prefs.bg = System.currentTimeMillis()
            Prefs.touch()
        } catch (_: Exception) {}
        render()
    }
}
