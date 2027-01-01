package app.bookworm

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

private const val PHONE = "w412dp-h892dp-port-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"
private const val LYING = "w892dp-h412dp-land-xhdpi"

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneWanderTest : Wander() { @Test fun wander() = wander(seed(1)); @Test fun fresh2() = stale() }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletWanderTest : Wander() { @Test fun wander() = wander(seed(2)); @Test fun fresh2() = stale(); @Test fun pinches() = pinch() }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = LYING) class LyingWanderTest : Wander() { @Test fun wander() = wander(seed(3)) }

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneOptionsTest : Wander() { @Test fun first() = options(0..4); @Test fun second() = options(5..10); @Test fun ai() = ai("phone"); @Test fun calm() = calm("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletOptionsTest : Wander() { @Test fun first() = options(0..2); @Test fun second() = options(3..10); @Test fun ai() = ai("tablet"); @Test fun calm() = calm("tablet") }

/** Goes through the app without a plan, to find what nobody thought of. */
abstract class Wander : Walk() {
    protected fun seed(n: Int) = (System.getenv("SEED")?.toIntOrNull() ?: 0) * 10 + n
    private fun nodes() = rule.onAllNodes(hasClickAction() and isEnabled())

    /** Presses whatever there is to press, for a while. Nothing may crash, and there must always be a way on. */
    protected fun wander(seed: Int) {
        val dice = Random(seed); val path = ArrayList<String>(); val end = System.currentTimeMillis() + (System.getenv("WANDER")?.toLongOrNull() ?: 25) * 1000; var steps = 0; var stuck = 0
        try { while (System.currentTimeMillis() < end) {
            val l = nodes().fetchSemanticsNodes(false); steps++
            if (l.isEmpty() || dice.nextInt(7) == 0) { path += "back"; stuck = if (l.isEmpty()) stuck + 1 else 0; assertTrue("nothing to press and no way back", stuck < 6); if (model.reading != null || model.tab != Tab.Library || model.detail != null || model.held != null) rule.runOnUiThread { if (rule.activity.onBackPressedDispatcher.hasEnabledCallbacks()) rule.activity.onBackPressedDispatcher.onBackPressed() } }
            else if (dice.nextInt(9) == 0) { path += "drag"; rule.onAllNodes(isRoot()).onLast().performTouchInput { val a = Offset(width * (.15f + dice.nextFloat() * .7f), height * (.15f + dice.nextFloat() * .7f)); val b = Offset(width * (.15f + dice.nextFloat() * .7f), height * (.15f + dice.nextFloat() * .7f)); if (dice.nextInt(3) == 0) longClick(a) else swipe(a, b, 180) } }
            else { val i = dice.nextInt(l.size); val c = l[i].config; path += (c.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: c.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "?").take(50)
                // nothing that searches, downloads or sends: no other people's computers are to be bothered by this
                if (Regex("(?i)find|search|download|^get|send|report|online|internet|catalogue|install|listen|read aloud|try|sample|hear|details").containsMatchIn(l[i].let { n -> listOfNotNull(path.last(), n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }).joinToString() + n.children.joinToString { k -> k.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty() } })) { path.removeAt(path.lastIndex); continue }
                try { nodes()[i].performSemanticsAction(SemanticsActions.OnClick) } catch (_: AssertionError) { path += "(gone)" } }
            repeat(3) { rule.waitForIdle(); Thread.sleep(25) }
            if (rule.activity.isFinishing) fail("the app closed itself")
        } } catch (e: Throwable) { throw AssertionError("seed $seed, step $steps: ${path.takeLast(14)}", e) }
        println("WANDER seed $seed: $steps steps, ${path.distinct().size} different")
    }

    private fun seen() = rule.onAllNodes(SemanticsMatcher("all") { true }, true).fetchSemanticsNodes(false).map { n -> val c = n.config; val r = n.boundsInRoot
        listOf(c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(), c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }, c.getOrNull(SemanticsProperties.StateDescription), c.getOrNull(SemanticsProperties.ToggleableState), c.getOrNull(SemanticsProperties.Selected)).filterNotNull().joinToString("|") to listOf(r.left, r.top, r.width, r.height).map { Math.round(it / 3) } }.filter { it.first.isNotEmpty() && it.second[2] > 0 && it.second[3] > 0 }.map { "${it.first.take(60)} ${it.second}" }.toSortedSet()

    /** Whatever changes, a screen shows it at once: it looks the same as when one leaves it and comes back. */
    protected fun stale() {
        val m = model; val all = m.books; m.settings { it.copy(spines = false) }; m.fill(all.take(5)); val b = m.books[0]; val wrong = ArrayList<String>()
        val acts = listOf<Pair<String, () -> Unit>>(
            "spines" to { m.settings { it.copy(spines = true) } }, "covers" to { m.settings { it.copy(spines = false) } }, "order" to { m.settings { it.copy(sortBy = 1) } }, "order 2" to { m.settings { it.copy(sortBy = 2) } },
            "plants" to { m.settings { it.copy(plants = 1) } }, "no plants" to { m.settings { it.copy(plants = 2) } }, "plants back" to { m.settings { it.copy(plants = 0) } }, "read" to { m.turnedTo(b, 40, .4f, 2); m.began(b); m.readFor(b, 700) }, "goal" to { m.settings { it.copy(goal = 30) } },
            "section" to { m.moveTo(m.book(b.id)!!, "Poetry") }, "title" to { m.learn(m.book(b.id)!!, Facts(title = "Another title", author = "Somebody")) }, "done" to { m.turnedTo(b, 99, 1f, 2) }, "apart" to { m.settings { it.copy(hideDone = true) } }, "together" to { m.settings { it.copy(hideDone = false) } },
            "no card" to { m.settings { it.copy(today = false) } }, "card" to { m.settings { it.copy(today = true) } }, "not won" to { m.settings { it.copy(unwon = false) } }, "large" to { m.settings { it.copy(menus = 2) } }, "usual" to { m.settings { it.copy(menus = 0) } }, "night" to { m.setNight(true) }, "day" to { m.setNight(false) },
            "gone" to { m.remove(m.book(b.id)!!) }, "one more" to { m.fill(m.memory.imported + all[6]) }, "none" to { m.fill(emptyList()) }, "some" to { m.fill(all.take(7)) })
        for ((n, f) in acts) {
            rule.runOnUiThread { f(); m.won = emptyList(); m.message = null }; settle(); Thread.sleep(250)
            for (t in listOf(Tab.Library, Tab.Add, Tab.Awards)) { if (t != Tab.Library && n !in listOf("title", "gone", "one more", "none", "done", "not won")) continue
                if (t != Tab.Library) { m.tab = t; settle(); continue }
                rule.runOnUiThread { m.won = emptyList(); m.message = null }; settle(); val a = seen(); m.tab = Tab.Settings; settle(); m.tab = Tab.Library; settle(); Thread.sleep(150); settle(); val c = seen(); if (a != c) wrong += "$n: only before ${(a - c).take(5)}, only after ${(c - a).take(5)}" }
            m.tab = Tab.Library; settle()
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Two fingers make the letters larger, and a second time larger still. */
    protected fun pinch() {
        val b = model.books.first { it.format != Format.PDF && it.format != Format.CBZ }; model.settings { it.copy(points = 16) }; model.open(b); Thread.sleep(600); settle(); rule.mainClock.advanceTimeBy(3000); settle(); Thread.sleep(600); settle()
        fun wider() { rule.onAllNodes(isRoot())[0].performTouchInput { val m = center; down(0, m - Offset(100f, 0f)); down(1, m + Offset(100f, 0f)); for (i in 1..10) { updatePointerTo(0, m - Offset(100f + i * 3, 0f)); updatePointerTo(1, m + Offset(100f + i * 3, 0f)); move() }; up(0); up(1) }; settle(); Thread.sleep(500); settle() }
        wider(); val one = model.memory.settings.points; assertTrue("larger: $one", one in 19..22); wider(); val two = model.memory.settings.points; assertTrue("larger still: $one, $two", two > one + 3)
    }

    // ---- every option of every page of the settings ----
    private fun name(n: androidx.compose.ui.semantics.SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "?"
    private fun kept(s: Settings) = Store.parse(Store.json(model.memory.copy(settings = s))).settings
    private fun quick() { repeat(4) { rule.waitForIdle(); Thread.sleep(25) }; rule.waitForIdle() }

    /** Each switch, each slider and each choice shows what was picked, is remembered, and can be put back. */
    protected fun options(pages: IntRange) {
        val m = model; val wrong = ArrayList<String>(); var tried = 0; val wide = rule.activity.resources.configuration.screenWidthDp > 800; m.scout.allowed = { true }; m.scout.roots = { emptyList() }; m.tab = Tab.Settings; rule.runOnUiThread { m.gather() }
        for (page in pages) { m.settingsTab = page; settle(); val done = HashSet<String>(); val scroll = { rule.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher("upright") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) })[if (wide) 1 else 0] }
            fun check(what: String, was: Settings, shown: Boolean) { if (what == "Add the app log") return; val s = m.memory.settings; tried++; if (s == was) wrong += "$page $what: nothing was set"; if (kept(s) != s) wrong += "$page $what: is not kept"; if (!shown) wrong += "$page $what: does not show" }
            fun here() {
                // switches
                while (true) { val n = rule.onAllNodes(isToggleable()).fetchSemanticsNodes(false).firstOrNull { "s:" + name(it) !in done } ?: break; val t = name(n); done += "s:$t"; val at = { rule.onAllNodes(isToggleable() and hasContentDescription(t)).onFirst() }; val state = { at().fetchSemanticsNode().config[SemanticsProperties.ToggleableState] }
                    val was = m.memory.settings; val a = state(); at().performSemanticsAction(SemanticsActions.OnClick); quick(); check(t, was, state() != a); at().performSemanticsAction(SemanticsActions.OnClick); quick(); if (m.memory.settings != was) wrong += "$page $t: does not go back"; if (state() != a) wrong += "$page $t: does not show that it went back" }
                // sliders
                while (true) { val n = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).fetchSemanticsNodes(false).firstOrNull { "p:" + name(it) !in done } ?: break; val t = name(n); done += "p:$t"; val at = { rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasContentDescription(t)).onFirst() }; val now = { at().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo] }
                    val was = m.memory.settings; val a = now(); val to = if (a.current > (a.range.start + a.range.endInclusive) / 2) a.range.start else a.range.endInclusive; at().performSemanticsAction(SemanticsActions.SetProgress) { it(to) }; quick(); check(t, was, kotlin.math.abs(now().current - to) < (a.range.endInclusive - a.range.start) * .06f); at().performSemanticsAction(SemanticsActions.SetProgress) { it(a.current) }; quick() }
                // lines that open and hold choices
                while (true) { val n = rule.onAllNodes(hasClickAction() and SemanticsMatcher("line") { Regex("^[A-Z].*: .+").matches(it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()) }).fetchSemanticsNodes(false).firstOrNull { "o:" + name(it).substringBefore(": ") !in done } ?: break; val t = name(n).substringBefore(": "); done += "o:$t"
                    val line = { rule.onAllNodes(hasClickAction() and SemanticsMatcher("line $t") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("$t: ") == true }).onFirst() }; val before = nodes().fetchSemanticsNodes(false).map(::name); val first = name(n).substringAfter(": "); line().performSemanticsAction(SemanticsActions.OnClick); quick()
                    val l = nodes().fetchSemanticsNodes(false).map(::name).filter { x -> x !in before }.distinct(); if (l.isEmpty()) wrong += "$page $t: nothing opens"
                    val turns = t != "Shelf light at night"; for (o in if (turns) l.filter { it != first } + first else l.take(6)) { val was = m.memory.settings; rule.onAllNodes(hasClickAction() and (hasText(o) or hasContentDescription(o))).onLast().performSemanticsAction(SemanticsActions.OnClick); quick(); if (turns) check("$t, $o", was, name(line().fetchSemanticsNode()) == "$t: $o") else { tried++; if (kept(m.memory.settings) != m.memory.settings) wrong += "$page $t, $o: is not kept" } }
                    line().performSemanticsAction(SemanticsActions.OnClick); quick() }
            }
            here(); for (i in 1..12) { try { scroll().performScrollToIndex(i); quick() } catch (_: Throwable) { break }; here() }
            println("WANDER page $page: ${done.size} options: ${done.sorted()}")
        }
        println("WANDER $tried tries"); assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** An AI of the reader's own, from the key to the page: a stand-in on this computer plays the company. */
    protected fun ai(p: String) {
        val m = model; m.keys = app.bookworm.voice.Keys(m.getApplication<android.app.Application>()) { javax.crypto.spec.SecretKeySpec(ByteArray(32) { 7 }, "AES") }; val asked = java.util.Collections.synchronizedList(ArrayList<String>()); var code = 200; var says = "The lighthouse stood alone."; var slow = 0L
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1")); kotlin.concurrent.thread(isDaemon = true) { try { while (true) server.accept().use { c -> val i = c.getInputStream().buffered(); fun line(): String { val b = StringBuilder(); while (true) { val x = i.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
            val path = line(); var n = 0; var key = ""; while (true) { val l = line(); if (l.isEmpty()) break; if (l.startsWith("content-length", true)) n = l.substringAfter(':').trim().toInt(); if (l.startsWith("authorization", true)) key = l.substringAfter(':').trim() }; repeat(n) { i.read() }; asked += "$path $key"; Thread.sleep(slow)
            val a = if ("/models" in path) "{\"data\":[{\"id\":\"eye-2\",\"created\":2},{\"id\":\"eye-1\",\"created\":1},{\"id\":\"text-embedding\",\"created\":3}]}" else org.json.JSONObject().put("choices", org.json.JSONArray().put(org.json.JSONObject().put("message", org.json.JSONObject().put("content", says)))).toString()
            val o = a.toByteArray(); c.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Length: ${o.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(o); flush() } } } catch (_: java.io.IOException) {} }
        fun see(t: String) = rule.onAllNodes(hasText(t, true)).fetchSemanticsNodes(false).isNotEmpty()
        fun press(t: String) { println("WANDER press $t, ${m.aiSaid}, ${m.keyed}"); rule.onAllNodes((hasText(t) or hasContentDescription(t)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle() }
        fun write(field: String, t: String) { rule.onNodeWithContentDescription(field).performTextReplacement(t); settle() }
        try {
            m.tab = Tab.Settings; m.settingsTab = 7; settle(); press("Another one"); assertFalse("nothing to try yet", see("Save and try it")); write("Address", "http://127.0.0.1:${server.localPort}/v1"); write("Key", "my-secret-key")
            // a key that is refused is not kept, and the company's answer is put in plain words
            code = 401; press("Save and try it"); wait("refused") { m.aiSaid != null }; settle(); assertTrue("${m.aiSaid} $asked", see("did not accept the key")); assertTrue(m.keyed.isEmpty()); assertFalse(m.memory.settings.ai); shot("$p-ai-no")
            // removed while it is being tried: it stays away
            code = 200; slow = 700; press("Save and try it"); rule.runOnUiThread { m.dropKey() }; Thread.sleep(2500); settle(); assertTrue("not saved behind the reader's back", m.keyed.isEmpty() && !m.aiBusy); slow = 0
            press("Save and try it"); wait("it works") { m.aiSaid?.first == true }; settle(); assertTrue(see("It works")); assertTrue(see("Your key is saved")); assertTrue(m.memory.settings.ai); assertEquals("eye-2", m.memory.settings.aiModel); assertTrue(asked.last().endsWith("Bearer my-secret-key")); shot("$p-ai-yes")
            assertFalse("the key is in no file that leaves the device", "my-secret-key" in Store.json(m.memory).toString()); press("eye-1"); assertEquals("eye-1", m.memory.settings.aiModel); wait("in use") { app.bookworm.voice.Ai.now?.model == "eye-1" }
            press("Read scanned pages with AI"); assertFalse(m.memory.settings.ai); wait("off") { app.bookworm.voice.Ai.now == null }; press("Read scanned pages with AI"); wait("on") { app.bookworm.voice.Ai.now != null }; assertEquals(m.memory.settings, kept(m.memory.settings))
            // a model that cannot see is found out
            says = "I cannot see anything."; press("Try it"); wait("blind") { m.aiSaid?.first == false }; settle(); assertTrue(see("could not read the picture")); assertFalse(m.memory.settings.ai); press("Remove"); assertTrue(m.keyed.isEmpty() && app.bookworm.voice.Ai.now == null); assertTrue(see("Paste your key here")); shot("$p-ai-gone")
            press("Claude"); assertEquals("Claude", m.memory.settings.aiFrom); assertTrue(see("platform.claude.com")); assertEquals("", m.memory.settings.aiModel)
        } finally { server.close(); app.bookworm.voice.Ai.now = null; app.bookworm.voice.Ai.told = null; app.bookworm.voice.Ai.rest = 0 }
    }

    /** With less movement everything still gets to where it belongs: the screens look the same as with it. */
    protected fun calm(p: String) {
        val m = model; fun seen(calm: Boolean): List<android.graphics.Bitmap> { m.settings { it.copy(calm = calm, quiet = false, today = true) }; m.tab = Tab.Library; settle(); val l = ArrayList<android.graphics.Bitmap>()
            for (t in listOf(Tab.Awards, Tab.Settings)) { m.settingsTab = 5; m.tab = t; settle(); Thread.sleep(700); settle(); l += pic() }
            for (n in listOf("Quiet awards", "Show today in the library")) rule.onAllNodes(isToggleable() and hasContentDescription(n)).onFirst().performClick(); settle(); Thread.sleep(700); settle(); l += pic(); shot("$p-calm-$calm"); return l }
        val a = seen(false); val b = seen(true); for (i in a.indices) { var far = 0; val w = a[i].width; val x = IntArray(w); val y = IntArray(w); for (r in 0 until a[i].height) { a[i].getPixels(x, 0, w, 0, r, w, 1); b[i].getPixels(y, 0, w, 0, r, w, 1); for (c in 0 until w) if (kotlin.math.abs((x[c] and 255) - (y[c] and 255)) + kotlin.math.abs((x[c] shr 8 and 255) - (y[c] shr 8 and 255)) > 40) far++ }; assertTrue("screen $i: $far dots differ", far < 300) }
    }
}
