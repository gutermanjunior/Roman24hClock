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
        val tClockRolledBack = t0 - 5000L // 5 seconds in the past

        val ageMs = LocationPolicyEngine.calculateFixAgeMs(t0, tClockRolledBack)
        assertEquals(-1L, ageMs)
        assertFalse("Negative delta fix must be invalid", LocationPolicyEngine.isValid(t0, tClockRolledBack))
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
