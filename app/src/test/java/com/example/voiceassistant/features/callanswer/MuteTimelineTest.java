package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MuteTimelineTest {
    static class Fake implements MuteTimeline.Control {
        boolean muted;
        boolean throwOnSet;
        final List<String> calls = new ArrayList<>();

        Fake(boolean initially) {
            muted = initially;
        }

        public boolean isMuted() {
            return muted;
        }

        public void setMuted(boolean m) {
            if (throwOnSet) throw new IllegalStateException("boom");
            calls.add(m ? "mute" : "unmute");
            muted = m;
        }
    }

    private final List<Long> pads = new ArrayList<>();

    private MuteTimeline make(Fake f) {
        return new MuteTimeline(f, pads::add, MuteTimeline.PAD_MS);
    }

    @Test
    public void mutedFromAnswerAndOpenOnlyInsideSpeech() {
        Fake f = new Fake(false);
        MuteTimeline t = make(f);
        assertTrue(t.begin());
        assertTrue(f.muted);
        t.speakStart();
        assertFalse(f.muted);
        t.speakEnd();
        assertTrue(f.muted);
        t.speakStart();
        t.speakEnd();
        t.restore();
        assertEquals("mute,unmute,mute,unmute,mute,unmute", String.join(",", f.calls));
        assertFalse("owner's original state back", f.muted);
        assertEquals(2, pads.size());
        assertEquals(150L, (long) pads.get(0));
    }

    @Test
    public void ownersOwnMuteIsRestoredEvenWhenAlreadyMuted() {
        Fake f = new Fake(true);
        MuteTimeline t = make(f);
        t.begin();
        t.speakStart();
        t.speakEnd();
        t.restore();
        assertTrue(f.muted);
    }

    @Test
    public void callerHangsUpWhileSpeakingStillRestores() {
        Fake f = new Fake(false);
        MuteTimeline t = make(f);
        t.begin();
        t.speakStart();
        // hang-up: the speech never reports done; the flow's finally restores
        t.restore();
        assertFalse(f.muted);
        assertFalse(t.active());
        t.speakStart(); // late callbacks after restore do nothing
        assertFalse(f.muted);
        t.speakEnd();
        assertFalse(f.muted);
    }

    @Test
    public void restoreIsIdempotent() {
        Fake f = new Fake(false);
        MuteTimeline t = make(f);
        t.begin();
        t.restore();
        int n = f.calls.size();
        t.restore();
        assertEquals(n, f.calls.size());
    }

    @Test
    public void exceptionsNeverEscape() {
        Fake f = new Fake(false);
        MuteTimeline t = make(f);
        f.throwOnSet = true;
        assertFalse(t.begin());
        t.speakStart();
        t.speakEnd();
        t.restore();
        f.throwOnSet = false;
        assertFalse(f.muted);
    }

    @Test
    public void speakEndWithoutStartDoesNothing() {
        Fake f = new Fake(false);
        MuteTimeline t = make(f);
        t.begin();
        t.speakEnd();
        assertEquals(1, f.calls.size());
        assertTrue(pads.isEmpty());
    }
}
