package com.example.roman24hclock.provider;

import static com.example.roman24hclock.provider.RefreshGate.Event.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class GateChecks {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public void orderAndCooldown() {
        RefreshGate<Object> g = new RefreshGate<>();
        var a = g.tap(0, true, Object::new);
        check(a.owner && a.event == UPDATING);
        check(g.automatic(Object::new).promise == a.promise);
        check(g.tap(1,true,Object::new).event == IN_PROGRESS);
        check(g.tap(6000,true,Object::new).event == SILENT);
        g.release(a.promise);
        check(g.finish(a.cycle,6900,UPDATED));
        check(!g.accepts(a.cycle,IN_PROGRESS) && !g.accepts(a.cycle,UPDATING));
        check(g.renderOnly(6901) && !g.renderOnly(13900) && g.cooling(13900));
        check(g.tap(6901,true,Object::new).event == SILENT);
        check(g.tap(11900,true,Object::new).event == ALREADY_UPDATED);
        check(g.tap(66899,true,Object::new).event == SILENT);
        var b = g.tap(66900,true,Object::new);
        check(b.owner && !g.accepts(a.cycle,UPDATED));
        check(!g.finish(a.cycle,67000,UNAVAILABLE));
        check(g.refreshing());
    }

    public void autoFirstAndTimeout() {
        RefreshGate<Object> g = new RefreshGate<>();
        check(g.tap(0,false,Object::new).event == DENIED && !g.refreshing());
        check(g.tap(6000,false,Object::new).event == SILENT);
        var a = g.automatic(Object::new);
        var b = g.tap(1,true,Object::new);
        check(!b.owner && a.promise == b.promise);
        check(g.finish(b.cycle,7001,TIMEOUT));
        check(g.automatic(Object::new).promise == a.promise);
        g.release(a.promise);
        check(g.tap(12001,true,Object::new).event == WAIT);
        check(g.tap(18000,true,Object::new).event == SILENT);
        check(g.tap(67001,true,Object::new).owner);
    }

    public void simultaneousOwners() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            var g = new RefreshGate<Object>();
            var count = new AtomicInteger();
            var start = new CountDownLatch(1);
            var tasks = new java.util.ArrayList<Future<?>>();
            for (int i=0; i<64; i++) {
                boolean manual = (i % 2 == 0);
                tasks.add(pool.submit(() -> {
                    start.await();
                    var t = manual ? g.tap(0,true,Object::new) : g.automatic(Object::new);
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
        check(RefreshGate.sameBucket(1.001,1.004));
        check(!RefreshGate.sameBucket(1.00499,1.00501));
    }
}
