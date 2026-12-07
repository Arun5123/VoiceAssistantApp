package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AnswerFlowTest {

    /** A scripted phone. Each call advances the clock by {@code tick} ms. */
    static class Fake implements AnswerEnv {
        long clock;
        long tick = 500;
        boolean acceptOk = true;
        boolean speakerOk = true;
        boolean volumeOk = true;
        boolean commStarts = true;
        boolean mediaStarts = true;
        boolean hangupDuringGreeting;
        boolean hangupDuringListen;
        boolean hangupDuringClosing;
        boolean active = true;
        boolean endOk = true;
        String heardText = "please call me back about the parcel";
        boolean heardSound = true;
        boolean recognizerOk = true;
        long listenTook = 6_000;
        long speakTook = 5_000;
        final List<String> log = new ArrayList<>();
        final List<String> spoken = new ArrayList<>();
        long listenMax;

        public long now() {
            return clock;
        }

        public boolean accept() {
            clock += tick;
            log.add("accept");
            return acceptOk;
        }

        public boolean callActive() {
            return active;
        }

        public boolean speakerOn() {
            log.add("speaker");
            return speakerOk;
        }

        public boolean raiseVolume() {
            log.add("volume");
            return volumeOk;
        }

        public Spoke speak(String text, boolean media) {
            log.add(media ? "speakMedia" : "speakComm");
            spoken.add(text);
            clock += speakTook;
            boolean first = spoken.size() == 1 || (spoken.size() == 2 && media);
            if (hangupDuringGreeting && first) {
                active = false;
                return new Spoke(true, false, true);
            }
            if (hangupDuringClosing && spoken.size() > 1) {
                active = false;
                return new Spoke(true, false, true);
            }
            boolean starts = media ? mediaStarts : commStarts;
            return new Spoke(starts, starts, false);
        }

        public Heard listen(long maxMs) {
            log.add("listen");
            listenMax = maxMs;
            clock += listenTook;
            if (hangupDuringListen) {
                active = false;
                return new Heard("", false, true, true);
            }
            return new Heard(heardText, heardSound, recognizerOk, false);
        }

        public boolean endCall() {
            log.add("end");
            active = false;
            return endOk;
        }

        public void restoreAudio() {
            log.add("restore");
        }

        public void pauseMic() {
            log.add("pause");
        }

        public void resumeMic() {
            log.add("resume");
        }

        public void log(String line) {
            log.add("diag");
        }
    }

    @Test
    public void happyPathRunsEveryStepInOrderAndCleansUp() {
        Fake f = new Fake();
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals("[pause, accept, speaker, volume, speakComm, listen, speakComm, end, restore, resume, diag]", f.log.toString());
        assertEquals("please call me back about the parcel", r.said);
        assertTrue(r.heardSound);
        assertFalse(r.hungUp);
        assertEquals("answered=ok speakerOn=ok volumeSet=ok ttsStarted=ok ttsDone=ok micHeard=ok textLen=36 ended=ok ttsPath=comm elapsed=16s", r.diag.line());
        assertEquals(AnswerText.greeting("Arun", false), f.spoken.get(0));
        assertEquals(AnswerText.closingHeard("Arun", false), f.spoken.get(1));
    }

    @Test
    public void callerHangsUpDuringGreetingStopsAtOnce() {
        Fake f = new Fake();
        f.hangupDuringGreeting = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(r.hungUp);
        assertFalse(f.log.contains("listen"));
        assertFalse(f.log.contains("end"));
        assertTrue(f.log.contains("restore"));
        assertTrue(f.log.contains("resume"));
        assertTrue(r.diag.line().contains("callerHungUp"));
        assertEquals(AnswerDiag.State.SKIP, r.diag.get("ended"));
    }

    @Test
    public void callerHangsUpWhileListeningKeepsNothingAndDoesNotEnd() {
        Fake f = new Fake();
        f.hangupDuringListen = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(r.hungUp);
        assertEquals(1, f.spoken.size());
        assertFalse(f.log.contains("end"));
        assertTrue(f.log.contains("resume"));
    }

    @Test
    public void callerHangsUpDuringClosingStillSavesWhatWasSaid() {
        Fake f = new Fake();
        f.hangupDuringClosing = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(r.hungUp);
        assertEquals("please call me back about the parcel", r.said);
        assertFalse(f.log.contains("end"));
    }

    @Test
    public void recognizerFailsButSoundWasHeard() {
        Fake f = new Fake();
        f.heardText = "";
        f.recognizerOk = false;
        f.heardSound = true;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals("", r.said);
        assertTrue(r.heardSound);
        assertEquals(AnswerDiag.State.OK, r.diag.get("micHeard"));
        assertEquals(0, r.diag.textLen());
        assertTrue(r.diag.line().contains("recognizer=failed"));
        assertEquals("Jarvis answered. The caller spoke but I couldn't make out the words.", AnswerText.noteText(r.said, r.heardSound, r.hungUp, false));
        assertEquals(AnswerText.closingNothing("Arun", false), f.spoken.get(1));
        assertTrue(f.log.contains("end"));
    }

    @Test
    public void silenceFromTheCallerIsReportedAsMicFailure() {
        Fake f = new Fake();
        f.heardText = "";
        f.heardSound = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals(AnswerDiag.State.FAIL, r.diag.get("micHeard"));
        assertTrue(r.diag.spoken(false).contains("heard nothing"));
    }

    @Test
    public void onlyTheGreetingComingBackIsNotTreatedAsTheCaller() {
        Fake f = new Fake();
        f.heardText = "hi this is arun's automated assistant arun can't take your call right now";
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals("", r.said);
        assertFalse(r.heardSound);
        assertTrue(r.diag.line().contains("heardOnlyOwnVoice"));
    }

    @Test
    public void speakerRefusesButTheFlowStillRunsAndSaysSo() {
        Fake f = new Fake();
        f.speakerOk = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals(AnswerDiag.State.FAIL, r.diag.get("speakerOn"));
        assertTrue(f.log.contains("listen"));
        assertTrue(f.log.contains("end"));
        assertTrue(r.diag.spoken(false).contains("speaker would not turn on"));
    }

    @Test
    public void greetingFallsBackToMediaRouteWhenCommunicationRouteDoesNotStart() {
        Fake f = new Fake();
        f.commStarts = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(f.log.contains("speakMedia"));
        assertTrue(r.diag.line().contains("ttsPath=media"));
        assertEquals(AnswerDiag.State.OK, r.diag.get("ttsStarted"));
        // the closing uses the route that worked
        assertEquals(2, f.log.stream().filter(s -> s.equals("speakMedia")).count());
    }

    @Test
    public void ttsDeadOnBothRoutesIsReported() {
        Fake f = new Fake();
        f.commStarts = false;
        f.mediaStarts = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertEquals(AnswerDiag.State.FAIL, r.diag.get("ttsStarted"));
        assertTrue(r.diag.spoken(false).contains("voice did not start"));
    }

    @Test
    public void answerFailureStopsEverythingButStillRestoresTheMic() {
        Fake f = new Fake();
        f.acceptOk = false;
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertFalse(r.answered);
        assertEquals("[pause, accept, restore, resume, diag]", f.log.toString());
        assertTrue(r.diag.spoken(false).contains("couldn't answer"));
    }

    @Test
    public void hardTimeoutShortensTheListenAndKeepsTheClosing() {
        Fake f = new Fake();
        f.speakTook = 30_000; // slow greeting: 30 s gone
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(f.listenMax <= AnswerFlow.HARD_MS - 30_000 - AnswerFlow.CLOSING_RESERVE_MS + 1);
        assertTrue(f.log.contains("end"));
    }

    @Test
    public void nothingLeftForListeningSkipsItAndEndsTheCall() {
        Fake f = new Fake();
        f.speakTook = 50_000; // greeting alone used 50 s of the 60
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertFalse(f.log.contains("listen"));
        assertTrue(r.diag.line().contains("hardTimeout"));
        assertTrue(f.log.contains("end"));
        assertEquals(2, f.spoken.size()); // the short closing still fits before 60 s
    }

    @Test
    public void unexpectedErrorStillRestoresAndEndsTheCall() {
        Fake f = new Fake() {
            @Override
            public Heard listen(long maxMs) {
                throw new IllegalStateException("boom");
            }
        };
        AnswerFlow.Result r = AnswerFlow.run(f, "Arun", false);
        assertTrue(f.log.contains("end"));
        assertTrue(f.log.contains("restore"));
        assertTrue(f.log.contains("resume"));
        assertTrue(r.diag.line().contains("error=IllegalStateException"));
    }

    @Test
    public void tamilRunUsesTamilLines() {
        Fake f = new Fake();
        AnswerFlow.run(f, "Arun", true);
        assertEquals(AnswerText.greeting("Arun", true), f.spoken.get(0));
        assertEquals(AnswerText.closingHeard("Arun", true), f.spoken.get(1));
    }
}
