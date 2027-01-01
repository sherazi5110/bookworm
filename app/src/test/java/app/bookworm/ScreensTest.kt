package app.bookworm

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

private const val PHONE = "w412dp-h892dp-port-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneWordsTest : Walk() { @Test fun words() = words("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletWordsTest : Walk() { @Test fun words() = words("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneTest : Walk() { @Test fun phone() = walk("phone"); @Test fun touch() = soft(); @Test fun fonts() = fonts0() }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletTest : Walk() { @Test fun tablet() = walk("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneStudioTest : Walk() { @Test fun studio() = studio("phone"); @Test fun film() = film("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletStudioTest : Walk() { @Test fun studio() = studio("tablet") }

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneShelfTest : Walk() { @Test fun shelves() = shelves("phone"); @Test fun welcome() = hello("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletShelfTest : Walk() { @Test fun shelves() = shelves("tablet"); @Test fun welcome() = hello("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneRowsTest : Walk() { @Test fun rows() = rows("phone", 4) }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletRowsTest : Walk() { @Test fun rows() = rows("tablet", 4) }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneRightTest : Walk() { @Test fun right() = right("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletRightTest : Walk() { @Test fun right() = right("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletDrawTest : Walk() { @Test fun drawn() = drawn("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneDrawTest : Walk() { @Test fun drawn() = drawn("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneAudioTest : Walk() { @Test fun audio() = audio("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletAudioTest : Walk() { @Test fun audio() = audio("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneStageTest : Walk() { @Test fun staged() = staged("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletStageTest : Walk() { @Test fun staged() = staged("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = "w892dp-h412dp-land-xhdpi") class LyingStageTest : Walk() { @Test fun lying() = lying("lying") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneRimTest : Walk() { @Test fun rims() = rims("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletRimTest : Walk() { @Test fun rims() = rims("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE, shadows = [Printed::class, PrintedPage::class]) class PhoneLookTest : Walk() { @Test fun looks() = looks("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET, shadows = [Printed::class, PrintedPage::class]) class TabletLookTest : Walk() { @Test fun looks() = looks("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneFindTest : Walk() { @Test fun found() = found("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletFindTest : Walk() { @Test fun found() = found("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletTwinTest : Walk() { @Test fun twins() = twins("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneTwinTest : Walk() { @Test fun twins() = twins("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneColoursTest : Walk() { @Test fun colours() = colours("phone") }

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneCarryTest : Walk() { @Test fun carried() = carried("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletCarryTest : Walk() { @Test fun carried() = carried("tablet") }

@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneComicTest : Walk() { @Test fun comics() = comics("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletComicTest : Walk() { @Test fun comics() = comics("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneFarTest : Walk() { @Test fun far() = far("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletFarTest : Walk() { @Test fun far() = far("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletAdvertTest : Walk() { @Test fun library() = advert("tablet", "library"); @Test fun book() = advert("tablet", "book"); @Test fun turn() = advert("tablet", "turn"); @Test fun awards() = advert("tablet", "awards"); @Test fun cover() = advert("tablet", "cover") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletLightsTest : Walk() { @Test fun light() = lights("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletFiguresTest : Walk() { @Test fun figures() = figures("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneFiguresTest : Walk() { @Test fun figures() = figures("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneLightsTest : Walk() { @Test fun light() = lights("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletAdvert2Test : Walk() { @Test fun shelf() = advert("tablet", "shelf"); @Test fun story() = advert("tablet", "story") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneAdvertTest : Walk() { @Test fun library() = advert("phone", "library"); @Test fun book() = advert("phone", "book"); @Test fun turn() = advert("phone", "turn"); @Test fun word() = advert("phone", "word"); @Test fun right() = advert("phone", "right"); @Test fun awards() = advert("phone", "awards"); @Test fun sounds() = advert("phone", "sounds"); @Test fun comic() = advert("phone", "comic") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneHelpTest : Walk() { @Test fun help() = help("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletHelpTest : Walk() { @Test fun help() = help("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneSoundsTest : Walk() { @Test fun sounds() = sounds("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletSoundsTest : Walk() { @Test fun sounds() = sounds("tablet") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneGatherTest : Walk() { @Test fun gathered() = gathered("phone") }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneTourTest : Walk() { @Test fun day() = tour("phone", false); @Test fun night() = tour("phone", true) }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = PHONE) class PhoneLargeTest : Walk() { @Test fun normal() { tour("phone-normal", false) }; @Test fun night() = tour("phone-large", true, 2);  @Test fun large() = tour("phone-large", false, 2); @Test fun settings() = pages("phone-large", 2); @Test fun huge() { RuntimeEnvironment.setFontScale(1.3f); rule.activityRule.scenario.recreate(); tour("phone-huge", false, 2) } }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = "w891dp-h411dp-land-420dpi") class LyingLargeTest : Walk() { @Test fun large() = tour("lying-large", false, 2) }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletLargeTest : Walk() { @Test fun large() = tour("tablet-large", false, 2); @Test fun settings() = pages("tablet-large", 2); @Test fun huge() { RuntimeEnvironment.setFontScale(1.3f); rule.activityRule.scenario.recreate(); tour("tablet-huge", false, 2) } }
@RunWith(AndroidJUnit4::class) @Config(qualifiers = TABLET) class TabletTourTest : Walk() { @Test fun day() = tour("tablet", false); @Test fun night() = tour("tablet", true) }
abstract class Walk {
    // the drawing library looks up its classes once, and has to do it from this thread
    init { android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4)) }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    protected fun settle() { repeat(12) { rule.waitForIdle(); Thread.sleep(60) }; rule.waitForIdle() }
    protected fun shot(name: String) { settle(); val dir = System.getProperty("shots") ?: return; val b = pic(); File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    /** What is on the screen now. */
    protected fun pic(): Bitmap {
        val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val latch = java.util.concurrent.CountDownLatch(1); android.view.PixelCopy.request(rule.activity.window, b, { latch.countDown() }, android.os.Handler(android.os.Looper.getMainLooper())); org.robolectric.shadows.ShadowLooper.idleMainLooper(); return b
    }
    protected val model get() = androidx.lifecycle.ViewModelProvider(rule.activity)[AppModel::class.java]

    @org.junit.Before fun fresh() { rule.activity.filesDir.deleteRecursively(); rule.activity.filesDir.mkdirs(); model.forget(); model.settings { it.copy(spines = true) }; model.fill(testBooks(model.getApplication<android.app.Application>())) }

    /** Every place in the app once, as it looks. */
    protected fun tour(q: String, night: Boolean, large: Int = 0) {
        val p = q + if (night) "-n" else "-d"; model.settings { it.copy(spines = false, menus = large, contrast = large > 0, calm = large > 0) }; model.setNight(night); val l = model.books; for (b in l.take(4)) { model.open(b); settle(); rule.runOnUiThread { model.closeBook() }; settle() }; model.readFor(l[0], 70 * 60); settle(); model.won = emptyList(); model.message = null
        shot("$p-01-library"); rule.onAllNodes(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0].performScrollToNode(hasText("Your awards")); shot("$p-02-library-end")
        model.settings { it.copy(spines = true) }; model.down = 0 to 0; settle(); shot("$p-03-spines"); model.settings { it.copy(spines = false) }
        model.held = Held.Volume(l[0].id); shot("$p-04-options"); rule.onNodeWithText("Section").performClick(); shot("$p-05-section"); model.held = null
        model.detail = l[0]; shot("$p-06-book"); rule.onAllNodesWithText("Notes").onLast().performClick(); shot("$p-07-notes"); rule.onAllNodesWithText("Options").onLast().performClick(); shot("$p-08-book-options"); model.detail = null
        model.tab = Tab.Awards; shot("$p-09-awards"); model.tab = Tab.Add; shot("$p-10-add"); model.tab = Tab.Settings; shot("$p-11-settings"); model.settingsTab = 0; shot("$p-12-appearance"); model.settingsTab = 1; shot("$p-13-set-library"); model.settingsTab = 3; shot("$p-14-set-listening")
        model.tab = Tab.Library; model.editing = l[0]; shot("$p-15-cover"); model.editing = null; settle(); model.discard(l[1]); settle(); rule.mainClock.autoAdvance = false; shot("$p-16-undo"); rule.mainClock.autoAdvance = true; model.undo?.invoke(); model.message = null
        // ---- an open book, and what is over it ----
        fun tab(t: String) { rule.onAllNodesWithText(t).onFirst().performClick() }; fun press(t: String) { rule.onAllNodesWithContentDescription(t).onLast().performClick(); settle() }
        val b = model.books.first { it.title == "Treasure Island" }; model.settings { it.copy(darkPages = night) }; model.open(b); settle(); settle(); rule.onRoot().performTouchInput { click(center) }; shot("$p-17-reader"); press("Reading view"); shot("$p-18-view-text"); tab("Light"); shot("$p-19-view-light"); tab("Page"); shot("$p-20-view-page")
        press("Close reading view"); val n = voice(); press("Listen"); wait("it speaks") { n.now != null }; settle(); shot("$p-21-listen"); press("Sleep timer"); press("15 min"); shot("$p-22-sleep"); rule.onAllNodesWithContentDescription("Close").onLast().performClick(); shot("$p-23-listen-timed"); n.stop(); model.stage = false; model.closeBook(); settle()
        model.editing = l[0]; settle(); for ((t, k) in listOf("Colour" to 24, "Words" to 25, "Details" to 26)) { press(t); shot("$p-$k-cover-${t.lowercase()}") }; model.editing = null
    }

    /** All pages of the settings, and the welcome. */
    protected fun pages(p: String, large: Int) {
        model.settings { it.copy(menus = large, contrast = large > 0) }; model.tab = Tab.Settings; val wide = rule.activity.resources.configuration.screenWidthDp > 800
        for (i in 0..10) { model.settingsTab = i; shot("$p-s$i"); try { rule.onAllNodes(hasScrollToNodeAction() and upright)[if (wide) 1 else 0].performScrollToIndex(2); shot("$p-s$i-b") } catch (_: Throwable) {} }
        model.tab = Tab.Library; model.settings { it.copy(met = false) }; for (i in 0..2) { shot("$p-w$i"); if (i < 2) rule.onAllNodes(hasText(if (i == 0) "Start" else "Next") and hasClickAction()).onLast().performClick() }
    }

    /** Holds what is at [from] and carries it to [to]; [rest] is how long it stays there before it is let go. */
    private fun haul(from: Offset, goal: Offset, name: String? = null, rest: Long = 200, late: (() -> Offset)? = null) {
        rule.onRoot().performTouchInput { down(from) }; Thread.sleep(20); rule.mainClock.advanceTimeBy(560); org.robolectric.shadows.ShadowLooper.idleMainLooper(); if (late != null) { rule.onRoot().performTouchInput { moveTo(from + Offset(40f, -40f)) }; rule.mainClock.advanceTimeBy(64) }; val to = late?.invoke() ?: goal
        for (i in 1..12) { rule.onRoot().performTouchInput { moveTo(from + (to - from) * (i / 12f)) }; rule.mainClock.advanceTimeBy(32); if (i == 6 && name != null) shot("$name-air") }
        rule.mainClock.advanceTimeBy(rest); if (name != null) shot("$name-over"); if (name != null) rule.mainClock.autoAdvance = false; rule.onRoot().performTouchInput { up() }
        if (name != null) { for (i in 1..3) { rule.mainClock.advanceTimeBy(96); shot("$name-down$i") }; rule.mainClock.autoAdvance = true }; settle(); if (name != null) shot("$name-done")
    }
    /** Books and ornaments carried from place to place. */
    protected fun carried(p: String) {
        val all = model.books; val mine = all.filter { it.genre == "Mine" }.take(4); val novels = all.filter { it.genre != "Mine" && !it.rtl }.take(3).map { it.copy(genre = "Novels") }; model.fill(mine + novels); model.settings { it.copy(night = false) }
        model.arrange("All", listOf(Thing(0, "tulips", Thing.LAST))); model.arrange("Awards", listOf(Thing(0, "cactus", Thing.LAST))); shelf("All"); shot("$p-c0"); val px = rule.density.density; val mid = { n: String -> box(n).center }; fun order(k: String): List<String> { return model.chosen(k).map { it.id } }
        fun awards() = rule.onAllNodes(hasContentDescription("Your awards", true)).fetchSemanticsNodes().first().boundsInRoot
        fun thing(k: String, kind: String) = model.things(k).any { it.kind == kind }
        // ---- an ornament from the books to the awards, and taken away ----
        assertTrue(thing("All", "tulips")); haul(mid("Tulips"), awards().let { Offset(it.left + it.width * .6f, it.center.y) }, "$p-c2"); if (p == "phone") { assertEquals("There is no room for it on this shelf.", model.message); assertTrue(thing("All", "tulips")); model.message = null; model.addThing("Awards", "tulips", 0); model.removeThing("All", model.things("All").first { it.kind == "tulips" }.id); settle() }; assertTrue("${model.memory.things}", thing("Awards", "tulips")); assertFalse(thing("All", "tulips")); assertNull(model.held); if (p == "tablet") assertTrue(box("Tulips").center.y in awards().top..awards().bottom)
        model.held = Held.Piece("Awards", model.things("Awards").first { it.kind == "tulips" }.id); settle(); act(rule.onNodeWithContentDescription("Remove")); assertEquals(0, rule.onAllNodesWithContentDescription("Tulips").fetchSemanticsNodes().size); shot("$p-c1-gone")
        // ---- a book between two others takes their section, and their order ----
        val b = mine[1]; val goal = box("Pull out ${novels[1].title}"); haul(mid("Pull out ${b.title}"), Offset(goal.left + 2 - box("Pull out ${b.title}").width, goal.center.y), "$p-c3"); assertEquals("Novels", model.book(b.id)!!.genre); assertEquals(listOf(novels[0].id, b.id, novels[1].id, novels[2].id), order("Novels")); assertNull(model.held)
        haul(mid("Pull out ${novels[2].title}"), mid("Pull out ${novels[0].title}") - Offset(20 * px, 0f)); assertEquals(listOf(novels[2].id, novels[0].id, b.id, novels[1].id), order("Novels"))
        // ---- the shelf of awards takes no books ----
        val before = order("All"); haul(mid("Pull out ${b.title}"), awards().center); assertEquals(before, order("All")); assertEquals("This shelf is for your awards.", model.message); model.message = null; settle(); assertNotNull(box("Pull out ${b.title}"))
        // ---- onto “New section” it begins one; onto the name of a section it goes there ----
        fun chip(n: String): () -> Offset = { rule.onAllNodes(hasText(n) and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot.center }
        haul(mid("Pull out ${b.title}"), Offset.Zero, late = chip("New section")); assertTrue("${model.held}", model.held is Held.Fresh); shot("$p-c4-name"); rule.onNodeWithContentDescription("Name of the shelf").performTextInput("Bedside"); settle(); act(rule.onNodeWithText("Put it there")); shot("$p-c5-begun"); assertEquals(listOf(b.id), model.sections.first { it.name == "Bedside" }.books.map { it.id })
        shelf("Bedside"); rule.onNodeWithContentDescription("Pull out ${b.title}", useUnmergedTree = true).performClick(); settle(); haul(mid("Open ${b.title}"), Offset.Zero, "$p-c6", late = chip("My books")); assertEquals("Mine", model.memory.homes[b.id]); assertFalse(model.sections.any { it.name == "Bedside" })
        shelf("Mine"); rule.onNodeWithContentDescription("Pull out ${b.title}", useUnmergedTree = true).performTouchInput { longClick(center, 1300) }; settle(); assertEquals(Held.Volume(b.id), model.held); model.held = null; settle()
        // ---- held near the foot of the screen: the next shelves come ----
        model.settings { it.copy(spines = false) }; model.fill(all); shelf("All"); shot("$p-c7"); val far = model.chosen("All")[1]; val w = rule.activity.window.decorView.width.toFloat(); val h = rule.activity.window.decorView.height.toFloat(); val from = mid("${far.title}, options"); val began = model.down
        rule.onRoot().performTouchInput { down(from) }; Thread.sleep(20); rule.mainClock.advanceTimeBy(560); org.robolectric.shadows.ShadowLooper.idleMainLooper(); for (i in 1..8) { rule.onRoot().performTouchInput { moveTo(from + (Offset(w / 2, h - 30) - from) * (i / 8f)) }; rule.mainClock.advanceTimeBy(32) }
        var n = 0; while (model.down.first < began.first + 2 && n++ < 200) { rule.mainClock.advanceTimeBy(64) }; rule.onRoot().performTouchInput { moveTo(Offset(w / 2, h / 2)) }; rule.mainClock.advanceTimeBy(200); shot("$p-c8-next"); rule.onRoot().performTouchInput { up() }; settle(); shot("$p-c9-there"); println("AWARD $p down ${model.down} from $began after $n held ${model.held} ${model.message}"); assertTrue(model.down.first > began.first); assertNotEquals(1, model.chosen("All").indexOfFirst { it.id == far.id })
        // ---- the shelf of books being read ----
        model.held = null; model.fill(mine + novels); settle(); model.open(mine[0], null); settle(); rule.runOnUiThread { model.closeBook() }; settle(); rule.mainClock.advanceTimeBy(3000); settle(); shot("$p-d0")
    }

    /** A book drawn out of its row, opened, and shut again, moment by moment. */
    protected fun drawn(p: String) {
        settle(); for ((who, b) in listOf("l" to model.sections.first { it.key == "Mine" }.books[1], "r" to model.books.first { it.id == "ghalib" })) {
            shelf(b.genre)
            shot("$p-$who-0"); rule.mainClock.autoAdvance = false; rule.onAllNodesWithContentDescription("Pull out ${b.title}", useUnmergedTree = true)[0].performClick(); for (i in 1..5) { rule.mainClock.advanceTimeBy(170); shot("$p-$who-$i") }
            rule.mainClock.autoAdvance = true; settle(); shot("$p-$who-6"); rule.mainClock.autoAdvance = false; rule.onAllNodesWithContentDescription("Open ${b.title}", useUnmergedTree = true)[0].performClick(); var n = 0; while (n < 60 && rule.onAllNodesWithContentDescription("Page ", substring = true).fetchSemanticsNodes().isEmpty()) { n++; rule.mainClock.advanceTimeBy(16); Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            for (i in 7..14) { rule.mainClock.advanceTimeBy(185); shot("$p-$who-$i") }; rule.mainClock.autoAdvance = true; settle(); shot("$p-$who-15"); assertEquals(b.id, model.reading?.id)
            rule.mainClock.autoAdvance = false; rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; for (i in 16..20) { rule.mainClock.advanceTimeBy(215); shot("$p-$who-$i") }; rule.mainClock.autoAdvance = true; settle(); shot("$p-$who-21"); assertNull(model.reading)
        }
    }

    /** A book that stands on two shelves, and one whose pages take long to be ready; then books that sort themselves. */
    protected fun twins(p: String) {
        val b = model.sections.first { it.key == "Mine" }.books[1]; model.began(b); settle(); fun ink(name: String): Int { val dir = File(System.getProperty("shots")!!, "$name.png"); val r = model.standing[b.id]!!()!!; val x = android.graphics.BitmapFactory.decodeFile(dir.path); var n = 0; for (i in 1..9) for (j in 1..9) n = n * 31 + x.getPixel((r.left + r.width * i / 10).toInt(), (r.top + r.height * j / 14).toInt()); return n }
        rule.onAllNodesWithContentDescription("Pull out ${b.title}", useUnmergedTree = true)[0].performClick(); settle(); shot("$p-w0"); val before = ink("$p-w0")
        // its text cannot be had yet: the lock is held, as if the work went on and on
        val gate = java.util.concurrent.CountDownLatch(1); app.bookworm.reader.Shelved.forget(model.getApplication(), b); val slow = Thread { synchronized(app.bookworm.reader.Shelved.lock(b)) { gate.await() } }.apply { start() }; Thread.sleep(50)
        rule.mainClock.autoAdvance = false; rule.onAllNodesWithContentDescription("Open ${b.title}", useUnmergedTree = true)[0].performClick(); rule.mainClock.advanceTimeBy(200); shot("$p-w1"); assertFalse(model.away); assertEquals("its twin stays on the shelf of open books", before, ink("$p-w1"))
        rule.mainClock.advanceTimeBy(1600); shot("$p-w2-waiting"); rule.onNodeWithText("Opening…").assertExists(); gate.countDown(); slow.join(); rule.mainClock.autoAdvance = true
        wait("it opens") { rule.onAllNodesWithContentDescription("Page ", substring = true).fetchSemanticsNodes().isNotEmpty() }; settle(); assertTrue(model.away); rule.onNodeWithText("Opening…").assertDoesNotExist(); shot("$p-w3-open")
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertNull(model.reading); shot("$p-w4-back")
        // ---- sorting ----
        fun book(id: String, t: String, a: String) = Book(id, t, a, "Mine", 0xFF335577.toInt(), app.bookworm.data.Format.TXT, 90, 130, 200, filePath = File(rule.activity.filesDir, "$id.txt").apply { writeText("Some plain words. ".repeat(60)) }.path)
        val l = listOf(book("s1", "The Complete Works of William Shakespeare", "William Shakespeare"), book("s2", "Gottfried Bammes Der Nackte Mensch", ""), book("s3", "Notes", "")); model.fill(l); settle(); model.moveTo(l[1], "Science"); model.message = null
        spot(1, "Sort 2 books now"); shot("$p-w5-settings")
        act(rule.onNodeWithText("Sort 2 books now")); wait("sorted") { model.memory.found.size == 2 }; settle(); assertEquals(listOf("Plays", "Science", "Mine"), listOf("s1", "s2", "s3").map { model.book(it)!!.genre }); assertEquals("The Complete Works of William Shakespeare is now in Plays.", model.message)
        model.message = null; model.release(l[1]); wait("found again") { model.book("s2")!!.genre == "Art" }; model.tab = Tab.Library; settle(); shot("$p-w6-sorted")
    }

    /** Books found in the storage: only books, each once, and never again after they were deleted. */
    protected fun gathered(p: String) {
        model.forget(); model.fill(emptyList()); val root = File(rule.activity.cacheDir, "storage").apply { mkdirs() }; fun put(n: String, t: String) = File(root, n).apply { parentFile!!.mkdirs(); writeText(t); setLastModified(System.currentTimeMillis() - 60_000) }
        fun fb(t: String) = "<?xml version='1.0' encoding='utf-8'?><FictionBook><description><title-info><author><first-name>Ann</first-name><last-name>Writer</last-name></author><book-title>$t</book-title></title-info></description><body><section><title><p>One</p></title><p>${"Some words of $t. ".repeat(40)}</p></section></body></FictionBook>"
        put("Books/river.fb2", fb("The River")); put("Download/deep/er/hill.FB2", fb("The Hill")); put("Download/copy.fb2", fb("The River")); put("Download/bill.pdf", "%PDF-1.4 bill"); put("Download/wrong.epub", "%PDF-1.4 bill"); put("letter.txt", "Dear Sir"); put("broken.epub", "nothing"); put(".hidden/a.fb2", fb("Hidden")); put("Android/data/b.fb2", fb("Of another app"))
        var ok = false; model.scout.allowed = { ok }; model.scout.roots = { listOf(root) }; fun titles() = model.memory.imported.map { it.title }.sorted()
        model.gather(); settle(); assertTrue("not before it is allowed", titles().isEmpty()); spot(1, "Find books on this device"); shot("$p-gather-off"); ok = true; rule.runOnUiThread { model.gather() }; wait("they come") { model.gathering == null && model.memory.imported.size == 2 }; settle(); assertEquals(listOf("The Hill", "The River"), titles()); assertEquals("2 books from this device are on your shelf.", model.message); shot("$p-gather-on"); assertTrue(File(root, "Books/river.fb2").exists())
        // one is deleted, a new one is put there, and another copy of the deleted one
        model.message = null; model.remove(model.memory.imported.first { it.title == "The River" }); Thread.sleep(200); settle(); put("again.fb2", fb("The River")); put("sea.fb2", fb("The Sea")); rule.runOnUiThread { model.gather() }; wait("the new one comes") { model.memory.imported.any { it.title == "The Sea" } }; settle(); assertEquals(listOf("The Hill", "The Sea"), titles()); assertTrue("the file itself stays", File(root, "Books/river.fb2").exists())
        model.message = null; rule.runOnUiThread { model.gather(true) }; wait("nothing new") { model.message == "No new books on this device." }
        model.settings { it.copy(gather = false) }; put("sky.fb2", fb("The Sky")); rule.runOnUiThread { model.gather() }; settle(); assertEquals(2, titles().size); model.message = null; model.tab = Tab.Add; shot("$p-gather-add")
    }

    /** A book looked up on the internet: its details and another cover. */
    protected fun found(p: String) {
        settle(); val art = java.io.ByteArrayOutputStream().also { o -> val c = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888); android.graphics.Canvas(c).apply { drawColor(0xFF7B2D43.toInt()); drawText("EMMA", 60f, 300f, android.graphics.Paint(1).apply { color = android.graphics.Color.WHITE; textSize = 90f }) }; c.compress(Bitmap.CompressFormat.JPEG, 90, o) }.toByteArray(); val asked = ArrayList<String>(); model.catalogue = app.bookworm.data.Catalogue(answers(art, asked))
        val f = File(rule.activity.cacheDir, "emma_jane austen_scan.txt").apply { writeText("Emma Woodhouse, handsome, clever, and rich, with a comfortable home. ".repeat(80)) }; f.renameTo(File(rule.activity.cacheDir, "Emma - Jane Austen.txt")); model.import(listOf(android.net.Uri.fromFile(File(rule.activity.cacheDir, "Emma - Jane Austen.txt")))); wait("the book comes") { model.memory.imported.isNotEmpty() }; settle()
        fun b() = model.memory.imported.first()
        assertTrue("nothing is asked before it is wanted", asked.isEmpty()); model.detail = b(); settle()
        fun press(t: String) { rule.onNodeWithContentDescription(t).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        hit("Find details online"); wait("found") { rule.onAllNodesWithContentDescription("Emma, Jane Austen").fetchSemanticsNodes().isNotEmpty() }; settle(); shot("$p-find"); press("Emma, Jane Austen"); wait("the covers come") { rule.onAllNodesWithContentDescription("Cover 3").fetchSemanticsNodes().isNotEmpty() }; settle(); settle(); shot("$p-find-one")
        press("Cover 3"); rule.onAllNodes(hasText("Save"))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); wait("it is kept") { model.memory.facts[b().id] != null }; settle(); settle(); val x = model.book(b().id)!!; assertEquals("Emma" to "Jane Austen", x.title to x.author); assertNotNull("it wears the cover", x.style?.photo); assertNull(model.finding); shot("$p-find-page")
        model.finding = AppModel.Finding(b(), true); wait("covers") { rule.onAllNodesWithContentDescription("Cover 2, Emma").fetchSemanticsNodes().isNotEmpty() }; settle(); shot("$p-find-cover"); model.finding = null; settle()
        model.detail = null; spot(1, "Book details and covers"); shot("$p-find-settings")
        for (u in asked) assertFalse(u, "scan" in u || "Woodhouse" in u)
        // no internet: it says so and nothing is lost
        model.catalogue = app.bookworm.data.Catalogue { throw java.io.IOException("off") }; model.finding = AppModel.Finding(b()); wait("it says so") { rule.onAllNodes(hasText("could not be reached", true), true).fetchSemanticsNodes().isNotEmpty() }; shot("$p-find-off"); model.finding = null; settle(); assertNotNull(model.memory.facts[b().id])
    }

    /** A voice of the test's own, which stops [seconds] into the first sentence and waits. */
    private fun voice(seconds: Float = 1.5f): app.bookworm.voice.Narrator {
        val m = model; m.settings { it.copy(voices = mapOf("en" to app.bookworm.voice.DEVICE, "ur" to app.bookworm.voice.DEVICE), music = app.bookworm.voice.Narrator.NONE) }; val stop = (seconds * 20_000).toLong()
        return app.bookworm.voice.Narrator(m.getApplication<android.app.Application>(), m.voices, kotlinx.coroutines.MainScope(), { m.memory.settings }, object : app.bookworm.voice.Engine { override suspend fun say(text: String, lang: String, voice: app.bookworm.voice.Voice) = app.bookworm.voice.Sound(ShortArray(1200 * text.length) { if (it % 2 == 0) 9000 else -9000 }, 20_000); override fun close() {} },
            object : app.bookworm.voice.Outlet { @Volatile var n = 0L; override fun open(rate: Int) { n = 0 }; override fun write(b: ShortArray, from: Int, n: Int): Int { if (this.n >= stop) return 0; this.n += n; return n }; override val heard get() = n; override fun pause() {}; override fun play() {}; override fun empty() {}; override fun close() {}; override fun pace(speed: Float, tone: Float) {} }).also { m.lend(it) }
    }
    protected fun wait(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (!f() && System.currentTimeMillis() < end) settle(); assertTrue(what, f()) }

    /** A book being read aloud: the narrator's own screen, the small player over the pages, and what a tap does meanwhile. */
    protected fun staged(p: String) {
        settle(); val b = model.books.first { it.title == "Treasure Island" }; val n = voice(); model.open(b, null); settle(); settle(); val first = model.memory.position[b.id] ?: 0
        rule.onRoot().performTouchInput { click(center) }; settle(); rule.onNodeWithContentDescription("Listen").performClick(); wait("it speaks") { n.now != null }; settle(); assertTrue(model.stage); shot("$p-stage-day")
        model.setNight(true); settle(); shot("$p-stage-night"); fun press(t: String) { rule.onNodeWithContentDescription(t).performClick(); settle() }
        for (t in listOf("Voice", "Subtitles", "Sounds", "Background sound", "Skip", "Sleep timer", "Speed")) { if (t in listOf("Subtitles", "Sounds", "Skip")) rule.onNodeWithContentDescription(t).performScrollTo(); press(t); shot("$p-stage-${t.lowercase()}"); rule.onAllNodesWithContentDescription("Close").onLast().performClick(); settle() }
        // the buttons beside play turn pages, there and back, and the voice goes with them
        fun leaf() = rule.onAllNodes(hasText("Page ", true) and hasText(" of ", true)).fetchSemanticsNodes().firstNotNullOf { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString("") { it.text }?.takeIf { it.startsWith("Page ") } }
        val begun = n.now!!.from; val was = leaf(); press("Next page"); wait("the next page is read") { n.now != null && n.now!!.from > begun }; val then = n.now!!.from; settle(); val far0 = n.now!!.from; println("AWARD $p leaves: $was, ${leaf()}, voice $begun to $then"); shot("$p-stage-turned"); press("Previous page"); wait("back") { n.now != null && n.now!!.from < far0 }; settle()
        // a finger on a word: the voice goes on from its sentence
        val open = rule.onNode(hasContentDescription("Tap a word", true)); val here = ArrayList<Int>(); for (y in listOf(.30f, .62f)) { open.performTouchInput { click(Offset(width * .72f, height * y)) }; if (y > .5f) { rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(120); shot("$p-stage-word"); rule.mainClock.autoAdvance = true }; Thread.sleep(200); settle(); wait("it reads from the word") { n.now != null }; here += n.now!!.from; println("AWARD $p word at $y: ${n.now!!.from} ${leaf()} ${n.now!!.words.take(6).joinToString(" ") { it.text }} ${model.message}") }
        assertTrue("$here", here[1] > here[0])
        press("Show the pages"); assertFalse(model.stage); assertEquals(b.id, model.reading?.id); shot("$p-mini")
        // a tap at the edge shows what there is to press and leaves the page where it is; a second one puts it away
        fun page() = rule.onAllNodes(SemanticsMatcher("page") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.any { it.startsWith("Page ") && " of " in it } == true })[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first().substringBefore('.')
        val at = page(); rule.onRoot().performTouchInput { click(Offset(width * .93f, height * .4f)) }; settle(); shot("$p-mini-panel"); assertEquals(at, page()); assertTrue(rule.onAllNodesWithContentDescription("Reading view").fetchSemanticsNodes().isNotEmpty())
        rule.onRoot().performTouchInput { click(Offset(width * .93f, height * .3f)) }; settle(); assertEquals(at, page()); assertTrue(rule.onAllNodesWithContentDescription("Reading view").fetchSemanticsNodes().isEmpty())
        rule.onAllNodesWithContentDescription("Pause")[0].performClick(); settle(); assertFalse(n.playing); val said = n.now; settle(); assertEquals(said, n.now); rule.onAllNodesWithContentDescription("Read on")[0].performClick(); settle(); assertTrue(n.playing)
        // with the narrator gone a tap turns the page again
        model.closeBook(); settle(); assertNull(model.reading); model.setNight(false); model.won = emptyList(); settle(); shot("$p-mini-shelf"); press("Open the narrator’s screen"); assertTrue(model.stage); press("Put the narrator’s screen away"); assertFalse(model.stage); press("Stop reading aloud"); assertNull(n.book)
        assertTrue("where the voice was is kept", (model.memory.heard[b.id] ?: -1) >= first)
        // stopped on another page: it offers to go on from there
        val long = File(rule.activity.cacheDir, "کہانی.txt").apply { writeText((1..60).joinToString("\n\n") { "ایک دفعہ کا ذکر ہے کہ ایک دور دراز شہر میں ایک بوڑھا آدمی رہتا تھا۔ اسے کتابوں سے بہت محبت تھی۔ وہ ہر شام اپنی پرانی کرسی پر بیٹھ کر کہانیاں پڑھتا تھا اور بچے اس کے گرد جمع ہو جاتے تھے۔" }) }
        model.import(listOf(android.net.Uri.fromFile(long))); wait("the long book comes") { model.memory.imported.isNotEmpty() }; settle(); settle(); val u = model.memory.imported.first(); model.detail = null; model.editing = null; settle()
        val far = app.bookworm.voice.tale(model.getApplication<android.app.Application>(), u).let { t -> t.place(t.parts - 1, kotlinx.coroutines.runBlocking { t.text(t.parts - 1).text.length } * 7 / 10) }; model.goOn(u); settle(); model.narrator.stop(); model.rememberHeard(u, far); model.openAt(u, 0); settle(); settle(); rule.onRoot().performTouchInput { click(center) }; settle(); hit("Listen"); shot("$p-listen-on-from")
        rule.onAllNodes(hasText("Listen on from page", true) or hasContentDescription("Listen on from page", true))[0].performClick(); wait("it goes on") { n.now != null }; assertTrue("${n.now?.from} is near $far", kotlin.math.abs(n.now!!.from - far) < 400); assertEquals("ur", n.lang); settle(); settle(); shot("$p-stage-urdu"); val left = rule.onNodeWithContentDescription("Next page").fetchSemanticsNode().boundsInRoot.left; assertTrue("the next page lies on the left", left < rule.onNodeWithContentDescription("Previous page").fetchSemanticsNode().boundsInRoot.left); val spot = n.now!!.from; rule.onNodeWithContentDescription("Next page").performClick(); wait("on to the left") { n.now != null && n.now!!.from > spot }
        // again and again it goes on, and back, also where a page begins inside a sentence
        for (by in listOf("Next page", "Next page", "Previous page", "Previous page")) { val x = n.now!!.from; rule.onNodeWithContentDescription(by).performClick(); wait("$by from $x") { n.now?.let { if (by[0] == 'N') it.from > x else it.from < x } == true } }
        // a word far into a long sentence is read from the start of that sentence
        val s0 = n.now!!; n.start(u, s0.to - 5, null, app.bookworm.voice.Aim.Word); wait("its own sentence") { n.now != null }; assertEquals(s0.from, n.now!!.from); model.narrator.stop(); settle(); assertFalse(model.stage)
    }

    /** With Android's own swipes switched on, a finger that starts at the very edge is Android's: the page stays. Then the panel for an AI. */
    protected fun rims(p: String) {
        android.provider.Settings.Secure.putInt(rule.activity.contentResolver, "navigation_mode", 2)
        settle(); val b = Book("long", "A long walk", "Nobody", "Mine", 0xFF335577.toInt(), app.bookworm.data.Format.TXT, 90, 130, 200, filePath = File(rule.activity.filesDir, "long.txt").apply { writeText("Some plain words about a long walk. ".repeat(900)) }.path); model.fill(listOf(b)); model.openAt(b, 0); settle(); settle()
        fun page() = rule.onAllNodes(SemanticsMatcher("page") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.any { it.startsWith("Page ") && " of " in it } == true })[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first().substringBefore('.')
        fun drag(from: Float, by: Float) { rule.onRoot().performTouchInput { val x = if (from < 0) width + from * density else from * density; swipe(Offset(x, height * .5f), Offset(x + by * width, height * .5f), 180) }; settle(); settle() }
        val a = page(); drag(-6f, -.6f); assertEquals("from the right edge", a, page()); drag(-60f, -.6f); val c = page(); assertNotEquals("from inside it turns", a, c)
        drag(5f, .6f); assertEquals("from the left edge", c, page()); drag(60f, .6f); assertEquals("from inside it turns back", a, page())
        rule.onRoot().performTouchInput { click(Offset(width - 8 * density, height * .5f)) }; settle(); settle(); assertNotEquals("a tap at the edge still turns", a, page()); println("AWARD $p rims: $a, $c, ${page()}")
        model.closeBook(); settle(); settle(); spot(7, "Claude"); shot("$p-ai"); rule.onAllNodesWithContentDescription("Claude").onLast().performScrollTo().performClick(); settle()
        rule.onNodeWithContentDescription("Key").performScrollTo().performTextInput("abc"); settle(); rule.onAllNodes(hasText("Save and try it") or hasContentDescription("Save and try it"))[0].assertExists(); shot("$p-ai-key"); model.setNight(true); settle(); shot("$p-ai-night")
    }

    /** Going to a page by its number, the colours and light of the pages, and printed pages brought nearer. */
    protected fun looks(p: String) {
        settle(); val b = Book("long", "A long walk", "Nobody", "Mine", 0xFF335577.toInt(), app.bookworm.data.Format.TXT, 90, 130, 200, filePath = File(rule.activity.filesDir, "long.txt").apply { writeText((1..240).joinToString("\n\n") { "Some plain words about a long walk in the hills, and what was seen there on day $it. The road went on, and so did we, until the evening came down over the valley." }) }.path)
        val f = File(rule.activity.filesDir, "print.pdf"); com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(rule.activity); val t = Book("print", "Printed", "Nobody", "Mine", 0xFF773355.toInt(), app.bookworm.data.Format.PDF, 6, 130, 200, filePath = f.path)
        com.tom_roush.pdfbox.pdmodel.PDDocument().use { d -> for (i in 0 until 6) { val pg = com.tom_roush.pdfbox.pdmodel.PDPage(com.tom_roush.pdfbox.pdmodel.common.PDRectangle(420f, 620f)); d.addPage(pg); com.tom_roush.pdfbox.pdmodel.PDPageContentStream(d, pg).use { c -> c.beginText(); c.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.TIMES_ROMAN, 11f); c.setLeading(15f); c.newLineAtOffset(90f, 480f); for (l in 0 until 24) { c.showText("Line $l of page $i, with some more words to it."); c.newLine() }; c.endText() } }; d.save(f) }
        model.fill(listOf(b, t)); model.openAt(b, 0); settle(); settle()
        fun page() = rule.onAllNodes(SemanticsMatcher("page") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.any { it.startsWith("Page ") && " of " in it } == true })[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first().substringBefore('.')
        fun press(n: String) { rule.onAllNodesWithContentDescription(n).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        fun slide(n: String, v: Float) { rule.onAllNodesWithContentDescription(n).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(v) }; settle(); Thread.sleep(120); settle() }
        fun middle() { rule.onRoot().performTouchInput { click(center) }; settle(); rule.mainClock.advanceTimeBy(500); settle() }
        fun colour(x: Float, y: Float): Int { val v = rule.activity.window.decorView; val pic = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); android.view.PixelCopy.request(rule.activity.window, pic, {}, android.os.Handler(android.os.Looper.getMainLooper())); org.robolectric.shadows.ShadowLooper.idleMainLooper(); return pic.getPixel((v.width * x).toInt(), (v.height * y).toInt()) }
        // ---- a page by its number ----
        middle(); shot("$p-look-panel"); press("Go to page"); rule.onNodeWithContentDescription("Page number").performTextReplacement("99999"); settle(); press("Go"); assertTrue("no such page", page().startsWith("Page 1 "))
        rule.onNodeWithContentDescription("Page number").performTextReplacement("9"); settle(); shot("$p-look-goto"); press("Go"); assertTrue(page(), page().startsWith("Page 9 ")); println("AWARD $p went to ${page()}")
        // ---- its look ----
        middle(); press("Reading view"); rule.onAllNodesWithText("Text").onFirst().performClick(); settle(); shot("$p-look-letters"); val many = page().substringAfter("of ").toInt(); slide("Text size", 34f); assertEquals(34, model.memory.settings.points); assertTrue(page().substringAfter("of ").toInt() > many); slide("Space between lines", 1.5f); slide("Side margins", 2f); shot("$p-look-large"); slide("Text size", 20f)
        fun tab(t: String) { rule.onAllNodesWithText(t).onFirst().performClick(); settle() }; slide("Stronger letters", 1f); press("Easy"); shot("$p-look-easy"); press("Book"); tab("Light"); press("Page: Sepia"); press("Text: Blue"); slide("Warm light", .5f); shot("$p-look-sepia"); slide("Warm light", 0f); model.settings { it.copy(darkPages = true) }; settle(); settle(); press("Page: Cocoa"); shot("$p-look-cocoa"); press("Page: Black"); press("Text: Amber"); shot("$p-look-black"); assertEquals("quite black", 0, colour(if (p == "tablet") .025f else .1f, .3f) and 0xF8F8F8); slide("Brightness", .06f); assertEquals(.01f, rule.activity.window.attributes.screenBrightness, .001f); shot("$p-look-dim")
        press("Back to the usual look"); assertEquals(-1f, rule.activity.window.attributes.screenBrightness, .001f); assertNull(model.memory.settings.inkDark); slide("Brightness", .6f); model.settings { it.copy(darkPages = false) }; press("Close reading view"); model.closeBook(); settle(); assertEquals("the screen gets its own light back", -1f, rule.activity.window.attributes.screenBrightness, .001f)
        // ---- a printed page, nearer ----
        model.settings { it.copy(glow = null) }; model.openAt(t, 0); settle(); settle(); shot("$p-look-pdf"); val a = page(); rule.onRoot().performTouchInput { doubleClick(Offset(width * .5f, height * .4f)) }; settle(); Thread.sleep(400); settle(); shot("$p-look-pdf-near"); assertEquals(a, page())
        rule.onRoot().performTouchInput { swipe(Offset(width * .4f, height * .5f), Offset(width * .55f, height * .3f), 200) }; settle(); Thread.sleep(300); settle(); shot("$p-look-pdf-moved"); assertEquals("a finger moves the page and does not turn it", a, page())
        for (i in 0..5) if (page() == a) { rule.onRoot().performTouchInput { swipe(Offset(width * .8f, height * .5f), Offset(width * .2f, height * .5f), 200) }; settle(); Thread.sleep(150); settle() }; assertNotEquals("pushed on at its side it turns", a, page()); Thread.sleep(300); settle(); shot("$p-look-pdf-turned")
        rule.onRoot().performTouchInput { doubleClick(center) }; settle(); val c = page(); rule.onRoot().performTouchInput { val m = center; down(0, m - Offset(60f, 0f)); down(1, m + Offset(60f, 0f)); for (i in 1..10) { updatePointerTo(0, m - Offset(60f + i * 12, 0f)); updatePointerTo(1, m + Offset(60f + i * 12, 0f)); move() }; up(0); up(1) }; settle(); Thread.sleep(400); settle(); shot("$p-look-pinched"); assertEquals(c, page())
        middle(); rule.mainClock.advanceTimeBy(600); settle(); press("Reading view"); press("Whole page"); press("Cut off the white edges"); settle(); Thread.sleep(300); settle(); assertTrue(model.memory.settings.trim); shot("$p-look-trim"); press("Fill the width"); settle(); model.settings { it.copy(darkPages = true, strong = .6f, inkDark = 0xFFE5B06A.toInt()) }; settle(); Thread.sleep(400); settle(); shot("$p-look-pdf-dark")
        model.closeBook(); settle()
    }

    /** A comic: page by page, panel by panel and as one strip, from both sides, and who speaks in it. */
    protected fun comics(p: String) {
        val ctx = model.getApplication<android.app.Application>(); val f = File(rule.activity.filesDir, "comic.cbz"); val shades = intArrayOf(0xFFE8B04A.toInt(), 0xFF6FA8C9.toInt(), 0xFFB5574B.toInt(), 0xFF7DA36B.toInt())
        val panels = listOf(RectF(.04f, .03f, .48f, .32f), RectF(.52f, .03f, .96f, .32f), RectF(.04f, .35f, .96f, .64f), RectF(.04f, .67f, .96f, .97f))
        java.util.zip.ZipOutputStream(f.outputStream()).use { z -> for (n in 0..4) { val b = Bitmap.createBitmap(800, 1200, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(-1); val q = android.graphics.Paint(1)
            panels.forEachIndexed { i, r -> q.color = shades[(i + n) % 4]; val x = r.left * 800; val y = r.top * 1200; c.drawRect(x, y, r.right * 800, r.bottom * 1200, q); q.color = 0xFF33261E.toInt(); c.drawCircle(x + 130, y + 240, 46f, q); c.drawCircle(r.right * 800 - 110, y + 250, 42f, q); q.color = -1; c.drawOval(x + 24, y + 24, x + 300, y + 120, q); q.color = 0xFF111111.toInt(); q.textSize = 30f; c.drawText("PAGE ${n + 1} PANEL ${i + 1}", x + 48, y + 82, q) }
            z.putNextEntry(java.util.zip.ZipEntry("p$n.png")); b.compress(Bitmap.CompressFormat.PNG, 100, z); z.closeEntry() } }
        val b = Book("comic", "Four Panels", "Nobody", "Comics", 0xFF335577.toInt(), app.bookworm.data.Format.CBZ, 5, 130, 200, filePath = f.path); val dir = app.bookworm.voice.Cast.home(ctx, b).apply { mkdirs() }
        for (n in 0..4) File(dir, "comic-$n.json").writeText(org.json.JSONObject().put("by", "eye4").put("rtl", false).put("panels", org.json.JSONArray(panels.map { org.json.JSONArray(listOf(it.left, it.top, it.right, it.bottom).map { v -> v.toDouble() }) })).put("bubbles", org.json.JSONArray(panels.mapIndexed { i, r -> org.json.JSONObject().put("text", "Page ${n + 1}, panel ${i + 1}, somebody talks.").put("box", org.json.JSONArray(listOf(r.left + .03, r.top + .02, r.left + .375, r.top + .1))).put("who", listOf(app.bookworm.voice.NARRATOR, 0, 1, app.bookworm.voice.UNSEEN)[i]) })).toString())
        app.bookworm.voice.Cast(dir).apply { roles += app.bookworm.voice.Role(0, "", .05f, 6); roles += app.bookworm.voice.Role(1, "Tom", -.05f, 4); save(); for ((i, r) in roles.withIndex()) Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).let { m -> m.eraseColor(shades[i]); face(r.id).outputStream().use { m.compress(Bitmap.CompressFormat.JPEG, 90, it) } } }
        val m = model; val packs = app.bookworm.voice.PACKS.filter { it.id == "story" } + app.bookworm.voice.COMIC; for (k in packs) for (q in k.parts) m.voices.file(k, q).let { t -> t.parentFile!!.mkdirs(); java.io.RandomAccessFile(t, "rw").use { it.setLength(q.bytes) } }; m.voices.look()
        val story = app.bookworm.voice.VOICES.first { it.pack == "story" && !it.woman }; val n = voice(); m.settings { it.copy(voices = mapOf("en" to story.id)) }; m.fill(m.books.take(12) + b); settle()
        assertEquals("Comics", m.books.first { it.id == "comic" }.genre); shelf("Comics"); shot("$p-comic-shelf")
        fun page() = rule.onAllNodes(SemanticsMatcher("page") { x -> x.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.any { it.startsWith("Page ") && " of " in it } == true })[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first().substringBefore('.')
        fun press(t: String) { rule.onAllNodesWithContentDescription(t).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        fun tapAt(x: Float) { rule.onRoot().performTouchInput { click(Offset(width * x, height * .5f)) }; settle(); rule.mainClock.advanceTimeBy(600); settle(); Thread.sleep(200); settle() }
        fun ready() { settle(); rule.mainClock.advanceTimeBy(600); settle(); Thread.sleep(500); settle(); Thread.sleep(300); settle() }
        m.openAt(b, 0); ready(); shot("$p-comic-pages"); val first = page()
        // ---- panel by panel ----
        rule.onRoot().performTouchInput { click(center) }; ready(); shot("$p-comic-look"); rule.onAllNodesWithText("Panels").onLast().performClick(); settle(); assertEquals(1, m.memory.settings.comic); rule.onRoot().performTouchInput { click(Offset(width * .5f, height * .3f)) }; ready(); shot("$p-comic-panel1")
        val onScreen = if (p == "tablet") 8 else 4; for (i in 2..onScreen) { tapAt(.92f); assertEquals("panel $i is on the same page", first, page()); if (i <= 3) shot("$p-comic-panel$i") }; tapAt(.92f); ready(); assertNotEquals("after the last panel the page turns", first, page()); shot("$p-comic-panel-next"); tapAt(.08f); ready(); assertEquals("and back", first, page()); shot("$p-comic-panel-back")
        // ---- read aloud: the panel goes along with the voice ----
        n.start(b, 0); wait("it speaks") { n.now != null }; ready(); assertNull("nothing is missing", n.need); shot("$p-comic-told"); assertFalse("the comic stays open, all over the screen", m.stage); rule.onAllNodesWithContentDescription("Pause").assertCountEquals(0)
        tapAt(.5f); shot("$p-comic-peek"); assertTrue("a tap shows the small player", rule.onAllNodesWithContentDescription("Pause").fetchSemanticsNodes().isNotEmpty()); press("Show everything there is to press"); ready(); shot("$p-comic-controls")
        rule.onNodeWithText("Who speaks").performScrollTo().performClick(); ready(); shot("$p-comic-who"); val had = n.cast!!.voice(1, n.voice!!, n.company()).first; val other = n.company().first { it.id != had.id && it.id != n.voice!!.id }
        press("Tom, read by ${had.name}"); shot("$p-comic-who-open"); press(other.name); ready(); assertEquals(other.id, n.cast!!.voice(1, n.voice!!, n.company()).first.id); rule.onAllNodesWithContentDescription("Tom, read by ${other.name}").onLast().assertExists(); n.stop(); ready(); rule.onRoot().performTouchInput { click(Offset(width * .5f, height * .2f)) }; ready()
        // ---- one long strip ----
        m.settings { it.copy(comic = 2) }; ready(); shot("$p-comic-strip"); val strip = rule.onNodeWithContentDescription("All pages, one under another"); val was = m.memory.position["comic"]; strip.performTouchInput { swipe(Offset(width * .5f, height * .85f), Offset(width * .5f, height * .1f), 250) }; ready(); strip.performTouchInput { swipe(Offset(width * .5f, height * .85f), Offset(width * .5f, height * .1f), 250) }; ready(); shot("$p-comic-strip-on"); assertNotEquals("the place is kept", was, m.memory.position["comic"]); println("AWARD $p strip: $was to ${m.memory.position["comic"]}")
        // ---- from the other side ----
        m.settings { it.copy(comic = 1) }; m.openFrom(m.books.first { it.id == "comic" }, true); m.openAt(m.books.first { it.id == "comic" }, 0); ready(); ready(); shot("$p-comic-manga"); val here = page(); tapAt(.08f); assertEquals("left is on, to the next panel", here, page()); shot("$p-comic-manga2")
        m.closeBook(); settle(); for (k in packs) for (q in k.parts) m.voices.file(k, q).delete()
    }

    /** The narrator's screen on a phone held sideways, with its subtitle settings. */
    protected fun lying(p: String) {
        settle(); val b = model.books.first { it.title == "Treasure Island" }; val n = voice(); model.open(b, null); settle(); settle()
        rule.onRoot().performTouchInput { click(center) }; settle(); hit("Listen"); wait("it speaks") { n.now != null }; settle(); shot("$p-stage-day"); model.setNight(true); settle(); shot("$p-stage-night")
        rule.onNodeWithContentDescription("Subtitles").performScrollTo().performClick(); settle(); shot("$p-stage-subtitles"); rule.onAllNodesWithContentDescription("Close").onLast().performClick(); settle()
        for (t in listOf("Put the narrator’s screen away", "Pause")) rule.onNodeWithContentDescription(t).assertIsDisplayed(); n.stop(); settle()
    }

    /** The voice on the reader's own computer: where it is set up, and where it is chosen. */
    protected fun far(p: String) {
        fun card(i: Int) = rule.onAllNodes(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToIndex(i).also { settle() }
        settle(); spot(7, "Computer’s address"); shot("$p-far-empty"); rule.onNodeWithContentDescription("Computer’s address").performTextInput("127.0.0.1:9"); settle(); hit("Save and try the voice"); wait("it says that nobody answers") { model.farSaid != null }; settle(); assertEquals(false, model.farSaid!!.first); assertEquals("", model.memory.settings.farBase); shot("$p-far-off")
        model.settings { it.copy(farBase = "http://127.0.0.1:9/v1", farVoice = "ryan") }; settle(); fun said(t: String) = rule.onAllNodes(hasText(t) or hasContentDescription(t)).onFirst()
        said("How to set it up").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); rule.onNodeWithText("The sentences being read", substring = true).performScrollTo(); shot("$p-far-steps"); model.setNight(true); settle(); shot("$p-far-night"); model.setNight(false)
        spot(3, "The voice on your computer"); said("The voice on your computer").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); assertEquals("far", model.memory.settings.voices["en"]); assertEquals("far", model.narrator.best("en")!!.id); shot("$p-far-chosen")
        model.dropFar(); settle(); assertEquals(null, model.memory.settings.voices["en"]); rule.onAllNodesWithText("The voice on your computer").assertCountEquals(0)
    }

    /** The log, and a report written, looked over and sent. */
    protected fun help(p: String) {
        val b = model.books.first { it.title == "Treasure Island" }; model.open(b, null); settle(); model.closeBook(); model.setNight(true); settle(); model.setNight(false); Thread.sleep(1300); settle(); Journal.trouble("The words of a page", java.io.IOException("/data/user/0/app/files/Treasure Island.pdf: broken"))
        fun card(i: Int) { rule.onAllNodes(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[if (rule.activity.resources.configuration.screenWidthDp > 800) 1 else 0].performScrollToIndex(i); settle() }
        fun press(t: String) { rule.onNode(hasText(t) or hasContentDescription(t)).performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        spot(10, "What went wrong?"); shot("$p-help")
        var link = ""; model.reportLink("It broke", true) { l, _ -> link = l }; settle(); assertTrue(link, link.startsWith("https://github.com/sherazi5110/bookworm/issues/new?title=It%20broke&body=")); assertFalse(link, "Treasure" in link)
        rule.onNodeWithContentDescription("What went wrong?").performTextInput("The voice stops at the end of page 3.\nI expected it to read on."); press("See what is sent"); rule.onNodeWithContentDescription("What is sent").performScrollTo(); shot("$p-help-seen")
        val r = model.report("x", true); assertTrue(r, "Opened «a book»" in r && "PROBLEM" in r); assertFalse(r, "Treasure" in r); press("Hide it")
        press("Use a GitHub key"); shot("$p-help-key"); model.keys = app.bookworm.voice.Keys(rule.activity) { javax.crypto.spec.SecretKeySpec(ByteArray(32) { 7 }, "AES") }; model.keepReportKey("github_pat_11AAAA"); settle(); assertTrue("the key is kept", model.canReport); val sent = ArrayList<String>(); model.post = { k, t, x -> sent += k; sent += t; sent += x; if (sent.size > 3) "https://github.com/sherazi5110/bookworm/issues/7" else throw ReportTrouble("GitHub cannot be reached. Is the internet on?") }
        press("Send to GitHub"); assertEquals(false, model.reported?.first); shot("$p-help-failed"); press("Send to GitHub"); assertEquals(true to "https://github.com/sherazi5110/bookworm/issues/7", model.reported); assertEquals("github_pat_11AAAA", sent[0]); assertEquals("The voice stops at the end of page 3.", sent[1]); assertFalse("github_pat" in sent[2]); shot("$p-help-sent")
        assertFalse("the key is in no log", Journal.read().any { "github_pat" in it }); card(1); shot("$p-log"); model.setNight(true); settle(); shot("$p-log-night"); model.setNight(false); model.dropReportKey(); assertFalse(model.canReport)
    }

    /** The list of all sounds: a kind is opened, a sound tried, a kind turned off. */
    protected fun sounds(p: String) {
        spot(3, "Hear 15")
        fun press(t: String) { rule.onNodeWithContentDescription(t).performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        shot("$p-sounds"); rule.onAllNodesWithContentDescription("Hear 15").onLast().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); rule.onNodeWithContentDescription("Church bells").performScrollTo(); shot("$p-sounds-faith"); press("Church bells"); press("Close")
        press("Horror"); assertEquals(setOf("horror"), model.memory.settings.mute); shot("$p-sounds-off"); press("Horror"); assertEquals(emptySet<String>(), model.memory.settings.mute); model.setNight(true); rule.onAllNodesWithContentDescription("Hear 18").onLast().performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); shot("$p-sounds-night"); model.setNight(false)
    }

    /** The five parts of the settings, and a book being read aloud. */
    protected fun audio(p: String) {
               model.tab = Tab.Settings; settle(); for ((i, n) in listOf("Appearance", "Library", "Reading", "Listening", "Comics", "Goals", "Accessibility", "Integrations", "Privacy", "Backup", "About and help").withIndex()) { model.settingsTab = -1; settle(); act(rule.onAllNodes(called(n) and hasClickAction()).onFirst()); assertEquals(i, model.settingsTab); shot("$p-set-$i") }
        fun card(i: Int, name: String) { rule.onAllNodes(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToIndex(i); settle(); shot("$p-set-$name") }
        model.settingsTab = 3; settle(); listOf("voices", "reads", "leaves", "subtitles", "music", "sounds").forEachIndexed { i, n -> card(i, n) }; model.setNight(true); card(2, "night"); model.setNight(false)
        // no voice yet: the reader is asked to choose one
        val b = model.books.first { it.title == "Treasure Island" }; model.open(b, null); settle(); settle(); rule.onRoot().performTouchInput { click(center) }; settle(); shot("$p-listen-off")
        hit("Listen"); settle(); val end = System.currentTimeMillis() + 15_000; while (model.narrator.need == null && System.currentTimeMillis() < end) settle(); assertEquals(app.bookworm.voice.Need.AVoice("en"), model.narrator.need); assertTrue("the narrator's screen opens", model.stage); shot("$p-listen-need")
        model.narrator.stop(); settle(); model.closeBook(); settle(); model.tab = Tab.Library; model.detail = b; shot("$p-page"); model.detail = null
        // a file whose words a machine guessed badly
        val zip = File(rule.activity.cacheDir, "Scan.epub"); java.util.zip.ZipOutputStream(zip.outputStream()).use { z -> fun put(f: String, t: String) { z.putNextEntry(java.util.zip.ZipEntry(f)); z.write(t.toByteArray()); z.closeEntry() }
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path='a.opf'/></rootfiles></container>"); put("a.opf", "<package xmlns:dc='x'><metadata><dc:title>An old scan</dc:title><dc:identifier>Access URL: http://archive.org/details/an_old_scan</dc:identifier></metadata><manifest><item id='a' href='a.html'/><item id='b' href='b.html'/></manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>"); for (x in listOf("a", "b")) put("$x.html", "<html><body><b>The text on this page is estimated to be only 3${if (x == "a") 2 else 6}.38% accurate</b><p>Wrods wihtout sesne on teh page.</p></body></html>") }
        model.import(listOf(android.net.Uri.fromFile(zip))); settle(); settle(); val scan = model.memory.imported.first(); assertEquals("An old scan", scan.title); assertTrue(Importer.text(scan).none { "estimated" in it.body }); val found = Importer.scan(scan)!!; assertEquals(34, found.right); assertEquals("https://archive.org/details/an_old_scan", found.home); shot("$p-scan"); assertTrue(rule.onAllNodes(hasText("Find the PDF") or hasContentDescription("Find the PDF"), true).fetchSemanticsNodes().isNotEmpty())
    }

    protected fun walk(p: String) {
        shot("$p-library")
        val f = File(rule.activity.cacheDir, "The_Long_Walk.txt").apply { writeText((1..3).joinToString("\n\n") { c -> "Chapter $c\n\n" + (1..30).joinToString("\n\n") { "Line $it of the walk. " + "We went on along the river until the light began to fail and the hills turned blue. ".repeat(it % 4 + 1) } }) }
        model.import(listOf(android.net.Uri.fromFile(f))); settle(); shot("$p-imported")
        val b = model.memory.imported.first(); assertEquals("The Long Walk", b.title); model.detail = null; settle(); model.message = null
        rule.onAllNodes(hasText("My books"))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        rule.onNodeWithContentDescription("Pull out The Long Walk", useUnmergedTree = true).performClick(); shot("$p-popped")
        rule.onNodeWithContentDescription("Open The Long Walk", useUnmergedTree = true).performClick(); settle()
        assertEquals(b.id, model.reading?.id); shot("$p-read")
        val before = model.memory.position[b.id]
        rule.onRoot().performTouchInput { down(Offset(width * .95f, height * .9f)); moveTo(Offset(width * .8f, height * .8f)); moveTo(Offset(width * .55f, height * .68f)) }
        shot("$p-fold")
        rule.onRoot().performTouchInput { moveTo(Offset(width * .1f, height * .7f)); up() }; settle()
        assertNotEquals(before, model.memory.position[b.id])
        rule.onRoot().performTouchInput { click(center) }; shot("$p-controls")
        rule.onNodeWithContentDescription("Close the book").performClick(); settle(); assertNull(model.reading)
        model.setNight(true); shot("$p-night"); model.setNight(false)
        model.books.filter { it.id != b.id }.let { l -> listOf(l[3], l[20], l[40], l[60], l[70]) }.forEachIndexed { i, x -> model.open(x, null); settle(); model.closeBook(); settle() }
        assertEquals(6, model.sections[0].books.size); rule.onNodeWithContentDescription("Continue reading, Tap a book to carry on").assertIsDisplayed(); shot("$p-continue"); model.setNight(true)
        for (t in listOf(Tab.Awards, Tab.Add, Tab.Settings)) { model.tab = t; shot("$p-${t.name}") }
        model.setNight(false); shot("$p-reading-day"); model.detail = model.book("frank"); if (model.detail == null) model.detail = model.books[5]; shot("$p-detail"); model.detail = null
        model.openAward = 3; shot("$p-award")
    }

    /** Dresses a sample in every way the editor offers, saves it, and checks that it lasts. */
    protected fun studio(p: String) {
        val b = model.books.first { it.id == "treasure" || it.title == "Treasure Island" }; model.detail = b; settle()
        hit("Edit cover"); shot("$p-studio-picture")
        fun tab(n: String) = hit(n)
        // the test library's own scrolling never ends on part-pixel positions, so press through the accessibility action
        fun press(n: String) { rule.onNodeWithContentDescription(n).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        tab("Texture"); press("Leather"); rule.onNodeWithContentDescription("Texture size").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .1f, height / 2f)) }; settle()
        tab("Colour"); press("Colour 1F4E79"); shot("$p-studio-colour")
        tab("Words"); tab("Show"); press("Kingstone"); rule.onNodeWithContentDescription("Front cover", useUnmergedTree = true).performTouchInput { down(center); repeat(5) { moveBy(Offset(-width * .04f, height * .06f)) }; up() }; shot("$p-studio-title")
        tab("Spine"); press("Belion Radego"); tab("Raised ribs"); press("Rose"); tab("Behind the title"); tab("Arabic"); press("Arabesque"); shot("$p-studio-patterns"); rule.onNodeWithContentDescription("Spine", useUnmergedTree = true).performTouchInput { down(center); repeat(5) { moveBy(Offset(0f, height * .05f)) }; up() }; settle(); shot("$p-studio-spine")
        tab("Its own"); rule.onNodeWithContentDescription("Title on the spine").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("The Sea Cook")) }; settle(); tab("Add Robert Louis Stevenson"); shot("$p-studio-words")
        tab("Details"); tab("French"); press("Damask"); tab("Top and bottom"); tab("Persian"); press("Palmettes"); shot("$p-studio-front")
        tab("Corners"); press("Corner 13"); shot("$p-studio-corners")
        tab("Elements"); press("Add compass"); shot("$p-studio-elements")
        rule.onNodeWithContentDescription("Front cover", useUnmergedTree = true).performTouchInput { down(androidx.compose.ui.geometry.Offset(width * .5f, height * .62f)); moveBy(androidx.compose.ui.geometry.Offset(0f, height * .1f)); up() }; settle()
        rule.onNodeWithText("Save").performClick(); settle(); shot("$p-studio-saved")
        val s = model.memory.covers.getValue(b.id); assertNull(model.editing)
        assertEquals("leather", s.binding); assertEquals("personal/Kingstone.ttf", s.font); assertEquals("personal/Belion Radego.otf", s.sideFont); assertEquals("ribs", s.bands); assertEquals(listOf("The Sea Cook", "Robert Louis Stevenson", "Damask", "Palmettes"), listOf(s.sideTitle, s.sideNote, s.faceArt, s.faceBand)); assertNull(s.title?.takeIf { it == "The Sea Cook" }); assertEquals(listOf("Rose", "Rose", "Arabesque"), listOf(s.sideTop, s.sideLow, s.sideBack)); assertTrue("${s.titleX} ${s.titleY}", s.titleX in .28f..0.36f && s.titleY in .25f..0.45f); assertTrue("${s.sideY}", s.sideY > .8f); assertEquals(12, s.corner); assertEquals("Compass", s.extras.single().kind)
        org.junit.Assert.assertTrue("texture got smaller: ${s.grain}", s.grain < .8f); org.junit.Assert.assertTrue("ornament moved: ${s.extras[0].y}", s.extras[0].y in .68f..0.76f)
        assertEquals(s, app.bookworm.data.CoverStyle.parse(org.json.JSONObject(s.json().toString())))
        model.detail = null; settle(); shot("$p-studio-shelf")
    }

    /** Under a finger the glass must stay pressed, and it must ring after the finger is gone. */
    protected fun soft() {
        settle(); val clock = rule.mainClock; clock.autoAdvance = false; val v = rule.activity.window.decorView
        fun look(node: SemanticsNodeInteraction): Int { val r = node.fetchSemanticsNode().boundsInRoot; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); android.view.PixelCopy.request(rule.activity.window, b, {}, android.os.Handler(android.os.Looper.getMainLooper())); org.robolectric.shadows.ShadowLooper.idleMainLooper(); var h = 0; for (y in r.top.toInt() - 8 until r.bottom.toInt() + 8 step 2) for (x in r.left.toInt() - 8 until r.right.toInt() + 8 step 2) if (x in 0 until b.width && y in 0 until b.height) h = h * 31 + b.getPixel(x, y); return h }
        fun run(ms: Long) { clock.advanceTimeBy(ms); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        for (node in listOf(rule.onNodeWithContentDescription("Dark theme"), rule.onNodeWithText("Awards"), rule.onAllNodes(hasText("Novels"))[0])) {
            run(2000); val rest = look(node); run(400); assertEquals("still when left alone", rest, look(node))
            node.performTouchInput { down(center) }; run(1500); assertNotEquals("stays pressed", rest, look(node)); node.performTouchInput { cancel() }; run(90); val a = look(node); run(60); assertNotEquals("rings after", a, look(node)); run(3000); assertEquals("comes to rest", rest, look(node))
        }
        clock.autoAdvance = true
    }

    /** Hold a word, look it up, highlight it, find both again in the history, and put a backup back. */
    protected fun words(p: String) {
        val f = File(rule.activity.cacheDir, "River.txt").apply { writeText("Chapter 1\n\n" + (1..60).joinToString("\n\n") { "The melancholy captain walked slowly towards the distant harbour, and the mice ran before him under a silver sky." }) }
        model.import(listOf(android.net.Uri.fromFile(f))); settle(); model.detail = null; model.message = null; val b = model.memory.imported.first(); model.open(b); settle(); settle()
        fun hold(x: Float, y: Float, drag: Float = 0f) { rule.onRoot().performTouchInput { down(Offset(width * x, height * y)) }; Thread.sleep(700); rule.mainClock.advanceTimeBy(700); settle(); rule.onRoot().performTouchInput { if (drag > 0) moveBy(Offset(width * drag, 0f)); up() }; settle() }
        hold(if (p == "phone") .4f else .2f, .42f); shot("$p-word"); rule.onNodeWithContentDescription("Dictionary").performClick(); settle(); shot("$p-meaning"); assertEquals(1, model.memory.words.size)
        rule.onNodeWithContentDescription("Close the dictionary").performClick(); settle(); rule.onNodeWithContentDescription("Close the dictionary").assertDoesNotExist()
        hold(if (p == "phone") .3f else .15f, .55f, .15f); rule.onNodeWithContentDescription("Highlight in green").performClick(); shot("$p-highlight"); val h = model.memory.highlights.getValue(b.id).single(); assertTrue(h.text, ' ' in h.text)
        rule.onRoot().performTouchInput { click(Offset(width * (if (p == "phone") .34f else .17f), height * .55f)) }; settle(); rule.onNodeWithContentDescription("Green highlight, chosen").assertExists(); rule.onNodeWithContentDescription("Highlight in pink").performClick(); settle(); assertEquals(3, model.memory.highlights.getValue(b.id).single().color)
        model.settings { it.copy(darkPages = true) }; settle(); hold(if (p == "phone") .4f else .2f, .42f); rule.onNodeWithContentDescription("Dictionary").performClick(); shot("$p-meaning-dark"); model.settings { it.copy(darkPages = false) }; settle()
        model.readFor(b, 600); model.closeBook(); settle(); model.place = Place.History; shot("$p-history"); assertTrue(model.memory.visits.single().seconds >= 600)
        rule.onAllNodes(hasText("Highlights"))[0].performClick(); shot("$p-history-highlights"); rule.onAllNodes(hasText("Words"))[0].performClick(); settle(); rule.onNodeWithContentDescription("Look up ${model.memory.words[0]}").performClick(); shot("$p-history-word")
        rule.onNodeWithContentDescription("Close the dictionary").performClick(); settle(); model.place = null; model.tab = Tab.Settings; shot("$p-settings")
        model.saveNow(); settle(); Thread.sleep(300); settle(); val before = model.memory; assertEquals(1, model.backups.size); model.forget(); settle(); model.restore(model.backups[0]); settle(); Thread.sleep(300); settle(); assertEquals(before.highlights, model.memory.highlights); assertEquals(before.position, model.memory.position); assertEquals(before.imported.filter { File(it.filePath ?: "").exists() }, model.memory.imported); assertTrue(b in model.memory.imported); model.place = null; shot("$p-message")
    }

    /** A book that opens from the right: on the shelf, on its page, in the reader and in the editor. */
    protected fun right(p: String) {
        val b = model.books.first { it.id == "ghalib" }; shelf(b.genre); shot("$p-right-shelf")
        val pull = rule.onNodeWithContentDescription("Pull out ${b.title}", useUnmergedTree = true); val was = pull.fetchSemanticsNode().boundsInRoot; rule.mainClock.autoAdvance = false; pull.performClick(); rule.mainClock.advanceTimeBy(560); shot("$p-right-half"); rule.mainClock.autoAdvance = true; shot("$p-right-popped")
        assertTrue(rule.onNodeWithContentDescription("Open ${b.title}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.width > was.width * 2)
        model.detail = b; shot("$p-right-page"); assertTrue(b.rtl); hit("Options"); rule.onNodeWithContentDescription("Opens from the right").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); assertFalse(model.book(b.id)!!.rtl); model.openFrom(b, true); settle()
        hit("Edit cover"); for (n in listOf("Words", "Spine", "Details")) hit(n); rule.onNodeWithText("Corners").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); rule.onNodeWithContentDescription("Corner 13").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); shot("$p-right-studio"); model.editing = null; model.detail = null; settle()
        val text = (1..60).joinToString("\n\n") { "وہ لڑکا دریا کے کنارے چلتا رہا یہاں تک کہ سورج پہاڑوں کے پیچھے ڈوب گیا اور پھر گھر لوٹ آیا۔ شام کی ہوا میں پھولوں کی خوشبو تھی۔" }
        val f = File(rule.activity.cacheDir, "دریا کے کنارے.txt").apply { writeText(text) }; model.import(listOf(android.net.Uri.fromFile(f))); settle(); model.detail = null; model.message = null; val m = model.memory.imported.first(); assertTrue(m.rtl); model.open(m); settle(); settle(); shot("$p-right-read"); val at = { model.memory.position[m.id] ?: 0 }; val start = at()
        // the left edge goes on, the right edge goes back
        rule.onRoot().performTouchInput { down(Offset(width * .05f, height * .9f)); moveTo(Offset(width * .2f, height * .8f)); moveTo(Offset(width * .45f, height * .68f)) }; shot("$p-right-fold"); rule.onRoot().performTouchInput { moveTo(Offset(width * .9f, height * .7f)); up() }; settle(); val second = at(); assertTrue("$start $second", second > start)
        rule.onRoot().performTouchInput { click(Offset(width * .08f, height * .5f)) }; settle(); settle(); val third = at(); assertTrue(third > second); rule.onRoot().performTouchInput { click(Offset(width * .92f, height * .5f)) }; settle(); settle(); assertEquals(second, at())
        rule.onRoot().performTouchInput { down(Offset(width * .8f, height * .4f)) }; Thread.sleep(700); rule.mainClock.advanceTimeBy(700); settle(); rule.onRoot().performTouchInput { up() }; shot("$p-right-word"); rule.onNodeWithContentDescription("Highlight in green").performClick(); shot("$p-right-marked"); assertEquals(1, model.memory.highlights.getValue(m.id).size)
        model.settings { it.copy(hand = 3) }; settle(); settle(); rule.onRoot().performTouchInput { click(center) }; shot("$p-right-controls"); rule.onNodeWithContentDescription("Close the book").performClick(); settle(); assertNull(model.reading)
    }

    private val upright = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)
    private fun called(t: String) = hasText(t) or hasContentDescription(t)
    /** What is called [t], or the topmost of several; pressed. */
    private fun hit(t: String) { rule.onAllNodes(called(t) and hasClickAction()).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
    /** The library with the books of one section on its shelves. */
    private fun shelf(k: String) { model.tab = Tab.Library; model.choice = k; model.full = true; settle(); rule.onAllNodes(hasScrollToNodeAction() and upright)[0].performScrollToNode(hasText("All books")); settle() }
    /** A page of the settings, where [t] stands. */
    private fun spot(page: Int, t: String) { model.tab = Tab.Settings; model.settingsTab = page; settle(); rule.onAllNodes(hasScrollToNodeAction() and upright)[if (rule.activity.resources.configuration.screenWidthDp > 800) 1 else 0].performScrollToNode(called(t)); settle() }
    private fun act(n: SemanticsNodeInteraction) { n.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
    private fun box(n: String, i: Int = 0) = rule.onAllNodesWithContentDescription(n, useUnmergedTree = true)[i].fetchSemanticsNode().boundsInRoot
    /** Books can be pulled out, held and moved, and what stands between them can be lit, swapped and slid along. */
    protected fun shelves(p: String) {
        shelf("Mine"); val shelf = model.sections.first { it.key == "Mine" }; val (a, b, c) = shelf.books.take(3); fun name(x: Book) = "Pull out ${x.title}"
        // ---- a book comes out without pushing its neighbours ----
        val left = box(name(a)); val right = box(name(c)); val mine = box(name(b)); rule.mainClock.autoAdvance = false; rule.onNodeWithContentDescription(name(b), useUnmergedTree = true).performClick(); rule.mainClock.advanceTimeBy(330); shot("$p-out"); rule.mainClock.advanceTimeBy(180); shot("$p-turning"); rule.mainClock.autoAdvance = true; shot("$p-turned")
        assertEquals(left, box(name(a))); assertEquals(right, box(name(c))); val open = box("Open ${b.title}"); assertTrue("$open $mine", open.width > mine.width * 1.8f); assertTrue("$open", open.left >= 0 && open.right <= rule.activity.window.decorView.width)
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(); assertEquals(mine, box(name(b)))
        // ---- a push moves the page, and it stays where it is left ----
        val kept = model.books; shelf("All"); val third = box(name(c)); rule.onRoot().performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, -14f)); advanceEventTime(30) }; advanceEventTime(300); up() }; settle(); val stays = box(name(c)); assertTrue("$third $stays", stays.top < third.top - 20); assertEquals(third.left, stays.left, .5f); Thread.sleep(300); settle(); assertEquals(stays, box(name(c)))
        model.fill(kept.filter { x -> x.genre != "Mine" || shelf.books.take(6).any { it.id == x.id } }); shelf("Mine")
        // ---- ornaments ----
        model.arrange("Mine", listOf(Thing(0, "tulips", 1), Thing(1, "lamp", 3), Thing(2, "vase", 4))); settle(); shot("$p-things"); val lamp = rule.onAllNodesWithContentDescription("Mushroom lamp")[0]; fun thing(i: Int) = model.things("Mine").first { it.id == i }
        lamp.performClick(); settle(); assertTrue(thing(1).lit); shot("$p-lit"); model.setNight(true); settle(); shot("$p-lit-night"); model.settings { it.copy(dim = true, accent = 1) }; shot("$p-lit-black"); model.settings { it.copy(dim = false, accent = 0) }; model.setNight(false); lamp.performClick(); settle(); assertFalse(thing(1).lit); assertNull(model.held)
        fun drag(i: String, by: Float) { val n = rule.onAllNodesWithContentDescription(i)[0]; n.performTouchInput { down(center) }; Thread.sleep(20); rule.mainClock.advanceTimeBy(560); org.robolectric.shadows.ShadowLooper.idleMainLooper(); repeat(10) { rule.onRoot().performTouchInput { moveBy(Offset(by / 10, 0f)) }; rule.mainClock.advanceTimeBy(32) }; if (by > 0) shot("$p-sliding"); rule.onRoot().performTouchInput { up() }; settle() }
        val step = box("Mushroom lamp"); drag("Tulips", step.right - box("Tulips").left); assertTrue("${thing(0)}", thing(0).at > 1); assertNull(model.held); val then = thing(0).at; drag("Tulips", box(name(b)).left - box("Tulips").center.x); assertTrue("${thing(0)}", thing(0).at < then)
        rule.onAllNodesWithContentDescription("Mushroom lamp")[0].performTouchInput { longClick(center, 1200) }; settle(); assertEquals(Held.Piece("Mine", 1), model.held); shot("$p-ornaments"); act(rule.onNodeWithText("Plants")); shot("$p-plants"); act(rule.onAllNodesWithContentDescription("Cactus").onLast()); assertEquals("cactus", thing(1).kind); assertNull(model.held); shot("$p-swapped")
        model.held = Held.Piece("Mine", 1); settle(); act(rule.onNodeWithContentDescription("Add another")); act(rule.onNodeWithText("Clocks")); act(rule.onAllNodesWithContentDescription("Alarm clock").onLast()); assertEquals(4, model.things("Mine").size); shot("$p-clock"); model.held = Held.Piece("Mine", 2); settle(); act(rule.onNodeWithContentDescription("Remove")); assertEquals(3, model.things("Mine").size)
        // ---- a held book ----
        model.arrange("Mine", emptyList()); settle(); rule.onNodeWithContentDescription(name(b), useUnmergedTree = true).performTouchInput { longClick() }; settle(); assertEquals(Held.Volume(b.id), model.held); model.message = null; shot("$p-held"); hit("Section"); hit("Poetry"); assertEquals("Poetry", model.memory.homes[b.id]); assertTrue(model.sections.first { it.key == "Poetry" }.books.any { it.id == b.id })
        model.held = Held.Volume(c.id); settle(); hit("Section"); hit("New section"); rule.onNodeWithContentDescription("Name of the new section").performTextInput("Night reading"); settle(); shot("$p-naming"); act(rule.onNodeWithText("Move it there")); assertTrue(model.sections.any { it.name == "Night reading" && it.books.single().id == c.id })
        model.held = Held.Volume(a.id); settle(); val file = a.filePath?.let { File(it) }; hit("Delete"); assertNull(model.held); assertTrue(model.books.none { it.id == a.id }); rule.mainClock.autoAdvance = false; shot("$p-delete"); rule.runOnUiThread { model.undo!!() }; rule.mainClock.autoAdvance = true; settle(); assertTrue("it is back", model.books.any { it.id == a.id })
        rule.runOnUiThread { model.discard(a) }; org.robolectric.shadows.ShadowLooper.idleMainLooper(6, java.util.concurrent.TimeUnit.SECONDS); settle(); Thread.sleep(200); settle(); assertNull(model.book(a.id)); if (file != null) assertFalse(file.exists())
        model.held = Held.Volume(b.id); settle(); hit("Edit cover"); assertEquals(b.id, model.editing?.id); model.editing = null
        // ---- another picture on the front ----
        val pic = File(rule.activity.cacheDir, "me.png"); pic.outputStream().use { o -> Bitmap.createBitmap(700, 500, Bitmap.Config.ARGB_8888).apply { android.graphics.Canvas(this).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 700f, 500f, 0xFFFF5A3C.toInt(), 0xFF3C5AFF.toInt(), android.graphics.Shader.TileMode.CLAMP) }) }.compress(Bitmap.CompressFormat.PNG, 100, o) }
        model.coverPhoto(b, android.net.Uri.fromFile(pic)); settle(); assertTrue(File(model.memory.covers.getValue(b.id).photo!!).exists()); model.dress(b, model.memory.covers.getValue(b.id).copy(binding = "hide")); model.editing = model.book(b.id); settle(); act(rule.onNodeWithText("Texture")); shot("$p-photo-cover"); model.editing = null
        // ---- walls ----
        model.tab = Tab.Library; model.message = null
        // whatever colour the buttons have, the wall is the same pale grey by day and black at night
        fun wall(name: String): Int { shot(name); val v = rule.activity.window.decorView; val pic = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); android.view.PixelCopy.request(rule.activity.window, pic, {}, android.os.Handler(android.os.Looper.getMainLooper())); org.robolectric.shadows.ShadowLooper.idleMainLooper(); return pic.getPixel(3, 3) }
        for (i in app.bookworm.ui.ACCENTS.indices step 3) { model.setNight(false); model.settings { it.copy(accent = i) }; assertEquals(0xFFE8E9EC.toInt(), wall("$p-day-$i")) }; for (i in app.bookworm.ui.ACCENTS.indices step 3) { model.setNight(true); model.settings { it.copy(accent = i) }; assertEquals(0xFF0C0A0E.toInt(), wall("$p-night-$i")) }
        model.setNight(false); model.settings { it.copy(accent = 0) }
    }

    /** Shelves fill the screen, nothing goes up or down, books come before ornaments, and too many books for a shelf lie in piles. */
    protected fun rows(p: String, rows: Int) {
        val all = testBooks(model.getApplication<android.app.Application>()); fun seen() = rule.onAllNodes(hasContentDescription("Pull out ", true), true).fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first() to it.boundsInRoot }.filter { it.second.width > 0 && it.second.height > 0 }
        fun feet() = seen().map { it.second.bottom }.distinct()
        fun near(n: String) { if (rule.onAllNodes(hasText(n)).fetchSemanticsNodes().isEmpty()) { rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText(n)); settle() } }
        model.forget(); model.settings { it.copy(spines = true) }; model.fill(emptyList()); shot("$p-rows-none"); rule.onAllNodes(hasText("Your books will stand here", true))[0].assertIsDisplayed(); assertTrue(rule.onAllNodes(hasText("Add your books") or hasContentDescription("Add your books")).fetchSemanticsNodes().isEmpty())
        model.fill(all.take(3).map { it.copy(genre = "Mine") }); settle(); shot("$p-rows-few"); assertEquals(3, seen().size)
        // few enough books for one shelf either way: it still changes at once, there and back
        rule.onNodeWithContentDescription("Show covers").performClick(); settle(); shot("$p-rows-few-covers"); assertEquals("covers at once", 0, seen().size)
        rule.onNodeWithContentDescription("Show spines").performClick(); settle(); shot("$p-rows-few-spines"); assertEquals("spines at once", 3, seen().size)
        model.fill(all); shelf("All"); shot("$p-rows-many"); model.setNight(true); shot("$p-rows-many-night"); model.setNight(false)
        // the page goes up and down, all shelves together, and nothing slides sideways
        val was = seen().toMap(); rule.onRoot().performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, -12f)); advanceEventTime(30) }; advanceEventTime(300); up() }; settle(); val now = seen().toMap(); for ((k, b) in was) now[k]?.let { assertEquals(k, b.left, it.left, .5f) }
        // one section alone, and all of them again
        shelf("Languages".takeIf { k -> all.any { it.genre == k } } ?: all.first { it.rtl }.genre); shot("$p-rows-next"); assertTrue(seen().isNotEmpty())
        // every book on one shelf: some of them lie down, and no ornament is left standing there
        all.forEach { model.moveTo(it, "Mine") }; model.message = null; shelf("Mine"); shot("$p-rows-full"); val flat = seen().filter { it.second.width > it.second.height * 1.5f }; assertTrue("${flat.size}", flat.size >= 4)
        // one from the middle of a pile comes out, stands up, turns, opens, and goes back
        val pick = flat.sortedByDescending { it.second.bottom }.filter { it.second.left > 0 && it.second.right < rule.activity.window.decorView.width && it.second.bottom < rule.activity.window.decorView.height * .85f }.let { l -> l.groupBy { f -> (f.second.center.x / 60).toInt() }.values.maxBy { it.size }[2] }; val title = pick.first.removePrefix("Pull out ")
        rule.mainClock.autoAdvance = false; rule.onAllNodesWithContentDescription(pick.first, useUnmergedTree = true)[0].performClick(); rule.mainClock.advanceTimeBy(230); shot("$p-pile-1"); rule.mainClock.advanceTimeBy(130); shot("$p-pile-2"); rule.mainClock.advanceTimeBy(130); shot("$p-pile-3"); rule.mainClock.autoAdvance = true; shot("$p-pile-4")
        val open = rule.onAllNodesWithContentDescription("Open $title", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot; assertTrue("$open", open.height > open.width && open.left >= 0 && open.right <= rule.activity.window.decorView.width)
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(); assertEquals(pick.second, seen().first { it.first == pick.first }.second)
    }

    /** A new app says hello, once, and has no books in it. */
    protected fun hello(p: String) {
        model.forget(); model.fill(emptyList()); model.settings { it.copy(met = false) }; shot("$p-hello-1"); act(rule.onAllNodesWithContentDescription("Mushroom lamp")[0]); shot("$p-hello-lit"); act(rule.onNodeWithText("Start")); shot("$p-hello-2"); act(rule.onNodeWithText("Next")); shot("$p-hello-3"); act(rule.onNodeWithText("I'll do it later"))
        assertTrue(model.memory.settings.met); Thread.sleep(700); settle(); rule.onNodeWithText("Start").assertDoesNotExist(); assertTrue(model.books.isEmpty()); rule.onNodeWithText("Your books will stand here", true).assertExists(); shot("$p-empty"); model.setNight(true); model.tab = Tab.Add; shot("$p-empty-add")
        // the question whether the app may send notes comes once
        app.bookworm.data.Learn.elsewhere = "http://127.0.0.1:9"; try { model.settings { it.copy(met = false) }; settle(); model.settings { it.copy(met = true) } } finally { app.bookworm.data.Learn.elsewhere = null }
    }

    /** The room in its other colours. */
    protected fun colours(p: String) {
        for (i in 1..6) { model.settings { it.copy(accent = i) }; shot("$p-day-$i") }
        model.setNight(true); for (i in 1..6) { model.settings { it.copy(accent = i) }; shot("$p-dark-$i") }
        model.settings { it.copy(dim = true, accent = 1) }; shot("$p-black"); model.detail = model.books.first { it.title == "Treasure Island" }; shot("$p-black-detail"); model.detail = null; model.tab = Tab.Settings; shot("$p-black-settings"); model.setNight(false); model.settings { it.copy(accent = 6) }; shot("$p-lilac-settings"); model.tab = Tab.Library
        // the light under the shelves
        model.settings { it.copy(dim = false, accent = 0) }; model.setNight(true); model.tab = Tab.Library; for ((n, c) in listOf("purple" to 0xFFA468FF, "blue" to 0xFF4C7DFF, "red" to 0xFFFF4A3D, "green" to 0xFF57E07A)) { model.settings { it.copy(strip = c.toInt()) }; shot("$p-strip-$n") }; model.settings { it.copy(strip = 0xFFFF8A2B.toInt(), power = .3f) }; shot("$p-strip-low"); model.settings { it.copy(power = 1.6f) }; shot("$p-strip-high"); model.settings { it.copy(power = 0f) }; shot("$p-strip-off")
        model.settings { it.copy(strip = null, power = 1f) }; spot(0, "Shelf light at night"); fun act(n: String) { rule.onAllNodesWithContentDescription(n).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        rule.onAllNodes(hasContentDescription("Shelf light at night: ", true)).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(); act("Purple light"); assertEquals(0xFFA468FF.toInt(), model.memory.settings.strip); shot("$p-strip-set"); act("A colour of your own"); rule.onNodeWithContentDescription("Shade").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(120f) }; settle(); shot("$p-strip-own"); assertNotEquals(0xFFA468FF.toInt(), model.memory.settings.strip); act("White light"); assertEquals(0xFFFFF4E4.toInt(), model.memory.settings.strip); act("As the buttons"); assertNull(model.memory.settings.strip); model.setNight(false); model.tab = Tab.Library
        model.settings { it.copy(accent = 0) }; shot("$p-day-0")
    }

    /** The light under the shelves in its moods, the many colours for buttons, and glass that shines no more than it should in the dark. */
    protected fun lights(p: String) {
        model.setNight(true); settle(); shot("$p-white"); fun act(n: String) { rule.onAllNodesWithContentDescription(n).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() }
        model.settings { it.copy(strip = 0xFFFF6FB5.toInt(), power = .23f, accent = 4) }; shot("$p-low"); model.settings { it.copy(power = 1f) }; shot("$p-pink")
        model.tab = Tab.Settings; model.settingsTab = 0; settle(); shot("$p-set"); act("A colour of your own"); assertEquals(-1, model.memory.settings.accent); shot("$p-own"); act("Teal"); assertEquals(4, model.memory.settings.accent)
        spot(0, "Shelf light at night"); rule.onAllNodes(hasContentDescription("Shelf light at night: ", true)).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        for (m in listOf("Sunset", "Neon", "Northern lights", "Candlelight")) { act(m); shot("$p-mood-$m"); model.tab = Tab.Library; settle(); shot("$p-wall-$m"); spot(0, "Shelf light at night"); if (rule.onAllNodesWithContentDescription("Neon").fetchSemanticsNodes().isEmpty()) { rule.onAllNodes(hasContentDescription("Shelf light at night: ", true)).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle() } }
        assertEquals(1, model.memory.settings.blend); act("Green as second colour"); assertEquals(0xFF57E07A.toInt(), model.memory.settings.second); act("Plain white"); assertEquals(0, model.memory.settings.blend); assertEquals(0xFFFFF4E4.toInt(), model.memory.settings.strip)
        // all of it is still there after a restart
        val s = model.memory.settings.copy(dayOwn = 0xFF123456.toInt(), day = -1, edges = .4f, second = 0xFF7A35D8.toInt(), blend = 2, accent = -1, plain = true, plants = 1, sun = true, spines = true, sortBy = 3, hideDone = true, goal = 30, today = false, quiet = true, menus = 2, contrast = true, calm = true, hidden = true, gather = false, unwon = false, tell = false, keys = true, sunset = true, type = 2, single = true, ruler = true); assertEquals(s, app.bookworm.data.Store.parse(app.bookworm.data.Store.json(app.bookworm.data.Memory(settings = s))).settings)
    }

    /** Pictures of one's own, cut into figurines: with OWN=file that picture, else a drawn one. */
    protected fun figures(p: String) {
        val b = Bitmap.createBitmap(900, 500, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val q = android.graphics.Paint(1); c.drawColor(0xFFFDFDFB.toInt()); q.color = 0xFF2A6FD0.toInt(); c.drawRoundRect(100f, 60f, 300f, 460f, 60f, 60f, q); q.color = -1; c.drawCircle(200f, 160f, 40f, q); q.color = 0xFFC03A2A.toInt(); c.drawOval(500f, 100f, 800f, 420f, q)
        val cut = app.bookworm.ui.Own.cut(b); assertEquals(2, cut.size); assertTrue("${cut[0].width}x${cut[0].height}", cut[0].width in 198..204 && cut[0].height in 398..404); assertEquals(0, android.graphics.Color.alpha(cut[0].getPixel(0, 0))); assertEquals(-1, cut[0].getPixel(100, 100)); assertTrue(cut[1].width in 298..304)
        val busy = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888); for (y in 0 until 200) for (x in 0 until 200) busy.setPixel(x, y, 0xFF000000.toInt() or ((x * 7919 + y * 104729) and 0xFFFFFF)); assertTrue(app.bookworm.ui.Own.cut(busy).single().width > 200)
        val f = System.getenv("OWN")?.let { File(it) } ?: File(rule.activity.cacheDir, "own.png").also { o -> o.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // what shows through a handle goes, and the white of an eye stays
        c.drawColor(-1); q.color = 0xFF2A6FD0.toInt(); c.drawRoundRect(100f, 60f, 500f, 460f, 60f, 60f, q); q.style = android.graphics.Paint.Style.STROKE; q.strokeWidth = 16f; c.drawCircle(550f, 260f, 60f, q); q.style = android.graphics.Paint.Style.FILL; q.color = -1; c.drawCircle(200f, 200f, 34f, q); q.color = 0xFF000000.toInt(); c.drawCircle(200f, 200f, 12f, q)
        val cup = app.bookworm.ui.Own.cut(b).single(); assertEquals(0, android.graphics.Color.alpha(cup.getPixel(460, 200))); assertEquals(-1, cup.getPixel(100 + 22, 140))
        model.held = Held.Space("Mine", 1); settle(); rule.onNodeWithText("Figurines").performClick(); settle(); shot("$p-fig-none"); model.held = null; settle()
        val t0 = System.nanoTime(); val keys = kotlinx.coroutines.runBlocking { model.addOwn(android.net.Uri.fromFile(f)) }; println("AWARD $p figurines ${keys.size} in ${(System.nanoTime() - t0) / 1000000} ms"); if (System.getenv("OWN") != null && p == "tablet") keys.forEachIndexed { i, k -> File(app.bookworm.ui.THINGS.getValue(k).file!!).copyTo(File(System.getProperty("shots")!!, "one-%02d.png".format(i)), true) }; assertTrue(keys.size > 1); assertTrue(keys.all { it in app.bookworm.ui.THINGS })
        model.sections.map { it.key }.filter { it != "Continue" }.zip(keys.chunked(if (p == "phone") 2 else 5)).forEach { (k, l) -> model.arrange(k, l.mapIndexed { i, n -> Thing(i, n, if (i % 2 == 0) i / 2 else Thing.LAST) }) }
        model.setNight(false); settle(); shot("$p-fig-day"); model.setNight(true); settle(); shot("$p-fig-night"); model.held = Held.Space("Mine", 1); settle(); rule.onNodeWithText("Figurines").performClick(); settle(); shot("$p-fig-pick"); model.held = null
        // a backup brings them back
        val zip = File(rule.activity.cacheDir, "all.zip"); fun wait(ok: () -> Boolean) { for (i in 0 until 100) { settle(); if (ok()) return; Thread.sleep(50) }; fail("took too long: ${model.message}") }
        model.message = null; model.backUpTo(android.net.Uri.fromFile(zip)); wait { model.message == "Backup saved." }; model.message = null; val last = keys.last(); model.dropOwn(last); wait { last !in app.bookworm.ui.THINGS }
        model.restore(android.net.Uri.fromFile(zip)); wait { model.message == "Everything is back." }; assertTrue(last in app.bookworm.ui.THINGS); assertTrue(p == "phone" || model.memory.things.values.flatten().any { it.kind == last })
        val key = keys[0]; model.dropOwn(key); settle(); Thread.sleep(400); settle(); assertFalse(key in app.bookworm.ui.THINGS); assertFalse(model.memory.things.values.flatten().any { it.kind == key })
    }

    /** Films the glass in motion, frame by frame on the app's own clock. Only when asked: FILM=1. */
    protected fun film(p: String) {
        val dir = System.getProperty("shots") ?: return; if (System.getenv("FILM") == null) return
        settle(); val clock = rule.mainClock; clock.autoAdvance = false; var n = 0; val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); File(dir, "film-$p").mkdirs()
        fun roll(frames: Int, each: (Int) -> Unit = {}) = repeat(frames) { i -> each(i); clock.advanceTimeBy(32); org.robolectric.shadows.ShadowLooper.idleMainLooper()
            android.view.PixelCopy.request(rule.activity.window, b, {}, android.os.Handler(android.os.Looper.getMainLooper())); org.robolectric.shadows.ShadowLooper.idleMainLooper(); File(dir, "film-$p/%04d.jpg".format(n++)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        roll(6); val sw = rule.onNodeWithContentDescription("Dark theme"); sw.performTouchInput { down(center) }; roll(5); sw.performTouchInput { up() }; roll(38)
        val bar = { x: Float, y: Float -> androidx.compose.ui.geometry.Offset(x, y) }; val w = v.width.toFloat(); val h = v.height.toFloat(); val y = if (p == "phone") h - 52 * rule.density.density else 40 * rule.density.density; val pill = minOf(w - 24 * rule.density.density, (if (p == "phone") 400 else 560) * rule.density.density); val x0 = (w - pill) / 2
        fun tab(i: Float) = bar(x0 + pill * (i + .5f) / 4, y)
        rule.onRoot().performTouchInput { down(tab(0f)) }; roll(4); roll(16) { i -> rule.onRoot().performTouchInput { moveTo(tab(3f * i / 15)) } }; roll(10) { i -> rule.onRoot().performTouchInput { moveTo(tab(3f - 2f * i / 9)) } }; rule.onRoot().performTouchInput { up() }; roll(34)
        rule.onRoot().performTouchInput { down(tab(0f)); up() }; roll(34)
        // a lamp, a book, one shelf along, and all of them up
        model.arrange("Mine", listOf(Thing(0, "tulips", 1), Thing(1, "lamp", 4))); roll(14); rule.onAllNodesWithContentDescription("Mushroom lamp")[0].performClick(); roll(26)
        val one = model.sections.first { it.key == "Mine" }.books[2]; rule.onNodeWithContentDescription("Pull out ${one.title}", useUnmergedTree = true).performClick(); roll(2); repeat(8) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; roll(44); rule.activity.onBackPressedDispatcher.onBackPressed(); roll(28)
        val hand = Offset(w * .7f, h * .32f); rule.onRoot().performTouchInput { down(hand) }; roll(12) { i -> rule.onRoot().performTouchInput { moveTo(hand - Offset(w * .045f * (i + 1), 0f)) } }; rule.onRoot().performTouchInput { up() }; roll(26)
        val low = Offset(w * .5f, h * .7f); rule.onRoot().performTouchInput { down(low) }; roll(10) { i -> rule.onRoot().performTouchInput { moveTo(low - Offset(0f, h * .04f * (i + 1))) } }; rule.onRoot().performTouchInput { up() }; roll(40)
        model.detail = model.books.first { it.title == "Treasure Island" }; roll(36)
        rule.onNodeWithText("Edit cover").performTouchInput { down(center) }; roll(5); rule.onNodeWithText("Edit cover").performTouchInput { up() }; roll(40)
        model.editing = null; model.detail = null; roll(8); model.openAward = 223; roll(40); model.openAward = null; roll(6)
        // a book that opens from the right, then a held word
        val g = model.books.first { it.id == "ghalib" }
        fun warm() { repeat(8) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper() } }
        model.open(g, null); roll(2); warm(); roll(4); warm(); roll(50)
        model.closeBook(); val f = File(rule.activity.cacheDir, "River.txt").apply { writeText((1..40).joinToString("\n\n") { "The melancholy captain walked slowly towards the distant harbour, and the mice ran before him under a silver sky." }) }; model.import(listOf(android.net.Uri.fromFile(f))); clock.autoAdvance = true; settle(); model.detail = null; model.message = null; model.open(model.memory.imported.first()); settle(); settle(); clock.autoAdvance = false
        rule.onRoot().performTouchInput { down(Offset(width * .4f, height * .55f)) }; roll(4); Thread.sleep(600); clock.advanceTimeBy(600); roll(4); rule.onRoot().performTouchInput { up() }; roll(24); rule.onNodeWithContentDescription("Dictionary").performClick(); roll(44); rule.onNodeWithContentDescription("Close the dictionary").performClick(); roll(12)
        rule.onRoot().performTouchInput { down(Offset(width * .95f, height * .9f)) }; roll(16) { i -> rule.onRoot().performTouchInput { moveTo(Offset(width * (.95f - .055f * i), height * (.9f - .012f * i))) } }; rule.onRoot().performTouchInput { up() }; roll(24)
        model.closeBook(); model.message = null; roll(8); model.setNight(true); roll(16); for (i in 1..3) { model.settings { it.copy(accent = i) }; roll(14) }; model.settings { it.copy(dim = true, accent = 1) }; roll(24); clock.autoAdvance = true
    }

    // ---- the advert: real screens, filmed on the app's own clock. Only when asked: ADVERT=folder with the voices and the comic ----
    protected fun advert(p: String, clip: String) {
        val home = File(System.getenv("ADVERT") ?: return); val dir = File(home, "clips/$p-$clip").apply { deleteRecursively(); mkdirs() }; val clock = rule.mainClock; var n = 0; val v = rule.activity.window.decorView; val pic = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val w = v.width.toFloat(); val h = v.height.toFloat()
        fun idle() = org.robolectric.shadows.ShadowLooper.idleMainLooper()
        fun warm(k: Int = 8) = repeat(k) { Thread.sleep(50); idle() }
        val log = StringBuilder(); fun mark(s: String) { log.append("$n $s\n"); File(dir, "marks.txt").writeText(log.toString()) }
        fun roll(frames: Int, each: (Int) -> Unit = {}) = repeat(frames) { i -> each(i); clock.advanceTimeBy(32); idle(); android.view.PixelCopy.request(rule.activity.window, pic, {}, android.os.Handler(android.os.Looper.getMainLooper())); idle(); File(dir, "%04d.jpg".format(n++)).outputStream().use { pic.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        fun root() = rule.onRoot()
        fun ease(i: Int, k: Int) = (i + 1f).div(k).let { it * it * (3 - 2 * it) }
        fun drag(a: Offset, b: Offset, k: Int, after: Int = 0) { root().performTouchInput { down(a) }; roll(k) { i -> root().performTouchInput { moveTo(a + (b - a) * ease(i, k)) } }; root().performTouchInput { up() }; roll(after) }
        fun press(m: SemanticsMatcher) = rule.onAllNodes(m).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        val m = model; m.settings { it.copy(accent = 5) }; val full = File(home, "text").listFiles()!!.associateBy { it.nameWithoutExtension }
        m.fill(m.books.filter { it.title != "The Long Walk" }.map { b -> b.copy(genre = when (b.genre) { "Mystery" -> "Novels"; "Fantasy" -> "Adventure"; else -> b.genre }, filePath = full[b.id]?.let { f -> File(rule.activity.filesDir, "${b.id}-all.txt").also { f.copyTo(it, true) }.path } ?: b.filePath) })
        for ((id, at) in listOf("wuther" to 40_000, "expect" to 260_000, "dracula" to 120_000, "hound" to 210_000)) m.books.firstOrNull { it.id == id }?.let { b -> m.open(b, null); settle(); m.openAt(b, at); settle(); m.closeBook(); settle() }
        m.detail = null; m.message = null; settle(); settle(); clock.autoAdvance = false; roll(2)
        when (clip) {
            "library" -> { roll(24); drag(Offset(w * .8f, h * .5f), Offset(w * .25f, h * .5f), 14, 34); drag(Offset(w * .25f, h * .5f), Offset(w * .85f, h * .5f), 14, 34); mark("night"); rule.onNodeWithContentDescription("Dark theme").let { s -> s.performTouchInput { down(center) }; roll(4); s.performTouchInput { up() } }; roll(46)
                for (c in listOf(0xFFA468FF, 0xFF4C7DFF, 0xFFFF4A3D, 0xFF57E07A)) { mark("light"); m.settings { it.copy(strip = c.toInt(), power = 1.4f) }; roll(16) }; m.settings { it.copy(strip = null, power = 1f) }; roll(12) }
            "book" -> { val b = m.books.first { it.id == "treasure" }; m.goOnShelf(b); roll(20); mark("pull"); press(hasContentDescription("Pull out ${b.title}")); roll(2); warm(); roll(40); mark("open"); m.open(b, null); roll(2); warm(); roll(2); warm(); roll(56) }
            "turn" -> { val b = m.books.first { it.id == "treasure" }; m.open(b, null); clock.autoAdvance = true; settle(); m.openAt(b, 0); settle(); settle(); clock.autoAdvance = false; roll(8)
                for (k in 0..1) { mark("page"); drag(Offset(w * .96f, h * (.92f - .5f * k)), Offset(w * .06f, h * (.60f - .1f * k)), 34, 22) } }
            "word" -> { val b = m.books.first { it.id == "treasure" }; m.open(b, null); clock.autoAdvance = true; settle(); settle(); clock.autoAdvance = false; roll(6); root().performTouchInput { down(Offset(w * .42f, h * .42f)) }; roll(4); Thread.sleep(600); clock.advanceTimeBy(600); roll(4); root().performTouchInput { up() }; roll(22); mark("dictionary"); rule.onAllNodesWithContentDescription("Dictionary").onFirst().performClick(); roll(46) }
            "right" -> { val b = m.books.first { it.id == "ghalib" }; m.open(b, null); clock.autoAdvance = true; settle(); settle(); clock.autoAdvance = false; roll(12); mark("page"); drag(Offset(w * .05f, h * .9f), Offset(w * .92f, h * .62f), 34, 26) }
            "awards" -> { AppModel::class.java.declaredMethods.first { it.name == "change" }.also { it.isAccessible = true }.invoke(m, { x: app.bookworm.data.Memory -> x.copy(earned = (0 until 1000).filter { it % 50 < 34 }.associateWith { java.time.LocalDate.now().toEpochDay() }) }); m.tab = Tab.Awards; roll(26); drag(Offset(w * .5f, h * .8f), Offset(w * .5f, h * .3f), 14, 26); mark("award"); m.openAward = 223; roll(44) }
            "cover" -> { val b = m.books.first { it.id == "treasure" }; m.editing = b; roll(2); warm(); roll(18); fun tab(x: String) { press(hasText(x) and hasClickAction() or (hasAnyDescendant(hasText(x)) and hasClickAction())); roll(9) }; fun pick(x: String, k: Int = 14) { press(hasContentDescription(x)); roll(2); warm(4); mark("dress"); roll(k) }
                tab("Texture"); pick("Leather"); pick("Gold leaf"); pick("Rich leather"); tab("Colour"); pick("Colour 1F4E79"); tab("Patterns"); tab("French"); pick("Damask"); tab("Corners"); pick("Corner 13"); tab("Elements"); pick("Add compass", 26) }
            "shelf" -> { m.arrange("Mine", listOf(Thing(0, "tulips", 1), Thing(1, "lamp", 4))); clock.autoAdvance = true; settle(); clock.autoAdvance = false; roll(8); mark("lamp"); rule.onAllNodesWithContentDescription("Mushroom lamp")[0].performClick(); roll(24)
                val o = box("Tulips").center; val to = box("Mushroom lamp").center + Offset(w * .16f, 0f); root().performTouchInput { down(o) }; roll(2); Thread.sleep(20); clock.advanceTimeBy(560); idle(); mark("lift"); roll(26) { i -> root().performTouchInput { moveTo(o + (to - o) * ease(i, 26) - Offset(0f, h * .05f * kotlin.math.sin(3.1416f * ease(i, 26)))) } }; root().performTouchInput { up() }; mark("put"); roll(34) }
            "sounds" -> { m.tab = Tab.Settings; m.settingsTab = 2; roll(10); for (k in 0..3) drag(Offset(w * .6f, h * .8f), Offset(w * .6f, h * .2f), 12, 14) }
            "story", "comic" -> told(p, clip, home, { roll(it) }, { mark(it) }, { warm(it) })
        }
        clock.autoAdvance = true; m.narrator.stop()
    }
    private fun AppModel.goOnShelf(b: Book) { tab = Tab.Library; message = null }
    /** The narrator with recorded sentences, on the film's clock: what it plays and when is written down, so that the film is heard as the app is. */
    private fun told(p: String, clip: String, home: File, roll: (Int) -> Unit, mark: (String) -> Unit, warm: (Int) -> Unit) {
        val m = model; val ctx = m.getApplication<android.app.Application>(); rule.mainClock.autoAdvance = true; m.setNight(clip == "story"); val keys = org.json.JSONObject(File(home, "say/keys.json").readText()); val rate = 24_000
        fun wav(t: String) = keys.optString(t.lowercase().filter { it in 'a'..'z' }).let { k -> if (k.isEmpty()) ShortArray(rate * 2) else File(home, "say/$k.wav").readBytes().let { b -> java.nio.ByteBuffer.wrap(b, 44, b.size - 44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().let { s -> ShortArray(s.remaining()).also { x -> s.get(x) } } } }
        val packs = app.bookworm.voice.PACKS.filter { it.id == "heart" } + app.bookworm.voice.COMIC; for (k in packs) for (q in k.parts) m.voices.file(k, q).let { t -> t.parentFile!!.mkdirs(); java.io.RandomAccessFile(t, "rw").use { it.setLength(q.bytes) } }; m.voices.look(); val time = java.util.concurrent.atomic.AtomicLong(0)
        val n = app.bookworm.voice.Narrator(ctx, m.voices, kotlinx.coroutines.MainScope(), { m.memory.settings }, object : app.bookworm.voice.Engine { override suspend fun say(text: String, lang: String, voice: app.bookworm.voice.Voice) = app.bookworm.voice.Sound(wav(text), rate).also { println("ADVERT ${voice.name}: $text") }; override fun close() {} },
            object : app.bookworm.voice.Outlet { override fun open(rate: Int) {}; override fun write(b: ShortArray, from: Int, n: Int) = n; override val heard get() = time.get(); override fun pause() {}; override fun play() {}; override fun empty() {}; override fun close() {}; override fun pace(speed: Float, tone: Float) {} }).also { m.lend(it) }
        m.settings { it.copy(voices = mapOf("en" to "heart-george"), music = app.bookworm.voice.Narrator.NONE, scenes = true) }
        val b = if (clip == "story") { val f = File(ctx.filesDir, "midnight.txt").apply { writeText("All evening, the rain drummed on the windows. Far off in the forest, a wolf howled. Then somebody knocked on the door. Thunder rolled over the roof, and the candle went out.\n\n" + listOf("Nobody ever came to the old mill after dark, and nobody came by that road in the autumn, when the river stood in the fields.", "Anna held her breath and listened. The kettle sang on the stove. The clock in the hall counted slowly, as if it had all the time in the world.", "“Who is there?” she asked at last.", "There was no answer, only the water running from the gutter, and then, very softly, the sound of somebody turning a page.", "She lit the candle again. On the mat behind the door lay a book that had not been there before. It was small and blue, and the rain had not touched it.", "On the first page stood her own name.", "“That is odd,” said Anna, though there was no one to hear it but the cat.", "She carried the book to the table and moved the lamp closer. The paper was thick and soft, and it smelled of salt and of very old summers. Somebody had read it often, and with care.", "On the second page there was a map of the valley. She knew every bend of the river on it, and the mill, and the long wall behind the church. But there was a house drawn on the hill where no house had ever stood, and in its window somebody had painted a tiny yellow light.", "Anna went to the window and wiped the glass with her sleeve. The hill was black against the sky. She counted to ten, as she used to do when she was small.", "At nine, the light came on.", "She did not think about it for long. She put on her father’s coat, took the lantern from its hook and the book under her arm, and told the cat to look after the fire.").joinToString("\n\n")) }
                Book("midnight", "A Knock at Midnight", "A short story", "Mystery", 0xFF27496B.toInt(), Format.TXT, 212, 130, 200, filePath = f.path) }
            else { val f = File(ctx.filesDir, "lighthouse.cbz"); java.util.zip.ZipOutputStream(f.outputStream()).use { z -> z.putNextEntry(java.util.zip.ZipEntry("p0.png")); z.write(File(home, "comic.png").readBytes()); z.closeEntry() }
                Book("lighthouse", "The Lighthouse", "Bookworm", "Comics", 0xFF16244D.toInt(), Format.CBZ, 1, 130, 195, filePath = f.path).also { k -> val d = app.bookworm.voice.Cast.home(ctx, k).apply { mkdirs() }; fun r(x: Int, y: Int, w: Int, h: Int) = org.json.JSONArray(listOf(x / 1200.0, y / 1800.0, (x + w) / 1200.0, (y + h) / 1800.0))
                    fun say(t: String, r: org.json.JSONArray, who: Int) = org.json.JSONObject().put("text", t).put("box", r).put("who", who)
                    File(d, "comic-0.json").writeText(org.json.JSONObject().put("by", "eye4").put("rtl", false).put("beds", org.json.JSONArray(listOf("storm", "", "", ""))).put("panels", org.json.JSONArray(listOf(r(40, 40, 1120, 560), r(40, 630, 520, 540), r(590, 630, 570, 540), r(40, 1200, 1120, 560)))).put("bubbles", org.json.JSONArray(listOf(say("That night, the storm came in.", r(62, 62, 330, 92), app.bookworm.voice.NARRATOR), say("knock", r(80, 640, 460, 480), app.bookworm.voice.NOISE), say("Tom! Did you hear that?", r(620, 645, 505, 78), 0), say("It is only the wind, Mara.", r(66, 1218, 490, 74), 1), say("The wind does not knock!", r(640, 1218, 494, 74), 0)))).toString())
                    app.bookworm.voice.Cast(d).apply { roles += app.bookworm.voice.Role(0, "Mara", .05f, 6); roles += app.bookworm.voice.Role(1, "Tom", -.05f, 4); save() } } }
        m.fill(m.books + b); settle(); m.open(b, null); settle(); settle(); n.start(b, 0); val end = System.currentTimeMillis() + 15_000; while (n.now == null && System.currentTimeMillis() < end) { settle() }; println("ADVERT ${n.now} ${n.problem} ${n.need}"); if (clip == "story") m.stage = true; settle(); settle(); rule.mainClock.autoAdvance = false
        var last: app.bookworm.voice.Saying? = null; for (i in 0 until if (clip == "story") 430 else 380) { val s = n.now; if (s !== last) { last = s; s?.let { mark("say ${n.spot} ${it.seconds} bed=${it.bed} hits=${it.hits.map { h -> "${h.first}:${h.second.sound}:${h.second.gain}" }} ${it.words.joinToString(" ") { w -> w.text }}") } }; roll(1); time.addAndGet(rate * 32L / 1000); Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    }

    /** Every font writes every character, borrowing what a trial font leaves out. */
    protected fun fonts0() {
        val f = model.fonts; org.junit.Assert.assertTrue(f.all().size >= 15)
        assertEquals(emptySet<Char>(), f.missing("crimson").filter { it in "Treasure Island 1883, Moby-Dick" }.toSet()); org.junit.Assert.assertTrue(f.missing("personal/Belion Radego.otf").containsAll("1883".toSet())); org.junit.Assert.assertFalse('T' in f.missing("personal/Belion Radego.otf"))
        val pictures = app.bookworm.ui.Pictures(rule.activity); val b = model.books.first { it.title == "Treasure Island" }.copy(title = "Moby-Dick’s 1883"); val out = Bitmap.createBitmap(220 * 5, 330 * 5, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(out)
        f.all().forEachIndexed { i, x -> c.drawBitmap(pictures.cover(b, 210, 320, 0, app.bookworm.data.CoverStyle(binding = app.bookworm.ui.MATERIALS[i % 18].first, title = "Moby-Dick’s 1883", font = x.id, corner = i % 16, extras = listOf(app.bookworm.data.Extra(app.bookworm.ui.ORNAMENTS.keys.toList()[i % 12])))), 220f * (i % 5), 330f * (i / 5), null) }
        System.getProperty("shots")?.let { d -> File(d, "covers.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

}
