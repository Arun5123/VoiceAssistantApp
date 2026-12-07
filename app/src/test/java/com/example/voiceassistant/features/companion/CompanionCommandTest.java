package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.CompanionCommand.Cmd;
import com.example.voiceassistant.features.companion.CompanionCommand.Kind;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

public class CompanionCommandTest {
    private static Cmd parse(String s) {
        return CompanionCommand.parse(s, false);
    }

    private static void kind(Kind k, String... phrases) {
        for (String p : phrases) {
            Cmd c = parse(p);
            assertNotNull(p, c);
            assertEquals(p, k, c.kind);
        }
    }

    @Test
    public void whatsAppDeleteSwitch() {
        kind(Kind.WA_DELETE_ON, "turn on whatsapp delete", "Turn on WhatsApp delete.", "enable whatsapp deleting", "whatsapp delete on", "allow deleting on whatsapp");
        kind(Kind.WA_DELETE_OFF, "turn off whatsapp delete", "disable whatsapp delete", "whatsapp delete off", "stop deleting in whatsapp");
        kind(Kind.WA_DELETE_STATUS, "is whatsapp delete on", "is whatsapp delete enabled");
        kind(Kind.SHOW_PROMO, "delete my promotional messages");
        assertTrue(com.example.voiceassistant.features.companion.wadelete.WaDelete.offLine(false).contains("turn on whatsapp delete"));
        assertFalse(com.example.voiceassistant.features.companion.wadelete.WaDelete.enabled(null));
    }

    @Test
    public void modeOnOffStatus() {
        kind(Kind.MODE_ON, "turn on companion mode", "turn on the companion mode", "Turn on companion mode.", "start companion mode", "companion mode on",
                "switch on companion mode please", "enable companion mode", "turn companion mode on", "activate companion");
        kind(Kind.MODE_OFF, "turn off companion mode", "stop companion mode", "companion mode off", "switch off the companion", "disable companion mode",
                "turn companion mode off");
        kind(Kind.STATUS, "is companion mode on", "companion status", "is the companion mode off");
        kind(Kind.SAVE_OFF, "stop saving my messages", "stop recording my incoming messages");
        kind(Kind.SAVE_ON, "start saving my messages", "resume saving my messages");
        kind(Kind.FORGET_ALL, "delete all my saved messages", "forget all the stored messages", "wipe saved messages", "clear my companion history");
    }

    @Test
    public void deleteEverythingOlderThanAnAge() { // E7 / R9
        Cmd c = parse("delete everything older than a week");
        assertEquals(Kind.FORGET_OLDER, c.kind);
        assertEquals(7, c.ageDays);
        assertEquals(7, parse("Delete everything older than a week.").ageDays);
        assertEquals(30, parse("delete all my saved messages older than a month").ageDays);
        assertEquals(10, parse("clear messages older than 10 days").ageDays);
        assertEquals(14, parse("delete saved messages older than two weeks").ageDays);
        assertEquals(14, parse("delete my messages older than a fortnight").ageDays);
        assertEquals(365, parse("delete everything older than a year").ageDays);
        assertEquals(1, parse("delete messages older than a day").ageDays);
        // still the whole store, not an age
        assertEquals(Kind.FORGET_ALL, parse("delete all my saved messages").kind);
        // nothing else may be deleted this way
        assertNull(parse("delete the file older than a week"));
        assertNull(parse("delete my note older than a week"));
    }

    @Test
    public void keepSavedMessagesForAnAge() { // D4 by voice (P25)
        Cmd c = parse("keep my messages for two weeks");
        assertEquals(Kind.KEEP_DAYS, c.kind);
        assertEquals(14, c.ageDays);
        assertEquals(10, parse("keep saved messages for 10 days").ageDays);
        assertEquals(30, parse("save my messages for a month").ageDays);
        assertEquals(7, parse("keep my messages for the next week").ageDays);
        assertEquals(365, parse("keep my messages for a year").ageDays);
        assertEquals(Kind.SAVE_ON, parse("keep saving my messages").kind); // the old phrase still means "save them again"
        assertNull(parse("keep my messages")); // no age said, no command
    }

    @Test
    public void reports() {
        Cmd c = parse("companion report");
        assertEquals(Kind.REPORT, c.kind);
        assertFalse(c.full);
        assertFalse(c.general);
        assertTrue(parse("give me a full companion report").full);
        assertTrue(parse("full report").full);
        assertTrue(parse("full report").general);
        assertTrue(parse("what's new").general);
        assertTrue(parse("whats new").general);
        assertTrue(parse("any new messages").general);
        assertTrue(parse("anything new").general);
        assertEquals(CompanionReport.Scope.NEW, parse("what's new").scope);
    }

    @Test
    public void sourcePhrases() {
        Cmd gmail = parse("what came on Gmail");
        assertEquals(Kind.REPORT, gmail.kind);
        assertTrue(gmail.sources.contains(Source.GMAIL));
        assertEquals(1, gmail.sources.size());
        assertEquals(CompanionReport.Scope.TODAY, gmail.scope);
        assertFalse(gmail.general);
        Cmd wa = parse("check my WhatsApp new messages");
        assertTrue(wa.sources.contains(Source.WHATSAPP) && wa.sources.contains(Source.WHATSAPP_BUSINESS));
        assertEquals(CompanionReport.Scope.NEW, wa.scope);
        assertEquals(Source.WHATSAPP_BUSINESS, parse("check my whatsapp business new messages").sources.iterator().next());
        Cmd sms = parse("SMS messages today");
        assertTrue(sms.sources.contains(Source.SMS));
        assertEquals(CompanionReport.Scope.TODAY, sms.scope);
        assertTrue(parse("what came in on my sms today").sources.contains(Source.SMS));
        assertTrue(parse("gmail messages today").sources.contains(Source.GMAIL));
        assertTrue(parse("show my gmail messages today").sources.contains(Source.GMAIL));
        assertTrue(parse("what's new on Gmail").sources.contains(Source.GMAIL));
        assertTrue(parse("what's new on gmail").sources.contains(Source.GMAIL));
        assertTrue(parse("what did i get on whatsapp").sources.contains(Source.WHATSAPP));
        assertTrue(parse("what came on g mail").sources.contains(Source.GMAIL));
        assertTrue(parse("check my whats app new messages").sources.contains(Source.WHATSAPP));
    }

    @Test
    public void readThemOnlyWhileASessionIsOpen() {
        assertNull(CompanionCommand.parse("read them", false));
        assertEquals(Kind.READ_THEM, CompanionCommand.parse("read them", true).kind);
        assertEquals(Kind.READ_THEM, CompanionCommand.parse("yes read them out", true).kind);
        assertNull(CompanionCommand.parse("next", true));
        assertTrue(CompanionCommand.isMore("next"));
        assertTrue(CompanionCommand.isMore("yes next one"));
        assertTrue(CompanionCommand.isMore("continue"));
        assertFalse(CompanionCommand.isMore("what time is it"));
    }

    @Test
    public void promoLabels() {
        Cmd c = parse("add this to promotional");
        assertEquals(Kind.ADD_PROMO, c.kind);
        assertNull(c.name);
        c = parse("add Flipkart to promotional");
        assertEquals(Kind.ADD_PROMO, c.kind);
        assertEquals("flipkart", c.name);
        assertEquals("sri murugan stores", parse("add Sri Murugan Stores to the promotional messages").name);
        assertEquals("flipkart", parse("mark Flipkart as promotional").name);
        assertEquals("flipkart", parse("Flipkart is promotional").name);
        assertNull(parse("this is promotional").name);
        assertEquals(Kind.ADD_PROMO, parse("this is promotional").kind);
        c = parse("Flipkart is not promotional");
        assertEquals(Kind.NOT_PROMO, c.kind);
        assertEquals("flipkart", c.name);
        assertEquals(Kind.NOT_PROMO, parse("Flipkart isn't promotional").kind);
        assertEquals(Kind.NOT_PROMO, parse("remove Flipkart from promotional").kind);
        assertEquals(Kind.NOT_PROMO, parse("mark Flipkart as not promotional").kind);
        assertNull(parse("mark this as not promotional").name);
        assertEquals(Kind.NOT_PROMO, parse("mark this as not promotional").kind);
        kind(Kind.SHOW_PROMO, "show my promotional messages", "read my promotional messages", "read the promotions", "list promotional messages",
                "what promotional messages do i have", "delete my promotional messages",
                "go through my promotions", "show me the saved promotional messages");
    }

    @Test
    public void mustNotTrigger() {
        String[] no = {
                // the WhatsApp round-up, the inbox walk-through, "what did I miss", the digest keep their own phrases
                "any new whatsapp messages", "go through my whatsapp messages", "what's on whatsapp", "analyse my whatsapp messages",
                "whatsapp summary", "who messaged me on whatsapp", "any important whatsapp messages", "catch me up", "what did i miss",
                "digest now", "give me a daily digest at 8 am", "read my notifications", "any messages", "read my messages",
                // the notification reader and other features
                "read my whatsapp notifications", "send a whatsapp message to ravi", "read my whatsapp chat with ravi", "open gmail", "check my email",
                "read my emails", "any new emails", "who emailed me", "unread messages",
                // not about promotions
                "add milk to my shopping list", "add a reminder to call ravi", "add this to my notes", "put it in the vault", "mark this as done",
                "is promotional spam", "what is a promotion", "is flipkart promotional", "how many promotional messages this week", "any spam messages today", "how many promotional messages do i have", "how are promotions calculated", "get a promotion at work",
                "i got a promotion", "send my promotional report", "companion", "my companion is sad",
                "be my companion", "talk to me", "i need a companion", "what is new in the news", "whats new with you", "what's the news",
                // stopping, saving and clearing other things
                "stop recording", "stop the music", "start recording", "delete all my notes", "delete my last note", "clear my cart",
                "forget everything about me", "forget all my messages", "wipe the test list", "delete my promotions at work",
                "turn on focus mode", "turn on do not disturb", "turn off the torch", "stop saving money", "save my messages to a file"};
        for (String s : no) {
            Cmd c = parse(s);
            assertTrue("should not be companion's: " + s + " -> " + (c == null ? "" : c.kind), c == null);
        }
    }

    @Test
    public void generalPhrasesAreFlaggedSoTheModeCanGateThem() {
        for (String s : new String[]{"what's new", "any new messages", "anything new", "full report", "do i have any new messages"}) {
            assertTrue(s, parse(s).general);
        }
        for (String s : new String[]{"companion report", "what came on gmail", "sms messages today", "show my promotional messages"}) {
            assertFalse(s, parse(s).general);
        }
    }

    /** No phrase any other feature (or built-in) is documented to answer may be the companion's. */
    @Test
    public void takesNothingFromTheRoutingTableOfRecord() {
        com.example.voiceassistant.features.companion.Companion.modeHint = true;
        CompanionFeature f = new CompanionFeature();
        try {
            for (String owner : com.example.voiceassistant.features.FeatureExamples.owners()) {
                if (owner.equals("companion")) continue;
                for (String phrase : com.example.voiceassistant.features.FeatureExamples.examples(owner)) {
                    assertFalse(owner + ": " + phrase, f.matches(phrase.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " ")));
                }
            }
            for (com.example.voiceassistant.features.FeatureExamples.MustNot m : com.example.voiceassistant.features.FeatureExamples.allMustNot()) {
                if (m.owner.equals("companion")) continue;
                // A row like no("callanswer", "turn on whatsapp delete") keeps a neighbour off companion's OWN phrase (batch 15).
                if (com.example.voiceassistant.features.FeatureExamples.examples("companion").stream().anyMatch(m.phrase::equalsIgnoreCase)) continue;
                assertFalse(m.owner + " must not: " + m.phrase, f.matches(m.phrase.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " ")));
            }
        } finally {
            com.example.voiceassistant.features.companion.Companion.modeHint = false;
        }
    }
}
