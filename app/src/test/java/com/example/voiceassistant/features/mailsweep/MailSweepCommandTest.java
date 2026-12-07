package com.example.voiceassistant.features.mailsweep;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.FeatureExamples;

import org.junit.Test;

import java.util.Locale;

public class MailSweepCommandTest {
    static final String[] YES = {
            "check my email", "check my emails", "check my mail", "Check my email.", "read my emails", "read my mail", "check Gmail and Outlook",
            "check my gmail and outlook", "check gmail and outlook emails", "check both gmail and outlook", "check g mail and out look",
            "any new email", "any new emails", "any new mail", "do I have any new email", "do I have any new mail", "have I got any email",
            "jarvis check my email please", "can you check my emails", "please check my mail now", "check all my emails", "check my new emails",
            "check my unread emails", "sweep my inbox", "sweep my email", "check my email and read them to me",
            "what's new in my email", "check my emails in both apps", "go ahead and check my email", "check my e-mail", "see my emails"};

    static final String[] NO = {
            "check my email from Ravi", "emails from yesterday", "read my latest email", "read that email", "check my gmail", "check my outlook",
            "go through my gmail", "go through my emails", "check my unreplied emails", "reply to Ravi's email saying ok", "send an email to Ravi",
            "write an email", "check my office mail", "check my emails today", "any new emails from Amazon", "any new messages", "any new whatsapp messages",
            "check my whatsapp messages", "what came on gmail", "show my promotional messages", "what's my email address", "email Ravi",
            "read my messages", "check my balance", "check my emails and delete them", "do I have any messages", "read my notifications",
            "check my inbox", "what's new", "check my sms", "what's in my inbox"};

    @Test
    public void takesTheWholeInboxPhrases() {
        for (String p : YES) assertTrue(p, MailSweepCommand.matches(p));
    }

    @Test
    public void leavesNarrowerPhrasesToTheirOwners() {
        for (String p : NO) assertFalse(p, MailSweepCommand.matches(p));
    }

    @Test
    public void emptyAndNull() {
        assertFalse(MailSweepCommand.matches(null));
        assertFalse(MailSweepCommand.matches(""));
    }

    private static String spoken(String phrase) {
        return phrase.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " ");
    }

    /** No phrase another feature documents as its own (examples or must-not-trigger) is the sweep's. */
    @Test
    public void takesNothingFromTheRoutingTableOfRecord() {
        for (String owner : FeatureExamples.owners()) {
            if (owner.equals("mailsweep")) continue;
            for (String phrase : FeatureExamples.examples(owner)) {
                assertFalse(owner + ": " + phrase, MailSweepCommand.matches(spoken(phrase)));
            }
        }
        for (FeatureExamples.MustNot m : FeatureExamples.allMustNot()) {
            // The registry note "reading the inbox stays a built-in" is what the sweep deliberately replaces (NEEDS-mailsweep.md item 2).
            if (m.owner.equals("email-compose") && m.phrase.equals("read my emails")) continue;
            assertFalse(m.owner + " must not: " + m.phrase, MailSweepCommand.matches(spoken(m.phrase)));
        }
    }
}
