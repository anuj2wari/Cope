package com.focusgate

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.delay
import kotlin.concurrent.thread

class GateService : AccessibilityService() {
    private var current = ""
    private val handler = Handler(Looper.getMainLooper())
    private var lastRecord = 0L

    // Rechecks the open app, so limits, schedules and sessions also apply mid-use.
    private val tick = object : Runnable {
        override fun run() {
            if (getSystemService(PowerManager::class.java).isInteractive) {
                if (current.isNotEmpty() && !GateActivity.showing) check(current)
                if (System.currentTimeMillis() - lastRecord > 600_000) {
                    lastRecord = System.currentTimeMillis()
                    thread { recordUsage(this@GateService, 0) }
                }
            }
            handler.postDelayed(this, 5_000)
        }
    }

    override fun onServiceConnected() { Store(this).migrate(); handler.post(tick) }
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui") return
        if (getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == pkg }) return
        if (pkg == current) return
        current = pkg
        check(pkg)
    }

    private fun check(pkg: String) {
        if (pkg == packageName) return
        val store = Store(this)
        val now = System.currentTimeMillis()
        val open = lockable(this, pkg)
        val session = store.session()
        val blocked = open && (now < store.lockedUntil(pkg) ||
            (session != null && session.pausedAt == 0L && ("*" in session.apps || pkg in session.apps) && phase(session, now).focusing))
        if (!blocked) {
            if (now < store.grantUntil(pkg)) return
            val scheduled = open && store.scheduledNow(pkg) != null
            if (!scheduled) {
                val rule = store.ruleFor(pkg) ?: return
                val usage = usageToday(this)
                val spent = if (rule.shared) rule.apps.sumOf { usage[it] ?: 0L } else usage[pkg] ?: 0L
                if (spent < rule.minutes * 60_000L) return
            }
        }
        startActivity(Intent(this, GateActivity::class.java).putExtra("pkg", pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
}

fun judge(c: Context, pkg: String, app: String, reason: String): Judgement {
    val store = Store(c)
    fun list(t: String) = t.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val mine = store.logs().filter { it.getString("app") == app }
    val today = java.time.LocalDate.now().toString()
    val used = (usageToday(c)[pkg] ?: 0L) / 60_000.0
    return Brain.judge(reason, Situation(
        pastReasons = mine.take(20).map { it.getString("reason") },
        passesToday = mine.count { it.getBoolean("allow") && it.getString("date") == today },
        maxPasses = store.maxPasses,
        overRatio = used / (store.limits()[pkg] ?: 1).coerceAtLeast(1),
        hour = java.time.LocalTime.now().hour,
        threshold = store.passMark / 100.0,
        maxMinutes = store.maxMinutes,
        allowWords = list(store.allowWords),
        denyWords = list(store.denyWords),
        taught = store.taught(),
        weights = store.weights(),
        appGood = mine.count { it.has("good") && it.getBoolean("good") },
        appRated = mine.count { it.has("good") }))
}

private const val PLEDGE = "i am choosing to waste time"

@Composable
fun RealityCheck(store: Store, pkg: String, name: String, open: () -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current
    val today = remember { (usageToday(c)[pkg] ?: 0L) / 60_000 }
    val limit = store.limits()[pkg] ?: 0
    val refused = remember { store.logs().count { it.getString("app") == name && !it.getBoolean("allow") } }
    var wait by remember { mutableIntStateOf(15) }
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (wait > 0) { delay(1000); wait-- } }
    Panel {
        Text("Reality check.", fontSize = 28.sp, color = Coral)
        Text("$today minutes on $name today. You set the limit at $limit. You, not me.", fontSize = 17.sp)
        Text("Keep this pace for a year and $name takes ${today * 365 / 60} hours. That is ${today * 365 / 60 / 24} full days of your life, spent watching other people live theirs.")
        if (refused > 1) Text("I have refused you $refused times on this app. The excuses change. The habit doesn't.")
        Text("Nothing in there is waiting for you. Your goals are.", color = Coral)
        if (wait > 0) Text("Sit with that for $wait seconds.", color = Dim)
        else {
            OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("Type: $PLEDGE") })
            Button(open, enabled = typed.trim().lowercase() == PLEDGE, modifier = Modifier.fillMaxWidth()) { Text("Open for ${store.overrideMinutes} min") }
        }
    }
}

class GateActivity : ComponentActivity() {
    companion object { @Volatile var showing = false }
    override fun onStart() { super.onStart(); showing = true }
    override fun onStop() { super.onStop(); showing = false }
    private var pkg by mutableStateOf("")

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); pkg = intent.getStringExtra("pkg") ?: pkg }

    private fun home() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pkg = intent.getStringExtra("pkg") ?: ""
        setContent {
            val name = remember(pkg) { runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg) }
            val store = remember { Store(this) }
            var reason by remember(pkg) { mutableStateOf("") }
            var verdict by remember(pkg) { mutableStateOf<Pair<Judgement, String>?>(null) }
            var busy by remember(pkg) { mutableStateOf(false) }
            var insist by remember(pkg) { mutableStateOf(false) }
            var said by remember(pkg) { mutableStateOf("") }
            var question by remember(pkg) { mutableStateOf<String?>(null) }
            val session = remember(pkg) { store.session()?.takeIf { ("*" in it.apps || pkg in it.apps) && it.pausedAt == 0L && lockable(this, pkg) && phase(it, System.currentTimeMillis()).focusing } }
            var wait by remember(pkg) { mutableIntStateOf(store.breathe) }
            val until = remember(pkg) { if (lockable(this, pkg)) store.lockedUntil(pkg) else 0L }
            val started = remember(pkg) { System.currentTimeMillis() }
            var now by remember(pkg) { mutableLongStateOf(started) }
            LaunchedEffect(pkg) { while (now < until) { delay(1000); now = System.currentTimeMillis() } }
            LaunchedEffect(pkg) { while (wait > 0) { delay(1000); wait-- } }
            LaunchedEffect(pkg) { if (store.useAI) LocalAI.warm(this@GateActivity) }
            BackHandler { home() }
            AppTheme {
                Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (session != null && until <= started) {
                        Title("Session in progress.", "$name can wait.")
                        Ring(1f, clock(phase(session, System.currentTimeMillis()).left), "left")
                        Text("End or pause the session inside COPE if this is truly needed.", color = Dim)
                    } else if (until > started) {
                        val left = (until - now).coerceAtLeast(0)
                        Title(if (left > 0) "$name is locked." else "Time's up.",
                            if (left > 0) listOf("Past you made this call. Respect it.", "Funny. You were so confident when you locked it.", "Locked means locked. Go do your work.")[store.strictness]
                            else "You waited it out. That counts.")
                        Ring(1f - left.toFloat() / (until - started), if (left > 0) clock(left) else "Done", "remaining")
                        if (left == 0L) Button({ packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }; finish() }, Modifier.fillMaxWidth()) { Text("Open $name") }
                    } else {
                        val planned = remember(pkg) { store.scheduledNow(pkg) }
                        Title(store.keeperName, if (planned != null) "${planned.name} is on." else "Take a breath, then answer.")
                        Ring(1f - wait / store.breathe.coerceAtLeast(1).toFloat(), if (wait > 0) "$wait" else "Go", if (wait > 0) "breathe" else "convince me")
                        Bubble(false, opener(store, name))
                        if (store.oneThing.isNotBlank()) Bubble(false, "You said today is about: ${store.oneThing}. Is it done?")
                        question?.let { Bubble(true, said); Bubble(false, it) }
                        Panel {
                            OutlinedTextField(reason, { reason = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Your answer") }, minLines = 3)
                            Button({
                                busy = true
                                insist = false
                                val followUp = question != null
                                val asked = if (followUp) "$said $reason" else reason
                                thread {
                                    val rule = judge(this@GateActivity, pkg, name, asked)
                                    val smart = LocalAI.judge(this@GateActivity, name, asked, rule)
                                    val j = smart?.first ?: rule
                                    val more = smart == null && !followUp && unsure(j, store, asked)
                                    if (!more && !j.crisis) store.log(name, asked, j.allow, j.features)
                                    val text = smart?.second ?: reply(store, j)
                                    if (smart == null) Thread.sleep(700)
                                    runOnUiThread {
                                        if (more) { said = asked; question = probe(store); reason = ""; verdict = null }
                                        else { said = asked; question = null; verdict = j to text }
                                        busy = false
                                    }
                                }
                            }, enabled = !busy && wait == 0 && reason.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                Text(if (busy) "Thinking..." else "Send")
                            }
                        }
                        if (insist) RealityCheck(store, pkg, name) {
                            store.log(name, "(insisted) " + said, true, override = true)
                            store.grant(pkg, store.overrideMinutes)
                            packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
                            finish()
                        }
                        verdict?.let { (j, text) ->
                            Panel {
                                Text(if (j.crisis) "I'm glad you told me." else if (j.allow) "Fine." else "No.", fontSize = 28.sp, color = if (j.allow) Sage else Coral)
                                Text(text, fontSize = 17.sp)
                                if (!j.crisis && j.why.firstOrNull() == "Decided by the AI on your phone") Text(j.why.first(), color = Dim, fontSize = 13.sp)
                                else if (!j.crisis) {
                                    Text("Approval odds: ${(j.probability * 100).toInt()}%  (needs ${store.passMark}%)", color = Dim)
                                    LinearProgressIndicator({ j.probability.toFloat() }, Modifier.fillMaxWidth())
                                    j.why.forEach { Text(it, color = Dim, fontSize = 13.sp) }
                                }
                                if (j.allow) Button({
                                    store.grant(pkg, j.minutes)
                                    packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
                                    finish()
                                }) { Text("Open for ${j.minutes} min") }
                                val today = java.time.LocalDate.now().toString()
                                val used = store.logs().count { it.optBoolean("override") && it.getString("app") == name && it.getString("date") == today }
                                if (!j.allow && !insist && store.overrideMinutes > 0 && used < store.overridesPerDay)
                                    OutlinedButton({ insist = true }, Modifier.fillMaxWidth()) { Text("I still want in") }
                            }
                        }
                    }
                    TextButton({ home() }, Modifier.fillMaxWidth()) { Text("Never mind, I have a life") }
                }
            }
        }
    }
}
