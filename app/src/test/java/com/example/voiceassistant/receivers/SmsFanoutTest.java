package com.example.voiceassistant.receivers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** The one SMS receiver's fan-out: fixed order, one failure can't stop the others, goAsync held until the last hold is done. */
public class SmsFanoutTest {
    private final List<String> calls = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final AtomicInteger asyncStarted = new AtomicInteger();
    private final AtomicInteger finished = new AtomicInteger();

    private final Supplier<Runnable> goAsync = () -> {
        asyncStarted.incrementAndGet();
        return finished::incrementAndGet;
    };

    private SmsFanout.Entry<Object, String> plain(String name) {
        return new SmsFanout.Entry<>(name, (c, s, hold) -> calls.add(name + ":" + s));
    }

    private void run(List<SmsFanout.Entry<Object, String>> handlers) {
        SmsFanout.dispatch(null, "hi", handlers, goAsync, (name, e) -> errors.add(name));
    }

    @Test
    public void everyHandlerGetsTheSameMessageInOrder() {
        run(Arrays.asList(plain("a"), plain("b"), plain("c")));
        assertEquals(Arrays.asList("a:hi", "b:hi", "c:hi"), calls);
        assertEquals("no hold, no goAsync", 0, asyncStarted.get());
        assertEquals(0, finished.get());
    }

    @Test
    public void aThrowingHandlerDoesNotStopTheOthers() {
        SmsFanout.Entry<Object, String> bad = new SmsFanout.Entry<>("bad", (c, s, hold) -> {
            calls.add("bad");
            throw new IllegalStateException("boom");
        });
        SmsFanout.Entry<Object, String> linkage = new SmsFanout.Entry<>("link", (c, s, hold) -> {
            throw new NoClassDefFoundError("x");
        });
        run(Arrays.asList(plain("a"), bad, linkage, plain("c")));
        assertEquals(Arrays.asList("a:hi", "bad", "c:hi"), calls);
        assertEquals(Arrays.asList("bad", "link"), errors);
    }

    @Test
    public void broadcastIsFinishedOnceAfterTheLastHold() {
        List<Runnable> later = new ArrayList<>();
        SmsFanout.Entry<Object, String> slow1 = new SmsFanout.Entry<>("s1", (c, s, hold) -> later.add(hold.get()));
        SmsFanout.Entry<Object, String> slow2 = new SmsFanout.Entry<>("s2", (c, s, hold) -> later.add(hold.get()));
        run(Arrays.asList(slow1, plain("a"), slow2));
        assertEquals("one goAsync for all handlers", 1, asyncStarted.get());
        assertEquals(0, finished.get());
        later.get(1).run();
        assertEquals(0, finished.get());
        later.get(1).run(); // a second run of the same release is ignored
        assertEquals(0, finished.get());
        later.get(0).run();
        assertEquals(1, finished.get());
        later.get(0).run();
        assertEquals(1, finished.get());
    }

    @Test
    public void holdsReleasedBeforeTheLoopEndsStillFinishOnlyAfterAllHandlersRan() {
        SmsFanout.Entry<Object, String> quick = new SmsFanout.Entry<>("q", (c, s, hold) -> hold.get().run());
        SmsFanout.Entry<Object, String> check = new SmsFanout.Entry<>("check", (c, s, hold) -> calls.add("finished=" + finished.get()));
        run(Arrays.asList(quick, check));
        assertEquals(Arrays.asList("finished=0"), calls);
        assertEquals(1, finished.get());
    }

    @Test
    public void aHandlerThatThrowsAfterHoldingDoesNotKeepTheBroadcastOpen() {
        List<Runnable> later = new ArrayList<>();
        SmsFanout.Entry<Object, String> bad = new SmsFanout.Entry<>("bad", (c, s, hold) -> {
            later.add(hold.get());
            throw new RuntimeException("rejected");
        });
        run(Arrays.asList(bad, plain("a")));
        assertEquals(Arrays.asList("a:hi"), calls);
        assertEquals(1, finished.get());
        later.get(0).run(); // its own late release changes nothing
        assertEquals(1, finished.get());
    }

    @Test
    public void goAsyncFailingStillRunsTheWork() {
        SmsFanout.Entry<Object, String> slow = new SmsFanout.Entry<>("s", (c, s, hold) -> {
            hold.get().run();
            calls.add("ran");
        });
        SmsFanout.dispatch(null, "hi", Arrays.asList(slow, plain("a")), () -> {
            throw new IllegalStateException("not in onReceive");
        }, (name, e) -> errors.add(name));
        assertEquals(Arrays.asList("ran", "a:hi"), calls);
        assertTrue(errors.isEmpty());
    }

    @Test
    public void inboxOrderIsFindPhoneFirst() {
        List<String> names = new ArrayList<>();
        for (SmsFanout.Entry<?, ?> e : SmsInbox.HANDLERS) names.add(e.name);
        assertEquals(Arrays.asList("findphone", "callreply", "ledger", "insights"), names);
    }
}
