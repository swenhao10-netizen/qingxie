package com.novi.qingxie

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import org.json.JSONArray

object Prefs {
    lateinit var sp: SharedPreferences
    fun init(c: Context) { if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("qx", Context.MODE_PRIVATE) }
    var material: Int
        get() = sp.getInt("material", 0)
        set(v) = sp.edit().putInt("material", v).apply()
    var mode: Int
        get() = sp.getInt("mode", 0)
        set(v) = sp.edit().putInt("mode", v).apply()
    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit().putInt("palette", v).apply()
    var custom: Int
        get() = sp.getInt("custom", 0)
        set(v) = sp.edit().putInt("custom", v).apply()
    var opacity: Int
        get() = sp.getInt("opacity", 35)
        set(v) = sp.edit().putInt("opacity", v).apply()
    var blur: Int
        get() = sp.getInt("blur", 24)
        set(v) = sp.edit().putInt("blur", v).apply()
    var shuang: Int
        get() = sp.getInt("shuang", 0)
        set(v) = sp.edit().putInt("shuang", v).apply()
    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()
    var sound: Boolean
        get() = sp.getBoolean("sound", false)
        set(v) = sp.edit().putBoolean("sound", v).apply()
    var height: Int
        get() = sp.getInt("height", 100)
        set(v) = sp.edit().putInt("height", v).apply()
    var bg: Long
        get() = sp.getLong("bg", 0L)
        set(v) = sp.edit().putLong("bg", v).apply()
    var stamp: Long
        get() = sp.getLong("stamp", 0L)
        set(v) = sp.edit().putLong("stamp", v).apply()
    fun touch() { stamp = System.currentTimeMillis() }
}

class Pal(val name: String, val c: IntArray)

object Look {
    val pals = listOf(
        Pal("青出于蓝", h(0xF7F4ED, 0x2B333E, 0x1661AB, 0x1772B4, 0x2775B6)),
        Pal("落红有情", h(0xFBECDE, 0x80766E, 0xF0ADA0, 0xCE5777, 0xF34718)),
        Pal("水绿相宜", h(0xEEF7F2, 0x314A43, 0x579572, 0x1BA784, 0x22A2C3)),
        Pal("白立五色", h(0xF1F0ED, 0x2F2F35, 0x1661AB, 0xF43E06, 0xFCC307)),
        Pal("宫墙丹黄", h(0xF7F4ED, 0x483332, 0xED5126, 0xFCC307, 0x5BAE23)),
        Pal("江山青绿", h(0xF7F4ED, 0x617172, 0xB9DEC9, 0x2C9678, 0x1661AB)),
        Pal("烟霞桃绛", h(0xE2E1E4, 0x80766E, 0xF0ADA0, 0xEA517F, 0xEE2C79)),
        Pal("霁雪岚青", h(0xD8E3E7, 0x5E616D, 0x2775B6, 0x22A2C3, 0x158BB8)),
        Pal("春融", h(0xEEF7F2, 0xCAD3C3, 0x55BB8A, 0xFBA414, 0xEA517F)),
        Pal("秋实", h(0xF7F4ED, 0xDE7622, 0xBEC936, 0xF34718, 0x4D4030)),
        Pal("冬夜", h(0xF1F0ED, 0x5E616D, 0x2E317C, 0x1661AB, 0x1E131D)),
        Pal("霜叶丹砂", h(0xF1F0ED, 0x80766E, 0xBE7E4A, 0xED5126, 0xF43E06)),
        Pal("国潮金朱", h(0xF7F4ED, 0x2F2F35, 0xFFD111, 0xF43E06, 0x4D1018)),
        Pal("青瓷雾岚", h(0xD8E3E7, 0x617172, 0x92B3A5, 0x22A2C3, 0x5E616D)),
        Pal("山茶暖棕", h(0xFBECDE, 0x4F4032, 0xBE7E4A, 0xCF7543, 0x5C1E19)),
        Pal("海棠绛紫", h(0xE2E1E4, 0x4F383E, 0xF03752, 0xAD6598, 0x1E131D)),
    )

    private fun h(vararg v: Int) = IntArray(v.size) { 0xFF000000.toInt() or v[it] }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = (((a shr s) and 255) * (1 - t) + ((b shr s) and 255) * t).toInt().coerceIn(0, 255)
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    fun lum(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0

    fun alpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    fun dark(ctx: Context) = when (Prefs.mode) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun colors(): IntArray {
        val cu = Prefs.custom
        return if (Prefs.palette < 0 && cu != 0) intArrayOf(0xFFF7F4ED.toInt(), 0xFF2B333E.toInt(), cu, cu, cu) else pals[Prefs.palette.coerceIn(0, pals.size - 1)].c
    }
}

class Th(ctx: Context) {
    val dark = Look.dark(ctx)
    val acry = Prefs.material == 1
    private val c = Look.colors()
    private fun lift(x: Int) = if (dark && Look.lum(x) < 0.3) Look.mix(x, Color.WHITE, 0.42f) else x
    val primary = lift(c[2])
    val accent = lift(c[3])
    val base = if (dark) Look.mix(c[1], Color.BLACK, 0.74f) else c[0]
    val ink = if (dark) Look.mix(c[0], Color.WHITE, 0.2f) else c[1]
    val o = Prefs.opacity / 100f
    val fg = if (acry) ink else if (dark) 0xF5FFFFFF.toInt() else 0xE6141414.toInt()
    val sub = Look.alpha(fg, 0.55f)
    val onPrimary = if (Look.lum(primary) > 0.72) 0xFF1A1A1A.toInt() else Color.WHITE
}

object Clips {
    private const val MAX = 60
    fun all(): MutableList<String> {
        val a = try { JSONArray(Prefs.sp.getString("clips", "[]")) } catch (_: Exception) { JSONArray() }
        return MutableList(a.length()) { a.getString(it) }
    }
    private fun save(l: List<String>) { Prefs.sp.edit().putString("clips", JSONArray(l).toString()).apply() }
    fun add(s: String) {
        val t = s.trim()
        if (t.isEmpty() || t.length > 5000) return
        val l = all(); l.remove(t); l.add(0, t)
        save(l.take(MAX))
    }
    fun remove(i: Int) { val l = all(); if (i in l.indices) { l.removeAt(i); save(l) } }
    fun clear() = save(emptyList())
}
