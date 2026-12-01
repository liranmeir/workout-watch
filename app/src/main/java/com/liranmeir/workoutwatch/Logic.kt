package com.liranmeir.workoutwatch

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

/* Pure helpers, unit-tested in src/test. */

/** Seconds → "m:ss". */
fun fmtClock(seconds: Long): String {
    val t = max(0L, seconds)
    return "${t / 60}:${(t % 60).toString().padStart(2, '0')}"
}

/** 45.0 → "45", 47.5 → "47.5". */
fun fmtWeight(w: Double?): String {
    if (w == null) return "–"
    val r = round(w * 10) / 10
    return if (r == floor(r)) r.toLong().toString() else r.toString()
}

/** Plate-sized jumps for heavy loads (barbell, machines), 1 kg for light dumbbells. */
fun weightStep(w: Double?): Double = if ((w ?: 0.0) >= 20.0) 2.5 else 1.0

fun bumpWeight(w: Double?, up: Boolean): Double {
    val cur = w ?: 0.0
    val next = if (up) cur + weightStep(cur) else cur - weightStep(cur - 0.001)
    return max(0.0, round(next * 10) / 10)
}

/**
 * The step to show after [current]: the next undone one after it, else the first undone one
 * before it (a skipped set), else -1 when everything is done.
 */
fun nextUndone(done: List<Boolean>, current: Int): Int {
    for (i in current + 1 until done.size) if (!done[i]) return i
    for (i in 0 until minOf(current + 1, done.size)) if (!done[i]) return i
    return -1
}

/** "סט 2/3 · 8–10" or just the reps for a checklist item. */
fun stepSubtitle(setNumber: Int, totalSets: Int, reps: String, isCheck: Boolean): String {
    val r = reps.trim()
    if (isCheck) return r
    val set = "סט $setNumber/$totalSets"
    return if (r.isEmpty()) set else "$set · $r"
}
