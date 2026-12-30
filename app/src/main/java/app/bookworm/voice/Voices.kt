package app.bookworm.voice

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class Kind { Story, Kokoro, Persian, Urdu, Nawa, Piper, Letters, Scribe, Music, Comic }

/** One file of a pack. A name with a folder in it is shared between packs. [sha] says whether it arrived whole. */
class Part(val name: String, val url: String, val bytes: Long, val sha: String)

/** Voices that are downloaded together. Nothing of them is inside the app. */
class Pack(val id: String, val name: String, val note: String, val kind: Kind, val langs: Set<String>, val parts: List<Part>) { val bytes = parts.sumOf { it.bytes } }

/** Someone who can read aloud. [pace] and [tone] make a voice slower or deeper than it was recorded. */
class Voice(val id: String, val name: String, val note: String, val pack: String, val n: Int, val langs: Set<String>, val pace: Float = 1f, val tone: Float = 1f, val style: String? = null) { val woman get() = note.contains("woman", true); fun slow(by: Float) = Voice(id, name, note, pack, n, langs, pace * by, tone, style); fun like(style: String) = Voice(id, name, note, pack, n, langs, pace, tone, style) }

/** Languages by their code, each written in its own letters. */
val LANGUAGES = linkedMapOf("en" to "English", "fr" to "Français", "es" to "Español", "it" to "Italiano", "de" to "Deutsch", "pt" to "Português", "el" to "Ελληνικά", "ur" to "اردو", "hi" to "हिन्दी", "fa" to "فارسی", "ar" to "العربية", "zh" to "中文", "ja" to "日本語", "ko" to "한국어", "tr" to "Türkçe", "ru" to "Русский", "nl" to "Nederlands", "pl" to "Polski", "sv" to "Svenska", "da" to "Dansk", "fi" to "Suomi", "cs" to "Čeština", "hu" to "Magyar", "ro" to "Română", "uk" to "Українська", "bg" to "Български", "id" to "Bahasa Indonesia", "vi" to "Tiếng Việt")

private const val HUB = "https://huggingface.co"
private val VOCODER = Part("shared/vocos22.onnx", "https://github.com/k2-fsa/sherpa-onnx/releases/download/vocoder-models/vocos-22khz-univ.onnx", 53884024, "0574a135aa1db2de6e181050db2ec528496cacd4a4701fc5d7faf9f9804c0081")

val PACKS: List<Pack> = run {
    val s = "$HUB/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4"; val k = "$HUB/csukuangfj/kokoro-multi-lang-v1_0/resolve/8da34122463e59320677a45b8b86ff182ba07c82"
    fun persian(id: String, who: String, note: String, rev: String, sha: String) = Pack(id, who, note, Kind.Persian, setOf("fa"), "$HUB/csukuangfj/matcha-tts-fa_en-$id/resolve/$rev".let { u -> listOf(Part("model.onnx", "$u/model.onnx", 74274830, sha), Part("tokens.txt", "$u/tokens.txt", 940, "a150821b57f584b5b76219e3d26441d85b857a4ea55675eafa9168c79bdfa54c"), VOCODER) })
    fun urdu(id: String, who: String, note: String, repo: String, rev: String, sha: String) = Pack(id, who, note, Kind.Urdu, setOf("ur"), listOf(Part("matcha_tts.onnx", "$HUB/AhsanTalal/$repo/resolve/$rev/matcha_tts.onnx", 75289695, sha), VOCODER))
    listOf(
        Pack("story", "Storytellers", "Ten clear voices that read 27 languages", Kind.Story, LANGUAGES.keys - setOf("ur", "fa", "zh"), listOf(
            Part("duration_predictor.int8.onnx", "$s/duration_predictor.int8.onnx", 3700147, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"), Part("text_encoder.int8.onnx", "$s/text_encoder.int8.onnx", 36416150, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
            Part("vector_estimator.int8.onnx", "$s/vector_estimator.int8.onnx", 78400833, "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"), Part("vocoder.int8.onnx", "$s/vocoder.int8.onnx", 25991073, "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"),
            Part("tts.json", "$s/tts.json", 8253, "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"), Part("unicode_indexer.bin", "$s/unicode_indexer.bin", 262144, "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"), Part("voice.bin", "$s/voice.bin", 517168, "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"))),
        Pack("heart", "Heart and friends", "Very natural English, and Chinese. Large, for fast devices", Kind.Kokoro, setOf("en", "zh"), listOf(
            Part("model.onnx", "$k/model.onnx", 325560556, "b40f62b166ac8164b0627ef48a0b358eda0985e272fb03ef5252e7206305da11"), Part("voices.bin", "$k/voices.bin", 28200960, "1c5a5b983d3d50d8586d437a51f3faa2da7919ce76a013c081e65671a3447c29"), Part("tokens.txt", "$k/tokens.txt", 687, "6ebb6bb288f20f3ae8d004d3c2ca27697da27c037d75e81a60e2a6a663f95425"),
            Part("lexicon-us-en.txt", "$k/lexicon-us-en.txt", 5956885, "7daaab53a181be9885b853a8582bf1838186317e5dadacbcef9c426d6fa0da14"), Part("lexicon-gb-en.txt", "$k/lexicon-gb-en.txt", 6366635, "c4cbb37316f62210dff52718a7afcaae24f50c032cc75ab47ae67b831d1049e7"), Part("lexicon-zh.txt", "$k/lexicon-zh.txt", 2367843, "5d099518aaa253253f4d65ea4a7d09cda204102fa2a44f929babc2ec3da3725c"))),
        Pack("nawa", "Mehr and Kamal", "Clear Urdu, a small download", Kind.Nawa, setOf("ur"), listOf(Part("nawa_fp32.onnx", "$HUB/mahwizzzz/Nawa-TTS/resolve/257e15bd77f8ee0eef8ee1597c99b3612c65eb23/nawa_fp32.onnx", 20321168, "570d0997ba9d45313c318c5b677af4e36352b072369a39fee753822b3e295aa5"))),
        Pack("fasih", "Fasih", "Urdu man, a recorded reader", Kind.Piper, setOf("ur"), listOf(Part("model.onnx", "$HUB/IhorShevchuk/piper-voice-ur-fasih/resolve/34436ca6cd529d3a49a80fb09d5cc2430475c0d8/ur_PK-fasih-medium-model.onnx", 64832023, "dd90575d8729222b1a90b3fc7137118588f7e3c89c41e4b88dfc8e4194313522"))),
        urdu("zara", "Zara", "Urdu woman", "urdu-matcha-tts-female", "3bbe26aee927294c03ecb98d497db31d7c4f9c4e", "8b8ce91c93365823b067ec61a7453f017092306f340dc222262bd9ba7deb9f26"),
        urdu("ahsan", "Ahsan", "Urdu man", "urdu-matcha-tts", "d2201d251bf13bc461e7ef88ba889aa780246ee4", "5d0fc22d9dac9b985e0b3a6e6e867b697997d73e790a65f4485c4ca4e231d88e"),
        persian("khadijah", "Khadijah", "Persian woman", "951717484f856d26493eeadf4292604772d514a3", "f787627c08c782fc47b7d3a8131cfa25e58eb3a9de117a39723f36cab9c682bc"),
        persian("musa", "Musa", "Persian man", "7700cfe784ea85591dd43ca469d3008bf46fc18d", "1f72fd770f9489b85d3f7634fc680f6b7813be5c85eebed372441c2902f7ea67"),
    )
}

val VOICES: List<Voice> = run {
    val many = PACKS[0].langs
    listOf("Clara" to "Woman, soft", "Sofia" to "Woman, bright", "Nora" to "Woman, clear", "Iris" to "Woman, light", "Elena" to "Woman, low", "Leo" to "Young man", "Victor" to "Man, deep", "Adam" to "Man, calm", "Daniel" to "Man, friendly", "Henry" to "Older man, deep").mapIndexed { i, (n, d) -> Voice("story-$i", n, d, "story", i, many) } +
        listOf(Voice("heart-heart", "Heart", "Woman, warm", "heart", 3, setOf("en")), Voice("heart-emma", "Emma", "British woman", "heart", 21, setOf("en")), Voice("heart-michael", "Michael", "Man", "heart", 16, setOf("en")), Voice("heart-george", "George", "British man", "heart", 26, setOf("en")),
            Voice("heart-grandfather", "Grandfather", "Old man, deep and slow", "heart", 26, setOf("en"), .94f, .9f), Voice("heart-santa", "Old storyteller", "Old man", "heart", 19, setOf("en")), Voice("heart-xiaoxiao", "晓晓", "Chinese woman", "heart", 47, setOf("zh")), Voice("heart-yunxi", "云希", "Chinese man", "heart", 50, setOf("zh"))) +
        listOf(Voice("nawa-0", "Mehr", "Urdu woman, clear", "nawa", 0, setOf("ur")), Voice("nawa-1", "Kamal", "Urdu man, clear", "nawa", 1, setOf("ur")), Voice("fasih", "Fasih", "Urdu man, a recorded reader", "fasih", 0, setOf("ur")), Voice("zara", "Zara", "Urdu woman", "zara", 0, setOf("ur")), Voice("ahsan", "Ahsan", "Urdu man", "ahsan", 0, setOf("ur")), Voice("khadijah", "Khadijah", "Persian woman", "khadijah", 0, setOf("fa")), Voice("musa", "Musa", "Persian man", "musa", 0, setOf("fa")))
}

/** Letters for the text recogniser, one small file for each language. */
val LETTERS: List<Pack> = run {
    val h = "$HUB/loay/pg-ocr"; val finder = Part("scribe/lines.onnx", "$h-shared-v1/resolve/376a3afd17b4033bfd42f376fd6bdf3a1fc01361/det_dbnet_v2.onnx", 8293928, "feb49d29e5fd92412ea4c5d2515f3a9e6f088320bdc16df1a3df6366b34a9200")
    fun scribe(l: String, note: String, vararg p: Part) = Pack("scribe-$l", LANGUAGES.getValue(l), note, Kind.Scribe, setOf(l), listOf(finder) + p)
    val ur = "$h-urdu-large-v1/resolve/c89bd3508c73f065a576065d977cb4bf805be36e"; val fa = "$h-persian-v1/resolve/5d74f08f2cd9045134c45f0d45db2042dc876ed5"; val ar = "$h-arabic-v1/resolve/9c5ddbf5c8a17fba1708510b4f67e6d98ac7078c"
    listOf(
        scribe("ur", "Reads Nastaliq too", Part("scribe/ur.onnx", "$ur/model_int8.onnx", 53738935, "c7bbac2eac9bc0c4408c5000821a0a5df8313f4c962f8b830dde7f3dfce09cc9"), Part("scribe/ur.json", "$ur/vocab.json", 5144, "84a873b612eef40cbc89715dbe8b03cc207654f251e034841961807752070482"), Part("scribe/ur.tsv.gz", "$h-urdu-v1/resolve/375e323777f24ea68a5d2b34d09d40b7fdcd8318/surface_freq.tsv.gz", 286083, "c9264e7d3629940c21e940942aea002e119edec26228ee4ceaaa1ba5122adc0b")),
        scribe("fa", "", Part("scribe/fa.onnx", "$fa/model_int8.onnx", 22527521, "d1429d8b58173c85ccdab8ec44199172d66dc2fa8087a48a4908ecba7d55774e"), Part("scribe/fa.json", "$fa/vocab.json", 2114, "2159ca38af3574a19e576189bc26a9dc11c17d6b12753a28d5d4697ce9edb0c1"), Part("scribe/fa.tsv.gz", "$fa/surface_freq.tsv.gz", 551723, "b9415ac9d8e45f6534e6315040ae418fa3093e431b27c6dce67880b735cb0fa9")),
        scribe("ar", "", Part("scribe/ar.onnx", "$ar/model_int8.onnx", 22581843, "c060c86dc4c22e7bb2883e43920844cff87bfb2736eb31d0cda4d779c5fa5526"), Part("scribe/ar.json", "$ar/vocab.json", 3551, "44d0be810c72bec6bda0d865b34201dd70e9e499ff3e6e2e3c4d0eee72230199")),
    )
} + listOf("en" to ("eng" to LETTER_EN), "hi" to ("hin" to LETTER_HI), "fr" to ("fra" to LETTER_FR), "es" to ("spa" to LETTER_ES), "it" to ("ita" to LETTER_IT), "de" to ("deu" to LETTER_DE), "pt" to ("por" to LETTER_PT), "el" to ("ell" to LETTER_EL), "tr" to ("tur" to LETTER_TR), "ru" to ("rus" to LETTER_RU), "zh" to ("chi_sim" to LETTER_ZH), "ja" to ("jpn" to LETTER_JA))
    .map { (l, f) -> Pack("letters-$l", LANGUAGES.getValue(l), "", Kind.Letters, setOf(l), listOf(Part("tessdata/${f.first}.traineddata", "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/$TESS/${f.first}.traineddata", f.second.first, f.second.second))) }

/** The voices as Bookworm keeps them itself. No file there is longer than [PIECE]; a longer one is several, one after the other. */
const val HOME = "https://raw.githubusercontent.com/sherazi5110/bookworm-voices/main/v1"
const val PIECE = 90_000_000L
/** Where Bookworm's own copy of a file is, piece by piece; nothing for what it has no copy of. */
fun copies(pack: Pack, p: Part, piece: Long = PIECE): List<String> {
    if (pack.kind !in setOf(Kind.Story, Kind.Kokoro, Kind.Urdu, Kind.Persian, Kind.Nawa, Kind.Piper, Kind.Comic)) return emptyList()
    val n = "$HOME/" + if ('/' in p.name) p.name.substringAfter('/') else if (pack.kind == Kind.Persian && p.name == "tokens.txt") "persian-tokens.txt" else "${pack.id}-${p.name}"
    return if (p.bytes <= piece) listOf(n) else (0..(p.bytes - 1) / piece).map { "$n.$it" }
}

/** What reads comics: it finds the balloons, reads them, and tells the speakers apart. */
val COMIC = Pack("comic", "Comics and manga", "Finds the balloons, reads them and tells the speakers apart", Kind.Comic, ComicEye.READS, listOf(Part("finder.onnx", "$HOME/comic-finder.onnx", 11120765, "5fe9e4f576e49d4e7e8b0e029d6d3cdc252abd4694113e1cae120e62c931ea79"), Part("eye.onnx", "$HOME/comic-eye.onnx", 24723469, "516041581b1caa86719a1593d4951119921cee14d91d09e96514d7f378cd7b3d"), Part("pen.onnx", "$HOME/comic-pen.onnx", 16234092, "a3e13f583851468bab687fc5247463512d0966f02588f63e3d4f5246f7aa360f"), Part("letters.txt", "$HOME/comic-letters.txt", 39220, "a3acd023af3f1e0e0d4cdabc57518f7c9faa621df98cd5f777574f79d6774935"), Part("heads.onnx", "$HOME/comic-heads.onnx", 12104665, "d230dfd504f230e8df7f07953e2f0b08dd4ba9c8db51eda89b25e3785cd40bc4"), Part("faces.onnx", "$HOME/comic-faces.onnx", 45060695, "dc2fdac7dc812af86cdb70be880c92223f6647189ad9bf2cbe73390e17ccb0cf"), Part("woman.bin", "$HOME/comic-woman.bin", 2048, "e7489c3f501e22bba2f72380d3c3e09a23eb73aa167ea194ad8e26349016b728")))
private val ALL get() = PACKS + LETTERS + MUSIC + COMIC

/** Fetches packs, carries on where a broken download stopped, checks every file, and removes packs again. */
class Voices(context: Context, private val scope: CoroutineScope, private val piece: Long = PIECE, private val fetch: (String, Long) -> HttpURLConnection = ::connect) {
    private val dir = File(context.filesDir, "voices")
    /** How much of a pack has arrived, from 0 to 1, while it is being fetched. */
    val coming = mutableStateMapOf<String, Float>()
    /** Packs that are all here. */
    var here by mutableStateOf(emptySet<String>()); private set
    var problem by mutableStateOf<String?>(null)
    private val jobs = HashMap<String, Job>()
    var arrived: (Pack) -> Unit = {}

    init { for (n in listOf("urd", "ara", "fas")) File(dir, "tessdata/$n.traineddata").delete(); look() }  // letters of earlier versions, which could not follow the script

    /** Where a part that belongs to several packs, or to none in particular, is kept. */
    fun at(p: Part) = File(dir, p.name)
    fun file(pack: Pack, p: Part) = if ('/' in p.name) File(dir, p.name) else File(dir, "${pack.id}/${p.name}")
    /** A file may have grown a label at its end since it arrived. */
    private fun whole(pack: Pack, p: Part) = file(pack, p).let { it.isFile && it.length() >= p.bytes }
    fun look() { here = ALL.filter { k -> k.parts.all { whole(k, it) } }.map { it.id }.toSet() }
    fun has(v: Voice) = v.pack in here
    fun pack(id: String) = ALL.first { it.id == id }
    fun size(pack: Pack) = pack.parts.filter { !whole(pack, it) }.sumOf { it.bytes }

    /** All the music at once would be too much for the one who sends it. */
    private val turns = kotlinx.coroutines.sync.Semaphore(2)

    fun get(pack: Pack) {
        if (pack.id in here || jobs[pack.id]?.isActive == true) return
        coming[pack.id] = 0f; problem = null; app.bookworm.data.Journal.note("Download of ${pack.id} starts")
        jobs[pack.id] = scope.launch {
            var mine = false
            try {
                if (pack.kind == Kind.Music) { turns.acquire(); mine = true }
                val need = size(pack); if (dir.apply { mkdirs() }.usableSpace < need + 60_000_000) throw IOException("There is not enough room. ${pack.name} needs ${need / 1_000_000} MB.")
                val all = pack.parts.sumOf { it.bytes }.toFloat(); var done = 0L
                for (p in pack.parts) { if (!whole(pack, p)) withContext(Dispatchers.IO) { bring(p, copies(pack, p, piece), file(pack, p)) { n -> scope.launch { if (pack.id in coming) coming[pack.id] = ((done + n) / all).coerceIn(0f, 1f) } } }; done += p.bytes; coming[pack.id] = done / all }
                look(); coming.remove(pack.id); app.bookworm.data.Journal.note("Download of ${pack.id} is done"); arrived(pack)
            } catch (e: CancellationException) { throw e } catch (e: IOException) { app.bookworm.data.Journal.trouble("Download of ${pack.id}", e); problem = e.message?.takeIf { it.endsWith(".") && ' ' in it } ?: "The download stopped. Check the internet, then tap Download again: it carries on where it was." } finally { if (mine) turns.release(); coming.remove(pack.id) }
        }
    }

    fun stop(pack: Pack) { jobs.remove(pack.id)?.cancel(); coming.remove(pack.id) }

    fun remove(pack: Pack) {
        stop(pack); File(dir, pack.id).deleteRecursively()
        for (p in pack.parts) if ('/' in p.name && ALL.none { it.id != pack.id && it.id in here && it.parts.any { q -> q.name == p.name } }) File(dir, p.name).delete()
        look()
    }

    /** From Bookworm's own [copies] if there are any; from the maker's page when those cannot be had. The files are the same, so either goes on where the other stopped. */
    private suspend fun bring(p: Part, copies: List<String>, to: File, seen: (Long) -> Unit) {
        to.parentFile!!.mkdirs(); val part = File(to.path + ".part"); var tries = 0; var last = 0L; var own = copies.isNotEmpty()
        while (true) {
            var had = part.length(); if (had > p.bytes) { part.delete(); had = 0 }
            try {
                if (had < p.bytes) {
                    val k = if (own && copies.size > 1) (had / piece).toInt() else 0; val inside = had - k * piece; val c = fetch(if (own) copies[k] else p.url, inside)
                    try {
                        val code = c.responseCode; if (code != 200 && code != 206) throw IOException("HTTP $code"); if (code == 200 && inside > 0) had -= inside // it starts over instead of going on
                        c.inputStream.use { i -> java.io.FileOutputStream(part, true).use { o -> o.channel.truncate(had); val b = ByteArray(1 shl 16); var n = had
                            while (true) { currentCoroutineContext().ensureActive(); val r = i.read(b); if (r < 0) break; o.write(b, 0, r); n += r; if (n - last > 300_000 || n < last) { last = n; seen(n) } } } }
                    } finally { c.disconnect() }
                }
                if (own && copies.size > 1 && part.length() > had && part.length() < p.bytes && part.length() % piece == 0L) continue // on to the next piece
                if (part.length() < p.bytes) throw IOException("cut off")
                if (sha(part) != p.sha) { part.delete(); throw IOException("damaged") }
                if (!part.renameTo(to)) throw IOException("rename"); return
            } catch (e: CancellationException) { throw e } catch (e: IOException) { if (part.length() > had + 1_000_000) tries = 0 else own = false; if (++tries > 4) throw e; delay(1500L * tries) }
        }
    }

    private fun sha(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val r = i.read(b); if (r < 0) break; d.update(b, 0, r) } }; return d.digest().joinToString("") { "%02x".format(it) } }
}

private fun connect(url: String, from: Long) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 30_000; setRequestProperty("User-Agent", "Bookworm"); setRequestProperty("Accept-Encoding", "identity"); if (from > 0) setRequestProperty("Range", "bytes=$from-") }

// the text recogniser's letter files: size and checksum of each
private const val TESS = "87416418657359cb625c412a48b6e1d6d41c29bd"
private val LETTER_EN get() = 4113088L to "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"
private val LETTER_HI get() = 1122751L to "4c73ffc59d497c186b19d1e90f5d721d678ea6b2e277b719bee4e2af12271825"
private val LETTER_FR get() = 1130365L to "ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca"
private val LETTER_ES get() = 2294433L to "6f2e04d02774a18f01bed44b1111f2cd7f3ba7ac9dc4373cd3f898a40ea6b464"
private val LETTER_IT get() = 2701314L to "b8f89e1e785118dac4d51ae042c029a64edb5c3ee42ef73027a6d412748d8827"
private val LETTER_DE get() = 1525436L to "19d219bbb6672c869d20a9636c6816a81eb9a71796cb93ebe0cb1530e2cdb22d"
private val LETTER_PT get() = 1982756L to "c4932b937207a9514b7514d518b931a99938c02a28a5a5a553f8599ed58b7deb"
private val LETTER_EL get() = 1419514L to "4fba8a0b461038d51f1c20d043d4f2ac38c4e778f1b90830847f7bd8fa3ba726"
private val LETTER_TR get() = 4550554L to "7393381111e1152420fc4092cb44eef4237580d21b92bf30d7d221aad192c6b7"
private val LETTER_RU get() = 3861738L to "e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225"
private val LETTER_ZH get() = 2469156L to "a5fcb6f0db1e1d6d8522f39db4e848f05984669172e584e8d76b6b3141e1f730"
private val LETTER_JA get() = 2471260L to "1f5de9236d2e85f5fdf4b3c500f2d4926f8d9449f28f5394472d9e8d83b91b4d"
