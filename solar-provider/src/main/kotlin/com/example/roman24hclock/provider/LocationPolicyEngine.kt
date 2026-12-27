package com.example.roman24hclock.provider

import java.util.concurrent.TimeUnit

object LocationPolicyEngine {
    fun acceptFix(epoch: Long, now: Long, elapsedNs: Long, nowNs: Long, limitMs: Long): Boolean {
        if (calculateFixAgeMs(epoch, now) !in 0L..limitMs) return false
        return elapsedNs > 0 && elapsedNs <= nowNs &&
            nowNs - elapsedNs <= TimeUnit.MILLISECONDS.toNanos(limitMs)
    }

    val CACHE_COMFORTABLE_MS = TimeUnit.HOURS.toMillis(2) // 2 hours
    val CACHE_MAX_VALIDITY_MS = TimeUnit.HOURS.toMillis(24) // 24 hours
    const val MAX_FUTURE_SKEW_MS = 5_000L // 5 seconds tolerance for small GNSS/mock clock skew

    val BACKOFF_STEPS_MS = listOf(
        TimeUnit.MINUTES.toMillis(15),
        TimeUnit.MINUTES.toMillis(30),
        TimeUnit.HOURS.toMillis(1),
        TimeUnit.HOURS.toMillis(2),
        TimeUnit.HOURS.toMillis(6)
    )

    /**
     * Calculates the age of a fix in milliseconds given current epoch time.
     * Returns -1L if fixEpochMs is invalid or beyond small future skew (clock rollback / invalid timestamp).
     * Small future skew <= 5s returns 0L age.
     */
    fun calculateFixAgeMs(fixEpochMs: Long, nowEpochMs: Long): Long {
        if (fixEpochMs <= 0L || fixEpochMs > nowEpochMs + MAX_FUTURE_SKEW_MS) {
            return -1L
        }
        if (fixEpochMs > nowEpochMs) {
            return 0L
        }
        return nowEpochMs - fixEpochMs
    }

    /**
     * Checks if a cached fix is comfortable (< 2 hours old).
     */
    fun isComfortable(fixEpochMs: Long, nowEpochMs: Long): Boolean {
        val ageMs = calculateFixAgeMs(fixEpochMs, nowEpochMs)
        return ageMs in 0L..CACHE_COMFORTABLE_MS
    }

    /**
     * Checks if a cached fix is still valid (< 24 hours old and non-negative delta).
     */
    fun isValid(fixEpochMs: Long, nowEpochMs: Long): Boolean {
        val ageMs = calculateFixAgeMs(fixEpochMs, nowEpochMs)
        return ageMs in 0L..CACHE_MAX_VALIDITY_MS
    }

    /**
     * Calculates the next backoff delay in milliseconds for a given failure step count.
     */
    fun getBackoffDelayMs(step: Int): Long {
        val index = step.coerceIn(0, BACKOFF_STEPS_MS.lastIndex)
        return BACKOFF_STEPS_MS[index]
    }
}
