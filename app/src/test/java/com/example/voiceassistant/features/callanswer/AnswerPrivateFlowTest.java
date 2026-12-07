package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The flow with private handling and the headset speaker rule. */
public class AnswerPrivateFlowTest {
    static class PFake extends AnswerFlowTest.Fake {
        int began;
        int ended;
        boolean beginOk = true;

        @Override
        public boolean beginPrivate() {
            began++;
            return beginOk;
        }

        @Override
        public void endPrivate() {
            ended++;
        }
    }

    private static AnswerFlow.Options priv() {
        AnswerFlow.Options o = new AnswerFlow.Options();
        o.privateMode = true;
        return o;
    }

    @Test
    public void mutedFromAnswerAndRestoredOnTheNormalPath() {
        PFake f = new PFake();
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, priv());
        assertEquals(1, f.began);
        assertEquals(1, f.ended);
        assertTrue(r.heardWhileMuted);
        assertFalse(r.smsFallback);
        assertTrue(r.diag.line().contains("muted=ok"));
        assertTrue(r.diag.line().contains("micHeardWhileMuted=true"));
    }

    @Test
    public void restoredWhenTheCallerHangsUp() {
        PFake f = new PFake();
        f.hangupDuringGreeting = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, priv());
        assertTrue(r.hungUp);
        assertEquals(1, f.ended);
    }

    @Test
    public void restoredWhenSomethingThrows() {
        PFake f = new PFake() {
            @Override
            public Heard listen(long maxMs) {
                throw new IllegalStateException("boom");
            }
        };
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, priv());
        assertEquals(1, f.ended);
        assertTrue(r.diag.line().contains("error=IllegalStateException"));
    }

    @Test
    public void restoredWhenAnswerFails() {
        PFake f = new PFake();
        f.acceptOk = false;
        AnswerFlow.run(f, "Arun", false, priv());
        assertEquals(0, f.began);
        assertEquals(1, f.ended);
    }

    @Test
    public void silentMutedMicAsksForAnSmsOnAPhoneThatNeverHeardWhileMuted() {
        PFake f = new PFake();
        f.heardText = "";
        f.heardSound = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, priv());
        assertTrue(r.smsFallback);
        assertTrue(f.spoken.get(f.spoken.size() - 1).contains("send your message to Arun by SMS"));
        assertTrue(r.diag.line().contains("micHeardWhileMuted=false"));
        assertTrue(r.diag.line().contains("smsFallback=true"));
    }

    @Test
    public void silentCallerIsNotBlamedOnceTheMutedMicIsKnownToWork() {
        PFake f = new PFake();
        f.heardText = "";
        f.heardSound = false;
        AnswerFlow.Options o = priv();
        o.mutedCaptureKnownGood = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, o);
        assertFalse(r.smsFallback);
    }

    @Test
    public void loudButUnreadableCallerIsNotAnSmsFallback() {
        PFake f = new PFake();
        f.heardText = "";
        f.heardSound = true;
        assertFalse(AnswerFlow.run(f, "Arun", false, priv()).smsFallback);
    }

    @Test
    public void headsetWithUnconfirmedSpeakerHangsUpAndTexts() {
        PFake f = new PFake();
        f.speakerOk = false;
        AnswerFlow.Options o = priv();
        o.requireSpeaker = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, o);
        assertTrue(r.smsFallback);
        assertTrue(f.spoken.isEmpty());
        assertTrue(f.log.contains("end"));
        assertEquals(1, f.ended);
        assertTrue(r.diag.line().contains("speaker=unconfirmed"));
    }

    @Test
    public void speakerFailureWithoutTheHeadsetRuleStillSpeaks() {
        PFake f = new PFake();
        f.speakerOk = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, priv());
        assertFalse(r.smsFallback);
        assertFalse(f.spoken.isEmpty());
    }

    @Test
    public void oldThreeArgumentRunIsNotPrivate() {
        PFake f = new PFake();
        AnswerFlow.run(f, "Arun", false);
        assertEquals(0, f.began);
        assertEquals(1, f.ended);
    }

    @Test
    public void routeNotesReachTheDiagnosticsLine() {
        PFake f = new PFake();
        AnswerFlow.Options o = priv();
        o.notes.put("route", "voice");
        o.notes.put("reason", "smart");
        o.notes.put("noise", "-41dB");
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false, o);
        assertTrue(r.diag.line().contains("route=voice reason=smart noise=-41dB"));
    }
}
