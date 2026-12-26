package com.example.roman24hclock.provider

import java.util.concurrent.TimeUnit

object LocationPolicyEngine {
    val CACHE_COMFORTABLE_MS = TimeUnit.HOURS.toMillis(2) // 2 hours
    val CACHE_MAX_VALIDITY_MS = TimeUnit.HOURS.toMillis(24) // 24 hours

    val BACKOFF_STEPS_MS = listOf(
        TimeUnit.MINUTES.toMillis(15),
        TimeUnit.MINUTES.toMillis(30),
        TimeUnit.HOURS.toMillis(1),
        TimeUnit.HOURS.toMillis(2),
        TimeUnit.HOURS.toMillis(6)
    )

    /**
     * Calculates the age of a fix in milliseconds given current epoch time.
     * Returns -1L if fixEpochMs is invalid or in the future (clock rollback / delta negative).
     */
    fun calculateFixAgeMs(fixEpochMs: Long, nowEpochMs: Long): Long {
        if (fixEpochMs <= 0L || nowEpochMs < fixEpochMs) {
            return -1L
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
