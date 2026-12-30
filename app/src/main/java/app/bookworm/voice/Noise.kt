package app.bookworm.voice

import android.graphics.Bitmap
import android.graphics.RectF
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Noises that are painted into a comic: which sound CRASH, KNOCK KNOCK or ドン stand for. */
object Noise {
    private fun r(sound: String, at: String) = sound to Regex("^(?:$at)$")
    // letters come one by one here: "CRAAAASH!!" is "crash", "KNOCK KNOCK" is "knock"
    private val RULES = listOf(
        r("laugh-evil", "(?:mu+|b+w*a+|g+[wy]*a+|n+ya+|he+|ke+|ku+|fu+)?(?:ha+r?){2,}|(?:ha+r+){2,}|(?:ku+){2,}|(?:ke+){2,}|zeha.*|(?:wa+)?(?:ha+){3,}"), r("laugh-man", "(?:he+h?){2,}|(?:ha+h?){2}|(?:ho+){2,}|(?:hi+){2,}|niya(?:niya)?|chu+ckle|snicker|snort"), r("gulp", "(?:g+l+[uo]+[gpk]+)+|gu+lp|goku(?:ri|goku)*|(?:gu+bi)+"), r("chew", "(?:mu+nch|cho+mp|ni+bble|paku|mogu|gatsu|sluu*rp)+|no+m(?:no+m)*"),
        r("steam", "f+s+t+|p+s+h+t*|h+i+s+s+|psst+|fu+shu+|tss+"), r("whispers", "(?:mu+r+mu+r*|cha+t+er|zawa|bla+h?|yada)+"), r("sigh", "si+gh|ha+[ae]h?|phe+w|who+f"), r("panting", "pa+nt(?:pa+nt)*|hu+ff(?:pu+ff)*|whee+ze|gasp"), r("groan", "[gn]+u+[hn]+|u+gh+|u+rgh+|o+f+|g+w*a+h+|gro+an"), r("sneeze", "a+h*cho+|hakusho.*"), r("snore", "z{3,}|sno+re"),
        r("rumble", "(?:go){3,}|(?:do){3,}|(?:zu){3,}|(?:ga){3,}"), r("punch", "t+h+r+[au]*c*k+|k+r+[au]*c+k+|(?:do|ba|bo|bi|go)(?:ki|kya|shi|ka|ga|su|go)+|bi+shi+|zu+ba+|ga+n+"), r("boom", "do+ka+n+|zu+do+n+|do+go+n+|bo+ka+n+"), r("heart", "(?:do+ki|do+kun|ba+ku)+"), r("snap", "sh*u+n+k+|k?ch+[ua]+n+k+|ga+cha+n?|cl+a+c+k+|(?:ka)?cha+(?:ri)?|ka+chi+|pa+chi+n?"), r("whoosh", "f+w+[sh]+k?|f+s+h+w+|s{3,}h+k?w?|fw+o+h*|hyu+n?|hyo+|shu+n?|byu+n?|za+|ba{2,}|sa{2,}|gyu+n"), r("splash", "(?:za{3,}|po+tsu|shi+to)+"), r("whoosh", "(?:pyu+|hyu{3,}|byu{3,})"),
        r("thunder", "k+r+a+(?:k|d)?a?[bt]?(?:h?o+m)|kra+ko+m|(?:b|k|d)?ru+m+b?l?e*|gr?o+m"), r("boom", "(?:k|s|f|t|p)?h?[aeiou]*(?:b|w|d)h?a*r?o+u?m+|bl?o+sh|bado+m|va+wo+m|fo+m|(?:ex|im)plo.*"), r("gun", "bl?a+m|ba+n+g|bu+d+a+|(?:r?a+t)?a*t+a+t+(?:a+t+)*|ra+ta+.*|pe+w|pi+ng|po+w+n?g|pa+ng|ptwing|spa+ng|ka+pow|bra+k+a?|bra+p+"),
        r("punch", "(?:k|s)?a*(?:p|b)[oa]+w+|w+h+a+m+|b[aio]+f+|s+[oa]+(?:c?k)|b+[aio]+s+h+|w?h?t?h?wh?a+c?k+|s+m+a+c?k+|s+l+a+p+|bo+n+k+|w+h+[ou]+m+p+|kru+nch|bu+mp|do+n+k+|to+n+k+|co+n+k+|whu+d|wha+p|wa+p|fwa+p|ki+ck|hit|do+f|kra+c?k|cra+c?k"),
        r("thud", "t+h+[auo]*[mnd]+[pbkcd]*|t+h+o+m+p*|t+h?[uo]+n?[kd]+|t+h+n+k+|dumf|flu*mp|wu*mp|pl[uo]+mp|du+n|do+m|clu+n?k|clo+mp|sto+mp|th?u*mp|klu*nk"),
        r("crash", "[ck]+(?:e?r+)?a+s+h+|s+m+a+s+h+|sma+k+sh|[ck]+r+u+n+c+h+|k+r+u+m+b.*|ka*bla+ng|kla+ta+.*|cla+t+e?r?|kra+s+k?|crumble"), r("glass", "s?h?a*t+e+r|shat+er|t+i+n+k+l*e*|[ck]+l*i+n+k+|cri+sh|kri+s+h?"),
        r("sword", "[ck]+l+a+n+[gk]+|[ck]+l+i+n+g+|s+h+i+n+[gk]+|s+c?h?w+i+n+g+|s+n+i+k+t+|t+c?h?i+n+g+|shi+k|sla+sh|schli+k|sla+sh|cla+ng|ka*cha+n+g"),
        r("splash", "(?:k|sp)?e*r?s*p+l+[aou]+s+h+|splo+sh|p+l+[oiu]+p+|dri+p|sploo?ge|glu+g|glo+p"), r("splat", "s+p+l+[aou]+[rt]+c?h?|s+q+u+[aei]+[lr]*[cs]*h+|squi+sh|splu+rt|splu+t|squi+rt|sho+rp"),
        r("whoosh", "[fv]*w+h*[oui]+s*h+|w+h*[oui]+[ps]+h*|(?:t|f|sh|v|s)*w+[aiou]+(?:p|sh|t|ff)+|w+h*[ip]+|whi*r*|sh+[ku]+|s+h+[ouw]*k+|s+w+[aio]+s*h+|z+[ou]+m+|f+l+[iau]+p+|fwo+.*|vo+m|s+h+[ouw]+m*|sho+p|z+i+p+|z+w+i+p+|f+s+h+|wo+sh|fi+t|thwi+p|swo+p|shuff|zoo*sh|ju+mp|lea+p|da+sh"),
        r("zap", "[bk]?z+[aiou]*[pktr]+[ck]*[aiou]*[pt]*|[bf]*z+[zt]+|bu*z+|cra+ckle|kra+ckle|si+z+le|fzz.*|skri*zz|ts+z+.*|pzz*t|bizz*t"), r("rip", "r+i+p+|sh?re+d|t+e+a+r+|s*k*r+i+p+|skri+tch|scra+tch|ra+sp|cha+k"), r("pop", "p+o+[pk]+|pu+ff?|poo+f|bo+p|blo+p|plu*ck"),
        r("knock", "k+n+o+c?k+|ra+p|kno+k|to+k"), r("door-slam", "s+l+a+m+|bla+p"), r("door-creak", "[ck]+r+[ei]+a*k+|c+r+e+a+[ck]+k*|s+c+r+e+[ec]*h+|s+k+r+e+[ec]*h*|squ+e+a+k+|e+r+k+|cre+k"), r("snap", "[ck]+l+[ia]+c?k+|s+n+[ai]+[pck]+|t+i+k+|t+c+h+k*|ch+[ia]*k+|sni+p|fli+ck|ka*chi*k|chu*nk|ka*cha+k|la+tch|ta+p|t+k+"),
        r("clock", "t+i+c+k+(?:to+c?k+)*|to+c+k+"), r("doorbell", "di+n+g+do+n+g+|do+n+g+|bi+n+g+(?:bo+n+g+)*"), r("phone", "b?r+i+n+g+|br+n+g*|ri*ng.*|br+i+ng"), r("bell", "d+i+n+g+|ti+ng|ja+ngle|ji+ngle|cla+nge*|ga+n+g|go+n+g+"), r("beep", "b+[eoi]+p+|blee+p|bli+p|bl+i+ng|di*t"),
        r("horn", "ho+n+k+|be+p+be+p|to+t|ho+n|pa+rp"), r("car", "v+r+[ou]+m+|br+u+m+|scre+ch|r+r+r+m*|vru+m|pu+t+|chu+g"), r("siren", "w+e+[eo]*w*o+.*|wa+i+l|we+o+|ne+no+"),
        r("dog", "w+[oau]+[ou]*f+|a+r+f+|b+a+r+k+|r+u+f+|bo+wo+w|ya+p|yi+p"), r("cat", "m+[eir]*[aeo]+w+|mi+a+[ou]+|pu+rr*|hi+s+"), r("growl", "g+r+[aou]*[wl]*[lh]*|r+[oa]+w*r+|r+a+w+r*|g+r+[aeiou]+w*l+|s+n+a+r+l+|ra+gh|ro+a+r.*|ra+[hw]+r*|gra+[hwr]+"),
        r("scream", "[ay]*a+[ie]*[eh]*h+|[aey]+i+e+[eh]*|e+k+|e+[ei]+k*|a+r+g+h+|y+a+[ahr]+g*h*|e+y+a+|a+u+g+h+|ya+|scre+a+m|shri+ek|na+h+"), r("wolf", "a+w*o+[ou]*w*|ho+wl|aro+"), r("owl", "ho+t|hu+t"), r("crow", "[ck]a+w+"), r("neigh", "ne+i+g+h+|whi+n+y+|hi+i+n"), r("horse", "[ck]+l+[io]+p+(?:clop)*|gallop"),
        r("steps", "st+e+p+|t+m+p+|pa+t+|pi+ta*pa+t.*|sku+ff|sta+p|tra+mp"), r("applause", "cla+p|a*pla+use"), r("coins", "cha*ching|ka*ching"), r("camera", "ka*cha+c?k|cli+ckcli+ck"), r("heart", "b+a+d+u+m+p*|thu*b|lubdub|ba+thu+mp|dokidoki"), r("bell", "ta+da+|chi+me"),
    )
    private val FAR = listOf("laugh-evil" to "ハハハ|ハッハッ|ククク|フハ|ワハ|ガハ|うへへ|하하하|크크|哈哈|嘿嘿", "laugh-man" to "あはは|アハ|ヘヘ|ニヤ|ニヤニヤ|くす|크|呵呵", "sneeze" to "ハックション|くしゅん|에취|阿嚏", "drip" to "ぼたぼた|ポタ|ピチョン|뚝뚝|滴答", "keyboard" to "カタカタ|타닥", "train-pass" to "ガタンゴトン|ガタゴト|덜컹|哐当", "neigh" to "ヒヒーン|히힝", "monkey" to "ウキ[ーィ]|キキー?ッ", "beep" to "ピコピコ|ピーピー|삐삐", "slap" to "パンパン|ピシャ|パチン|찰싹", "door-slam" to "バタン|バタッ|쾅당|嘭", "door-creak" to "ギシ|キイ|삐걱|吱", "scratching" to "ガリ|カリカリ|긁적|沙沙", "chew" to "ぱくぱく|パク|モグ|ムシャ|ガツガツ|우걱|냠", "gulp" to "ゴク|グビ|꿀꺽|咕嘟", "wings" to "パタパタ|バサ|펄럭|扑", "splash" to "ザーザー|ザアア|シトシト|쏴아|哗哗", "whoosh" to "ヒュー[ーウ]?|ビュウ|휘이|呼呼", "whispers" to "ザワ|ガヤ|웅성|嘈杂", "rumble" to "ガガガ|ゴゴゴ|ドドド|우르르|隆隆", "sigh" to "ハァ|はぁ|フゥ|ふう|하아|唉", "snore" to "グー|グウ|ZZZ|쿨쿨|呼噜", "panting" to "ハアハア|ゼエ|ぜぇ|헉헉", "whistle" to "ヒュルル|ピュー", "sting" to "ガーン|두둥", "thunder" to "ゴゴ|ゴロ|ドドド|쿠르|轟|轰隆", "gun" to "バン|パン|ダダ|バキュ|ズドン|탕|砰", "boom" to "ドー*ン|ドカ[ーァ]*ン|ボン|ボカン|쾅|콰|펑|爆", "heart" to "ドキ|ドク|두근", "glass" to "ガシャ|パリン|ガチャン|쨍", "crash" to "ガラガラ|グシャ|メキ|와장", "punch" to "バキ|ドカ|ボカ|ガッ|ゴッ|バシ|ゲシ|ドゴ|퍽|빠|啪", "thud" to "ドサ|ドス|ズシ|ドタ|털썩|咚", "knock" to "コンコン|トントン|똑똑|叩", "door-open" to "ガチャ|ガラッ|ギイ|철컥|덜컥",
        "whoosh" to "ヒュ|シュ|ビュ|ブン|サッ|バッ|ザッ|ダッ|휙|쉭|슉|嗖|唰", "splash" to "バシャ|ザバ|ドボ|ポチャ|첨벙|풍덩|哗", "zap" to "ビリ|バチ|ピカ|지직|파직", "sword" to "キン|ガキ|ジャキ|チャキ|챙|锵|鏘", "applause" to "パチパチ|짝짝", "snap" to "カチ|カチャ|パチ|ポキ|딱|찰칵|咔", "scream" to "キャ[ーァア]|うわ[ーぁあ]|ギャ[ーァア]|꺄|으악|啊啊", "dog" to "ワン|멍멍|汪", "cat" to "ニャ|야옹|喵", "steps" to "タッタ|コツ|カツ|スタ|ザク|저벅|뚜벅", "beep" to "ピピ|ピッ|삐", "phone" to "プルル|リリリ|따르릉|铃", "doorbell" to "ピンポン|딩동|叮", "car" to "ブロロ|ブオ|キキ[ーィ]|부릉|끼익", "growl" to "グル|ガオ|グオ|크르|크아|吼").map { (s, p) -> s to Regex(p) }

    /** The sound that [text] stands for; null if it is no noise that is known. */
    fun sound(text: String): String? {
        if (text.any { it.code > 0x2E80 }) return if (text.length > 14) null else FAR.firstOrNull { it.second.containsMatchIn(text) }?.first
        val w = text.lowercase().replace(Regex("[^a-z]+"), " ").trim().split(' ').filter { it.isNotEmpty() }; if (w.isEmpty() || w.size > 4 || w.sumOf { it.length } > 26) return null
        fun one(s: String): String? { if (s.length < 2) return null; val k = s.replace(Regex("(.)\\1{2,}"), "$1$1"); return RULES.firstOrNull { it.second.matches(k) }?.first }
        return one(w.joinToString("")) ?: w.firstNotNullOfOrNull { if (it.length > 2) one(it) else null }?.takeIf { w.size == w.count { x -> x.length < 3 || one(x) != null } }
    }
    /** What a noise begins like, when the rest of it was painted too wildly to be read. */
    fun like(text: String): String? { val t = text.lowercase().filter { it in 'a'..'z' }; if (t.length !in 2..7) return null
        return listOf("wh" to "whoosh", "sw" to "whoosh", "fw" to "whoosh", "sh" to "whoosh", "th" to "thud", "bo" to "boom", "ba" to "gun", "bl" to "gun", "po" to "punch", "cr" to "crash", "kr" to "crash", "sm" to "punch", "spl" to "splash", "sk" to "door-creak", "za" to "zap", "zz" to "zap", "kn" to "knock", "cl" to "snap", "sn" to "snap", "rr" to "growl", "gr" to "growl").firstOrNull { t.startsWith(it.first) }?.second }
    /** A painted noise nobody could read: long ones fly past, the others land. */
    fun some(box: RectF) = if (box.width() > box.height() * 1.25f) "thud" else "whoosh"

    val NEEDS: Set<String> = (RULES.map { it.first } + FAR.map { it.first } + listOf("thud", "whoosh")).toSet()
}

/** Where the pictures of a comic take place, as far as it can be heard. What was seen is remembered from panel to panel: one of them alone proves little. */
class Places(bytes: ByteArray, private val acc: FloatArray = FloatArray(NAMES.size)) {
    private val rows = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { b -> val n = b.remaining() / NAMES.size; Array(NAMES.size) { FloatArray(n).also { r -> b.get(r) } } }
    val state: FloatArray get() = acc.copyOf()
    var bed: String? = null; private set
    private var quiet = 0
    fun start(from: FloatArray?, bed: String?) { acc.fill(0f); from?.takeIf { it.size == acc.size }?.copyInto(acc); this.bed = bed; quiet = 0 }

    /** One more panel, as the eye that tells faces apart sees it. */
    fun see(v: FloatArray): String? {
        val z = FloatArray(rows.size) { k -> val r = rows[k]; var s = 0f; for (i in v.indices) s += v[i] * r[i]; (s - r[v.size]) * 100 }; val mid = z.sorted()[z.size / 2]
        for (k in z.indices) acc[k] = .6f * acc[k] + .4f * min(9f, max(-2f, z[k] - mid)); val o = acc.indices.sortedByDescending { acc[it] }; val top = o[0]
        if (top < BEDS && acc[top] > (SURE[NAMES[top]] ?: 3.6f)) { if (acc[top] - acc[o[1]] > .5f) { bed = SOUND[NAMES[top]] ?: NAMES[top]; quiet = 0 } } else if (++quiet > 8) bed = null
        return bed
    }
    companion object {
        private val NAMES = listOf("tavern", "city", "forest", "sea", "rain", "night", "fire", "cave", "market", "desert", "car", "plane", "room", "dog", "none"); /** The first of them can be heard; the rest only keep them honest. */ private const val BEDS = 10
        private val SURE = mapOf("rain" to 6.5f, "sea" to 6f, "night" to 5.5f, "market" to 4f, "desert" to 5f); private val SOUND = mapOf("desert" to "wind")
    }
}
