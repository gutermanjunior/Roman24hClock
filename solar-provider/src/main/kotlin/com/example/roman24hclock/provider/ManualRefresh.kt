package com.example.roman24hclock.provider

import com.example.roman24hclock.provider.RefreshGate.Event
import com.google.android.gms.tasks.CancellationToken
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

internal typealias Flight = CompletableDeferred<FixResult>
internal typealias Ticket = RefreshGate.Ticket<Flight>

internal enum class Origin { NEW_FIX, RECENT_FIX, NO_FIX, TIMEOUT, DENIED, DISABLED, CANCELLED }

internal data class FixResult(val origin: Origin, val fix: LocationSnapshot? = null) {
    fun event(previous: LocationSnapshot?, now: Long): Event {
        return when (origin) {
            Origin.DENIED -> Event.DENIED
            Origin.DISABLED -> Event.DISABLED
            Origin.TIMEOUT -> Event.TIMEOUT
            Origin.NO_FIX, Origin.CANCELLED -> Event.UNAVAILABLE
            else -> {
                val position = fix ?: return Event.UNAVAILABLE
                val age = LocationPolicyEngine.calculateFixAgeMs(position.fixEpochMs, now)
                if (age !in 0L..RefreshGate.RECENT_MS) return Event.UNAVAILABLE
                val old = previous?.coordinates
                val new = position.coordinates
                when {
                    old != null && RefreshGate.sameBucket(old.latitude, new.latitude) &&
                        RefreshGate.sameBucket(old.longitude, new.longitude) -> Event.UNCHANGED
                    origin == Origin.RECENT_FIX -> Event.RECENT
                    else -> Event.UPDATED
                }
            }
        }
    }
}

// The very token handed to Play services is cancelled even when Task.await() is interrupted.
internal suspend fun <T> withLocationToken(request: suspend (CancellationToken) -> T): T {
    val source = CancellationTokenSource()
    try {
        return request(source.token)
    } finally {
        source.cancel()
    }
}

internal class Acquisition {
    val gate = RefreshGate<Flight>()

    suspend fun run(ticket: Ticket, budgetMs: Long, acquire: suspend () -> FixResult): FixResult {
        val promise = requireNotNull(ticket.promise)
        val timeout = FixResult(Origin.TIMEOUT)
        if (!ticket.owner) return withTimeoutOrNull(budgetMs) { promise.await() } ?: timeout
        try {
            currentCoroutineContext().ensureActive()
            val result = withTimeoutOrNull(budgetMs) { acquire() } ?: timeout
            promise.complete(result)
            return result
        } finally {
            // No suspending cleanup. Followers survive cancellation of the initiating component.
            promise.complete(FixResult(Origin.CANCELLED))
            gate.release(promise)
        }
    }
}
