package com.focusgate

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/** One per day on the home screen. */
val JOKES = listOf(
    "Your phone will survive without you. It has been practising.",
    "Nobody on their deathbed wished for one more reel.",
    "That assignment is not going to read itself. We checked.",
    "You opened this app to be productive. Brave. Continue.",
    "The algorithm misses you. Let it suffer.",
    "Future you is watching, and they look slightly disappointed. Fix that.",
    "Drink water. You are basically a houseplant with a data plan.",
    "Motivation left on read? Start anyway.",
    "Your thumb has run a marathon. Give your brain a turn.",
    "Five more minutes is how Tuesdays disappear.",
    "You don't need a new planner. You need to do the thing.",
    "Somewhere, a book is waiting for you. Patiently. Judgementally.",
    "Sleep is free. Scrolling costs tomorrow.",
    "Main characters also do their chores. Off screen, but still.",
    "If overthinking burned calories, you'd be shredded.")

/** Shown when a focus round or session is finished. */
private val HYPE = listOf(
    "You did it! Now you gotta do more.",
    "Look at you, finishing things. Again?",
    "That round never stood a chance.",
    "Certified focused human. Stretch, then go again.",
    "Your phone is confused. Keep it that way.",
    "Legend behaviour. One more like that.",
    "Done! Your excuses have left the chat.",
    "Future you just said thank you.",
    "Brain: 1. Distractions: 0.",
    "That's how it's done. Water break, then round two.",
    "You showed up and stayed. Huge.",
    "Proof that you can. Remember this one.")

fun jokeToday() = JOKES[java.time.LocalDate.now().dayOfYear % JOKES.size]

/** Watches the running session and celebrates each finished focus round, with a new line every time. */
@Composable
fun SessionCheers() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            val s = store.session()
            var won = store.takeCheer()
            if (s != null && s.rounds > 1) {
                val p = phase(s, System.currentTimeMillis())
                val completed = if (p.focusing) p.round - 1 else p.round
                val key = "${s.start}:$completed"
                if (completed > 0 && store.lastRound != key) { store.lastRound = key; won = true }
            }
            if (won) message = HYPE[store.nextHype() % HYPE.size]
            delay(1000)
        }
    }
    message?.let { Celebration(it, 4500) { message = null } }
}
