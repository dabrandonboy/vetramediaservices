package com.nightstand.launcher.core

/**
 * Decides when the screen on the stand goes dark.
 *
 * Dark means every pixel black, which on an OLED panel means switched off: it can't wear, and it
 * gives no light. The touch layer stays awake, so one tap brings the picture back at once.
 */
object ScreenRest {
    /** What the setting steps through, in minutes. The last one never goes dark. */
    val CHOICES = listOf(1, 5, 10, 30, 60, NEVER)
    const val NEVER = 0

    /**
     * @param wokeAt when something last woke the screen, or null if it was sent to rest by hand
     * @param urgent something the person should see, even if they haven't touched the screen
     */
    fun lit(nowMs: Long, wokeAt: Long?, minutes: Int, dawning: Boolean, urgent: Boolean): Boolean = when {
        dawning || urgent -> true
        wokeAt == null -> false
        minutes == NEVER -> true
        else -> nowMs - wokeAt < minutes * 60_000L
    }

    fun step(minutes: Int, by: Int): Int {
        val at = CHOICES.indexOf(minutes).takeIf { it >= 0 } ?: CHOICES.indexOf(10)
        return CHOICES[(at + by).coerceIn(CHOICES.indices)]
    }
}

/** "in 8 hr 21 min" */
fun untilLabel(nowMs: Long, thenMs: Long): String {
    val minutes = ((thenMs - nowMs + 59_999) / 60_000).coerceAtLeast(0)
    val hours = minutes / 60
    return when {
        minutes == 0L -> "now"
        hours == 0L -> "in $minutes min"
        minutes % 60 == 0L -> "in $hours hr"
        else -> "in $hours hr ${minutes % 60} min"
    }
}
