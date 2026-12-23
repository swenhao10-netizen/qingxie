package com.novi.qingxie

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo

class QxIme : InputMethodService() {
    lateinit var dec: Decoder
    private var kv: KeyboardView? = null
    private var stamp = -1L
    private var info: EditorInfo? = null
    private var cm: ClipboardManager? = null
    private val clipL = ClipboardManager.OnPrimaryClipChangedListener { grabClip() }
    private val blurL = java.util.function.Consumer<Boolean> { ok -> kv?.let { it.blurOk = ok && Prefs.bg == 0L; it.invalidate() }; applyWindow() }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        dec = Decoder(this)
        cm = getSystemService(ClipboardManager::class.java)
        cm?.addPrimaryClipChangedListener(clipL)
        if (Build.VERSION.SDK_INT >= 31) getSystemService(WindowManager::class.java)?.addCrossWindowBlurEnabledListener(mainExecutor, blurL)
    }

    override fun onDestroy() {
        cm?.removePrimaryClipChangedListener(clipL)
        if (Build.VERSION.SDK_INT >= 31) getSystemService(WindowManager::class.java)?.removeCrossWindowBlurEnabledListener(blurL)
        dec.flush()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val v = KeyboardView(this, this)
        v.setOnApplyWindowInsetsListener { view, ins ->
            val nb = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.navigationBars()).bottom else @Suppress("DEPRECATION") ins.systemWindowInsetBottom
            val k = view as KeyboardView
            if (k.navInset != nb) { k.navInset = nb; k.requestLayout() }
            ins
        }
        kv = v
        stamp = Prefs.stamp
        return v
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(ei: EditorInfo, restarting: Boolean) {
        super.onStartInputView(ei, restarting)
        info = ei
        dec.reset()
        val v = kv ?: return
        if (Prefs.stamp != stamp) { stamp = Prefs.stamp; v.reload(); v.newBg() }
        v.start(ei)
        applyWindow()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        dec.reset()
        dec.flush()
        kv?.refresh()
    }

    private fun applyWindow() {
        val w = window?.window ?: return
        w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        w.setGravity(android.view.Gravity.BOTTOM)
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w.setFormat(PixelFormat.TRANSLUCENT)
        @Suppress("DEPRECATION")
        w.navigationBarColor = Color.TRANSPARENT
        var ok = false
        if (Build.VERSION.SDK_INT >= 31) {
            ok = getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true && Prefs.bg == 0L
            w.setBackgroundBlurRadius(if (ok) (Prefs.blur * resources.displayMetrics.density).toInt() else 0)
        }
        kv?.let { it.blurOk = ok; it.invalidate() }
    }

    private fun ic() = currentInputConnection

    private fun commit(s: CharSequence) { ic()?.commitText(s, 1) }

    fun commitRaw() {
        if (dec.composing) commit(dec.raw.toString())
        dec.reset()
        kv?.refresh()
    }

    fun onChar(s: String, zhMode: Boolean) {
        val c = s[0]
        val letter = s.length == 1 && (c in 'a'..'z' || (c == ';' && Prefs.shuang == 3))
        if (zhMode && letter) {
            dec.clearPredict()
            if (dec.raw.length < 26) dec.raw.append(c)
            dec.search(Prefs.shuang)
            kv?.refresh()
            return
        }
        if (dec.composing) {
            val first = dec.choose(0)
            if (first != null) commit(first) else commit(dec.raw.toString())
        }
        dec.reset()
        commit(s)
        kv?.refresh()
    }

    fun onDelete() {
        when {
            dec.composing -> {
                dec.raw.setLength(dec.raw.length - 1)
                if (dec.raw.isEmpty()) dec.reset() else dec.search(Prefs.shuang)
            }
            dec.predicting -> dec.clearPredict()
            else -> {
                val ic = ic() ?: return
                val sel = ic.getSelectedText(0)
                if (!sel.isNullOrEmpty()) ic.commitText("", 1) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        kv?.refresh()
    }

    fun onSpace() {
        if (dec.composing) { onPick(0); return }
        dec.clearPredict()
        commit(" ")
        kv?.refresh()
    }

    fun onEnter() {
        if (dec.composing) { commitRaw(); return }
        dec.clearPredict()
        val ei = info
        val ic = ic()
        if (ei != null && ic != null) {
            val act = ei.imeOptions and EditorInfo.IME_MASK_ACTION
            val noAct = (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val multi = (ei.inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            if (!noAct && !multi && act != EditorInfo.IME_ACTION_NONE && act != EditorInfo.IME_ACTION_UNSPECIFIED) { ic.performEditorAction(act); kv?.refresh(); return }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        kv?.refresh()
    }

    fun onPick(i: Int) {
        val wasPredict = dec.predicting
        val s = dec.choose(i)
        if (s != null) {
            commit(s)
            dec.reset()
            dec.predict(s.takeLast(if (wasPredict) 2 else 3))
        }
        kv?.refresh()
    }

    fun moveCursor(n: Int) {
        if (n == 0 || dec.composing) return
        val code = if (n > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(n)) { sendDownUpKeyEvents(code) }
    }

    fun paste(s: String) { commitRaw(); commit(s) }

    fun grabClip() {
        try {
            val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!t.isNullOrBlank()) Clips.add(t)
        } catch (_: Exception) {}
    }

    fun click() {
        getSystemService(AudioManager::class.java)?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, -1f)
    }

    fun openSettings() {
        commitRaw()
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun hide() { commitRaw(); requestHideSelf(0) }
}
