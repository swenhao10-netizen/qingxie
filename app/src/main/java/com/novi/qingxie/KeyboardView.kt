package com.novi.qingxie

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

@SuppressLint("ViewConstructor")
class KeyboardView(ctx: Context, private val ime: QxIme) : View(ctx) {

    class K(val label: String, val code: String, val type: Int, val u: Float, val alt: String = "") {
        val r = RectF()
        var rim: Shader? = null
        var cap: Shader? = null
    }

    companion object {
        const val CH = 0; const val SHIFT = 1; const val DEL = 2; const val NUM = 3; const val LANG = 4
        const val SPACE = 5; const val ENTER = 6; const val BACK = 7; const val MORE = 8; const val GAP = 9
        const val M_LET = 0; const val M_NUM = 1; const val M_MORE = 2; const val M_CLIP = 3
    }

    private val dp = resources.displayMetrics.density
    private fun d(v: Float) = v * dp
    private val sp = resources.displayMetrics.scaledDensity

    var th = Th(ctx)
    var zh = true
    var mode = M_LET
    var shift = 0
    private var lastShift = 0L
    var enterLabel = ""
    var blurOk = false
    var navInset = 0

    private var rows: List<List<K>> = emptyList()
    private val keys get() = rows.flatten().filter { it.type != GAP }

    private val barH get() = d(46f)
    private val keyH get() = d(47f) * Prefs.height / 100f
    private val gap get() = d(6f)
    private val rowGap get() = d(10f)
    private val padH get() = d(4f)
    private val padTop get() = d(6f)
    private val padBot get() = d(8f)

    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val pSmall = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pCand = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pNoise = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pLayer = Paint()
    private val pSheen = Paint()
    private val pTop = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmp = RectF()

    private var noise: Bitmap? = null
    private var bgSrc: Bitmap? = null
    private var bgBmp: Bitmap? = null
    private var bgStamp = -1L

    private val icons = HashMap<Int, Drawable>()
    private fun icon(id: Int) = icons.getOrPut(id) { context.getDrawable(id)!!.mutate() }

    class Press(val k: K, val x0: Float) { var done = false; var steps = 0 }
    private val pressed = HashMap<Int, Press>()
    private var expanded = false
    private var gridScroll = 0f
    private var gridMax = 0f
    private val gridR = ArrayList<RectF>()
    private val alt = Runnable {
        val e = pressed.entries.firstOrNull { it.value.k.type == CH && !it.value.done && it.value.k.alt.isNotEmpty() } ?: return@Runnable
        e.value.done = true
        buzz()
        ime.onChar(e.value.k.alt, false)
        popAlt = true
        invalidate()
    }
    private var popAlt = false
    private var popKey: K? = null
    private val h = Handler(Looper.getMainLooper())
    private var repeatPid = -1
    private val repeat = object : Runnable {
        override fun run() { ime.onDelete(); h.postDelayed(this, 55) }
    }

    private var scroll = 0f
    private var maxScroll = 0f
    private var trackPid = -1
    private var trackX0 = 0f
    private var trackY0 = 0f
    private var scroll0 = 0f
    private var moved = false
    private var trackArea = 0
    private val candX = ArrayList<Float>()
    private val candW = ArrayList<Float>()

    private var clipScroll = 0f
    private var clipMax = 0f
    private var clips: List<String> = emptyList()
    private var longFired = false
    private var longIdx = -1
    private val longPress = Runnable {
        if (longIdx >= 0) { longFired = true; Clips.remove(longIdx); clips = Clips.all(); buzz(); invalidate() }
    }

    init {
        isHapticFeedbackEnabled = true
        reload()
    }

    fun reload() {
        th = Th(context)
        noise = makeNoise()
        pNoise.shader = BitmapShader(noise!!, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        bgStamp = -1L
        build()
        requestLayout()
    }

    private fun makeNoise(): Bitmap {
        val s = 128
        val px = IntArray(s * s) { val v = Random.nextInt(256); Color.argb(255, v, v, v) }
        return Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888)
    }

    fun start(info: EditorInfo) {
        val cls = info.inputType and EditorInfo.TYPE_MASK_CLASS
        val vr = info.inputType and EditorInfo.TYPE_MASK_VARIATION
        mode = M_LET
        zh = true
        shift = 0
        when (cls) {
            EditorInfo.TYPE_CLASS_NUMBER, EditorInfo.TYPE_CLASS_PHONE, EditorInfo.TYPE_CLASS_DATETIME -> mode = M_NUM
            EditorInfo.TYPE_CLASS_TEXT -> if (vr == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD || vr == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                vr == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD || vr == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                vr == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || vr == EditorInfo.TYPE_TEXT_VARIATION_URI) zh = false
        }
        val multi = (info.inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val act = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noAct = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        enterLabel = if (noAct || multi) "" else when (act) {
            EditorInfo.IME_ACTION_GO -> "前往"
            EditorInfo.IME_ACTION_SEARCH -> "搜索"
            EditorInfo.IME_ACTION_SEND -> "发送"
            EditorInfo.IME_ACTION_NEXT -> "下一项"
            EditorInfo.IME_ACTION_DONE -> "完成"
            else -> ""
        }
        scroll = 0f
        build()
    }

    private fun ch(s: String, u: Float = 1f) = K(s, s, CH, u)

    fun build() {
        val shuangMs = zh && Prefs.shuang == 3
        val comma = if (zh) "，" else ","
        val dot = if (zh) "。" else "."
        rows = when (mode) {
            M_LET -> listOf(
                "qwertyuiop".mapIndexed { i, c -> K(c.toString(), c.toString(), CH, 1f, "1234567890"[i].toString()) },
                listOf(K("", "", GAP, .5f)) + "asdfghjkl".map { ch(it.toString()) } + K("", "", GAP, .5f),
                listOf(K("", "", SHIFT, 1.5f)) + "zxcvbnm".map { ch(it.toString()) } + K("", "", DEL, 1.5f),
                listOf(K("123", "", NUM, 1.3f), K(if (zh) "中" else "英", "", LANG, 1.1f),
                    if (shuangMs) K("；", ";", CH, 1f) else ch(comma), K("", " ", SPACE, 3.7f), ch(dot), K("", "", ENTER, 1.9f))
            )
            M_NUM -> listOf(
                "1234567890".map { ch(it.toString()) },
                (if (zh) listOf("-", "/", "：", "；", "（", "）", "¥", "@", "“", "”") else listOf("-", "/", ":", ";", "(", ")", "$", "@", "\"", "'")).map { ch(it) },
                listOf(K("#+=", "", MORE, 1.5f)) + (if (zh) listOf("。", "，", "、", "？", "！", "…", "～") else listOf(".", ",", "?", "!", "'", "…", "~")).map { ch(it) } + K("", "", DEL, 1.5f),
                listOf(K("返回", "", BACK, 1.5f), ch(comma), K("", " ", SPACE, 5f), ch(dot), K("", "", ENTER, 1.5f))
            )
            M_MORE -> listOf(
                listOf("[", "]", "{", "}", "#", "%", "^", "*", "+", "=").map { ch(it) },
                listOf("_", "\\", "|", "~", "<", ">", "€", "£", "·", "•").map { ch(it) },
                listOf(K("123", "", NUM, 1.5f)) + listOf("《", "》", "「", "」", "【", "】", "&").map { ch(it) } + K("", "", DEL, 1.5f),
                listOf(K("返回", "", BACK, 1.5f), ch(comma), K("", " ", SPACE, 5f), ch(dot), K("", "", ENTER, 1.5f))
            )
            else -> emptyList()
        }
        if (mode == M_CLIP) { clips = Clips.all(); clipScroll = 0f }
        if (width > 0) layoutKeys()
        invalidate()
    }

    private fun totalH(): Int = (barH + padTop + 4 * keyH + 3 * rowGap + padBot).toInt() + navInset

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), totalH())
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        layoutKeys()
        bgStamp = -1L
    }

    private fun layoutKeys() {
        val w = width.toFloat()
        var y = barH + padTop
        val white = Color.WHITE
        for (row in rows) {
            val sum = row.sumOf { it.u.toDouble() }.toFloat()
            val n = row.size
            val unit = (w - 2 * padH - (n - 1) * gap) / sum
            var x = padH
            for (k in row) {
                val kw = k.u * unit
                k.r.set(x, y, x + kw, y + keyH)
                x += kw + gap
                val r = k.r
                if (th.acry) {
                    k.rim = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Look.alpha(white, .6f), 0, 0, Look.alpha(Look.mix(th.accent, white, .4f), .7f)), floatArrayOf(0f, .35f, .8f, 1f), Shader.TileMode.CLAMP)
                    val k1 = if (th.dark) .24f else .7f
                    val k2 = if (th.dark) .1f else .42f
                    val f = if (k.type == CH || k.type == SPACE) 0f else .08f
                    k.cap = LinearGradient(0f, r.top, 0f, r.bottom, Look.alpha(white, k1 - f), Look.alpha(white, k2 - f), Shader.TileMode.CLAMP)
                } else {
                    val a = if (th.dark) 1f else .8f
                    k.rim = LinearGradient(r.left, r.top, r.right, r.bottom, intArrayOf(Look.alpha(white, .75f * a), Look.alpha(white, .14f * a), Look.alpha(white, .04f * a), Look.alpha(white, .35f * a)), floatArrayOf(0f, .38f, .62f, 1f), Shader.TileMode.CLAMP)
                }
            }
            y += keyH + rowGap
        }
        pSheen.shader = LinearGradient(0f, 0f, w, height.toFloat(), intArrayOf(0, Look.alpha(white, if (th.acry) .04f else .07f), 0), floatArrayOf(.3f, .46f, .62f), Shader.TileMode.CLAMP)
        val top = if (th.acry) Look.mix(th.accent, white, .45f) else white
        pTop.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(Look.alpha(top, .7f), Look.alpha(top, .15f), Look.alpha(top, .45f)), null, Shader.TileMode.CLAMP)
    }

    private fun loadBg() {
        val st = Prefs.bg
        if (st == bgStamp && (st == 0L || bgBmp != null)) return
        bgStamp = st
        bgBmp = null
        if (st == 0L || width == 0 || height == 0) return
        val f = File(context.filesDir, "bg.jpg")
        if (!f.exists()) return
        try {
            val src = bgSrc ?: BitmapFactory.decodeFile(f.path).also { bgSrc = it }
            val w = width; val hh = height
            val s = max(w.toFloat() / src.width, hh.toFloat() / src.height)
            val cw = (w / s).toInt().coerceAtMost(src.width); val chh = (hh / s).toInt().coerceAtMost(src.height)
            val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - chh) / 2, cw, chh)
            val k = (Prefs.blur / 3 + 1).coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(crop, max(4, w / k), max(4, hh / k), true)
            val small2 = Bitmap.createScaledBitmap(small, max(2, small.width / 2), max(2, small.height / 2), true)
            bgBmp = Bitmap.createScaledBitmap(small2, w, hh, true)
        } catch (_: Throwable) { bgBmp = null }
    }

    fun newBg() { bgSrc = null; bgStamp = -1L; invalidate() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val hh = height.toFloat()
        loadBg()
        val bg = bgBmp
        if (bg != null) c.drawBitmap(bg, 0f, 0f, null)
        else if (!blurOk) {
            pLayer.color = if (th.dark) 0xFF1B1D21.toInt() else 0xFFD4D7DC.toInt()
            c.drawRect(0f, 0f, w, hh, pLayer)
        }
        val o = th.o
        if (th.acry) {
            pLayer.color = if (th.dark) Look.alpha(Color.BLACK, .16f + (1 - o) * .3f) else Look.alpha(Color.WHITE, .25f + (1 - o) * .35f)
            c.drawRect(0f, 0f, w, hh, pLayer)
            pLayer.color = Look.alpha(Look.mix(th.base, th.primary, if (th.dark) .3f else .12f), .22f + (1 - o) * .45f)
            c.drawRect(0f, 0f, w, hh, pLayer)
            pNoise.alpha = if (th.dark) 16 else 22
            c.drawRect(0f, 0f, w, hh, pNoise)
        } else {
            pLayer.color = if (th.dark) Look.alpha(Color.BLACK, .2f + (1 - o) * .35f) else Look.alpha(0xFFCDD1D7.toInt(), .3f + (1 - o) * .45f)
            c.drawRect(0f, 0f, w, hh, pLayer)
        }
        c.drawRect(0f, 0f, w, hh, pSheen)
        c.drawRect(0f, 0f, w, d(1f), pTop)

        drawBar(c)
        when {
            gridMode -> drawGrid(c)
            mode == M_CLIP -> drawClips(c)
            else -> { for (k in keys) drawKey(c, k); popKey?.let { drawPop(c, it) } }
        }
    }

    private fun drawBar(c: Canvas) {
        val w = width.toFloat()
        val dec = ime.dec
        candX.clear(); candW.clear()
        if (mode == M_CLIP) {
            drawIcon(c, R.drawable.i_back, d(28f), barH / 2, th.fg)
            pText.textSize = 15 * sp; pText.color = th.fg; pText.typeface = Typeface.DEFAULT_BOLD
            c.drawText("剪贴板", w / 2, barH / 2 + 5 * sp, pText)
            pText.typeface = Typeface.DEFAULT
            pText.textSize = 14 * sp; pText.color = th.sub
            c.drawText("清空", w - d(34f), barH / 2 + 5 * sp, pText)
            return
        }
        if (dec.composing || dec.predicting) {
            var base = barH / 2 + 7 * sp
            if (dec.composing) {
                pSmall.textSize = 14 * sp; pSmall.color = th.sub
                c.drawText(dec.display, padH + d(10f), d(15f), pSmall)
                base = d(38f)
            }
            pCand.textSize = 19 * sp
            var x = padH + d(4f)
            c.save()
            c.clipRect(0f, 0f, if (expanded) 0f else w - d(44f), barH)
            dec.cands.forEachIndexed { i, s ->
                val tw = pCand.measureText(s) + d(24f)
                candX.add(x); candW.add(tw)
                val dx = x - scroll
                if (dx + tw > 0 && dx < w) {
                    pCand.color = if (i == 0 && !dec.predicting) th.accent else th.fg
                    pCand.typeface = if (i == 0 && !dec.predicting) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    c.drawText(s, dx + d(12f), base, pCand)
                }
                x += tw
            }
            c.restore()
            maxScroll = max(0f, x - w + padH + d(44f))
            if (expanded || maxScroll > 0f) {
                drawIcon(c, if (expanded) R.drawable.i_up else R.drawable.i_down, w - d(24f), if (dec.composing) d(30f) else barH / 2, th.fg)
            }
            return
        }
        drawIcon(c, R.drawable.i_clip, d(30f), barH / 2, th.fg)
        drawIcon(c, R.drawable.i_set, d(82f), barH / 2, th.fg)
        pSmall.textSize = 12 * sp; pSmall.color = th.sub
        if (zh && Prefs.shuang > 0) c.drawText(Shuang.names[Prefs.shuang] + "双拼", d(112f), barH / 2 + 4 * sp, pSmall)
        drawIcon(c, R.drawable.i_down, w - d(30f), barH / 2, th.fg)
    }

    private fun drawIcon(c: Canvas, id: Int, cx: Float, cy: Float, color: Int, size: Float = 22f) {
        val dr = icon(id)
        val s = d(size) / 2
        dr.setBounds((cx - s).toInt(), (cy - s).toInt(), (cx + s).toInt(), (cy + s).toInt())
        dr.setTint(color)
        dr.draw(c)
    }

    private fun isFunc(k: K) = k.type != CH && k.type != SPACE

    private fun drawKey(c: Canvas, k: K) {
        val down = pressed.values.any { it.k === k }
        val r = tmp
        r.set(k.r)
        val rad = d(12f)
        val enter = k.type == ENTER
        if (th.acry) {
            val lift = d(3f)
            pFill.shader = null
            pFill.color = if (enter) Look.mix(th.primary, Color.BLACK, .25f) else Look.alpha(Look.mix(th.accent, th.base, .45f), if (th.dark) .55f else .45f)
            pFill.setShadowLayer(d(5f), 0f, d(2f), 0x33000000)
            c.drawRoundRect(r, rad, rad, pFill)
            pFill.clearShadowLayer()
            if (down) r.set(r.left, r.top + d(2f), r.right, r.bottom - d(1f)) else r.set(r.left, r.top, r.right, r.bottom - lift)
            if (enter) { pFill.shader = null; pFill.color = Look.mix(th.primary, Color.WHITE, .08f) } else pFill.shader = k.cap
            c.drawRoundRect(r, rad, rad, pFill)
            pFill.shader = null
            if (!enter) { pNoise.alpha = 26; c.drawRoundRect(r, rad, rad, pNoise) }
            pRim.shader = k.rim; pRim.strokeWidth = d(1f)
            c.drawRoundRect(r.left + d(.5f), r.top + d(.5f), r.right - d(.5f), r.bottom - d(.5f), rad, rad, pRim)
        } else {
            if (down) { val s = .94f; val cx = r.centerX(); val cy = r.centerY(); r.set(cx - r.width() * s / 2, cy - r.height() * s / 2, cx + r.width() * s / 2, cy + r.height() * s / 2) }
            pFill.shader = null
            pFill.color = when {
                enter -> Look.alpha(th.primary, .85f)
                down -> Look.alpha(Color.WHITE, if (th.dark) .3f else .55f)
                isFunc(k) -> Look.alpha(Color.WHITE, if (th.dark) .08f else .5f)
                else -> Look.alpha(Color.WHITE, if (th.dark) .16f else .88f)
            }
            pFill.setShadowLayer(d(6f), 0f, d(2f), if (th.dark) 0x30000000 else 0x1A000000)
            c.drawRoundRect(r, rad, rad, pFill)
            pFill.clearShadowLayer()
            pRim.shader = k.rim; pRim.strokeWidth = d(1f)
            c.drawRoundRect(r.left + d(.5f), r.top + d(.5f), r.right - d(.5f), r.bottom - d(.5f), rad, rad, pRim)
        }
        val fg = if (enter) th.onPrimary else th.fg
        val cx = r.centerX(); val cy = r.centerY()
        when (k.type) {
            SHIFT -> {
                drawIcon(c, if (shift > 0) R.drawable.i_shift_on else R.drawable.i_shift, cx, cy, fg)
                if (shift == 2) { pFill.color = fg; c.drawRoundRect(cx - d(7f), cy + d(13f), cx + d(7f), cy + d(14.5f), d(1f), d(1f), pFill) }
            }
            DEL -> drawIcon(c, R.drawable.i_del, cx, cy, fg)
            ENTER -> if (enterLabel.isEmpty()) drawIcon(c, R.drawable.i_enter, cx, cy, fg) else label(c, enterLabel, cx, cy, 15f, fg, true)
            SPACE -> label(c, if (zh && mode == M_LET) "轻写" else "space", cx, cy, 13f, th.sub, false)
            NUM, LANG, BACK, MORE -> label(c, k.label, cx, cy, if (k.label.length > 1) 15f else 17f, fg, false)
            else -> {
                val t = if (!zh && mode == M_LET && shift > 0 && k.label.length == 1 && k.label[0].isLetter()) k.label.uppercase() else k.label
                label(c, t, cx, cy, if (t.length == 1 && t[0].isLetterOrDigit()) 22f else 19f, fg, false)
                if (k.alt.isNotEmpty()) { pSmall.textSize = 9 * sp; pSmall.color = th.sub; c.drawText(k.alt, r.right - d(10f), r.top + d(12f), pSmall) }
            }
        }
    }

    private fun label(c: Canvas, t: String, cx: Float, cy: Float, size: Float, color: Int, bold: Boolean) {
        pText.textSize = size * sp
        pText.color = color
        pText.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val fm = pText.fontMetrics
        c.drawText(t, cx, cy - (fm.ascent + fm.descent) / 2, pText)
    }

    private fun drawPop(c: Canvas, k: K) {
        val bw = max(k.r.width() * 1.25f, d(46f))
        val bh = keyH * 1.18f
        var bottom = k.r.top + keyH * .18f
        var top = bottom - bh
        if (top < d(2f)) { top = d(2f); bottom = top + bh }
        val left = (k.r.centerX() - bw / 2).coerceIn(d(2f), width - bw - d(2f))
        tmp.set(left, top, left + bw, bottom)
        val rad = d(16f)
        pFill.shader = null
        pFill.color = if (th.dark) Look.alpha(Look.mix(th.base, Color.WHITE, .14f), .96f) else Look.alpha(Look.mix(th.base, Color.WHITE, .7f), .97f)
        pFill.setShadowLayer(d(12f), 0f, d(4f), 0x40000000)
        c.drawRoundRect(tmp, rad, rad, pFill)
        pFill.clearShadowLayer()
        pRim.shader = LinearGradient(tmp.left, tmp.top, tmp.right, tmp.bottom, intArrayOf(Look.alpha(Color.WHITE, .8f), Look.alpha(Color.WHITE, .1f), Look.alpha(Color.WHITE, .4f)), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(tmp, rad, rad, pRim)
        val t = if (popAlt && k.alt.isNotEmpty()) k.alt else if (!zh && mode == M_LET && shift > 0 && k.label[0].isLetter()) k.label.uppercase() else k.label
        label(c, t, tmp.centerX(), tmp.top + bh * .42f, 30f, if (th.acry) th.ink else if (th.dark) Color.WHITE else 0xFF141414.toInt(), false)
    }

    private val clipTop get() = barH + padTop
    private val clipBottom get() = height - navInset - padBot
    private val itemH get() = d(56f)

    private fun drawClips(c: Canvas) {
        val w = width.toFloat()
        c.save()
        c.clipRect(0f, clipTop, w, clipBottom)
        if (clips.isEmpty()) {
            label(c, "复制的内容会出现在这里", w / 2, (clipTop + clipBottom) / 2, 14f, th.sub, false)
        }
        pSmall.textSize = 15 * sp; pSmall.color = th.fg
        var y = clipTop - clipScroll
        clips.forEach { s ->
            if (y + itemH > clipTop && y < clipBottom) {
                tmp.set(padH + d(4f), y, w - padH - d(4f), y + itemH - d(8f))
                pFill.shader = null
                pFill.color = if (th.acry) Look.alpha(Color.WHITE, if (th.dark) .14f else .55f) else Look.alpha(Color.WHITE, if (th.dark) .09f else .4f)
                c.drawRoundRect(tmp, d(12f), d(12f), pFill)
                pRim.shader = null; pRim.color = Look.alpha(Color.WHITE, if (th.dark) .14f else .5f); pRim.strokeWidth = d(.8f)
                c.drawRoundRect(tmp, d(12f), d(12f), pRim)
                val one = s.replace('\n', ' ')
                val t = TextUtils.ellipsize(one, pSmall, tmp.width() - d(28f), TextUtils.TruncateAt.END)
                val fm = pSmall.fontMetrics
                c.drawText(t, 0, t.length, tmp.left + d(14f), tmp.centerY() - (fm.ascent + fm.descent) / 2, pSmall)
            }
            y += itemH
        }
        c.restore()
        clipMax = max(0f, clips.size * itemH - (clipBottom - clipTop))
    }

    private fun hit(x: Float, y: Float): K? {
        var best: K? = null
        var bd = Float.MAX_VALUE
        for (k in keys) {
            val dx = max(max(k.r.left - x, 0f), x - k.r.right)
            val dy = max(max(k.r.top - y, 0f), y - k.r.bottom)
            val dd = dx * dx + dy * dy * 3
            if (dd < bd) { bd = dd; best = k }
        }
        return if (bd < d(28f) * d(28f)) best else null
    }

    private fun buzz() {
        if (Prefs.vibrate) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (Prefs.sound) ime.click()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_MOVE -> for (p in 0 until e.pointerCount) move(e.getPointerId(p), e.getX(p), e.getY(p))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_CANCEL -> {
                pressed.clear(); popKey = null; trackPid = -1; stopRepeat()
                h.removeCallbacks(longPress); h.removeCallbacks(alt); invalidate()
            }
        }
        return true
    }

    private val gridMode get() = expanded && (ime.dec.composing || ime.dec.predicting)

    private fun down(pid: Int, x: Float, y: Float) {
        if (y < barH) {
            trackPid = pid; trackArea = 0; trackX0 = x; trackY0 = y; scroll0 = scroll; moved = false
            return
        }
        if (gridMode) {
            trackPid = pid; trackArea = 2; trackX0 = x; trackY0 = y; scroll0 = gridScroll; moved = false
            return
        }
        if (mode == M_CLIP) {
            trackPid = pid; trackArea = 1; trackX0 = x; trackY0 = y; scroll0 = clipScroll; moved = false; longFired = false
            longIdx = ((y - clipTop + clipScroll) / itemH).toInt().let { if (it in clips.indices) it else -1 }
            h.postDelayed(longPress, 500)
            return
        }
        val k = hit(x, y) ?: return
        pressed.values.filter { it.k.type == CH && !it.done }.forEach { it.done = true; commitKey(it.k) }
        buzz()
        pressed[pid] = Press(k, x)
        popAlt = false
        popKey = if (k.type == CH) k else null
        when (k.type) {
            CH -> { h.removeCallbacks(alt); if (k.alt.isNotEmpty()) h.postDelayed(alt, 380) }
            SPACE -> {}
            else -> act(k, pid)
        }
        invalidate()
    }

    private fun move(pid: Int, x: Float, y: Float) {
        if (pid == trackPid) {
            when (trackArea) {
                0 -> {
                    if (abs(x - trackX0) > d(8f)) moved = true
                    if (moved) { scroll = (scroll0 - (x - trackX0)).coerceIn(0f, maxScroll); invalidate() }
                }
                1 -> {
                    if (abs(y - trackY0) > d(8f)) { moved = true; h.removeCallbacks(longPress) }
                    if (moved) { clipScroll = (scroll0 - (y - trackY0)).coerceIn(0f, clipMax); invalidate() }
                }
                else -> {
                    if (abs(y - trackY0) > d(8f)) moved = true
                    if (moved) { gridScroll = (scroll0 - (y - trackY0)).coerceIn(0f, gridMax); invalidate() }
                }
            }
            return
        }
        val p = pressed[pid] ?: return
        if (p.k.type == SPACE) {
            val st = ((x - p.x0) / d(13f)).toInt()
            if (st != p.steps) {
                if (!p.done && abs(x - p.x0) > d(16f)) p.done = true
                if (p.done) { ime.moveCursor(st - p.steps); p.steps = st; if (Prefs.vibrate) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
        }
    }

    private fun up(pid: Int, x: Float, y: Float) {
        if (pid == trackPid) {
            trackPid = -1
            h.removeCallbacks(longPress)
            if (!moved) when (trackArea) {
                0 -> barTap(x)
                1 -> if (!longFired && longIdx >= 0) { buzz(); ime.paste(clips[longIdx]) }
                else -> gridTap(x, y)
            }
            return
        }
        val p = pressed.remove(pid) ?: return
        val k = p.k
        when (k.type) {
            CH -> { h.removeCallbacks(alt); if (!p.done) commitKey(k) }
            SPACE -> if (!p.done) ime.onSpace()
            DEL -> if (pid == repeatPid) stopRepeat()
        }
        if (popKey == k) popKey = null
        invalidate()
    }

    private fun commitKey(k: K) {
        var s = k.code
        if (!zh && mode == M_LET && shift > 0 && s.length == 1 && s[0].isLetter()) s = s.uppercase()
        ime.onChar(s, zh && mode == M_LET)
        if (shift == 1 && !zh) shift = 0
    }

    private fun stopRepeat() { h.removeCallbacks(repeat); repeatPid = -1 }

    private fun barTap(x: Float) {
        val w = width.toFloat()
        if (mode == M_CLIP) {
            if (x < d(70f)) { buzz(); mode = M_LET; build() }
            else if (x > w - d(80f)) { buzz(); Clips.clear(); clips = emptyList(); invalidate() }
            return
        }
        val dec = ime.dec
        if (dec.composing || dec.predicting) {
            if (x > w - d(48f) && (expanded || maxScroll > 0f)) { buzz(); expanded = !expanded; gridScroll = 0f; invalidate(); return }
            if (expanded) return
            val xx = x + scroll
            for (j in candX.indices) if (xx >= candX[j] && xx < candX[j] + candW[j]) { buzz(); scroll = 0f; ime.onPick(j); return }
            return
        }
        when {
            x < d(56f) -> { buzz(); ime.grabClip(); mode = M_CLIP; build() }
            x < d(108f) -> { buzz(); ime.openSettings() }
            x > w - d(60f) -> { buzz(); ime.hide() }
        }
    }

    private fun gridTap(x: Float, y: Float) {
        val yy = y + gridScroll
        gridR.forEachIndexed { j, r -> if (r.contains(x, yy)) { buzz(); ime.onPick(j); gridScroll = 0f; return } }
    }

    private fun drawGrid(c: Canvas) {
        val w = width.toFloat()
        val top = barH + padTop
        val bottom = height - navInset - padBot
        pCand.textSize = 19 * sp
        pCand.typeface = Typeface.DEFAULT
        gridR.clear()
        val cellH = d(50f)
        val minW = (w - 2 * padH) / 5
        var x = padH; var y = top
        ime.dec.cands.forEach { s ->
            val cw = max(minW, pCand.measureText(s) + d(28f)).coerceAtMost(w - 2 * padH)
            if (x + cw > w - padH + 1) { x = padH; y += cellH }
            gridR.add(RectF(x, y, x + cw, y + cellH))
            x += cw
        }
        gridMax = max(0f, y + cellH - bottom)
        c.save()
        c.clipRect(0f, top, w, bottom)
        pRim.shader = null; pRim.strokeWidth = d(.6f); pRim.color = Look.alpha(th.fg, .12f)
        gridR.forEachIndexed { j, r ->
            val ty = r.top - gridScroll
            if (ty + cellH < top || ty > bottom) return@forEachIndexed
            c.drawLine(r.left, ty + cellH, r.right, ty + cellH, pRim)
            pCand.color = if (j == 0 && !ime.dec.predicting) th.accent else th.fg
            val tw = pCand.measureText(ime.dec.cands[j])
            val fm = pCand.fontMetrics
            c.drawText(ime.dec.cands[j], r.centerX() - tw / 2, ty + cellH / 2 - (fm.ascent + fm.descent) / 2, pCand)
        }
        c.restore()
    }

    private fun act(k: K, pid: Int) {
        when (k.type) {
            DEL -> { ime.onDelete(); repeatPid = pid; h.removeCallbacks(repeat); h.postDelayed(repeat, 420) }
            SHIFT -> {
                val now = System.currentTimeMillis()
                shift = when {
                    shift == 2 -> 0
                    shift == 1 && now - lastShift < 350 -> 2
                    shift == 1 -> 0
                    else -> 1
                }
                lastShift = now
                if (zh && shift > 0) { ime.commitRaw(); zh = false; build() }
            }
            NUM -> { ime.commitRaw(); mode = M_NUM; build() }
            MORE -> { mode = M_MORE; build() }
            BACK -> { mode = M_LET; build() }
            LANG -> { ime.commitRaw(); zh = !zh; shift = 0; build() }
            ENTER -> ime.onEnter()
        }
    }

    fun refresh() {
        val dec = ime.dec
        if (!dec.composing && !dec.predicting) { scroll = 0f; expanded = false }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        h.removeCallbacksAndMessages(null)
    }
}
