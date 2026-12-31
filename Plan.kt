package com.focusgate

/** Rules for limits, schedules and sessions. No Android code, so it can be tested on its own. "*" means every app. */
data class Rule(val id: Long, val apps: Set<String>, val minutes: Int, val shared: Boolean, val days: Int)
data class Schedule(val id: Long, val name: String, val apps: Set<String>, val start: Int, val end: Int, val days: Int)
data class Session(val apps: Set<String>, val focus: Int, val rest: Int, val rounds: Int, val start: Long, val pausedAt: Long = 0, val pausedTotal: Long = 0)
data class Phase(val focusing: Boolean, val left: Long, val length: Long, val round: Int, val done: Boolean, val focused: Long)

val DAY_NAMES = listOf("Every day", "Weekdays", "Weekends")

/** dow: 1 is Monday, 7 is Sunday. */
fun dayMatches(days: Int, dow: Int) = when (days) { 1 -> dow <= 5; 2 -> dow >= 6; else -> true }

fun inWindow(s: Schedule, dow: Int, minute: Int): Boolean = when {
    s.start <= s.end -> dayMatches(s.days, dow) && minute >= s.start && minute < s.end
    // Overnight: the early hours belong to the day the window started.
    minute >= s.start -> dayMatches(s.days, dow)
    else -> minute < s.end && dayMatches(s.days, if (dow == 1) 7 else dow - 1)
}

fun phase(s: Session, now: Long): Phase {
    var t = ((if (s.pausedAt > 0) s.pausedAt else now) - s.start - s.pausedTotal).coerceAtLeast(0)
    val focus = s.focus * 60_000L
    val rest = s.rest * 60_000L
    var focused = 0L
    for (round in 1..s.rounds) {
        if (t < focus) return Phase(true, focus - t, focus, round, false, focused + t)
        t -= focus
        focused += focus
        if (round < s.rounds) {
            if (t < rest) return Phase(false, rest - t, rest, round, false, focused)
            t -= rest
        }
    }
    return Phase(false, 0, focus, s.rounds, true, focused)
}
