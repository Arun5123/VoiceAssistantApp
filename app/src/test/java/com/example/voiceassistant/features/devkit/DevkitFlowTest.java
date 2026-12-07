package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The spoken flow of the offline features through a fake conversation: what is said, what goes to the notification, "copy it". */
public class DevkitFlowTest {
    private static final class FakeConversation implements Conversation {
        final boolean tamil;
        final String original;
        final List<String> replies = new ArrayList<>();
        String question;
        Reply pending;

        FakeConversation(boolean tamil, String original) {
            this.tamil = tamil;
            this.original = original;
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return tamil; }
        @Override public String t(String ta, String en) { return tamil ? ta : en; }
        @Override public void reply(String text) { replies.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { replies.add(text); }
        @Override public void progress(String text, Runnable afterSpoken) { }
        @Override public void ask(String q, Reply handler) { question = q; pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { replies.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String reply) { return reply.matches("(?i)yes|yeah|yep|sure|ok|okay"); }
        @Override public boolean isNo(String reply) { return reply.matches("(?i)no|nope|don't"); }

        String said() { return question != null ? question : String.join(" ", replies); }
    }

    private String notified;
    private String copied;
    private DevkitFeature.Output saved;

    @Before
    public void install() {
        saved = DevkitFeature.output;
        DevkitFeature.output = new DevkitFeature.Output() {
            @Override public void notifyText(Context ctx, String title, String text) { notified = text; }
            @Override public void copy(Context ctx, String text) { copied = text; }
        };
    }

    @After
    public void restore() {
        DevkitFeature.output = saved;
    }

    private FakeConversation run(String spoken, boolean tamil) {
        FakeConversation c = new FakeConversation(tamil, spoken);
        String command = Jargon.fix(spoken.toLowerCase().replaceAll("[\\p{Punct}&&[^:.'@/]]", " ").replaceAll("\\s+", " ").trim());
        DevkitFeature f = new DevkitFeature();
        assertTrue("'" + spoken + "' should match", f.matches(command));
        f.handle(c, command);
        return c;
    }

    @Test
    public void commandIsSpokenInWordsAndSentToTheNotification() {
        FakeConversation c = run("git command to undo the last commit", false);
        assertTrue(c.said(), c.said().contains("The command is: git reset dash dash soft head tilde 1."));
        assertTrue(c.said(), c.said().endsWith("Say copy it, and I'll copy the exact text."));
        assertEquals("git reset --soft HEAD~1", notified);
        assertFalse(c.said().contains("--"));
        assertFalse(c.said().contains("~"));
        // "copy it" copies the exact command
        assertTrue(c.pending.handle("copy it"));
        assertEquals("git reset --soft HEAD~1", copied);
        assertEquals("Copied.", c.replies.get(0));
    }

    @Test
    public void anythingElseAfterACommandRunsAsANewCommand() {
        FakeConversation c = run("what is http 502", false);
        // an HTTP code has no exact text: plain reply
        assertNull(notified);
        assertTrue(c.replies.get(0), c.replies.get(0).startsWith("HTTP 502 is Bad Gateway."));
        FakeConversation g = run("docker command to list containers", false);
        assertFalse(g.pending.handle("what time is it"));
        assertNull(copied);
        assertTrue(g.pending.handle("no"));
        assertEquals("Okay.", g.replies.get(0));
    }

    @Test
    public void tamilReplyKeepsTheCommandInEnglish() {
        FakeConversation c = run("git command to undo the last commit", true);
        assertTrue(c.said(), c.said().contains("கடைசி commit-ஐ நீக்கும்"));
        assertTrue(c.said(), c.said().contains("git reset dash dash soft head tilde 1"));
        assertTrue(c.said(), c.said().contains("copy it"));
        assertEquals("git reset --soft HEAD~1", notified);
        assertTrue(c.pending.handle("copy it"));
        assertEquals("நகலெடுத்துவிட்டேன்.", c.replies.get(0));
    }

    @Test
    public void longSnippetsAreNotReadOut() {
        FakeConversation c = run("ofbiz snippet to find a record by primary key", false);
        assertTrue(c.said(), c.said().contains("It is a long one, so I won't read it out"));
        assertFalse(c.said(), c.said().contains("open bracket"));
        assertEquals("GenericValue product = delegator.findOne(\"Product\", UtilMisc.toMap(\"productId\", id), false);", notified);
        FakeConversation s = run("sql query to find duplicates", false);
        assertTrue(s.said(), s.said().contains("The command is: SELECT col comma COUNT"));
    }

    @Test
    public void unknownCommandOffersStackOverflow() {
        FakeConversation c = run("git command to knit a sweater", false);
        assertEquals("I don't have that one offline. Shall I search Stack Overflow for it?", c.question);
        assertTrue(c.pending.handle("no"));
        assertEquals("Okay.", c.replies.get(0));
    }

    @Test
    public void converters() {
        FakeConversation c = run("convert 255 to hex", false);
        assertTrue(c.said(), c.said().contains("F F in hexadecimal"));
        assertEquals("0xFF", notified);

        c = run("explain cron 0 9 star star 1 to 5", false);
        assertTrue(c.said(), c.said().contains("at 9:00 AM, Monday to Friday"));
        assertTrue(c.said(), c.said().contains("Cron 0 9 star star 1 to 5:"));
        assertEquals("0 9 * * 1-5", notified);

        // the literal asterisks survive when the recogniser keeps them
        c = run("What does cron 30 8 * * mon mean", false);
        assertEquals("30 8 * * mon", notified);
        assertTrue(c.said(), c.said().contains("8:30 AM, on Monday"));

        c = run("write a cron for every weekday at 9 am", false);
        assertEquals("0 9 * * 1-5", notified);

        c = run("Base64 encode Hello World", false);
        assertEquals("SGVsbG8gV29ybGQ=", notified);
        assertTrue(c.said(), c.said().startsWith("Base64 of that: SGVs, bG8g, V29y, bGQ equals."));

        c = run("0xff to decimal", false);
        assertEquals("255", notified);

        c = run("base64 decode SGVsbG8gV29ybGQ=", false);
        assertEquals("Hello World", notified);

        c = run("URL encode hello world & more", false);
        assertEquals("hello%20world%20%26%20more", notified);

        c = run("JSON escape say \"hi\"", false);
        assertEquals("say \\\"hi\\\"", notified);

        c = run("convert 2 gb to mb", false);
        assertEquals("2 GB is 2,048 MB, counting 1024 per step.", c.replies.get(0));

        c = run("epoch 1700000000 to date", false);
        assertTrue(c.said(), c.said().contains("Wednesday 15 November 2023, 3:43 AM India time"));

        c = run("sprint progress 12 of 20 points", true);
        assertTrue(c.replies.get(0), c.replies.get(0).contains("60 சதவீதம்"));
    }

    @Test
    public void badInputIsHandledGently() {
        FakeConversation c = run("base64 decode not valid!", false);
        assertEquals("I couldn't decode that. Check that the text is valid.", c.replies.get(0));
        assertNull(notified);
        c = run("base64 encode", false);
        assertTrue(c.replies.get(0), c.replies.get(0).startsWith("Which text?"));
        c = run("explain cron expression", false);
        assertTrue(c.replies.get(0), c.replies.get(0).startsWith("I couldn't read a cron expression"));
        c = run("is aws down", false);
        assertTrue(c.replies.get(0), c.replies.get(0).contains("can't read aws's status"));
    }

    @Test
    public void noReplySaysSir() {
        String[] phrases = {"git command to undo the last commit", "what is http 502", "convert 255 to hex", "explain cron 0 9 star star 1 to 5", "is aws down",
                "sprint progress 12 of 20 points", "convert 2 gb to mb", "big o of quicksort", "what port does postgres use", "base64 encode hi"};
        for (String p : phrases) {
            for (boolean ta : new boolean[] {false, true}) {
                FakeConversation c = run(p, ta);
                String all = c.said().toLowerCase();
                assertFalse(p + ": " + all, all.matches(".*\\bsir\\b.*"));
                assertNotNull(c.said());
                assertFalse(p + " empty", c.said().trim().isEmpty());
            }
        }
    }
}
