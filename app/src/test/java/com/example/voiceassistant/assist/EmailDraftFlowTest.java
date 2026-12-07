package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.AssistantAccessibilityService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Pure-JVM conversation tests for writing an email: draft, read back, edits, and never sending without a yes. */
public class EmailDraftFlowTest {
    private static final String SIG = "Best regards,\nArun\n98765 43210";

    /** A phone with Gmail, one contact with an email, and a fake accessibility service. */
    static final class FakeEnv implements EmailDraftFlow.Env {
        boolean screen = true;
        boolean contacts = true;
        List<String> apps = new ArrayList<>(Arrays.asList(EmailDraftFlow.GMAIL));
        List<EmailDraftFlow.Candidate> people = new ArrayList<>(Arrays.asList(
                new EmailDraftFlow.Candidate("Ravi Kumar", "ravi.kumar@example.com")));
        String opened; // "pkg|to|subject|text"
        String sendSubject;
        String sendText;
        String replied;
        String clipboard;
        boolean sendWorks = true;

        @Override public String signature() { return SIG; }
        @Override public List<String> mailApps() { return apps; }
        @Override public String savedApp() { return null; }
        @Override public void saveApp(String pkg) {}
        @Override public boolean contactsAllowed() { return contacts; }
        @Override public void findContacts(String name, Consumer<List<EmailDraftFlow.Candidate>> found) {
            List<EmailDraftFlow.Candidate> out = new ArrayList<>();
            for (EmailDraftFlow.Candidate cand : people) if (EmailDraftFlow.nameScore(name, cand.name) > 0) out.add(cand);
            found.accept(out);
        }
        @Override public boolean canDriveScreen() { return screen; }
        @Override public boolean openCompose(String pkg, String to, String subject, String text) {
            opened = pkg + "|" + to + "|" + subject + "|" + text;
            return true;
        }
        @Override public void pressSend(String pkg, String subject, String text, AssistantAccessibilityService.Result sent) {
            sendSubject = subject;
            sendText = text;
            sent.done(sendWorks);
        }
        @Override public void replyInApp(String pkg, String text, AssistantAccessibilityService.Result typed) {
            replied = text;
            typed.done(true);
        }
        @Override public void copyToClipboard(String text) { clipboard = text; }
        @Override public boolean aiReady() { return false; }
        @Override public void rewrite(String body, Consumer<String> result) { result.accept(null); }

        List<String> accounts = new ArrayList<>();
        String switchedTo;
        boolean switchWorks = true;
        @Override public void listAccounts(String pkg, Consumer<List<String>> found) { found.accept(accounts); }
        @Override public List<String> cachedAccounts(String pkg) { return accounts; }
        @Override public void switchAccount(String pkg, String email, AssistantAccessibilityService.Result switched) {
            switchedTo = email;
            switched.done(switchWorks);
        }
    }

    private final FakeConversation c = new FakeConversation(null);
    private final FakeEnv env = new FakeEnv();

    private void start(String command) {
        new EmailDraftFlow(c, env).begin(EmailComposer.parse(command));
    }

    @Test
    public void fullCommandDraftsReadsBackAndSendsOnlyAfterYes() {
        start("email ravi about the meeting saying i'll be late");
        String review = c.last();
        assertTrue(review, review.contains("Subject: Meeting."));
        assertTrue(review, review.contains("Hi Ravi, I wanted to let you know that I will be late."));
        assertTrue(review, review.contains("Best regards, Arun"));
        assertFalse("phone number isn't read aloud", review.contains("98765"));
        assertTrue(review, review.contains("Shall I send it?"));
        assertNull("nothing opened before the yes", env.opened);

        assertTrue(c.user("yes"));
        assertEquals(EmailDraftFlow.GMAIL + "|ravi.kumar@example.com|Meeting|Hi Ravi,\n\nI wanted to let you know that "
                + "I will be late.\n\n" + SIG, env.opened);
        assertEquals("Meeting", env.sendSubject);
        assertTrue(c.last(), c.last().contains("Your email to Ravi is on its way"));
    }

    @Test
    public void noCancelsAndNothingIsOpened() {
        start("email ravi saying the files are uploaded");
        assertTrue(c.user("no"));
        assertNull(env.opened);
        assertNull(env.sendText);
        assertTrue(c.last(), c.last().contains("Nothing was sent"));
    }

    @Test
    public void aCommandSaidAsTheBodyAsksCommandOrReply() {
        // P2 (BUG-B14-1 for email): "is call answering on" is a feature's command, not the email body.
        start("write a mail to ravi at gmail dot com");
        assertTrue(c.user("is call answering on"));
        assertTrue(c.last(), c.last().startsWith("Did you mean the command \"is call answering on\", or is that your reply?"));
        assertTrue(c.user("reply"));
        assertTrue(c.last(), c.last().contains("Is call answering on"));
        assertNull(env.sendText);
    }

    @Test
    public void aPlainBodyGoesStraightToTheReadBack() {
        start("write a mail to ravi at gmail dot com");
        assertTrue(c.user("I'll call you later"));
        assertFalse(c.last(), c.last().startsWith("Did you mean"));
        assertTrue(c.last(), c.last().contains("I'll call you later") || c.last().contains("I will call you later"));
    }

    @Test
    public void spokenAddressThenDictationAndEdits() {
        start("write a mail to ravi at gmail dot com");
        assertEquals("What would you like to say to Ravi?", c.last());
        assertTrue(c.user("the files are uploaded"));
        assertTrue(c.last(), c.last().contains("Subject: Files Are Uploaded."));

        assertTrue(c.user("change the subject to files ready"));
        assertTrue(c.last(), c.last().startsWith("Subject changed. Subject: Files Ready."));

        assertTrue(c.user("add that the link is in the drive"));
        assertTrue(c.last(), c.last().contains("The files are uploaded. The link is in the drive."));

        assertTrue(c.user("make it more formal"));
        assertTrue(c.last(), c.last().contains("Dear Ravi,"));

        assertTrue(c.user("read it again"));
        assertTrue(c.last(), c.last().contains("Subject: Files Ready."));
        assertNull(env.opened);

        // Accessibility off: the draft is left open and Jarvis says so.
        env.screen = false;
        assertTrue(c.user("send it"));
        assertTrue(env.opened, env.opened.startsWith(EmailDraftFlow.GMAIL + "|ravi@gmail.com|Files Ready|Dear Ravi,\n\n"));
        assertNull("Send isn't pressed without the service", env.sendText);
        assertTrue(c.last(), c.last().contains("just tap send"));
    }

    @Test
    public void dontSendItYetHoldsTheDraft() {
        start("email ravi saying the files are uploaded");
        assertTrue(c.user("no don't send it yet"));
        assertNull("'send' inside a refusal is never a yes", env.opened);
        assertNull(env.sendText);
        assertTrue(c.last(), c.last().contains("I'll hold it"));
        assertTrue(c.user("send it"));
        assertTrue(env.opened, env.opened.contains("ravi.kumar@example.com"));
    }

    @Test
    public void sendItToSomeoneElseNeverSendsToTheOldRecipient() {
        env.people.add(new EmailDraftFlow.Candidate("Priya S", "priya@example.com"));
        start("email ravi saying the files are uploaded");
        assertTrue(c.user("send it to priya"));
        assertNull("not sent to Ravi", env.opened);
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
        assertTrue(c.last(), c.last().contains("Priya"));
        assertTrue(c.user("yes"));
        assertTrue(env.opened, env.opened.contains("|priya@example.com|"));
    }

    @Test
    public void sendItToTheSamePersonSends() {
        start("email ravi saying the files are uploaded");
        assertTrue(c.user("send it to ravi"));
        assertTrue(env.opened, env.opened.contains("|ravi.kumar@example.com|"));
    }

    @Test
    public void unknownContactAsksForTheAddress() {
        start("send an email to priya");
        assertTrue(c.last(), c.last().contains("I don't have an email address for Priya"));
        assertTrue(c.user("priya dot s at outlook dot com"));
        assertEquals("What would you like to say to Priya?", c.last());
    }

    @Test
    public void replyUsesTheThreadAndKeepsTheSubject() {
        new EmailDraftFlow(c, env).beginReply(EmailDraftFlow.GMAIL, "me, Ravi Kumar 3", "Re: Budget", null);
        assertEquals("What should I say?", c.last());
        assertTrue(c.user("thanks i'll check the numbers"));
        String review = c.last();
        assertTrue(review, review.contains("Subject: Re: Budget."));
        assertTrue(review, review.contains("Hi Ravi, Thank you, I will check the numbers.")
                || review.contains("Hi Ravi, Thank you. I will check the numbers.")
                || review.contains("Hi Ravi, Thanks"));

        assertTrue(c.user("change the subject to hello"));
        assertTrue(c.last(), c.last().contains("Subject: Re: Budget."));

        assertTrue(c.user("yes send it"));
        assertNull("replies never open a new compose", env.opened);
        assertTrue(env.replied, env.replied.startsWith("Hi Ravi,\n\n"));
        assertTrue(env.replied, env.replied.endsWith(SIG));
        assertNull("the thread keeps its subject", env.sendSubject);
        assertTrue(c.last(), c.last().contains("replied to Ravi"));
    }

    @Test
    public void replyWithoutAccessibilityCopiesTheText() {
        env.screen = false;
        new EmailDraftFlow(c, env).beginReply(EmailDraftFlow.GMAIL, "Ravi", "Budget", "sounds good");
        assertTrue(c.user("yes"));
        assertTrue(env.clipboard, env.clipboard.startsWith("Hi Ravi,"));
        assertNull(env.sendText);
    }

    @Test
    public void unrelatedRepliesArePassedOnAfterOneRetry() {
        start("email ravi saying the files are uploaded");
        assertTrue(c.user("what's the weather"));
        assertTrue(c.last(), c.last().startsWith("Sorry, shall I send it?"));
        assertFalse(c.user("what's the weather"));
        assertNull(env.opened);
    }

    private void startWithAccount(String command) {
        EmailDraftFlow flow = new EmailDraftFlow(c, env);
        flow.accountHint = MailAccounts.hint(command);
        flow.begin(EmailComposer.parse(MailAccounts.strip(command)));
    }

    private static final List<String> FOUR = Arrays.asList("arun@gmail.com", "arun.k@certusone.in", "arunkumar@yahoo.com",
            "arun.home@gmail.com");

    @Test
    public void severalAccountsAreListedAndAskedThenSwitchedBeforeSending() {
        env.accounts = new ArrayList<>(FOUR);
        start("email ravi saying the files are uploaded");
        String q = c.last();
        assertTrue(q, q.contains("You're signed in to Gmail with 4 accounts: arun@gmail.com, arun.k@certusone.in, "
                + "arunkumar@yahoo.com and arun.home@gmail.com. Which one should I send it from?"));
        assertTrue(c.user("the fourth one"));
        assertTrue(c.last(), c.last().startsWith("Here's the draft. From arun.home@gmail.com."));
        assertNull(env.switchedTo);
        assertTrue(c.user("yes"));
        assertEquals("arun.home@gmail.com", env.switchedTo);
        assertTrue(env.opened, env.opened.startsWith(EmailDraftFlow.GMAIL + "|ravi.kumar@example.com|"));
        assertEquals("Files Are Uploaded", env.sendSubject);
    }

    @Test
    public void accountNamedInTheRequestIsUsedWithoutAsking() {
        env.accounts = new ArrayList<>(FOUR);
        startWithAccount("send an email to ravi from my office account saying the report is ready");
        assertTrue(c.last(), c.last().startsWith("Here's the draft. From arun.k@certusone.in."));
        assertTrue(c.last(), c.last().contains("The report is ready."));
    }

    @Test
    public void unknownNamedAccountAsksAndCancelSendsNothing() {
        env.accounts = new ArrayList<>(FOUR);
        startWithAccount("email ravi using my college mail saying hi");
        assertTrue(c.last(), c.last().startsWith("I couldn't find an account matching college. You're signed in to Gmail with 4 accounts"));
        assertTrue(c.user("cancel"));
        assertNull(env.opened);
        assertNull(env.switchedTo);
    }

    @Test
    public void failedSwitchNeverPressesSend() {
        env.accounts = new ArrayList<>(FOUR);
        start("email ravi saying hi");
        assertTrue(c.user("arun at gmail dot com"));
        env.switchWorks = false;
        assertTrue(c.user("yes"));
        assertEquals("arun@gmail.com", env.switchedTo);
        assertNull("not sent from the wrong account", env.sendText);
        assertTrue(c.last(), c.last().contains("check the From address"));
    }

    @Test
    public void accountHintsAndMatching() {
        assertEquals("office", MailAccounts.hint("send an email to ravi from my office account"));
        assertEquals("arun@gmail.com", MailAccounts.hint("check emails on arun at gmail dot com"));
        assertEquals("work", MailAccounts.hint("check my work mail"));
        assertEquals("", MailAccounts.hint("check my email"));
        assertEquals("", MailAccounts.hint("send an email to ravi"));
        assertEquals("send an email to ravi saying hi", MailAccounts.strip("send an email to ravi from my office account saying hi"));
        assertEquals("arun.k@certusone.in", MailAccounts.match("the work one", FOUR));
        assertEquals("arunkumar@yahoo.com", MailAccounts.match("yahoo", FOUR));
        assertEquals("arun.home@gmail.com", MailAccounts.match("the last one", FOUR));
        assertEquals("arun.home@gmail.com", MailAccounts.match("4", FOUR));
        assertEquals("arun@gmail.com", MailAccounts.match("arun at gmail dot com", FOUR));
        assertNull(MailAccounts.match("personal", FOUR)); // three personal accounts: ask again
    }
}
