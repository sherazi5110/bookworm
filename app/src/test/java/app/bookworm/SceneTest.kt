package app.bookworm

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.bookworm.voice.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class)
class SceneTest {
    private fun hits(s: String) = Director().hear(s, true).hits.map { it.sound }
    private fun bed(s: String) = Director().hear(s, true).bed

    @Test fun `what happens is heard`() {
        for ((s, w) in listOf("Then he rapped on the door with a bit of stick." to "knock", "There was a loud knock at the door." to "knock", "The door creaked on its hinges." to "door-creak", "She slammed the door." to "door-slam", "A clap of thunder shook the house." to "thunder",
            "The horses galloped down the lane." to "horse", "Somewhere a dog barked." to "dog", "A wolf howled in the hills." to "wolf", "The clock struck twelve." to "bell", "The telephone rang." to "phone", "A shot rang out across the water." to "gun", "He struck a match and lit the lamp." to "match",
            "The window shattered." to "glass", "She could hear footsteps on the stairs." to "steps", "The audience burst into applause." to "applause", "He fell heavily to the floor." to "thud", "He turned the page." to "page", "An owl hooted." to "owl", "The church bells rang." to "bell", "He poured himself a glass of wine." to "pour"))
            assertTrue("$s ${hits(s)}", w in hits(s))
        for ((s, w) in listOf("It was raining." to "rain", "The rain beat against the window." to "rain-window", "The wind howled round the house." to "wind", "They sat by the fire." to "fire", "The waves crashed on the rocks." to "sea", "Birds were singing in the trees." to "forest", "She walked through the woods." to "forest", "The crickets chirped." to "night",
            "The train rattled through the dark." to "train", "The storm broke over the hills." to "storm", "They walked across the creek." to "stream", "He went into the tavern." to "tavern")) assertEquals(s, w, bed(s))
    }

    @Test fun `what does not happen makes no sound`() {
        for (s in listOf("No horses galloped down the lane.", "He never knocked at the door.", "“The door creaked,” said Tom, “and a dog barked.”", "\"It was raining,\" she said.", "‘A shot rang out,’ he told them.", "Her voice was like a clap of thunder.", "It sounded as if a dog barked.", "He would have slammed the door.",
            "She dreamed that the telephone rang.", "There was a storm of applause in his heart.", "If the bell rang, he would go.", "The fire in his eyes was gone.", "He did not hear the clock ticking.", "A sea of faces looked up.", "He had knocked at the door the day before.", "Rain of blows fell on him.", "He wished it was raining."))
            Director().hear(s, true).let { x -> assertTrue("$s $x", x.bed == null && x.hits.isEmpty()) }
    }

    @Test fun `backgrounds come, stay a while and go`() {
        val d = Director(); assertNull(d.hear("He woke early.", true).bed); assertEquals("rain", d.hear("It was raining.").bed); repeat(Director.LASTS - 1) { assertEquals("rain", d.hear("Nobody spoke.").bed) }; assertNull(d.hear("Nobody spoke.").bed)
        d.hear("It was raining."); assertNull(d.hear("At last the rain stopped.").bed); d.hear("They walked through the woods."); assertNull(d.hear("She went into the house.").bed)
        d.hear("They sat by the fire."); d.fresh(); assertNull(d.hear("He woke early.").bed)
        // a quotation that runs over several sentences
        d.hear("“I was there.", true); assertTrue(d.hear("The door slammed.").hits.isEmpty()); assertTrue(d.hear("A dog barked.”").hits.isEmpty()); assertEquals("dog", d.hear("A dog barked.").hits.single().sound)
        // the same sound is not heard again and again
        val e = Director(); assertEquals(1, (1..4).sumOf { e.hear("The dog barked.").hits.size })
    }

    @Test fun `every sound is there, short and long`() {
        val a = ApplicationProvider.getApplicationContext<Application>().assets.list("scenes")!!.map { it.removeSuffix(".ogg") }.toSet(); assertEquals(Director.NEEDS, a)
    }

    /** With whole novels at hand: how much is heard in each, and what. */
    @Test fun `in whole novels`() {
        val dir = System.getenv("NOVELS")?.let(::File)?.takeIf { it.isDirectory }; assumeTrue(dir != null)
        for (f in dir!!.listFiles()!!.sorted()) {
            val t = f.readText().substringAfter("START OF").replace("\r", "").replace(Regex("(?<!\n)\n(?!\n)"), " ").replace("--", "—"); val l = Speech.cut(t.take(900_000), "en", 0, false).filter { it.say.isNotEmpty() }; val d = Director(); val n = HashMap<String, Int>(); val beds = HashMap<String, Int>(); val say = ArrayList<String>(); var was = 0; val start = System.nanoTime(); var none = 0
            for (p in l) { val s = t.substring(p.from, p.to); val x = d.hear(s, t.substring(was, p.from).contains('\n')); was = p.to; for (h in x.hits) { n.merge(h.sound, 1, Int::plus); say += h.sound + ": …" + s.substring((h.at - 25).coerceAtLeast(0), (h.at + 45).coerceAtMost(s.length)).replace('\n', ' ') }; val b = x.bed; if (b != null) beds.merge(b, 1, Int::plus) else none++ }
            println("AWARD ## ${f.name} ${l.size} sentences, ${n.values.sum()} sounds, background in ${100 - none * 100 / l.size}%, ${(System.nanoTime() - start) / 1000 / l.size} µs each"); println("AWARD " + n.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" }); println("AWARD " + beds.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
            say.shuffled(java.util.Random(3)).take(22).forEach { println("AWARD   $it") }
        }
    }
}
