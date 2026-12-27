package com.example.roman24hclock.provider;

import java.util.function.Supplier;

/** Process-local policy. The factory only allocates a promise. Never run I/O under this monitor. */
public final class RefreshGate<T> {
    public static final long COOLDOWN_MS = 60_000, INFO_MS = 5_000, TOTAL_MS = 7_000;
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

        private Ticket(long cycle, T promise, boolean owner, Event event) {
            this.cycle = cycle;
            this.promise = promise;
            this.owner = owner;
            this.event = event;
        }
    }

    private T flight;
    private long cycle, completed, lastInfo;
    private boolean denialShown;
    private boolean manual, finished, success, progressSent, cooldownSent, informed;

    public synchronized boolean refreshing() { return manual; }

    public synchronized boolean cooling(long now) {
        return finished && now >= completed && now - completed < COOLDOWN_MS;
    }

    // Absorb redraws from the terminal update without imposing the entire manual cooldown
    // on ordinary periodic callbacks.
    public synchronized boolean renderOnly(long now) {
        return finished && now >= completed && now - completed < TOTAL_MS;
    }

    public synchronized Ticket<T> automatic(Supplier<T> factory) {
        boolean owner = flight == null;
        if (owner) flight = factory.get();
        return new Ticket<>(cycle, flight, owner, Event.SILENT);
    }

    private boolean allowInfo(long now) {
        if (informed && now >= lastInfo && now - lastInfo < INFO_MS) return false;
        lastInfo = now;
        informed = true;
        return true;
    }

    public synchronized Ticket<T> tap(long now, boolean permitted, Supplier<T> factory) {
        Event event = Event.SILENT;
        if (manual) {
            if (!progressSent && allowInfo(now)) {
                progressSent = true;
                event = Event.IN_PROGRESS;
            }
        } else if (!permitted) {
            if (!denialShown && allowInfo(now)) {
                denialShown = true;
                event = Event.DENIED;
            }
        } else if (cooling(now)) {
            if (!cooldownSent && now - completed >= INFO_MS && allowInfo(now)) {
                cooldownSent = true;
                event = success ? Event.ALREADY_UPDATED : Event.WAIT;
            }
        } else {
            boolean owner = flight == null;
            if (owner) flight = factory.get();
            denialShown = false;
            manual = true;
            finished = progressSent = cooldownSent = informed = false;
            return new Ticket<>(++cycle, flight, owner, Event.UPDATING);
        }
        return new Ticket<>(cycle, null, false, event);
    }

    public synchronized void release(T promise) {
        if (promise == flight) flight = null;
    }

    public synchronized boolean finish(long id, long now, Event result) {
        if (!manual || id != cycle) return false;
        manual = false;
        finished = true;
        denialShown = result == Event.DENIED;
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

    public static boolean sameBucket(double a, double b) {
        return Math.round(a * BUCKET_SCALE) == Math.round(b * BUCKET_SCALE);
    }
}
