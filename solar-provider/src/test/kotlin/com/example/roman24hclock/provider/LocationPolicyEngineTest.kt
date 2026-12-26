package com.example.roman24hclock.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class LocationPolicyEngineTest {

    @Test
    fun testFixAgeCalculation() {
        val t0 = 1_000_000_000L
        val t6MinLater = t0 + TimeUnit.MINUTES.toMillis(6)

        val ageMs = LocationPolicyEngine.calculateFixAgeMs(t0, t6MinLater)
        assertEquals(TimeUnit.MINUTES.toMillis(6), ageMs)
    }

    @Test
    fun testInvalidFixEpochMsZeroOrNegative() {
        val t0 = 1_000_000_000L
        assertEquals(-1L, LocationPolicyEngine.calculateFixAgeMs(0L, t0))
        assertEquals(-1L, LocationPolicyEngine.calculateFixAgeMs(-100L, t0))
        assertFalse(LocationPolicyEngine.isValid(0L, t0))
        assertFalse(LocationPolicyEngine.isValid(-100L, t0))
    }

    @Test
    fun testFix5h59NotRenewedByReRead() {
        val t0 = 1_000_000_000L
        val t5h59Later = t0 + TimeUnit.HOURS.toMillis(5) + TimeUnit.MINUTES.toMillis(59)

        // At 5h59, fix is no longer comfortable (<2h) but still valid (<24h)
        assertFalse("5h59 fix is not comfortable (<2h)", LocationPolicyEngine.isComfortable(t0, t5h59Later))
        assertTrue("5h59 fix is still valid (<24h)", LocationPolicyEngine.isValid(t0, t5h59Later))

        // Re-reading old cache preserves t0 as fixEpochMs (does NOT renew fix time)
        val t24h1MinLater = t0 + TimeUnit.HOURS.toMillis(24) + TimeUnit.MINUTES.toMillis(1)
        assertFalse("Re-read fix expires after 24h from original t0", LocationPolicyEngine.isValid(t0, t24h1MinLater))
    }

    @Test
    fun testNegativeDeltaClockRollback() {
        val t0 = 1_000_000_000L
        val tClockRolledBack = t0 - 10_000L // 10 seconds in the past (beyond 5s skew tolerance)

        val ageMs = LocationPolicyEngine.calculateFixAgeMs(t0, tClockRolledBack)
        assertEquals(-1L, ageMs)
        assertFalse("Rollback beyond 5s tolerance must be invalid", LocationPolicyEngine.isValid(t0, tClockRolledBack))
    }

    @Test
    fun testSmallFutureSkewTolerated() {
        val t0 = 1_000_000_000L
        val tFutureSkew = t0 + 1000L // 1 second in the future (within 5s skew tolerance)

        val ageMs = LocationPolicyEngine.calculateFixAgeMs(tFutureSkew, t0)
        assertEquals(0L, ageMs)
        assertTrue("Small future skew <= 5s must be valid", LocationPolicyEngine.isValid(tFutureSkew, t0))

        val tFutureExcessive = t0 + 6000L // 6 seconds in the future (exceeds 5s tolerance)
        assertEquals(-1L, LocationPolicyEngine.calculateFixAgeMs(tFutureExcessive, t0))
        assertFalse("Future skew > 5s must be invalid", LocationPolicyEngine.isValid(tFutureExcessive, t0))
    }

    @Test
    fun testExpirationAfter24h() {
        val t0 = 1_000_000_000L
        val t24h = t0 + TimeUnit.HOURS.toMillis(24)
        val t24h1Min = t0 + TimeUnit.HOURS.toMillis(24) + TimeUnit.MINUTES.toMillis(1)

        assertTrue("24h exact fix is valid", LocationPolicyEngine.isValid(t0, t24h))
        assertFalse("24h + 1min fix is expired", LocationPolicyEngine.isValid(t0, t24h1Min))
    }

    @Test
    fun testBackoffSequence() {
        assertEquals(TimeUnit.MINUTES.toMillis(15), LocationPolicyEngine.getBackoffDelayMs(0))
        assertEquals(TimeUnit.MINUTES.toMillis(30), LocationPolicyEngine.getBackoffDelayMs(1))
        assertEquals(TimeUnit.HOURS.toMillis(1), LocationPolicyEngine.getBackoffDelayMs(2))
        assertEquals(TimeUnit.HOURS.toMillis(2), LocationPolicyEngine.getBackoffDelayMs(3))
        assertEquals(TimeUnit.HOURS.toMillis(6), LocationPolicyEngine.getBackoffDelayMs(4))
        assertEquals(TimeUnit.HOURS.toMillis(6), LocationPolicyEngine.getBackoffDelayMs(10)) // max step capped
    }
}
