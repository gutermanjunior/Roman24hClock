package com.example.roman24hclock.provider

import com.example.roman24hclock.provider.RefreshGate.Event
import com.example.roman24hclock.solar.Coordinates
import com.google.android.gms.tasks.CancellationToken
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ManualRefreshTest {
    private val now = 10_000_000L
    private fun fix(age: Long, lon: Double = 0.0) = LocationSnapshot(
        Coordinates(0.0, lon), null, "test", now - age, 1L, 1, now
    )

    @Test fun checkFixTimes() {
        assertFalse(LocationPolicyEngine.acceptFix(0, now, 1, 1, 100))
        assertFalse(LocationPolicyEngine.acceptFix(now, now, 2, 1, 100))
        assertFalse(LocationPolicyEngine.acceptFix(now, now, 1, 101_000_001, 100))
        assertTrue(LocationPolicyEngine.acceptFix(now - 100, now, 1, 100_000_001, 100))
    }

    @Test fun truthfulOutcomes() {
        val old = fix(600_000)
        assertEquals(Event.UNAVAILABLE, FixResult(Origin.NO_FIX).event(old, now))
        assertEquals(Event.UNAVAILABLE, FixResult(Origin.RECENT_FIX, old).event(old, now))
        assertEquals(Event.RECENT, FixResult(Origin.RECENT_FIX, fix(300_000)).event(null, now))
        assertEquals(Event.UNCHANGED, FixResult(Origin.NEW_FIX, fix(0, 0.001)).event(old, now))
        assertEquals(Event.UPDATED, FixResult(Origin.NEW_FIX, fix(0, 0.02)).event(old, now))
        assertEquals(Event.DENIED, FixResult(Origin.DENIED).event(old, now))
        assertEquals(Event.DISABLED, FixResult(Origin.DISABLED).event(old, now))
    }

    @Test fun timeoutCancelsActualTokenPassedToFakeProvider() = runTest {
        val a = Acquisition()
        val ticket = a.gate.tap(0, true) { CompletableDeferred<FixResult>() }
        lateinit var received: CancellationToken
        val result = a.run(ticket, RefreshGate.TOTAL_MS) {
            withLocationToken { token ->
                received = token
                assertFalse(token.isCancellationRequested)
                awaitCancellation()
            }
        }
        assertEquals(Origin.TIMEOUT, result.origin)
        assertTrue(received.isCancellationRequested)
        assertTrue(ticket.promise.isCompleted)
        assertTrue(a.gate.finish(ticket.cycle, 7000, Event.TIMEOUT))
        assertFalse(a.gate.refreshing())
    }

    @Test fun manualTimeoutDoesNotCancelAutoOwner() = runTest {
        val a = Acquisition()
        val auto = a.gate.automatic { CompletableDeferred<FixResult>() }
        val input = CompletableDeferred<FixResult>()
        val owner = async(start = CoroutineStart.UNDISPATCHED) { a.run(auto, 10000) { input.await() } }
        val manual = a.gate.tap(0, true) { CompletableDeferred<FixResult>() }
        assertFalse(manual.owner)
        assertEquals(Origin.TIMEOUT, a.run(manual, 7000) { error("duplicate") }.origin)
        assertTrue(owner.isActive)
        input.complete(FixResult(Origin.NEW_FIX, fix(0)))
        assertEquals(Origin.NEW_FIX, owner.await().origin)
    }

    @Test fun cancellingOwnerReleasesFollowersAndToken() = runTest {
        val a = Acquisition()
        val first = a.gate.automatic { CompletableDeferred<FixResult>() }
        lateinit var received: CancellationToken
        val owner = async(start = CoroutineStart.UNDISPATCHED) {
            a.run(first, 7000) {
                withLocationToken { token ->
                    received = token
                    awaitCancellation()
                }
            }
        }
        val other = a.gate.automatic { CompletableDeferred<FixResult>() }
        owner.cancelAndJoin()
        assertTrue(received.isCancellationRequested)
        assertEquals(Origin.CANCELLED, a.run(other, 500) { error("duplicate") }.origin)
        assertTrue(a.gate.automatic { CompletableDeferred<FixResult>() }.owner)
    }
}
