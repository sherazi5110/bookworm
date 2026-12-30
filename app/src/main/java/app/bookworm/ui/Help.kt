package app.bookworm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.AppModel
import app.bookworm.data.Journal
import app.bookworm.data.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two cards under Settings, Help. */
internal fun helpSettings(model: AppModel): List<@Composable () -> Unit> = listOf({ Card("Report a problem") { ReportCard(model) } }, { Card("App log") { LogCard(model) } })

private fun copy(c: android.content.Context, t: String) = c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Bookworm", t))

@Composable
private fun ReportCard(model: AppModel) {
    val look = LocalLook.current; val context = LocalContext.current; val go = LocalUriHandler.current
    var said by rememberSaveable { mutableStateOf("") }; var log by rememberSaveable { mutableStateOf(true) }; var seen by remember { mutableStateOf<String?>(null) }; var key by remember { mutableStateOf("") }; var help by remember { mutableStateOf(false) }
    val crash = Journal.crash
    if (crash != null) Words("Bookworm stopped by itself last time. A report helps to mend it.", 16.sp, weight = FontWeight.SemiBold)
    Words("What went wrong?", 17.sp, weight = FontWeight.SemiBold)
    Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(24.dp)).background(look.chip).padding(horizontal = 20.dp, vertical = 14.dp)) {
        if (said.isEmpty()) Words("What you did, what happened, and what you expected", 17.sp, color = look.soft)
        BasicTextField(said, { said = it; seen = null; model.reported = null }, Modifier.fillMaxWidth().heightIn(min = 92.dp).semantics { contentDescription = "What went wrong?" }, textStyle = TextStyle(look.text, 17.sp, fontFamily = Type.figtree), cursorBrush = SolidColor(look.text), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    }
    Choice("Add the app log", "What the app did last, and its errors", log) { log = it; seen = null }
    Words("Reports are public: everybody can read them on GitHub. Names of books and files, addresses and keys are taken out of the log. Your own words are sent as you write them.", 15.sp, color = look.soft)
    LaunchedEffect(seen == "") { if (seen == "") seen = withContext(Dispatchers.IO) { model.report(said, log) } }
    Flat(if (seen == null) "See what is sent" else "Hide it") { seen = if (seen == null) "" else null }
    seen?.let { t -> Lines(t.lines(), "What is sent") }
    MainButton(if (model.reporting) "Sending…" else if (model.canReport) "Send to GitHub" else "Continue on GitHub", Modifier.fillMaxWidth(), Icons.ahead) {
        if (!model.reporting) { if (model.canReport) model.sendReport(said, log) else model.reportLink(said, log) { link, all -> copy(context, all); try { go.openUri(link) } catch (_: Exception) { model.message = "No browser could be opened. The report is copied." } } }
    }
    model.reported?.let { (ok, t) -> if (ok) { Words("Thank you. The report is on GitHub.", 16.sp, weight = FontWeight.SemiBold); Flat("Open the report") { try { go.openUri(t) } catch (_: Exception) { model.message = "No browser could be opened." } } } else Words(t, 16.sp, color = look.bar1, weight = FontWeight.SemiBold) }
    if (!model.canReport) Words("GitHub opens with the report filled in; sign in there and press Create. The whole report is also copied, in case you want to paste more of it. To send from here without leaving the app, save a GitHub key.", 15.sp, color = look.soft)
    if (model.canReport) Flat("Remove the GitHub key") { model.dropReportKey() } else {
        Flat(if (help) "Hide the GitHub key" else "Use a GitHub key") { help = !help }
        if (help) {
            Words("1. On github.com open Settings, Developer settings, Personal access tokens, Fine-grained tokens, and make a new one.", 16.sp); Words("2. Choose only the repository ${Report.REPO}, and under Permissions set Issues to “Read and write”. Nothing else is needed.", 16.sp); Words("3. Paste it here. It is locked on this device, is in no backup, and goes only to GitHub.", 16.sp)
            Entry("GitHub key", key, "github_pat_…", true) { key = it }; if (key.isNotBlank()) Flat("Save the key", main = true) { model.keepReportKey(key); key = "" }
        }
    }
}

@Composable
private fun LogCard(model: AppModel) {
    val context = LocalContext.current; val turn by Journal.turns.collectAsState(); var bad by rememberSaveable { mutableStateOf(false) }; var all by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(turn) { kotlinx.coroutines.delay(150); all = withContext(Dispatchers.IO) { Journal.read() } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { u -> if (u != null) model.saveLog(u) }
    Words("What Bookworm did and what went wrong: books opened, voices, downloads, settings, errors. It stays on this device until you send it.", 16.sp)
    Chips(listOf("Everything", "Problems"), if (bad) 1 else 0) { bad = it == 1 }
    val shown = remember(all, bad) { all.asReversed().let { l -> if (bad) l.filter(Journal::bad) else l } }
    if (shown.isEmpty()) Words(if (bad) "No problems so far." else "Nothing yet.", 16.sp) else Lines(shown, "The log, newest first")
    @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Flat("Save the log as a file") { save.launch("Bookworm log ${java.time.LocalDate.now()}.txt") }; Flat("Copy the log") { copy(context, all.joinToString("\n").takeLast(200_000)); model.message = "The log is copied." }; Flat("Clear the log") { Journal.clear() }
    }
}

/** Small print in a window of its own, which scrolls by itself. */
@Composable
private fun Lines(l: List<String>, name: String) {
    val look = LocalLook.current
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp).clip(RoundedCornerShape(20.dp)).background(look.chip).semantics { contentDescription = name }, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(l) { t -> BasicText(t, style = TextStyle(if (Journal.bad(t)) look.bar1 else look.text, 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, lineHeight = 18.sp)) }
    }
}
