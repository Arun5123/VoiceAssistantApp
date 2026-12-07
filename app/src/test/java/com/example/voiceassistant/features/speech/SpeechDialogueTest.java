package com.example.voiceassistant.features.speech;

import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.DialogueHarness;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.SpeechProcessor;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Decision 7(3): scripted dialogues through the real SpeechProcessor ({@link SpeechPhone}: Robolectric, fake contacts, SMS
 * inbox, notifications and network). Runs every .dlg in resources/dialogues/speech. Same file format as
 * {@link DialogueHarness} ("dialogue", "&gt;", "&lt;", "!&lt;", "clock", "phone-only"), plus:
 * <pre>
 *  contact Ravi | 98765 43210        a contact (fake contacts provider)
 *  sms Ravi | running late           a received SMS in the inbox
 *  notif WhatsApp | Ravi | hi        a notification the listener holds (notification access on)
 *  notif-access                      notification access on, nothing waiting
 *  timer 300                         Jarvis's own timer ends in 300 s
 *  net (?i)wikipedia => {...}        requests whose URL matches answer this body; all others fail like no signal
 *  fetched (?i)wikipedia / !fetched  some / no request URL of the dialogue so far matches
 *  sent none                         nothing was sent, called or opened since the last "sent" check
 *  sent (?i)smsto:98765.*on my way   an outbound action since the last check matches (smsto:/tel:/VIEW .../SEND ...)
 *  rate = 1.0 | rate &lt; 1.0 | rate &gt; 1.0   the speech rate setting
 *  waiting yes|no                    a question is open (SpeechProcessor's pending reply)
 *  online                            the phone reports internet (a "net" rule turns it on too); requests still stay fake
 *  tamil on|off                      reply language
 * </pre>
 * Lives in a sub-folder: the JVM kits glob test folders without Robolectric on the classpath (the file names Robolectric,
 * so grep -L robolectric leaves it out).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SpeechDialogueTest {
    /** The speech dialogue files that must exist. */
    static final List<String> REQUIRED = Arrays.asList("bugs-speech.dlg", "send-safety.dlg");

    @After
    public void clearClock() {
        DialogueHarness.Clock.clear();
    }

    @Test
    public void everySpeechDialoguePasses() throws Exception {
        List<String> fails = new ArrayList<>();
        List<String> files = files();
        for (String r : REQUIRED) if (!files.contains(r)) fails.add("missing resources/dialogues/speech/" + r);
        int ran = 0, skipped = 0;
        for (String f : files) {
            for (DialogueHarness.Dialogue d : DialogueHarness.parse("dialogues/speech/" + f)) {
                if (d.phoneOnly != null) continue;
                if (d.usesClock() && !DialogueHarness.Clock.available()) {
                    skipped++;
                    continue;
                }
                ran++;
                fails.addAll(run(d));
            }
        }
        System.out.println("speech dialogues: ran " + ran + (skipped > 0 ? ", skipped " + skipped + " (no fake clock)" : "") + ", failures " + fails.size());
        assertTrue(String.join("\n", fails), fails.isEmpty());
    }

    /** Every bug in bugs.dlg that says "speech:" (moved off phone-only) has a dialogue here. */
    @Test
    public void bugsMovedToTheSpeechHarnessHaveADialogue() throws Exception {
        java.util.Set<String> here = new java.util.HashSet<>();
        for (String f : files()) for (DialogueHarness.Dialogue d : DialogueHarness.parse("dialogues/speech/" + f)) here.add(d.id);
        List<String> missing = new ArrayList<>();
        for (DialogueHarness.Dialogue d : DialogueHarness.parse("dialogues/bugs.dlg")) {
            if (d.phoneOnly != null && d.phoneOnly.startsWith("speech:") && !here.contains(d.id)) missing.add(d.id);
        }
        assertTrue("bugs.dlg says speech: but no speech dialogue: " + missing, missing.isEmpty());
    }

    static List<String> files() throws Exception {
        URL any = SpeechDialogueTest.class.getClassLoader().getResource("dialogues/speech/bugs-speech.dlg");
        if (any == null) return new ArrayList<>();
        if (!"file".equals(any.getProtocol())) return REQUIRED;
        File[] all = new File(any.toURI()).getParentFile().listFiles((dir, name) -> name.endsWith(".dlg"));
        TreeSet<String> names = new TreeSet<>();
        if (all != null) for (File f : all) names.add(f.getName());
        return new ArrayList<>(names);
    }

    /** -Dspeech.trace=true prints every turn (what was said, every reply, what left). */
    static final boolean TRACE = Boolean.getBoolean("speech.trace");

    static List<String> run(DialogueHarness.Dialogue d) {
        List<String> fails = new ArrayList<>();
        SpeechPhone p = new SpeechPhone();
        String lastUser = "";
        int sentFrom = 0;
        try {
            for (String[] s : d.steps) {
                String key = s[0], arg = s[1];
                try {
                    switch (key) {
                        case "clock":
                            DialogueHarness.Clock.setForTests(clockMillis(arg));
                            break;
                        case ">":
                            lastUser = arg;
                            p.say(arg);
                            if (TRACE) System.out.println("  [" + d.id + "] > " + arg + "\n      < " + p.replies + (p.outbound.isEmpty() ? "" : "\n      out " + p.outbound));
                            if (p.replies.isEmpty()) fails.add(d.id + ": no reply at all to \"" + arg + "\"");
                            break;
                        case "<":
                            if (!any(p.replies, arg)) fails.add(d.id + ": after \"" + lastUser + "\" expected /" + arg + "/ but got " + p.replies);
                            break;
                        case "!<":
                            if (any(p.replies, arg)) fails.add(d.id + ": after \"" + lastUser + "\" must NOT match /" + arg + "/ but got " + p.replies);
                            break;
                        case "contact": {
                            String[] a = arg.split("\\s*\\|\\s*");
                            p.contact(a[0], a[1]);
                            break;
                        }
                        case "sms": {
                            String[] a = arg.split("\\s*\\|\\s*", 2);
                            p.smsIn(a[0], a[1]);
                            break;
                        }
                        case "notif": {
                            String[] a = arg.split("\\s*\\|\\s*", 3);
                            p.notification(a[0], a[1], a[2]);
                            break;
                        }
                        case "notif-access":
                            p.notificationAccess();
                            break;
                        case "timer":
                            p.timer(Long.parseLong(arg.trim()));
                            break;
                        case "net": {
                            String[] a = arg.split("\\s*=>\\s*", 2);
                            p.net(a[0], a[1]);
                            break;
                        }
                        case "fetched":
                            if (!any(p.requested(), arg)) fails.add(d.id + ": no request matched /" + arg + "/: " + p.requested());
                            break;
                        case "!fetched":
                            if (any(p.requested(), arg)) fails.add(d.id + ": a request must NOT match /" + arg + "/: " + p.requested());
                            break;
                        case "sent": {
                            List<String> since = new ArrayList<>(p.outbound.subList(sentFrom, p.outbound.size()));
                            sentFrom = p.outbound.size();
                            if (arg.trim().equals("none")) {
                                if (!since.isEmpty()) fails.add(d.id + ": after \"" + lastUser + "\" nothing may be sent or opened, but: " + since);
                            } else if (!any(since, arg)) {
                                fails.add(d.id + ": after \"" + lastUser + "\" expected an outbound /" + arg + "/ but got " + since);
                            }
                            break;
                        }
                        case "rate": {
                            String[] a = arg.trim().split("\\s+");
                            float got = ConfigManager.getTtsRate(p.app), want = Float.parseFloat(a[1]);
                            boolean ok = a[0].equals("=") ? Math.abs(got - want) < 0.001f : a[0].equals("<") ? got < want - 0.001f : got > want + 0.001f;
                            if (!ok) fails.add(d.id + ": speech rate is " + got + ", expected " + arg);
                            break;
                        }
                        case "waiting": {
                            boolean want = arg.trim().equals("yes"), got = pending(p.sp) != null;
                            if (got != want) fails.add(d.id + ": after \"" + lastUser + "\" a question open is " + got + ", expected " + want);
                            break;
                        }
                        case "online":
                            p.online();
                            break;
                        case "tamil":
                            ConfigManager.setTamilReplies(p.app, arg.trim().equals("on"));
                            break;
                        default:
                            fails.add(d.id + ": unknown speech directive " + key);
                    }
                } catch (RuntimeException e) {
                    fails.add(d.id + ": step '" + key + " " + arg + "' threw " + e);
                }
            }
            // Ground rule: never "sir", in any reply of any turn.
            for (String r : p.allReplies) {
                if (Pattern.compile("(?i)\\bsir\\b|சார்").matcher(r).find()) fails.add(d.id + ": a reply says sir: " + r);
            }
        } finally {
            DialogueHarness.Clock.clear();
        }
        return fails;
    }

    private static long clockMillis(String arg) {
        return java.time.LocalDateTime.parse(arg.trim()).atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    private static boolean any(List<String> lines, String regex) {
        Pattern pat = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        for (String l : lines) if (pat.matcher(l).find()) return true;
        return false;
    }

    private static Object pending(SpeechProcessor sp) {
        try {
            java.lang.reflect.Field f = SpeechProcessor.class.getDeclaredField("pending");
            f.setAccessible(true);
            return f.get(sp);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
