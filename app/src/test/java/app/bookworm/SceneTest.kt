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
            "The horses galloped down the lane." to "horse", "Somewhere a dog barked." to "dog", "A wolf howled in the hills." to "wolf", "The clock struck twelve." to "clock-strikes", "The telephone rang." to "phone", "A shot rang out across the water." to "gun", "He struck a match and lit the lamp." to "match",
            "The window shattered." to "glass", "She could hear footsteps on the stairs." to "stairs", "The audience burst into applause." to "applause", "He fell heavily to the floor." to "thud", "He turned the page." to "page", "An owl hooted." to "owl", "The church bells rang." to "church-bells", "He poured himself a glass of wine." to "pour"))
            assertTrue("$s ${hits(s)}", w in hits(s))
        for ((s, w) in listOf("It was raining." to "rain", "The rain beat against the window." to "rain-window", "The wind howled round the house." to "wind", "They sat by the fire." to "fire", "The waves crashed on the rocks." to "sea", "Birds were singing in the trees." to "forest", "She walked through the woods." to "forest", "The crickets chirped." to "night",
            "The train rattled through the dark." to "train", "The storm broke over the hills." to "storm", "They walked across the creek." to "stream", "He went into the tavern." to "tavern")) assertEquals(s, w, bed(s))
    }

    @Test fun `every new sound has its sentence`() {
        val wrong = ArrayList<String>(); val all = listOf(
            "He laughed." to "laugh-man", "The queen laughed softly." to "laugh-woman", "The little girl giggled." to "laugh-child", "They all burst out laughing." to "laugh-crowd",
            "The witch cackled in the darkness." to "laugh-evil", "She burst into tears." to "cry-woman", "The old man wept." to "cry-man", "\"No!\" she gasped." to "gasp-woman",
            "The captain gasped." to "gasp-man", "A gasp went through the hall." to "gasp-crowd", "She screamed." to "scream", "The sailor screamed in terror." to "scream-man",
            "He sighed." to "sigh", "Whispers filled the darkness." to "whispers", "The wounded man groaned." to "groan", "He was panting." to "panting",
            "She coughed." to "cough", "Harry sneezed." to "sneeze", "He yawned." to "yawn", "The giant was snoring." to "snore",
            "He gulped down some water." to "gulp", "He drank greedily." to "gulp", "She bit into the apple." to "chew", "The ogre belched." to "burp", "She sang a soft lullaby." to "lullaby",
            "The crowd booed." to "boo", "The protesters chanted in the square." to "protest", "The crowd roared." to "roar-crowd", "She slapped him." to "slap",
            "He kicked the door." to "kick", "A fight broke out." to "fight", "He punched the wall." to "punch", "The driver cracked his whip." to "whip",
            "An arrow whistled past." to "arrow", "He plunged the dagger into its heart." to "stab", "A machine gun rattled." to "machine-gun", "A distant explosion lit the hills." to "blast-far",
            "The car exploded." to "boom", "The shelf crashed to the floor." to "crash", "The roof collapsed." to "collapse", "The ground shook." to "rumble",
            "The train hooted." to "train-horn", "The express thundered past." to "train-pass", "Steam hissed from the pipes." to "steam", "A plane roared overhead." to "airplane",
            "The helicopter landed on the lawn." to "helicopter", "The rocket lifted off." to "rocket", "A motorcycle roared up the road." to "motorcycle", "A truck rumbled past." to "truck",
            "He rang his bicycle bell." to "bicycle-bell", "The tyres screeched." to "brakes", "The car smashed into a tree." to "car-crash", "The foghorn sounded." to "ship-horn",
            "She unlocked the chest." to "lock", "The iron gate creaked." to "gate", "A floorboard creaked." to "floorboard", "He opened the drawer." to "drawer",
            "She ran up the stairs." to "stairs", "Her heels clicked across the hall." to "heels", "The elevator doors opened." to "elevator", "The alarm clock rang." to "alarm-clock",
            "The alarm sounded." to "alarm", "Bacon sizzled in the pan." to "frying", "The cauldron bubbled." to "bubbles", "Water dripped from the ceiling." to "drip",
            "He took a shower." to "shower", "She flushed the toilet." to "flush", "She was vacuuming the hall." to "vacuum", "He blew out the candle." to "blow-out",
            "He lit a torch." to "torch", "She typed at the keyboard." to "keyboard", "The cash register rang." to "cash-register", "He shuffled the cards." to "cards",
            "He was chopping wood." to "chop", "The drill whined." to "drill", "The sewing machine hummed." to "sewing", "The gears turned." to "gears",
            "The chains rattled." to "chains", "He zipped up his jacket." to "zip", "She tore the letter in two." to "rip", "A twig snapped." to "snap",
            "Fireworks burst over the river." to "fireworks", "The ice cracked." to "ice", "The monitor beeped." to "beep", "Something whizzed past." to "whoosh",
            "Sparks flew." to "zap", "The cork popped." to "pop", "It landed with a splat." to "splat", "The cow mooed." to "cow",
            "The sheep bleated." to "sheep", "The goat bleated." to "goat", "The pigs grunted." to "pig", "The hens clucked." to "hens",
            "The ducks quacked." to "duck", "The geese honked." to "geese", "The pigeons cooed." to "pigeon", "Gulls screamed." to "gulls",
            "A hawk screeched." to "hawk", "There was a flutter of wings." to "wings", "The lion roared." to "lion", "The monkeys howled." to "monkey",
            "A snake hissed." to "rattlesnake", "The frogs croaked." to "frogs", "The bees hummed." to "bees", "A mouse squeaked." to "mouse",
            "The cat purred." to "purr", "The ghost wailed." to "ghost", "The corpse sat up." to "zombie", "Something scratched at the window." to "scratching",
            "Her blood ran cold." to "sting", "A child sang in the darkness." to "spooky-song", "The organ played." to "organ", "The choir sang." to "choir",
            "The monks chanted." to "chant", "The temple bells rang." to "temple-bell", "He struck the bronze bowl." to "singing-bowl", "The great gong sounded." to "temple-gong",
            "She rang for tea." to "altar-bell", "The heralds blew a fanfare." to "fanfare", "A bugle sounded." to "trumpet", "The muezzin called from the minaret." to "call-to-prayer", "The old man recited the Quran." to "koran-school",
            "He stood before the Western Wall." to "praying", "The Tibetan monks were chanting." to "sutra", "The bugler sounded the charge." to "bugle-charge", "A bugler played the Last Post." to "taps", "The skirl of the pipes came over the hill." to "bagpipes", "The drums rolled." to "drum-roll",
            "A brass band stood on the pier." to "army-band", "The soldiers marched past." to "marching", "He played the violin." to "violin", "She sat down at the piano." to "piano",
            "He strummed his guitar." to "guitar", "She played the harp." to "harp", "The shepherd played his flute." to "flute", "Somebody had an accordion." to "accordion",
            "A saxophone wailed." to "saxophone", "The sound of a sitar came through the wall." to "sitar", "A tabla joined in." to "tabla", "He blew into the didgeridoo." to "didgeridoo",
            "The wizard muttered a spell." to "magic", "The dragon roared." to "dragon", "He vanished in a puff of smoke." to "teleport", "The laser fired." to "laser",
            "The robot turned its head." to "robot", "The spaceship hovered above the farm." to "theremin")
        for ((s, w) in all) if (w !in hits(s)) wrong += "$s wanted $w, heard ${hits(s)}"
        for ((s, w) in listOf("Hail rattled on the roof." to "hail", "They stood behind the waterfall." to "waterfall", "The cicadas sang." to "cicadas", "They waded through the swamp." to "swamp", "The children were playing in the yard." to "children", "She walked through the factory." to "factory", "The courtroom was packed." to "crowd-hum", "They took the subway home." to "metro")) Director().hear(s).bed.let { if (it != w) wrong += "$s wanted $w, heard $it" }
        assertEquals("", wrong.joinToString("\n"))
        // and nothing new is without one
        val shown = Sounds.ALL; assertEquals(shown, Director.NEEDS + app.bookworm.voice.Noise.NEEDS)
    }

    @Test fun `who it is that laughs`() {
        for (s in listOf("I laughed.", "\"Good night,\" he said in a hollow voice.", "The book went from hand to hand.", "He whipped his musket to his shoulder.", "He did not laugh.", "She felt like screaming.", "There was a drop of blood on her sleeve.", "I was weeping as much for him as for her.")) assertEquals(s, emptyList<String>(), hits(s))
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
        val a = ApplicationProvider.getApplicationContext<Application>().assets.list("scenes")!!.map { it.removeSuffix(".ogg") }.toSet(); assertEquals(Director.NEEDS + app.bookworm.voice.Noise.NEEDS, a)
    }

    /** With whole novels at hand: how much is heard in each, and what. */
    @Test fun `in whole novels`() {
        val dir = System.getenv("NOVELS")?.let(::File)?.takeIf { it.isDirectory }; assumeTrue(dir != null)
        for (f in dir!!.listFiles()!!.sorted()) {
            val t = f.readText().substringAfter("START OF").replace("\r", "").replace(Regex("(?<!\n)\n(?!\n)"), " ").replace("--", "—"); val l = Speech.cut(t.take(900_000), "en", 0, false).filter { it.say.isNotEmpty() }; val d = Director(); val n = HashMap<String, Int>(); val beds = HashMap<String, Int>(); val say = ArrayList<String>(); var was = 0; val start = System.nanoTime(); var none = 0
            for (p in l) { val s = t.substring(p.from, p.to); val x = d.hear(s, t.substring(was, p.from).contains('\n')); was = p.to; for (h in x.hits) { n.merge(h.sound, 1, Int::plus); say += h.sound + ": …" + s.substring((h.at - 25).coerceAtLeast(0), (h.at + 45).coerceAtMost(s.length)).replace('\n', ' ') }; val b = x.bed; if (b != null) beds.merge(b, 1, Int::plus) else none++ }
            println("AWARD ## ${f.name} ${l.size} sentences, ${n.values.sum()} sounds, background in ${100 - none * 100 / l.size}%, ${(System.nanoTime() - start) / 1000 / l.size} µs each"); println("AWARD " + n.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" }); println("AWARD " + beds.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
            say.groupBy { it.substringBefore(':') }.toSortedMap().forEach { (_, v) -> v.shuffled(java.util.Random(3)).take(System.getenv("EACH")?.toInt() ?: 1).forEach { println("AWARD   $it") } }
        }
    }
}
