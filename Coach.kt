package com.focusgate

/** Picks small daily tasks and learns which kinds you finish. No Android code, so it can be tested alone. */
data class Quest(val text: String, val cat: String, val level: Int, val why: String, val done: Boolean = false)

object Coach {
    val CATS = listOf("Study", "Body", "Mind", "Kindness", "Discipline", "Joy")
    // Three levels of two tasks each, easiest first.
    private val BANK = mapOf(
        "Study" to listOf("Revise yesterday's notes for 10 minutes", "Write down one thing you learned today",
            "Solve 3 practice questions without help", "Explain one concept aloud as if teaching it",
            "Do a 45 minute study session with the phone away", "Build or analyse something small with what you studied"),
        "Body" to listOf("Drink a glass of water right now", "Stretch for 3 minutes",
            "Take a 15 minute walk without your phone", "Eat one meal with no screen",
            "Exercise for 30 minutes", "Be in bed with the phone away by 11"),
        "Mind" to listOf("Sit quietly and take 10 slow breaths", "Write three things you're grateful for",
            "Meditate for 10 minutes", "Write one worry and the next step for it",
            "Spend one full hour with no social media", "Journal for 15 minutes about who you want to become"),
        "Kindness" to listOf("Thank someone sincerely", "Send a kind message to someone you miss",
            "Help at home without being asked", "Listen to someone without interrupting",
            "Forgive one small thing and let it go", "Do something helpful that nobody will know about"),
        "Discipline" to listOf("Make your bed", "Tidy your desk for 5 minutes",
            "Do the task you've been avoiding for 10 minutes", "Plan tomorrow in three lines",
            "Finish your hardest task before any entertainment", "Keep one promise to yourself from morning to night"),
        "Joy" to listOf("Laugh at something on purpose", "Play one song and do nothing else",
            "Call a friend just to chat", "Cook or draw something, badly is fine",
            "Spend 30 minutes on a hobby with no screen", "Plan one outing for this week"))
    private val HINTS = mapOf(
        "Study" to listOf("lec", "lecture", "study", "maths", "dsmp", "exam", "read", "code", "python", "class", "revise"),
        "Body" to listOf("gym", "run", "walk", "exercise", "yoga", "sleep", "water", "workout"),
        "Mind" to listOf("meditat", "journal", "breath", "gratitude"),
        "Kindness" to listOf("kind", "help", "family", "friend"),
        "Discipline" to listOf("wake", "clean", "plan", "early", "bed"),
        "Joy" to listOf("music", "draw", "paint", "cook", "play", "hobby", "dance"))

    fun category(text: String): String? {
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
        return CATS.firstOrNull { c -> HINTS.getValue(c).any { hint -> words.any { it.startsWith(hint) } } }
    }

    /** Share of this kind you finish, starting at one half until there is evidence. */
    fun rate(stats: Map<String, Pair<Int, Int>>, cat: String): Double {
        val (done, skipped) = stats[cat] ?: (0 to 0)
        return (done + 1.0) / (done + skipped + 2.0)
    }

    fun level(stats: Map<String, Pair<Int, Int>>, cat: String): Int {
        val done = stats[cat]?.first ?: 0
        return if (rate(stats, cat) < .4) 1 else (1 + done / 4).coerceAtMost(3)
    }

    fun make(cat: String, stats: Map<String, Pair<Int, Int>>, why: String, seed: Long, avoid: Set<String>): Quest {
        val level = level(stats, cat)
        val pool = BANK.getValue(cat).subList((level - 1) * 2, level * 2)
        val options = pool.filter { it !in avoid }.ifEmpty { BANK.getValue(cat).filter { it !in avoid } }.ifEmpty { pool }
        return Quest(options[java.util.Random(seed).nextInt(options.size)], cat, level, why)
    }

    /** One task you're likely to do, one where you're weakest, one for variety. */
    fun daily(habits: List<String>, stats: Map<String, Pair<Int, Int>>, day: Long, avoid: Set<String> = emptySet()): List<Quest> {
        val r = java.util.Random(day * 31 + 7)
        val liked = habits.mapNotNull { category(it) }.groupingBy { it }.eachCount()
        val strong = CATS.maxByOrNull { rate(stats, it) + (liked[it] ?: 0) * .2 }!!
        val weak = CATS.filter { it != strong }.minByOrNull { rate(stats, it) + (liked[it] ?: 0) * .2 + r.nextDouble() * .15 }!!
        val rest = CATS.filter { it != strong && it != weak }
        val other = rest[r.nextInt(rest.size)]
        return listOf(
            make(strong, stats, if (strong in liked) "Builds on your own habits" else "You tend to finish these", day, avoid),
            make(weak, stats, "Your least practised side", day + 1, avoid),
            make(other, stats, "For balance", day + 2, avoid))
    }
}
