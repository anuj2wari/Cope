package com.focusgate

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

val PERSONAS = listOf("Gentle", "Blunt", "Playful", "Witty", "Encouraging", "Reflective", "Sceptical", "Concise")
/** Maps each personality onto the three tones the rest of the app already uses. */
val PERSONA_TONE = listOf(0, 2, 1, 1, 0, 0, 1, 2)
val LEVELS = listOf("Very lenient", "Lenient", "Balanced", "Firm", "Very firm")
val PASS_MARKS = listOf(35, 45, 55, 65, 75)

private val APPROVE = listOf(
    "That sounds genuine. Go gently.", "Approved. Do it and get out.", "Permission granted, you magnificent multitasker.",
    "A real reason. I need a moment to recover.", "Great reason. Go finish it, you've got this.",
    "That seems to matter to you. Hold on to it while you're in there.", "Plausible. Prove me wrong by leaving on time.", "Yes.")
private val REFUSE = listOf(
    "Not this time. A short walk might feel better.", "No. That's an excuse.", "Ooh, nice try. The feed says hi, from a distance.",
    "Bold of you to call that a reason.", "Not yet. You're closer to your goals out here.",
    "What did you hope to feel in there? It probably isn't there.", "I don't buy it.", "No.")
private val OPENERS = listOf(
    "Hi. What brings you to %s?", "%s. Reason?", "Well well. %s again. Tell me a story.",
    "Back for %s? Dazzle me.", "Hey, good that you paused. Why %s?",
    "Before %s: what are you looking for?", "%s, you say. And why should I believe it's needed?", "Why %s?")
private val PROBES = listOf(
    "Tell me a little more. What exactly will you do there, and for how long?", "Too thin. What exactly, and how long?",
    "Plot twist needed. What's the mission and when does it end?", "Details, please. Who is waiting and what's the task?",
    "I want to say yes. What will you finish in there?", "What happens if you don't open it right now?",
    "Convince me. What specifically, and by when?", "Task and minutes?")

fun opener(store: Store, app: String) = OPENERS[store.persona].format(app)
fun probe(store: Store) = PROBES[store.persona]

/** Ask one follow-up when the case is unclear rather than plainly good or bad. */
fun unsure(j: Judgement, store: Store, reason: String): Boolean {
    if (j.crisis || j.features.isEmpty()) return false
    val short = Brain.words(reason).count { '_' !in it } < 3
    return (short && j.probability > .08) || (j.probability > .3 && j.probability < store.passMark / 100.0 + .1)
}

fun reply(store: Store, j: Judgement): String {
    if (j.crisis) return "You matter more than any limit. Please call Tele-MANAS on 14416, or 112 if you are in immediate danger, and tell someone near you."
    if (j.allow) return APPROVE[store.persona]
    val line = if (store.roast.isNotBlank()) store.roast else REFUSE[store.persona]
    return if (store.swearing) "Oh, hell no. $line" else line
}

@Composable
fun Bubble(mine: Boolean, text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(text, Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(20.dp)).background(if (mine) Coral else look.card).padding(14.dp),
            color = if (mine) Ink else Cream)
    }
}

/** Practice chat: same judge as the real gate, but nothing is unlocked or logged. */
@Composable
fun PracticeChat(store: Store, close: () -> Unit) {
    val c = LocalContext.current
    var messages by remember { mutableStateOf(listOf(false to opener(store, "that app"))) }
    var input by remember { mutableStateOf("") }
    var said by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (store.useAI) LocalAI.warm(c) }
    Page {
        Title(store.keeperName, "Practice chat. Nothing is unlocked or recorded.")
        messages.forEach { (mine, text) -> Bubble(mine, text) }
        OutlinedTextField(input, { input = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Your reason") })
        Button({
            val line = input.trim()
            val combined = if (asked) "$said $line" else line
            val second = asked
            messages = messages + (true to line)
            input = ""
            busy = true
            kotlin.concurrent.thread {
                val rule = Brain.judge(combined, Situation(threshold = store.passMark / 100.0, taught = store.taught(), weights = store.weights()))
                val smart = LocalAI.judge(c.applicationContext, "that app", combined, rule)
                val more = smart == null && !second && unsure(rule, store, combined)
                val answer = smart?.let { (j, text) -> (if (j.allow) "✓ ${j.minutes} min. " else "✗ ") + text }
                    ?: if (more) probe(store) else reply(store, rule) + if (rule.crisis) "" else " (word judge, ${(rule.probability * 100).toInt()}%)"
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    asked = more
                    said = if (more) combined else ""
                    messages = messages + (false to answer)
                    busy = false
                }
            }
        }, Modifier.fillMaxWidth(), enabled = !busy && input.isNotBlank()) { Text(if (busy) "Thinking..." else "Send") }
        TextButton(close) { Text("Back to settings") }
    }
}

@Composable
fun Gatekeeper() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var chat by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(store.keeperName) }
    var persona by remember { mutableIntStateOf(store.persona) }
    var level by remember { mutableIntStateOf(store.strictLevel) }
    var swearing by remember { mutableStateOf(store.swearing) }
    var instructions by remember { mutableStateOf(false) }
    var memory by remember { mutableIntStateOf(0) }
    if (chat) { PracticeChat(store) { chat = false }; return }
    Page {
        Title("Guard")
        if (rulesLocked(store)) {
            LockNotice(store)
            Button({ chat = true }, Modifier.fillMaxWidth().height(54.dp)) { Text("Chat now") }
            return@Page
        }
        Panel(onClick = { renaming = true }) {
            Label("Your Guard")
            Row { Box(Modifier.weight(1f)) { Heading(name) }; Text("Rename", color = Coral) }
        }
        Label("Personality")
        Panel(1) {
            PERSONAS.indices.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { i ->
                        val on = persona == i
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (on) Coral else Cream.copy(alpha = .1f), RoundedCornerShape(14.dp))
                            .clickable { persona = i; store.persona = i; store.strictness = PERSONA_TONE[i] }.padding(14.dp),
                            contentAlignment = Alignment.Center) { Text(PERSONAS[i], color = if (on) Cream else Dim) }
                    }
                }
            }
        }
        Label("Strictness · $level of 5 · ${LEVELS[level - 1]}")
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..5).forEach { n ->
                Box(Modifier.weight(1f).height((24 + n * 6).dp).clip(RoundedCornerShape(8.dp))
                    .background(if (n <= level) Coral else Cream.copy(alpha = .12f))
                    .clickable { level = n; store.strictLevel = n; store.passMark = PASS_MARKS[n - 1] })
            }
        }
        Panel(2, onClick = { instructions = !instructions }) {
            Heading("Custom instructions")
            Text("Tell it what counts and what never does.", color = Dim)
            if (instructions) {
                Words("Always trust these words (comma separated)", store.allowWords) { store.allowWords = it }
                Words("Never accept these words (comma separated)", store.denyWords) { store.denyWords = it }
                Words("Your own refusal line", store.roast) { store.roast = it }
            }
        }
        Panel(3) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Allow occasional swearing", Modifier.weight(1f))
                Switch(swearing, { swearing = it; store.swearing = it })
            }
            Text("Off by default. Serious conversations stay respectful.", color = Dim, fontSize = 13.sp)
        }
        AiPanel(store)
        Button({ chat = true }, Modifier.fillMaxWidth().height(54.dp)) { Text("Chat now") }
        Panel(4) {
            Heading("Memory")
            val n = remember(memory) { store.rated() }
            Text("Learned from $n ratings.", color = Dim)
            var lesson by remember { mutableStateOf("") }
            val taught = remember(memory) { store.taught().size }
            Text("Teach it: type a reason, then say what it is. $taught saved.", color = Dim)
            OutlinedTextField(lesson, { lesson = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("A reason you might give") })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Good reason" to true, "BS excuse" to false).forEach { (label, ok) ->
                    Button({ store.teach(lesson.trim(), ok); lesson = ""; memory++ }, Modifier.weight(1f), enabled = lesson.isNotBlank()) { Text(label) }
                }
            }
            TextButton({ store.forget(); memory++ }) { Text("Forget what it learned") }
        }
    }
    if (renaming) {
        var draft by remember { mutableStateOf(name) }
        AlertDialog(onDismissRequest = { renaming = false }, title = { Text("Name your Guard") },
            text = { OutlinedTextField(draft, { draft = it.take(20) }, singleLine = true) },
            confirmButton = { TextButton({ name = draft.ifBlank { "Porter" }; store.keeperName = name; renaming = false }) { Text("Save") } },
            dismissButton = { TextButton({ renaming = false }) { Text("Cancel") } })
    }
}

@Composable
fun AiPanel(store: Store) {
    val c = LocalContext.current.applicationContext
    var installed by remember { mutableStateOf(LocalAI.installed(c)) }
    var copied by remember { mutableLongStateOf(-1L) }
    var on by remember { mutableStateOf(store.useAI) }
    var error by remember { mutableStateOf("") }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            copied = 0L
            error = ""
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            kotlin.concurrent.thread {
                var shown = 0L
                val ok = LocalAI.import(c, uri) { n -> if (n - shown > 20_000_000) { shown = n; main.post { copied = n } } }
                main.post { copied = -1L; installed = LocalAI.installed(c); if (!ok) error = LocalAI.lastError }
            }
        }
    }
    Panel(2) {
        Heading("On-device AI")
        Text(if (installed) "Model ready (${LocalAI.file(c).length() / 1_000_000} MB). Nothing leaves your phone."
            else "Import a .litertlm model file to give your Guard a real brain.", color = Dim)
        if (copied >= 0) {
            Text("Copying ${copied / 1_000_000} MB. Stay on this screen.")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else Button({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text(if (installed) "Replace model" else "Import AI model") }
        if (installed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use AI for decisions", Modifier.weight(1f))
                Switch(on, { on = it; store.useAI = it; if (!it) LocalAI.release() })
            }
            TextButton({ LocalAI.release(); LocalAI.file(c).delete(); installed = false }) { Text("Remove model", color = Dim) }
        }
        val problem = error.ifEmpty { LocalAI.lastError }
        if (problem.isNotEmpty()) Text(problem, color = look.second, fontSize = 13.sp)
    }
}
