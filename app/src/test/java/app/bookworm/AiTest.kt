package app.bookworm

import android.app.Application
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import app.bookworm.voice.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class) @Config(sdk = [36], application = Application::class)
class AiTest {
    private class Asked(val way: String, val path: String, val heads: Map<String, String>, val body: String)
    private val asked = java.util.Collections.synchronizedList(ArrayList<Asked>()); @Volatile private var code = 200; @Volatile private var answer = "{}"; private lateinit var serving: Thread
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { s -> serving = kotlin.concurrent.thread(isDaemon = true) { try { while (true) s.accept().use { c ->
        val i = c.getInputStream().buffered(); fun line(): String { val b = StringBuilder(); while (true) { val x = i.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
        val (way, path) = line().split(' '); val heads = HashMap<String, String>(); while (true) { val l = line(); if (l.isEmpty()) break; heads[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim() }; val body = ByteArray(heads["content-length"]?.toInt() ?: 0); var n = 0; while (n < body.size) n += i.read(body, n, body.size - n)
        asked += Asked(way, path, heads, body.decodeToString()); val out = answer.toByteArray(); c.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() } } } catch (_: java.io.IOException) {} } }
    private val base = "http://127.0.0.1:${server.localPort}/v1"
    @After fun close() { server.close(); Ai.now = null; Ai.told = null; Ai.rest = 0 }

    @Test fun `each company is asked in its own way`() {
        val pic = ByteArray(3000) { it.toByte() }; val b64 = java.util.Base64.getEncoder().encodeToString(pic)
        answer = JSONObject().put("stop_reason", "end_turn").put("content", JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "hm")).put(JSONObject().put("type", "text").put("text", "One\nTwo"))).toString()
        assertEquals("One\nTwo", Ai(Maker.Claude, "k1", "m", base).read(pic, "ur")); asked.removeAt(0).let { a -> assertEquals("POST /v1/messages", a.way + " " + a.path); assertEquals("k1", a.heads["x-api-key"]); assertNotNull(a.heads["anthropic-version"]); val c = JSONObject(a.body).getJSONArray("messages").getJSONObject(0).getJSONArray("content"); assertEquals(b64, c.getJSONObject(0).getJSONObject("source").getString("data")); assertTrue("Urdu" in c.getJSONObject(1).getString("text")) }
        answer = JSONObject().put("candidates", JSONArray().put(JSONObject().put("finishReason", "STOP").put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "One\n")).put(JSONObject().put("text", "Two")))))).toString()
        assertEquals("One\nTwo", Ai(Maker.Gemini, "k2", "gemini-x", base).read(pic, "en")); asked.removeAt(0).let { a -> assertEquals("/v1/models/gemini-x:generateContent", a.path); assertEquals("k2", a.heads["x-goog-api-key"]); assertFalse("the key is not in the address", "k2" in a.path); assertTrue(b64 in a.body.replace("\\/", "/")) }
        answer = JSONObject().put("choices", JSONArray().put(JSONObject().put("finish_reason", "stop").put("message", JSONObject().put("content", "```\nOne\nTwo\n```")))).toString()
        assertEquals("One\nTwo", Ai(Maker.Other, "k3", "m", "$base/").read(pic, "en")); asked.removeAt(0).let { a -> assertEquals("/v1/chat/completions", a.path); assertEquals("Bearer k3", a.heads["authorization"]) }
        answer = JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", "[no text]")))).toString(); assertEquals("", Ai(Maker.OpenAI, "k3", "m", base).read(pic, "en"))
    }

    @Test fun `models that can see come first, others not at all`() {
        fun data(vararg s: String) = JSONObject().put("data", JSONArray(s.mapIndexed { i, x -> JSONObject().put("id", x).put("created", 100 - i) })).toString()
        answer = data("gpt-9-mini", "gpt-9", "whisper-2", "text-embedding-4", "gpt-8"); assertEquals(listOf("gpt-9", "gpt-9-mini", "gpt-8"), Ai(Maker.OpenAI, "k", "", base).models())
        answer = JSONObject().put("models", JSONArray(listOf("gemini-3.5-pro", "gemini-3.5-flash", "gemini-3.6-flash", "gemini-3.6-flash-lite", "gemini-embedding-2", "gemini-3.6-flash-tts").map { JSONObject().put("name", "models/$it").put("supportedGenerationMethods", JSONArray(listOf("generateContent"))) })).toString()
        Ai(Maker.Gemini, "k", "", base).models().let { assertEquals("gemini-3.6-flash", it[0]); assertEquals(4, it.size) }
        answer = data("claude-b", "claude-a"); assertEquals(listOf("claude-b", "claude-a"), Ai(Maker.Claude, "k", "", base).models())
    }

    @Test fun `trouble is told in plain words, and never with the key`() {
        fun say(c: Int, body: String, m: Maker = Maker.Claude, base: String = this.base) = try { code = c; answer = body; Ai(m, "secret-key", "m", base).read(ByteArray(9), "en"); fail(); throw Error() } catch (e: AiTrouble) { assertFalse(e.message, "secret" in e.message!!); e }
        assertEquals("Claude did not accept the key.", say(401, "{}").message); assertFalse(say(401, "x").later); assertTrue(say(429, "{}").later); assertTrue(say(529, "").later); assertEquals("OpenAI does not know this model. Choose another one.", say(404, "{}", Maker.OpenAI).message)
        assertTrue(say(400, "{\"error\":{\"message\":\"bad thing secret-key\"}}").message!!.contains("bad thing …")); assertTrue(say(200, "<html>").message!!.contains("did not answer like an AI")); assertEquals("Claude would not read this page.", say(200, "{\"stop_reason\":\"refusal\",\"content\":[]}").message)
        assertTrue(say(200, "{}", Maker.Other, "http://example.com/v1").message!!.contains("https")); server.close(); serving.join(5000); assertTrue(say(200, "").later)
    }

    private fun page(vararg l: String, rtl: Boolean = false) = l.flatMapIndexed { n, s -> val w = s.split(' '); w.mapIndexed { i, t -> val x = .1f + .8f * i / w.size; val r = RectF(x, .1f * n + .1f, x + .7f / w.size, .1f * n + .16f); Word(t, if (rtl) RectF(1 - r.right, r.top, 1 - r.left, r.bottom) else r, n, 0) } }

    @Test fun `what the AI read takes the places the device found`() {
        // the device misread some words, lost one, took two for one, and saw a speck as a word
        val seen = page("Tke old rnan sat hythe fire", "and said rothing . for a", "time"); val l = Ai.lay("The old man sat by the fire\nand said nothing for a long\ntime", seen, false)!!
        assertEquals("The old man sat by the fire and said nothing for a long time", l.joinToString(" ") { it.text }); assertEquals(l.map { it.line }.sorted(), l.map { it.line }); assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 2), l.map { it.line })
        val by = l[4].box; val the = l[5].box; val both = seen[4].box; assertEquals(both.left, by.left, .001f); assertEquals(by.right, the.left, .001f); assertEquals(both.right, the.right, .001f); assertEquals(seen[0].box, l[0].box); for (w in l) assertTrue(w.box.width() > 0 && w.box.left >= 0 && w.box.right <= 1)
        // from the right
        val u = Ai.lay("اک دن کسی مکھی سے یہ کہنے لگا مکڑا\n\nاس راہ سے ہوتا ہے گزر روز تمھارا", page("اکدن کسی سکھی سے یہ کہنے کا مکڑا", "اس اہ سے ہوتا ہے گزر روز تمھارا", rtl = true), true)!!; assertEquals(17, u.size); assertTrue("the first of two is on the right", u[0].box.left >= u[1].box.right - .001f); assertTrue(u[8].block < u[9].block); assertEquals(1, u[9].line)
        // an excuse in place of the page, or next to nothing, is not taken for the page
        assertNull(Ai.lay("I'm sorry, but I can't help with reading this copyrighted page of the book.", page("اک دن کسی مکھی سے یہ کہنے لگا مکڑا", "اس راہ سے ہوتا ہے گزر روز تمھارا", rtl = true), true)); assertNull(Ai.lay("The", seen, false)); assertNull(Ai.lay("", seen, false))
        // the device found nothing at all
        val e = Ai.lay("One two\nthree\n\nfour", emptyList(), false)!!; assertEquals(4, e.size); assertTrue(e[0].box.right <= e[1].box.left + .001f && e[1].box.bottom < e[2].box.top && e[2].block < e[3].block)
    }

    @Test fun `keys are locked away`() {
        val c = ApplicationProvider.getApplicationContext<Application>(); val k = javax.crypto.spec.SecretKeySpec(ByteArray(32) { 7 }, "AES"); val keys = Keys(c) { k }; assertFalse(keys.has(Maker.Claude)); assertTrue(keys.put(Maker.Claude, " abc-123 ")); assertEquals("abc-123", keys.get(Maker.Claude)); assertNull(keys.get(Maker.Gemini))
        assertFalse(c.getSharedPreferences("keys", 0).all.values.any { "abc" in "$it" }); assertNull("not with another lock", Keys(c) { javax.crypto.spec.SecretKeySpec(ByteArray(32) { 8 }, "AES") }.get(Maker.Claude)); keys.drop(Maker.Claude); assertFalse(keys.has(Maker.Claude))
    }
}
