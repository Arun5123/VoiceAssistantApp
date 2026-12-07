package com.example.voiceassistant.features.lockscreen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.lockscreen.LockPolicy.Decision;
import com.example.voiceassistant.features.lockscreen.LockPolicy.Rule;
import com.example.voiceassistant.features.lockscreen.LockPolicy.Verdict;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Batch 12, decision 21: the lock-screen policy is one table; these tests are generated over it. */
public class LockTableTest {

    /** At least one phrase per row: the table cannot grow a row nobody can reach (or lose one silently). */
    private static final Map<String, List<String>> EXAMPLES = new LinkedHashMap<>();

    static {
        EXAMPLES.put("emergency", Arrays.asList("call an ambulance", "sos", "dial 108", "find my phone"));
        EXAMPLES.put("lockscreen-setting", Arrays.asList("what can you do on the lock screen", "is lock screen reading on"));
        EXAMPLES.put("voice", Arrays.asList("speak slower", "reply in tamil"));
        EXAMPLES.put("new-reminder", Arrays.asList("remind me to call ravi at 5", "set a reminder to pay the eb bill"));
        EXAMPLES.put("money-book", Arrays.asList("what's my bank balance", "show my money book", "any spam messages today"));
        EXAMPLES.put("missed-summary", Arrays.asList("did anyone call me while i was away"));
        EXAMPLES.put("call-question", Arrays.asList("any missed calls", "who called me", "did ravi call"));
        EXAMPLES.put("email-question", Arrays.asList("any emails", "did i get any email from hdfc"));
        EXAMPLES.put("message-question", Arrays.asList("any messages", "who messaged me", "did amma message me"));
        EXAMPLES.put("send", Arrays.asList("send a message to ravi", "text amma i'm on the way", "reply to priya"));
        EXAMPLES.put("call", Arrays.asList("call ravi", "video call amma", "call him back"));
        EXAMPLES.put("alarm-timer", Arrays.asList("set an alarm for 6 am", "set a timer for 10 minutes", "turn off my alarm"));
        EXAMPLES.put("torch", Arrays.asList("turn on the torch"));
        EXAMPLES.put("media-control", Arrays.asList("pause", "next song", "volume up"));
        EXAMPLES.put("read-email", Arrays.asList("read my latest email", "read that email"));
        EXAMPLES.put("read-chat", Arrays.asList("read my messages", "read this chat"));
        EXAMPLES.put("read-other", Arrays.asList("read it", "summarise it", "give me the gist"));
        EXAMPLES.put("money", Arrays.asList("how much did i spend this month", "pay the electricity bill", "show my portfolio"));
        EXAMPLES.put("private", Arrays.asList("read my notes", "what's on my calendar", "what is my pan number"));
        EXAMPLES.put("settings", Arrays.asList("turn on wifi", "delete my last note", "change my password"));
        EXAMPLES.put("open", Arrays.asList("open youtube", "take a selfie", "navigate to the airport"));
        EXAMPLES.put("play-music", Arrays.asList("play ilaiyaraaja songs"));
        EXAMPLES.put("general", Arrays.asList("what time is it", "what's the weather", "tell me a joke", "say that again slowly", "shorter"));
    }

    @Test
    public void everyRowHasExamplesAndEachExampleLandsOnItsRow() {
        Set<String> rows = new HashSet<>();
        for (Rule r : LockPolicy.TABLE) {
            assertTrue("duplicate class " + r.cls, rows.add(r.cls));
            assertTrue("no example phrase for row " + r.cls + ": add one to EXAMPLES", EXAMPLES.containsKey(r.cls));
        }
        for (Map.Entry<String, List<String>> e : EXAMPLES.entrySet()) {
            assertTrue("EXAMPLES names a row the table does not have: " + e.getKey(), rows.contains(e.getKey()));
            for (String phrase : e.getValue()) {
                assertEquals(phrase, e.getKey(), LockPolicy.decide(phrase, false).rule.cls);
            }
        }
        assertEquals("the last row catches everything", "general", LockPolicy.TABLE.get(LockPolicy.TABLE.size() - 1).cls);
    }

    @Test
    public void everyRefusalHasAnHonestReasonInEnglishAndTamil() {
        for (Rule r : LockPolicy.TABLE) {
            boolean refuses = r.verdict == Verdict.UNLOCK || r.verdictReadOn == Verdict.UNLOCK;
            if (!refuses) continue;
            assertNotNull(r.cls + ": English reason", r.reasonEn);
            assertNotNull(r.cls + ": Tamil reason", r.reasonTa);
            assertTrue(r.cls + ": the Tamil reason is in Tamil", r.reasonTa.matches("(?s).*[\\u0B80-\\u0BFF].*"));
            assertTrue(r.cls + ": says why, not just 'please unlock': " + r.reasonEn,
                    r.reasonEn.matches("(?s).*\\b(?:won't|can't|needs|waits|private)\\b.*"));
            for (boolean ta : new boolean[] {false, true}) {
                String line = LockPolicy.decide(EXAMPLES.get(r.cls).get(0), false).unlockLine(ta);
                assertFalse(r.cls + ": never 'sir'", line.toLowerCase().matches("(?s).*\\bsir\\b.*") || line.contains("சார்"));
                assertFalse(r.cls + ": no double spaces", line.contains("  "));
                assertTrue(r.cls + ": the line ends a sentence", line.endsWith("."));
            }
        }
    }

    @Test
    public void theRefusalSaysWhyAndWhatIsSafe() {
        Decision money = LockPolicy.decide("what's my bank balance", false);
        assertEquals(Verdict.UNLOCK, money.verdict);
        assertEquals("I won't talk about your money or bank details on a locked phone. "
                + "Unlock and I'll carry on, or ask me the time, the weather or a timer.", money.unlockLine(false));
        assertTrue(money.unlockLine(true).contains("நேரம், வானிலை, டைமர்"));
        assertTrue(LockPolicy.decide("call ravi", false).unlockLine(false).startsWith("I won't place calls from a locked phone, only emergency numbers."));
    }

    @Test
    public void readOnlyRunsAfterUnlockAndAnythingThatActsAsksAgain() {
        assertEquals("Unlocked, doing it now.", LockPolicy.decide("what's my bank balance", false).resumeLine(false));
        assertEquals("Unlocked, doing it now.", LockPolicy.decide("read my latest email", false).resumeLine(false));
        assertEquals("Unlocked, doing it now.", LockPolicy.decide("what's on my calendar", false).resumeLine(false));
        for (String acts : new String[] {"send a message to ravi", "call ravi", "turn on wifi", "open youtube", "play ilaiyaraaja songs",
                "delete my last note"}) {
            Decision d = LockPolicy.decide(acts, false);
            assertTrue(acts, d.rule.acts);
            assertEquals(acts, "Unlocked.", d.resumeLine(false));
        }
    }

    @Test
    public void readingSettingOpensChatContentOnly() {
        assertEquals(Verdict.SAFE, LockPolicy.decide("read my messages", true).verdict);
        assertEquals(Verdict.UNLOCK, LockPolicy.decide("read my messages", false).verdict);
        assertEquals(Verdict.UNLOCK, LockPolicy.decide("read my latest email", true).verdict);
        assertEquals(Verdict.MESSAGE_COUNT, LockPolicy.decide("any emails", true).verdict);
    }

    @Test
    public void debugReportNamesTheClassAndVerdict() {
        assertEquals("lock-policy class=money-book verdict=UNLOCK", LockPolicy.explain("what's my bank balance", false));
        assertEquals("lock-policy class=send verdict=UNLOCK acts", LockPolicy.explain("send a message to ravi", false));
        assertEquals("lock-policy class=general verdict=SAFE", LockPolicy.explain("what time is it", false));
        assertEquals("lock-policy class=empty verdict=SAFE", LockPolicy.explain("  ", false));
    }

    /** User decision 8 (2026-11-14): a recognised voice never unlocks a read-only answer, or anything else. */
    @Test
    public void voiceIdIsNotAPolicyAndTheGateNeverAsksIt() throws IOException {
        assertEquals("verdicts are SAFE, UNLOCK, MESSAGE_COUNT only (no voice-ID verdict)",
                new HashSet<>(Arrays.asList(Verdict.SAFE, Verdict.UNLOCK, Verdict.MESSAGE_COUNT)), new HashSet<>(Arrays.asList(Verdict.values())));
        for (String file : new String[] {"LockGate.java", "LockPolicy.java"}) {
            String src = source(file);
            if (src == null) continue; // sources not visible from this working directory
            String code = src.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\n]*", "");
            assertFalse(file + " must not consult voice-ID", code.matches("(?s).*(?i:voiceid|VoiceLock|isVoiceLock|speakerVerif).*"));
        }
    }

    @Test
    public void safetyPhrasesAreNeverAskedToUnlock() {
        for (String s : new String[] {"call an ambulance", "help me", "i need help", "call 112", "dial 1930", "emergency", "i have fallen",
                "i want to die", "someone is asking for my otp", "is this a scam"}) {
            boolean protectedSet = com.example.voiceassistant.features.guard.SafetySet.isProtected(s, null);
            assertTrue(s + ": either the safety set (checked first by the gate) or a safe row",
                    protectedSet || LockPolicy.decide(s, false).verdict != Verdict.UNLOCK);
        }
    }

    /** The staged copy while it is staged, the app/src copy once integrated (whichever carries the table). */
    static String source(String file) throws IOException {
        String rel = "src/main/java/com/example/voiceassistant/features/lockscreen/" + file;
        for (String base : new String[] {"app/", "", ".jarvis-work/batch12/stage/voice/app/", "../.jarvis-work/batch12/stage/voice/app/"}) {
            Path p = Paths.get(base + rel);
            if (!Files.exists(p)) continue;
            String s = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
            if (s.contains("decision 21")) return s;
        }
        return null;
    }
}
