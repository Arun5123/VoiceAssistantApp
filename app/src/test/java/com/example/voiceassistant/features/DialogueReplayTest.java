package com.example.voiceassistant.features;
import org.robolectric.Shadows;

import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
@RunWith(org.robolectric.RobolectricTestRunner.class)
 * Replays every scripted dialogue file in resources/dialogues: bugs.dlg (BUG-1..34), journeys.dlg (the developer,
 * trader and easy-mode days and the friend's follow-up day, on the fake clock) and tamil.dlg (Tamil and Tanglish
 * text-to-intent). The files are found by listing the folder, so a new .dlg file runs without a code change, and a
 * missing journey or Tamil file fails the build.
 * <p>
 * Limits: Tamil here is the text that reaches the router when the on-device translator leaves it in Tamil (the ML Kit
 * translation itself is phone-only, scripts/smoke.sh test 20), and the harness speaks English only (FakeConversation).
 */
public class DialogueReplayTest {
    /** Files that must exist (decision 7: dialogue replay, fake-clock journeys, Tamil text-to-intent). */
    static final List<String> REQUIRED = Arrays.asList("bugs.dlg", "journeys.dlg", "tamil.dlg");
    /** The persona days decision 7(4) asks for: each must be a dialogue in journeys.dlg that sets the fake clock. */
    static final List<String> JOURNEYS = Arrays.asList("JOURNEY-DEV", "JOURNEY-TRADER", "JOURNEY-EASY", "JOURNEY-FRIEND");

    private static List<String> runFile(String resource) throws Exception {
        List<String> fails = new ArrayList<>();
        int ran = 0, phoneOnly = 0, speech = 0, noClock = 0;
        boolean clock = DialogueHarness.Clock.available();
        for (DialogueHarness.Dialogue d : DialogueHarness.parse(resource)) {
            if (d.phoneOnly != null) {
                if (d.phoneOnly.startsWith("speech:")) speech++; else phoneOnly++;
                continue;
            }
            if (d.usesClock() && !clock) {
                noClock++;
                continue;
            }
            ran++;
            fails.addAll(DialogueHarness.run(d));
        }
        System.out.println("dialogues " + resource + ": ran " + ran + ", phone-only " + phoneOnly
                + (speech > 0 ? ", in the SpeechProcessor harness " + speech : "")
                + (noClock > 0 ? ", skipped " + noClock + " (no fake clock in this variant)" : "") + ", failures " + fails.size());
        return fails;
    }

    /** Every .dlg file in resources/dialogues, by name. */
    static List<String> dialogueFiles() throws IOException, URISyntaxException {
        URL any = DialogueReplayTest.class.getClassLoader().getResource("dialogues/bugs.dlg");
        if (any == null) throw new IOException("resources/dialogues is not on the test classpath");
        if (!"file".equals(any.getProtocol())) return REQUIRED; // inside a jar: the required set
        File[] all = new File(any.toURI()).getParentFile().listFiles((dir, name) -> name.endsWith(".dlg"));
        List<String> out = new ArrayList<>(new TreeSet<>(names(all)));
        return out;
    }

    private static List<String> names(File[] files) {
        List<String> out = new ArrayList<>();
        if (files != null) for (File f : files) out.add(f.getName());
        return out;
    }

    @Test
    public void everyDialogueFilePasses() throws Exception {
        List<String> fails = new ArrayList<>();
        for (String f : dialogueFiles()) fails.addAll(runFile("dialogues/" + f));
        assertTrue(String.join("\n", fails), fails.isEmpty());
    }

    @Test
    public void theJourneyAndTamilFilesExist() throws Exception {
        List<String> files = dialogueFiles();
        List<String> missing = new ArrayList<>();
        for (String r : REQUIRED) if (!files.contains(r)) missing.add(r);
        assertTrue("missing dialogue files " + missing + " in resources/dialogues", missing.isEmpty());
    }

    @Test
    public void everyPersonaDayIsAJourneyOnTheFakeClock() throws Exception {
        List<String> missing = new ArrayList<>();
        List<DialogueHarness.Dialogue> all = DialogueHarness.parse("dialogues/journeys.dlg");
        for (String id : JOURNEYS) {
            boolean ok = false;
            for (DialogueHarness.Dialogue d : all) if (d.id.equals(id) && d.phoneOnly == null && d.usesClock()) ok = true;
            if (!ok) missing.add(id);
        }
        assertTrue("journeys without a fake-clock dialogue: " + missing, missing.isEmpty());
    }

    @Test
    public void theTamilFileHasTamilLines() throws Exception {
        int tamil = 0;
        for (DialogueHarness.Dialogue d : DialogueHarness.parse("dialogues/tamil.dlg")) {
            for (String[] s : d.steps) if (s[1].matches("(?s).*[\\u0B80-\\u0BFF].*")) tamil++;
        }
        assertTrue("tamil.dlg needs Tamil-script lines (has " + tamil + ")", tamil >= 5);
    }

    @Test
    public void theClockRunsInTheDebugVariant() {
        Assume.assumeTrue("release variant: no fake clock", DialogueHarness.Clock.available());
        assertTrue(DialogueHarness.Clock.parserAvailable());
    }

    @Test
    public void everyBugFrom1To34HasADialogueOrAPhoneOnlyNote() throws Exception {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (DialogueHarness.Dialogue d : DialogueHarness.parse("dialogues/bugs.dlg")) ids.add(d.id);
        List<String> missing = new ArrayList<>();
        for (int i = 1; i <= 34; i++) if (!ids.contains("BUG-" + i)) missing.add("BUG-" + i);
        assertTrue("no dialogue for " + missing, missing.isEmpty());
    }

    /**
     * app/src/test is compiled for the debug AND the release unit tests. The fake clock's test controls and the
     * TestTimeParser exist only in src/debug, so a direct call breaks testReleaseUnitTest (and "gradlew test/build").
     * Only DialogueHarness.Clock may reach them, by reflection.
     */
    @Test
    public void sharedTestSourcesCallNoDebugOnlyApi() throws IOException {
        File root = new File("src/test/java");
        if (!root.isDirectory()) root = new File("app/src/test/java");
        Assume.assumeTrue("test sources not found from " + new File(".").getAbsolutePath(), root.isDirectory());
        Pattern debugOnly = Pattern.compile("JarvisClock\\s*\\.\\s*(setForTests|clear|setTestTime|isActive|expiresAt|setOnExpire|describe)\\b"
                + "|\\bTestTimeParser\\s*\\.|\\bTestTimeStores\\b|\\bDebugQa\\b|\\bDebugAccess\\b|\\bDebugCommandReceiver\\b|\\bQaModeActivity\\b");
        List<String> bad = new ArrayList<>();
        try (java.util.stream.Stream<java.nio.file.Path> s = Files.walk(root.toPath())) {
            for (java.nio.file.Path f : (Iterable<java.nio.file.Path>) s.filter(x -> x.toString().endsWith(".java"))::iterator) {
                if (f.getFileName().toString().equals("DialogueReplayTest.java")) continue; // the pattern above
                String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                Matcher m = debugOnly.matcher(text);
                while (m.find()) {
                    int line = text.substring(0, m.start()).split("\n", -1).length;
                    String l = text.split("\n", -1)[line - 1];
                    if (l.contains("\"")) continue; // a reflection name or a message, not a call
                    bad.add(root.toPath().relativize(f) + ":" + line + " " + m.group());
                }
            }
        }
        assertTrue("debug-only API in the shared unit-test sources (use DialogueHarness.Clock or move the test to src/testDebug):\n"
                + String.join("\n", bad), bad.isEmpty());
    }
}
