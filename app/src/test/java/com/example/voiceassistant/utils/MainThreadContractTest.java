package com.example.voiceassistant.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Batch 15 (meeting 2026-12-02, action 7): ConversationState is main thread only. Off the main thread a permit is refused, at
 * grant and at use, with a loud log line, instead of acting. Plain JVM tests (no Android looper) count as the main thread.
 */
public class MainThreadContractTest {
    private final ConversationState s = ConversationState.forTests(() -> 1_000_000L);
    private final Object handler = new Object();
    private boolean main = true;

    private ConversationState.Claim confirm() {
        s.setMainThreadCheckForTests(() -> main);
        s.prepare(ConversationState.Spec.confirm("message"));
        return s.open(handler, "Send it?");
    }

    @Test
    public void plainJvmTestsCountAsTheMainThread() {
        assertTrue(ConversationState.androidMainThread());
        assertTrue(s.onMainThread());
    }

    @Test
    public void noPermitIsGrantedOffTheMainThread() {
        ConversationState.Claim c = confirm();
        main = false;
        ConversationState.Permit[] got = new ConversationState.Permit[1];
        s.deliver(c, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNull(got[0]);
        assertFalse(s.mayAct("message"));
        assertNull("standing permit", s.standing("message"));
        assertTrue(s.log().toString(), s.log().toString().contains("OFF MAIN THREAD"));
    }

    @Test
    public void aPermitUsedOffTheMainThreadIsRefused() {
        ConversationState.Claim c = confirm();
        ConversationState.Permit[] got = new ConversationState.Permit[1];
        s.deliver(c, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNotNull(got[0]);
        main = false;
        assertFalse("off main: refused", got[0].use());
        main = true;
        assertTrue("back on main, still unused: the one effect may run", got[0].use());
    }

    @Test
    public void aRealBackgroundThreadIsRefused() throws InterruptedException {
        // The Android check (no looper in a plain JVM) counts every thread as main, so use a check that knows this thread.
        Thread testThread = Thread.currentThread();
        s.setMainThreadCheckForTests(() -> Thread.currentThread() == testThread);
        s.prepare(ConversationState.Spec.confirm("message"));
        ConversationState.Claim c = s.open(handler, "Send it?");
        ConversationState.Permit[] got = new ConversationState.Permit[1];
        s.deliver(c, "yes", () -> { got[0] = s.permit("message"); return true; });
        assertNotNull(got[0]);
        boolean[] used = {true};
        Thread t = new Thread(() -> used[0] = got[0].use());
        t.start();
        t.join();
        assertFalse(used[0]);
    }
}
