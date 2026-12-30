package app.bookworm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.Journal
import app.bookworm.data.Learn
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LearnTest {
    private val app = ApplicationProvider.getApplicationContext<Context>(); private val got = java.util.Collections.synchronizedList(ArrayList<Pair<String, JSONObject>>()); private var code = 200
    private val server = java.net.ServerSocket(0, 20, java.net.InetAddress.getByName("127.0.0.1")).also { s -> kotlin.concurrent.thread(isDaemon = true) { try { while (true) s.accept().use { c ->
        val i = c.getInputStream(); fun line(): String { val b = StringBuilder(); while (true) { val x = i.read(); if (x < 0 || x == 10) return b.toString().trim(); b.append(x.toChar()) } }
        val first = line().split(' '); var n = 0; while (true) { val l = line(); if (l.isEmpty()) break; if (l.startsWith("content-length:", true)) n = l.substringAfter(':').trim().toInt() }
        val b = ByteArray(n); var at = 0; while (at < n) at += i.read(b, at, n - at); if (first[1] == "/v1/notes") got += first[0] to JSONObject(b.decodeToString()); c.getOutputStream().write("HTTP/1.1 $code x\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()) } } catch (_: java.io.IOException) {} } }
    @Before fun up() { Learn.elsewhere = "http://127.0.0.1:${server.localPort}"; app.getSharedPreferences("learn", Context.MODE_PRIVATE).edit().clear().commit(); Learn.open(app) }
    @After fun down() { Learn.choose(app, false, false); Learn.elsewhere = null; Learn.open(app); server.close() }

    @Test fun `nothing is noted or sent without a yes`() {
        assertFalse(Learn.asked(app)); Learn.speed("narrator.start", 5000); Learn.trouble("bad"); Learn.crash("in main\nbad"); Learn.note("ai", "missed", 2); assertTrue(Learn.waiting().isEmpty()); assertTrue(Learn.send(app)); assertTrue(got.isEmpty())
        // each of the two is a choice of its own; a no afterwards throws away what was waiting
        Learn.choose(app, true, false); Learn.speed("narrator.start", 5000); Learn.note("ai", "missed", 2); assertEquals(1, Learn.waiting().size); Learn.choose(app, false, true); Learn.speed("x", 1); Learn.note("ai", "missed", 2); assertEquals(2, Learn.waiting().size)
        Learn.choose(app, false, false); assertTrue(Learn.asked(app)); assertTrue(Learn.waiting().isEmpty()); assertTrue(got.isEmpty())
    }
    @Test fun `notes go out once and hold nothing private`() {
        Learn.choose(app, true, true); Learn.trouble("Opening «My Secret Diary» (PDF)\njava.io.IOException: /data/user/0/x/My Secret.pdf: open failed\norg.json.JSONException: Value She loved him of type String"); Learn.speed("narrator.start", 9100, "lang" to "en"); Learn.crash("in main\njava.lang.IllegalStateException: no")
        code = 500; assertFalse(Learn.send(app)); assertEquals("kept for later", 3, Learn.waiting().size); got.clear(); code = 200; assertTrue(Learn.send(app)); assertTrue(Learn.waiting().isEmpty()); assertTrue(Learn.send(app)); assertEquals(1, got.size)
        val o = got[0].second; assertTrue(Regex("[0-9a-f]{32}").matches(o.getString("id"))); assertEquals(Journal.version(app), o.getString("app")); assertEquals(3, o.getJSONArray("notes").length()); assertEquals(9100, (0..2).map { o.getJSONArray("notes").getJSONObject(it) }.first { it.getString("k") == "speed" }.getInt("v"))
        for (w in listOf("Secret", "Diary", "She loved", "/data")) assertFalse(w, w in o.toString())
        // more than one parcel's worth
        got.clear(); repeat(450) { Learn.speed("n$it", 1) }; assertTrue(Learn.send(app)); assertEquals(listOf(200, 200, 50), got.map { it.second.getJSONArray("notes").length() })
        // what the server will never take is let go
        got.clear(); Learn.speed("n", 1); code = 400; assertTrue(Learn.send(app)); assertTrue(Learn.waiting().isEmpty()); code = 200; got.clear(); val was = o.getString("id"); assertTrue(Learn.forget(app)); assertEquals("DELETE", got.single().first); assertEquals(was, got.single().second.getString("id")); assertNotEquals(was, Learn.batch(app, emptyList()).getString("id"))
    }
    @Test fun `only the misread words are kept`() {
        assertEquals(listOf(listOf("bxigtance", "existence")), Learn.words("this trail was in bxigtance before the mountain rose".split(' '), "This trail was in existence before the mountain rose!".split(' '))); assertTrue(Learn.words("one two".split(' '), "three four five six".split(' ')).isEmpty())
    }
}
