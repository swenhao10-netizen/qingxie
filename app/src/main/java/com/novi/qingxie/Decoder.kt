package com.novi.qingxie

import android.content.Context
import java.io.File

class Decoder(ctx: Context) {
    var ok = false
    val raw = StringBuilder()
    var cands: List<String> = emptyList()
    var display = ""
    var predicting = false
    private var fixed = 0
    private var full = ""
    private var finished = false

    init {
        try {
            val f = File(ctx.filesDir, "dict_pinyin.dat")
            val len = ctx.assets.openFd("dict_pinyin.dat").use { it.length }
            if (!f.exists() || f.length() != len) ctx.assets.open("dict_pinyin.dat").use { i -> f.outputStream().use { i.copyTo(it) } }
            ok = Engine.nativeImOpenDecoder(cs(f.path), cs(File(ctx.filesDir, "usr_dict.dat").path))
        } catch (_: Throwable) { ok = false }
    }

    private fun cs(s: String) = (s + "\u0000").toByteArray()

    val composing get() = raw.isNotEmpty()

    fun reset() {
        raw.setLength(0); cands = emptyList(); display = ""; predicting = false; fixed = 0; full = ""
        if (ok) Engine.nativeImResetSearch()
    }

    fun search(scheme: Int) {
        predicting = false
        if (raw.isEmpty()) { reset(); return }
        if (!ok) { cands = listOf(raw.toString()); display = raw.toString(); return }
        val sp = if (scheme == 0) raw.toString() else Shuang.toFull(raw.toString(), scheme)
        val b = cs(sp)
        Engine.nativeImResetSearch()
        update(Engine.nativeImSearch(b, sp.length))
        if (scheme != 0 && fixed == 0) display = sp.replace('\'', ' ')
    }

    private fun update(n0: Int) {
        val n = n0.coerceAtLeast(0)
        full = Engine.nativeImGetChoice(0)
        fixed = Engine.nativeImGetFixedLen()
        val ss = Engine.nativeImGetSplStart()
        val py = Engine.nativeImGetPyStr(false)
        val rest = if (fixed + 1 < ss.size) py.substring(ss[fixed + 1].coerceIn(0, py.length)) else ""
        display = full.take(fixed) + rest
        finished = ss.size == fixed + 2
        val l = ArrayList<String>()
        for (i in 0 until minOf(n, 120)) {
            var s = Engine.nativeImGetChoice(i)
            if (i == 0) s = s.substring(fixed.coerceAtMost(s.length))
            if (s.isNotEmpty()) l.add(s)
        }
        if (l.isEmpty()) l.add(raw.toString())
        cands = l
    }

    fun choose(i: Int): String? {
        if (predicting) { val s = cands.getOrNull(i); predicting = false; cands = emptyList(); return s }
        if (!ok) { val s = raw.toString(); reset(); return s }
        update(Engine.nativeImChoose(i))
        return if (finished) full.take(fixed) else null
    }

    fun predict(before: CharSequence) {
        raw.setLength(0); display = ""
        if (!ok || before.isEmpty()) { cands = emptyList(); predicting = false; return }
        val n = Engine.nativeImGetPredictsNum(before.toString())
        val l = ArrayList<String>()
        for (i in 0 until minOf(n, 40)) { val s = Engine.nativeImGetPredictItem(i); if (s.isNotEmpty()) l.add(s) }
        cands = l
        predicting = l.isNotEmpty()
    }

    fun clearPredict() { if (predicting) { predicting = false; cands = emptyList() } }

    fun flush() { if (ok) Engine.nativeImFlushCache() }
}

object Shuang {
    private val valid = ("a ai an ang ao ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua chuai chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo da dai dan dang dao de dei den deng di dia dian diao die ding diu dong dou du duan dui dun duo e ei en eng er fa fan fang fei fen feng fo fou fu ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo ha hai han hang hao he hei hen heng hong hou hu hua huai huan huang hui hun huo ji jia jian jiang jiao jie jin jing jiong jiu ju juan jue jun ka kai kan kang kao ke kei ken keng kong kou ku kua kuai kuan kuang kui kun kuo la lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu lo long lou lu luan lue lun luo lv ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo mou mu na nai nan nang nao ne nei nen neng ni nian niang niao nie nin ning niu nong nou nu nuan nue nuo nv o ou pa pai pan pang pao pei pen peng pi pian piao pie pin ping po pou pu qi qia qian qiang qiao qie qin qing qiong qiu qu quan que qun ran rang rao re ren reng ri rong rou ru ruan rui run ruo sa sai san sang sao se sen seng sha shai shan shang shao she shei shen sheng shi shou shu shua shuai shuan shuang shui shun shuo si song sou su suan sui sun suo ta tai tan tang tao te tei teng ti tian tiao tie ting tong tou tu tuan tui tun tuo wa wai wan wang wei wen weng wo wu xi xia xian xiang xiao xie xin xing xiong xiu xu xuan xue xun ya yan yang yao ye yi yin ying yo yong you yu yuan yue yun za zai zan zang zao ze zei zen zeng zha zhai zhan zhang zhao zhe zhei zhen zheng zhi zhong zhou zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong zou zu zuan zui zun zuo").split(" ").toHashSet()

    private fun fin(s: String): Map<Char, List<String>> = s.split(" ").associate { p -> p[0] to p.substring(2).split(",") }

    private val xiaohe = fin("q:iu w:ei e:e r:uan,van t:ue,ve y:un,vn u:u i:i o:o,uo p:ie a:a s:ong,iong d:ai f:en g:eng h:ang j:an k:ing,uai l:iang,uang z:ou x:ia,ua c:ao v:ui,v b:in n:iao m:ian")
    private val ziranma = fin("q:iu w:ua,ia e:e r:uan,van t:ue,ve y:ing,uai u:u i:i o:o,uo p:un,vn a:a s:ong,iong d:iang,uang f:en g:eng h:ang j:an k:ao l:ai z:ei x:ie c:iao v:ui,v b:ou n:in m:ian")
    private val weiruan = fin("q:iu w:ia,ua e:e r:uan,er t:ue y:uai,v u:u i:i o:o,uo p:un a:a s:ong,iong d:iang,uang f:en g:eng h:ang j:an k:ao l:ai ;:ing z:ei x:ie c:iao v:ui,ve b:ou n:in m:ian")

    val names = listOf("关闭", "小鹤", "自然码", "微软")

    private fun ini(c: Char) = when (c) { 'v' -> "zh"; 'i' -> "ch"; 'u' -> "sh"; else -> c.toString() }

    private fun pair(a: Char, b: Char, scheme: Int): String {
        val t = when (scheme) { 1 -> xiaohe; 2 -> ziranma; else -> weiruan }
        val fs = t[b].orEmpty()
        if (scheme == 3 && a == 'o') {
            fs.firstOrNull { it in valid && it[0] in "aeo" }?.let { return it }
            return "o"
        }
        if (scheme != 3 && a in "aeo") {
            if (a == b) return a.toString()
            fs.firstOrNull { it.startsWith(a) && it in valid }?.let { return it }
            val lit = "$a$b"
            if (lit in valid) return lit
            return a.toString()
        }
        val i = ini(a)
        fs.forEach { f ->
            val s = i + f
            if (s in valid) return s
            val s2 = i + f.replace('v', 'u')
            if (s2 in valid) return s2
        }
        return i + b
    }

    fun toFull(keys: String, scheme: Int): String {
        val out = ArrayList<String>()
        var i = 0
        while (i < keys.length) {
            if (i + 1 < keys.length) { out.add(pair(keys[i], keys[i + 1], scheme)); i += 2 }
            else { out.add(if (scheme != 3 && keys[i] in "aeo") keys[i].toString() else ini(keys[i])); i++ }
        }
        return out.joinToString("'")
    }
}
