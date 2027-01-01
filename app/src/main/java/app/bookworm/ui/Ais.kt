package app.bookworm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bookworm.AppModel
import app.bookworm.voice.Maker

/** Settings, Integrations: an AI on the internet, with the reader's own key. */
fun integrationSettings(model: AppModel): List<@Composable () -> Unit> = listOf(
    { Card("AI for scanned pages") { AiSettings(model) } },
    { Card("Voice on your computer") { FarSettings(model) } },
    { Card("What is sent") { Words("When this is on, Bookworm sends a picture of each scanned page to the company you chose, just before the page is read aloud. Pages that already hold their own text are never sent, nor is anything else about you or your library. Your account there pays for every page, and the company’s own rules on privacy apply. The text is kept on this device, so no page is sent twice.", 16.sp); Words("Your key is locked on this device and is in no backup file.", 16.sp) } },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.AiSettings(model: AppModel) {
    val set = model.memory.settings; val look = LocalLook.current; val m = model.maker; val has = m in model.keyed
    var key by remember(m, has) { mutableStateOf("") }; var base by remember(m) { mutableStateOf(set.aiBase) }; var name by remember(m, set.aiModel) { mutableStateOf(set.aiModel) }; var all by remember(m) { mutableStateOf(false) }
    Words("Bookworm reads scanned pages on the device, and with old print or Urdu’s Nastaliq hand it makes mistakes. An AI on the internet reads them much better. You need a key from one of these companies.", 16.sp)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Maker.entries.forEach { x -> Flat(x.label, main = x == m) { model.pickMaker(x) } } }
    if (m == Maker.Other) { Words("Any company whose AI understands the same requests as OpenAI’s, and can see pictures.", 15.sp, color = look.soft); Entry("Address", base, "https://…/v1") { base = it } }
    if (has) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Words("Your key is saved", 17.sp, weight = FontWeight.SemiBold); Words("Only this device can open it", 15.sp, color = look.soft) }; Flat("Remove") { model.dropKey() } }
    else { Entry("Key", key, "Paste your key here", true) { key = it }; if (m.where.isNotEmpty()) Words("You make a key at ${m.where}.", 15.sp, color = look.soft) }
    if (m == Maker.Other) Entry("Model", name, "The model’s name") { name = it }
    if (has && model.aiModels.isNotEmpty()) {
        Words("Model", 17.sp, weight = FontWeight.SemiBold); val l = model.aiModels; val shown = if (all) l else (l.take(5) + set.aiModel).filter { it in l }.distinct()
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { shown.forEach { x -> Flat(x, main = x == set.aiModel) { model.pickAi(x) } }; if (l.size > shown.size) Flat("Show all ${l.size}") { all = true } }
    } else if (has && m != Maker.Other && set.aiModel.isNotEmpty()) Words("Model: ${set.aiModel}", 16.sp)
    val go = has || key.isNotBlank(); if (go) MainButton(if (model.aiBusy) "Trying it…" else if (has) "Try it" else "Save and try it", Modifier.fillMaxWidth(), Icons.look) { if (!model.aiBusy) model.tryAi(key.trim().ifEmpty { null }, base.trim(), name.trim()) }
    model.aiSaid?.let { (ok, t) -> Words(t, 16.sp, color = if (ok) look.text else look.title, weight = FontWeight.SemiBold) }
    if (has) { Choice("Read scanned pages with AI", if (set.aiModel.isEmpty()) "Try it first" else "Before the narrator reads them", set.ai) { on -> model.useAi(on) }; if (model.aiPages > 0) Words("${model.aiPages} page${if (model.aiPages == 1) "" else "s"} read this way so far.", 15.sp, color = look.soft) }
}

/** The big voice models need a computer; this is where the reader says which. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.FarSettings(model: AppModel) {
    val set = model.memory.settings; val look = LocalLook.current; val here = set.farBase.isNotEmpty(); var help by remember { mutableStateOf(false) }
    var base by remember(set.farBase) { mutableStateOf(set.farBase) }; var name by remember(set.farModel) { mutableStateOf(set.farModel) }; var voice by remember(set.farVoice) { mutableStateOf(set.farVoice) }; var key by remember(model.farKey) { mutableStateOf("") }
    Words("Voice models such as Qwen3-TTS are too large for a phone or tablet. Run one on a computer at home, and Bookworm has it read your books and tells it the tone that suits each book and sentence.", 16.sp)
    Entry("Computer’s address", base, "192.168.1.20:8080") { base = it }; Entry("Voice’s name", voice, "ryan") { voice = it }
    if (model.farVoices.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { model.farVoices.take(24).forEach { x -> Flat(x, main = x == voice) { voice = x } } }
    Entry("Voice model", name, "Only if your program asks for it") { name = it }; Entry("Computer’s key", key, if (model.farKey) "Saved" else "Only if you set one", true) { key = it }
    if (base.isNotBlank()) MainButton(if (model.farBusy) "Trying it…" else if (here) "Save and try again" else "Save and try the voice", Modifier.fillMaxWidth(), Icons.play) { model.tryFar(base.trim(), name.trim(), voice.trim(), key.trim().ifEmpty { null }) }
    model.farSaid?.let { (ok, t) -> Words(t, 16.sp, color = if (ok) look.text else look.title, weight = FontWeight.SemiBold) }
    Choice("Tone suits the book", "Hushed for a ghost story, bright for children", set.farStyle) { model.styleFar(it) }
    if (here) Flat("Remove this computer") { model.dropFar() }
    Flat(if (help) "Hide the steps" else "How to set it up") { help = !help }
    if (help) { Words("1. On the computer, install a program that runs a voice model and answers at “/v1/audio/speech”. For Qwen3-TTS there are vLLM-Omni, for a strong graphics card, and qwen3-tts by gabriele-mastrapasqua, which needs none.", 16.sp); Words("2. Choose the 1.7B CustomVoice model if the computer can carry it: it keeps one voice and follows the tone. The 0.6B one is quicker, but was not made to follow it.", 16.sp); Words("3. Start it so that other devices at home can reach it, and write its address above.", 16.sp) }
    Words("The sentences being read are sent to that computer and nowhere else. At home they travel without a lock, so use this only on a network you trust. If the computer does not answer, a downloaded voice reads on. None of these models was made for Urdu.", 15.sp, color = look.soft)
}

/** A line to write in. */
@Composable
internal fun Entry(title: String, text: String, hint: String, secret: Boolean = false, onChange: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val look = LocalLook.current; Words(title, 17.sp, weight = FontWeight.SemiBold)
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).background(look.chip).padding(horizontal = 20.dp, vertical = 14.dp)) {
        if (text.isEmpty()) Words(hint, 17.sp, color = look.soft)
        BasicTextField(text, onChange, Modifier.fillMaxWidth().semantics { contentDescription = title }, singleLine = true, textStyle = TextStyle(look.text, 17.sp, fontFamily = Type.figtree), cursorBrush = SolidColor(look.text),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}
