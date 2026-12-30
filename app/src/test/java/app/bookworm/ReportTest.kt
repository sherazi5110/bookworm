package app.bookworm

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.bookworm.data.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@RunWith(AndroidJUnit4::class)
class ReportTest {
    private val app = ApplicationProvider.getApplicationContext<android.content.Context>()

    private class Reply(val at: String, val code: Int, val text: String) : HttpURLConnection(URL(at)) {
        val sent = ByteArrayOutputStream(); val heads = HashMap<String, String>()
        override fun setRequestProperty(k: String, v: String) { heads[k] = v }
        override fun getOutputStream() = sent; override fun getInputStream() = ByteArrayInputStream(text.toByteArray()); override fun getResponseCode() = code; override fun getHeaderField(n: String?): String? = null
        override fun connect() {}; override fun disconnect() {}; override fun usingProxy() = false
    }

    @Test fun `nothing private leaves in a log`() {
        for ((s, w) in listOf("Opened «My Secret Diary» (PDF, 3 pages)" to "Opened «a book» (PDF, 3 pages)", "java.io.IOException: /data/user/0/app.bookworm/files/My Secret.pdf: open failed" to "java.io.IOException: /…: open failed",
            "at content://com.android.providers/document/raw%3A%2Fstorage%2FSecret.pdf now" to "at content://… now", "GET https://openlibrary.org/search.json?q=secret failed" to "GET https://openlibrary.org/… failed", "http://192.168.1.7:8000/v1/audio" to "http://…/…", "failed to connect to 192.168.1.7 (port 80)" to "failed to connect to … (port 80)",
            "write to me@example.com" to "write to …@…", "key sk-ant-abcdefghijklmnop1234 no" to "key … no", "Bearer abcdef" to "Bearer …", "ghp_AAAAAAAAAAAAAAAAAAAAAAAA" to "…")) assertEquals(w, Journal.clean(s))
        assertEquals("  at app.bookworm.voice.Narrator.start(Narrator.kt:120)", Journal.clean("  at app.bookworm.voice.Narrator.start(Narrator.kt:120)"))
    }

    @Test fun `the log keeps what happened and does not grow for ever`() {
        Journal.clear(); Journal.note("one"); Journal.trouble("two", IllegalStateException("bad", RuntimeException("deep"))); val l = Journal.read()
        assertEquals(2, l.size); assertFalse(Journal.bad(l[0])); assertTrue(l[1], Journal.bad(l[1]) && "caused by java.lang.RuntimeException: deep" in l[1])
        repeat(1500) { Journal.note("$it " + "x".repeat(900)) }; val all = Journal.read(); assertTrue(all.last(), " 1499 x" in all.last()); assertTrue(File(app.filesDir, "log").listFiles()!!.sumOf { it.length() } < 820_000); Journal.clear(); assertTrue(Journal.read().isEmpty())
    }

    @Test fun `a crash is remembered`() {
        val was = Thread.getDefaultUncaughtExceptionHandler()!!; try { was.uncaughtException(Thread.currentThread(), IllegalStateException("boom")) } catch (_: Throwable) {}
        assertTrue(Journal.read().any { "CRASH" in it && "boom" in it }); Journal.open(app); assertTrue("${Journal.crash}", Journal.crash!!.startsWith("IllegalStateException at app.bookworm.ReportTest")); assertTrue(Report.title("", Journal.crash).startsWith("It stopped: IllegalStateException")); Journal.open(app); assertNull("told once", Journal.crash)
    }

    @Test fun `a report has room for the newest of the log`() {
        val log = List(3000) { "2026-01-01 10:00:00.000 entry $it ```" }; val b = Report.body("It broke", "Bookworm 1", log); assertTrue(b.length <= 60_000); assertTrue("entry 2999 " in b); assertFalse("entry 3 " in b); assertEquals("only its own fence", 2, b.split("```").size - 1)
        for (said in listOf("It broke & how?", "ٹوٹ گیا ".repeat(2000), "")) { val l = Report.link(said, "Bookworm 1", log, null); assertTrue("${l.length}", l.length <= 7000); assertTrue(l.startsWith("https://github.com/sherazi5110/bookworm/issues/new?title=")); assertFalse(' ' in l) }
    }

    @Test fun `it is sent to GitHub and nowhere else`() {
        var r: Reply? = null; fun reply(code: Int, text: String = "{}") = { u: String -> Reply(u, code, text).also { r = it } }
        assertEquals("https://github.com/sherazi5110/bookworm/issues/5", Report.send("k1", "T", "B", reply(201, """{"html_url":"https://github.com/sherazi5110/bookworm/issues/5"}"""))); assertEquals("https://api.github.com/repos/sherazi5110/bookworm/issues", r!!.at); assertEquals("Bearer k1", r!!.heads["Authorization"]); assertFalse(r!!.instanceFollowRedirects)
        JSONObject(r!!.sent.toString()).let { assertEquals("T", it.getString("title")); assertEquals("B", it.getString("body")) }
        for ((n, w) in listOf(401 to "does not know that key", 403 to "may not write", 404 to "may not write", 410 to "turned off", 500 to "(500)")) try { Report.send("k", "T", "B", reply(n)); fail() } catch (e: ReportTrouble) { assertTrue(e.message, w in e.message!!) }
    }
}
