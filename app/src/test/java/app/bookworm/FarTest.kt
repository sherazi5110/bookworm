package app.bookworm

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.bookworm.data.Settings
import app.bookworm.voice.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class)
class FarTest {
    private val asked = java.util.Collections.synchronizedList(ArrayList<Triple<String, String, String>>()); @Volatile private var code = 200; @Volatile private var answer: (String) -> ByteArray = { wav() }
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { s -> kotlin.concurrent.thread(isDaemon = true) { try { while (true) s.accept().use { c ->
        val i = c.getInputStream().buffered(); fun line(): String { val b = StringBuilder(); while (true) { val x = i.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
        val path = line().split(' ')[1]; var n = 0; var auth = ""; while (true) { val l = line(); if (l.isEmpty()) break; if (l.startsWith("content-length", true)) n = l.substringAfter(':').trim().toInt(); if (l.startsWith("authorization", true)) auth = l.substringAfter(':').trim() }
        val body = ByteArray(n); var k = 0; while (k < n) k += i.read(body, k, n - k); asked += Triple(path, auth, body.decodeToString()); val out = answer(path)
        c.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() } } } catch (_: java.io.IOException) {} } }
    private val base = "127.0.0.1:${server.localPort}"
    /** Where nobody listens. */
    private fun gone() = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { "127.0.0.1:${it.localPort}" }
    @After fun close() { server.close(); Far.now = null; Far.told = null; Far.rest = 0 }

    private fun wav(rate: Int = 24000, sides: Int = 1, bits: Int = 16, float: Boolean = false, length: Int? = null, extra: Boolean = false): ByteArray {
        val o = ByteArrayOutputStream(); fun n(v: Int, k: Int) { for (j in 0 until k) o.write(v ushr (8 * j)) }; val w = bits / 8; val size = rate * w * sides
        o.write("RIFF".toByteArray()); n(36 + size, 4); o.write("WAVE".toByteArray()); if (extra) { o.write("LIST".toByteArray()); n(3, 4); n(0, 4) }
        o.write("fmt ".toByteArray()); n(16, 4); n(if (float) 3 else 1, 2); n(sides, 2); n(rate, 4); n(rate * w * sides, 4); n(w * sides, 2); n(bits, 2); o.write("data".toByteArray()); n(length ?: size, 4)
        for (i in 0 until rate) { val x = .5f * sin(i * .05f); repeat(sides) { if (float) n(x.toRawBits(), 4) else n((x * (1L shl (bits - 1))).toInt(), w) } }; return o.toByteArray()
    }

    @Test fun `the computer is asked for the same voice in a fitting tone`() {
        val s = Far(base, "k-1", "qwen", "ryan", true).say("Hello there.", Manner.of(Mood.Horror)); assertEquals(24000, s.rate); assertTrue(s.seconds in .8f..1.2f)
        val (path, auth, body) = asked.single(); assertEquals("/v1/audio/speech", path); assertEquals("Bearer k-1", auth); val o = JSONObject(body); assertEquals("Hello there.", o.getString("input")); assertEquals("ryan", o.getString("voice")); assertEquals("qwen", o.getString("model")); assertEquals("wav", o.getString("response_format")); assertTrue("dread" in o.getString("instructions")); assertEquals(o.getString("instructions"), o.getString("instruct"))
        Far(base, "", "", "", false).say("Hello.", "sad"); val p = asked.last(); assertEquals("", p.second); JSONObject(p.third).let { assertFalse(it.has("instructions") || it.has("instruct") || it.has("model") || it.has("voice")) }
        answer = { """{"voices":["ryan",{"name":"vivian"},{"id":"eric"}]}""".toByteArray() }; assertEquals(listOf("ryan", "vivian", "eric"), Far(base, "", "", "", true).voices()); answer = { "<html>".toByteArray() }; assertEquals(emptyList<String>(), Far(base, "", "", "", true).voices())
    }

    @Test fun `every kind of wav is understood`() {
        for ((b, r) in listOf(wav() to 24000, wav(48000, 2) to 48000, wav(24000, 1, 24) to 24000, wav(24000, 2, 32) to 24000, wav(24000, 1, 32, true) to 24000, wav(length = -1) to 24000, wav(length = 0) to 24000, wav(length = Int.MAX_VALUE) to 24000, wav(extra = true) to 24000)) { val (x, rate) = Far.wave(b); assertEquals(r, rate); assertEquals(r, x.size); assertEquals(.5f * sin(100 * .05f), x[100], .001f) }
        for (b in listOf(ByteArray(0), ByteArray(100), "ID3 this is an mp3 and not a wav sound at all, really".toByteArray(), wav().copyOf(44).also { it[20] = 7 }, wav().copyOf(30), wav().copyOf(44).also { it[24] = 0; it[25] = 0 })) try { val x = Far.wave(b); fail("${x.first.size}") } catch (_: FarTrouble) {}
    }

    @Test fun `plain addresses only at home`() {
        for (h in listOf("localhost", "192.168.1.20", "10.0.0.4", "172.16.9.1", "172.31.0.1", "100.101.2.3", "desk.local", "desk", "[fe80::1]", "fd12::9", "::1")) assertTrue(h, Far.near(h))
        for (h in listOf("example.com", "8.8.8.8", "172.32.0.1", "192.169.1.1", "100.128.0.1", "10.0.0.4.example.com", "10.0.0", "fc.example.com", "2001:db8::1", "192.168.1.999", "")) assertFalse(h, Far.near(h))
        assertEquals("http://192.168.1.20:8080/v1", Far.tidy(" 192.168.1.20:8080/ ")); assertEquals("https://voice.example.com/v1", Far.tidy("voice.example.com")); assertEquals("http://desk.local:8000/api/v2", Far.tidy("http://desk.local:8000/api/v2")); assertEquals("https://a.example/v1", Far.tidy("https://a.example/v1/audio/speech")); assertEquals("http://[fe80::1]:80/v1", Far.tidy("[fe80::1]:80"))
        for (a in listOf("http://example.com", "ftp://192.168.1.2", "http://192.168.1.2@example.com")) try { Far(a, "", "", "", true).say("x", null); fail(a) } catch (e: FarTrouble) { assertTrue("$a ${e.message}", "https" in e.message!!) }
    }

    @Test fun `trouble is told plainly and without the key`() {
        fun say() = try { Far(base, "s3cret", "", "", true).say("x", null); throw AssertionError() } catch (e: FarTrouble) { e.message!!.also { assertFalse(it, "s3cret" in it); assertTrue(it, it.endsWith(".")) } }
        code = 500; answer = { """{"error":{"message":"no voice for s3cret"}}""".toByteArray() }; assertTrue("no voice" in say()); answer = { """{"detail":[{"loc":1}]}""".toByteArray() }; say(); code = 401; assertTrue("key" in say()); code = 404; say(); code = 200; answer = { ByteArray(9) }; say(); try { Far(gone(), "", "", "", true).say("x", null); fail() } catch (e: FarTrouble) { assertTrue(e.message!!, "does not answer" in e.message!! && e.message!!.endsWith(".")) }
    }

    @Test fun `the tone follows book and sentence`() {
        assertEquals(Mood.entries.size, Mood.entries.map { Manner.of(it) }.count { it.length in 40..140 }); val calm = Manner.of(Mood.Calm, "He sat down.", "en"); assertTrue("Say this" !in calm && "same voice" in calm)
        assertTrue("whispering" in Manner.of(Mood.Calm, "“Who is there?” she whispered.", "en")); assertTrue("sadness" in Manner.of(Mood.Calm, "She wept for hours.", "en")); assertTrue("Say this" !in Manner.of(Mood.Calm, "She wept.", "fr")); assertTrue("poem" in Manner.of(Mood.Calm, "O rose", "en", true)); assertTrue("Say this" !in Manner.of(Mood.Calm, "The mistletears grew.", "en"))
    }

    @Test fun `without another voice the narrator says that the computer is gone`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>(); val e = Engines(app, Voices(app, this)); try { e.say("x", "en", FAR_VOICE); fail() } catch (_: FarTrouble) {}
        Far.now = Far(base, "", "", "ryan", true); assertEquals(24000, e.say("x", "en", FAR_VOICE.like("calm")).rate); assertEquals("calm", JSONObject(asked.last().third).getString("instruct")); Far.now = Far(gone(), "", "", "ryan", true); try { e.say("x", "en", FAR_VOICE); fail() } catch (_: FarTrouble) {}
    }
}
