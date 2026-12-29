package com.example.roman24hclock.provider;

import java.util.function.Supplier;

/** Process-local policy. The factory only allocates a promise. Never run I/O under this monitor. */
public final class RefreshGate<T> {
    public static final long COOLDOWN_MS = 60_000, TAP_DEBOUNCE_MS = 350, TOTAL_MS = 7_000;
    public static final long ACTIVE_MS = 5_500, CURRENT_AGE_MS = 30_000, RECENT_MS = 300_000;
    public static final long CLICK_MS = 35, BUCKET_SCALE = 100;

    public enum Event {
        UPDATING, IN_PROGRESS, UPDATED, UNCHANGED, RECENT, UNAVAILABLE, TIMEOUT,
        DENIED, DISABLED, ALREADY_UPDATED, WAIT, SILENT
    }

    public static final class Ticket<T> {
        public final long cycle;
        public final T promise;
        public final boolean owner;
        public final Event event;
        public final long cooldownRemainingMs;

        private Ticket(long cycle, T promise, boolean owner, Event event, long cooldownRemainingMs) {
            this.cycle = cycle;
            this.promise = promise;
            this.owner = owner;
            this.event = event;
            this.cooldownRemainingMs = cooldownRemainingMs;
        }
    }

    private T flight;
    private long cycle, completed, lastTap;
    private boolean manual, finished, success, tapped;

    public synchronized boolean refreshing() { return manual; }

    public synchronized boolean cooling(long now) {
        return finished && now >= completed && now - completed < COOLDOWN_MS;
    }

    public synchronized long cooldownRemainingMs(long now) {
        if (!cooling(now)) return 0L;
        return COOLDOWN_MS - (now - completed);
    }

    // Absorb redraws from the terminal update without imposing the entire manual cooldown
    // on ordinary periodic callbacks.
    public synchronized boolean renderOnly(long now) {
        return finished && now >= completed && now - completed < TOTAL_MS;
    }

    public synchronized Ticket<T> automatic(Supplier<T> factory) {
        boolean owner = flight == null;
        if (owner) flight = factory.get();
        return new Ticket<>(cycle, flight, owner, Event.SILENT, 0L);
    }

    private boolean allowTapFeedback(long now) {
        if (tapped && now >= lastTap && now - lastTap < TAP_DEBOUNCE_MS) return false;
        lastTap = now;
        tapped = true;
        return true;
    }

    public synchronized Ticket<T> tap(long now, boolean permitted, Supplier<T> factory) {
        if (manual) {
            Event event = allowTapFeedback(now) ? Event.IN_PROGRESS : Event.SILENT;
            return new Ticket<>(cycle, null, false, event, 0L);
        }
        if (!permitted) {
            Event event = allowTapFeedback(now) ? Event.DENIED : Event.SILENT;
            return new Ticket<>(cycle, null, false, event, 0L);
        }
        if (cooling(now)) {
            long remaining = cooldownRemainingMs(now);
            Event event = allowTapFeedback(now)
                ? (success ? Event.ALREADY_UPDATED : Event.WAIT)
                : Event.SILENT;
            return new Ticket<>(cycle, null, false, event, remaining);
        }
        boolean owner = flight == null;
        if (owner) flight = factory.get();
        manual = true;
        finished = false;
        lastTap = now;
        tapped = true;
        return new Ticket<>(++cycle, flight, owner, Event.UPDATING, 0L);
    }

    public synchronized void release(T promise) {
        if (promise == flight) flight = null;
    }

    public synchronized boolean finish(long id, long now, Event result) {
        if (!manual || id != cycle) return false;
        manual = false;
        finished = true;
        completed = now;
        success = result == Event.UPDATED || result == Event.UNCHANGED || result == Event.RECENT;
        return true;
    }

    /** Called on the UI thread at delivery, not when the event was posted. */
    public synchronized boolean accepts(long id, Event event) {
        if (id != cycle || event == Event.SILENT) return false;
        if (event == Event.IN_PROGRESS || event == Event.UPDATING) return manual;
        return !manual;
    }

    /** Rounds positive remaining cooldown upward to whole seconds so active cooldown never shows 0s. */
    public static int remainingSeconds(long remainingMs) {
        if (remainingMs <= 0L) return 0;
        return (int) ((remainingMs + 999L) / 1_000L);
    }

    public static boolean sameBucket(double a, double b) {
        return Math.round(a * BUCKET_SCALE) == Math.round(b * BUCKET_SCALE);
    }
}