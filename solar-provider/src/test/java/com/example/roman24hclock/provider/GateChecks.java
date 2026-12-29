package com.example.roman24hclock.provider;

import static com.example.roman24hclock.provider.RefreshGate.Event.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class GateChecks {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public void orderAndCooldown() {
        RefreshGate<Object> g = new RefreshGate<>();
        var a = g.tap(0, true, Object::new);
        check(a.owner && a.event == UPDATING && a.cooldownRemainingMs == 0);
        check(g.automatic(Object::new).promise == a.promise);

        // Bounce (< 350ms) is absorbed; every deliberate tap notifies IN_PROGRESS without extra acquisition.
        check(g.tap(349, true, Object::new).event == SILENT);
        var p1 = g.tap(350, true, Object::new);
        check(p1.event == IN_PROGRESS && !p1.owner && p1.promise == null);
        check(g.tap(699, true, Object::new).event == SILENT);
        check(g.tap(700, true, Object::new).event == IN_PROGRESS);
        check(g.tap(6000, true, Object::new).event == IN_PROGRESS);

        g.release(a.promise);
        check(g.finish(a.cycle, 6900, UPDATED));
        // Late non-terminal events cannot overwrite terminal results.
        check(!g.accepts(a.cycle, IN_PROGRESS) && !g.accepts(a.cycle, UPDATING));
        check(g.accepts(a.cycle, UPDATED));
        check(g.renderOnly(6901) && !g.renderOnly(13900) && g.cooling(13900));

        // Every deliberate tap during the 60s cooldown emits ALREADY_UPDATED with exact remaining ms.
        var c1 = g.tap(6901, true, Object::new);
        check(c1.event == ALREADY_UPDATED && !c1.owner && c1.promise == null && c1.cooldownRemainingMs == 59_999);
        check(g.tap(7250, true, Object::new).event == SILENT);
        var c2 = g.tap(7251, true, Object::new);
        check(c2.event == ALREADY_UPDATED && c2.cooldownRemainingMs == 59_649);
        var c3 = g.tap(24900, true, Object::new);
        check(c3.event == ALREADY_UPDATED && c3.cooldownRemainingMs == 42_000);
        var c4 = g.tap(66899, true, Object::new);
        check(c4.event == ALREADY_UPDATED && c4.cooldownRemainingMs == 1);

        // Cooldown expires at 66900: new acquisition starts and stale cycle events are rejected.
        var b = g.tap(66900, true, Object::new);
        check(b.owner && b.event == UPDATING && b.cooldownRemainingMs == 0);
        check(!g.accepts(a.cycle, UPDATED) && !g.accepts(a.cycle, ALREADY_UPDATED));
        check(!g.finish(a.cycle, 67000, UNAVAILABLE));
        check(g.refreshing());
    }

    public void autoFirstAndTimeout() {
        RefreshGate<Object> g = new RefreshGate<>();
        check(g.tap(0, false, Object::new).event == DENIED && !g.refreshing());
        check(g.tap(349, false, Object::new).event == SILENT);
        check(g.tap(350, false, Object::new).event == DENIED && !g.refreshing());

        var a = g.automatic(Object::new);
        var b = g.tap(351, true, Object::new);
        check(!b.owner && a.promise == b.promise && b.event == UPDATING);
        check(g.finish(b.cycle, 7001, TIMEOUT));
        check(g.automatic(Object::new).promise == a.promise);
        g.release(a.promise);

        var w1 = g.tap(7351, true, Object::new);
        check(w1.event == WAIT && !w1.owner && w1.promise == null && w1.cooldownRemainingMs == 59_650);
        var w2 = g.tap(25001, true, Object::new);
        check(w2.event == WAIT && w2.cooldownRemainingMs == 42_000);
        var w3 = g.tap(40000, true, Object::new);
        check(w3.event == WAIT && w3.cooldownRemainingMs == 27_001);
        check(g.tap(67001, true, Object::new).owner);
    }

    public void simultaneousOwners() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            var g = new RefreshGate<Object>();
            var count = new AtomicInteger();
            var start = new CountDownLatch(1);
            var tasks = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < 64; i++) {
                boolean manual = (i % 2 == 0);
                tasks.add(pool.submit(() -> {
                    start.await();
                    var t = manual ? g.tap(0, true, Object::new) : g.automatic(Object::new);
                    if (t.owner) count.incrementAndGet();
                    return null;
                }));
            }
            start.countDown();
            for (var f : tasks) f.get(5, TimeUnit.SECONDS);
            check(count.get() == 1);
        } finally { pool.shutdownNow(); }
    }

    public void boundary() {
        check(RefreshGate.sameBucket(1.001, 1.004));
        check(!RefreshGate.sameBucket(1.00499, 1.00501));
        check(RefreshGate.remainingSeconds(-10) == 0);
        check(RefreshGate.remainingSeconds(0) == 0);
        check(RefreshGate.remainingSeconds(1) == 1);
        check(RefreshGate.remainingSeconds(1000) == 1);
        check(RefreshGate.remainingSeconds(1001) == 2);
        check(RefreshGate.remainingSeconds(41001) == 42);
        check(RefreshGate.remainingSeconds(42000) == 42);
        check(RefreshGate.remainingSeconds(60000) == 60);
    }
}