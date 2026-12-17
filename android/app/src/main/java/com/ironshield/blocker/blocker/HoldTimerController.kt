package com.ironshield.blocker.blocker

/**
 * Pure state machine governing the strict 5+ minute continuous Hold-to-Unlock button.
 * Releasing the finger, dragging outside the hold circle, or losing focus/backgrounding
 * immediately resets elapsed progress to 0ms.
 */
class HoldTimerController(
    requiredDurationSeconds: Int = MIN_HOLD_SECONDS
) {
    companion object {
        const val MIN_HOLD_SECONDS = 300 // Mandatory 5-minute floor
        const val MAX_HOLD_SECONDS = 1800
    }

    val requiredDurationMs: Long =
        requiredDurationSeconds.coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS) * 1000L

    var isHolding: Boolean = false
        private set

    var isCompleted: Boolean = false
        private set

    var holdStartElapsedMs: Long = 0L
        private set

    var currentElapsedMs: Long = 0L
        private set

    var lastResetReason: String? = null
        private set

    var resetCount: Int = 0
        private set

    fun onPressStart(nowElapsedMs: Long) {
        if (isCompleted) return
        isHolding = true
        holdStartElapsedMs = nowElapsedMs
        currentElapsedMs = 0L
        lastResetReason = null
    }

    fun onTick(nowElapsedMs: Long): Boolean {
        if (!isHolding || isCompleted) return isCompleted
        val elapsed = (nowElapsedMs - holdStartElapsedMs).coerceAtLeast(0L)
        currentElapsedMs = elapsed.coerceAtMost(requiredDurationMs)
        if (elapsed >= requiredDurationMs) {
            isCompleted = true
            isHolding = false
            return true
        }
        return false
    }

    fun onCancel(reason: String) {
        if (isCompleted) return
        if (isHolding) {
            resetCount++
            lastResetReason = reason
        }
        isHolding = false
        holdStartElapsedMs = 0L
        currentElapsedMs = 0L
    }

    val progress: Float
        get() = (currentElapsedMs.toFloat() / requiredDurationMs.toFloat()).coerceIn(0f, 1f)

    val remainingMs: Long
        get() = (requiredDurationMs - currentElapsedMs).coerceAtLeast(0L)

    fun formattedRemaining(): String {
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return String.format("%02d:%02d", minutes, seconds)
    }

    fun motivationalPrompt(): String {
        val elapsedSec = currentElapsedMs / 1000L
        return when {
            !isHolding -> "Halte den Knopf ununterbrochen für ${requiredDurationMs / 60_000L} Minuten gedrückt. Loslassen setzt sofort auf 00:00 zurück."
            elapsedSec < 30 -> "Bleib ruhig. Atme tief durch – warum wolltest du diesen Schutz eigentlich aktivieren?"
            elapsedSec < 90 -> "Ein Impuls dauert meist nur wenige Minuten. Lass los und schütze deine Ziele."
            elapsedSec < 150 -> "Du hast es schon so weit geschafft. Ist dieser Moment es wirklich wert?"
            elapsedSec < 210 -> "Halbzeit überschritten. Jeder Moment, in dem du loslässt, ist ein Sieg für deine Disziplin."
            elapsedSec < 270 -> "Letzte Chance: Lass los und bleib geschützt!"
            else -> "Fast abgelaufen. Überlege ein letztes Mal, ob du wirklich entsperren willst."
        }
    }
}
