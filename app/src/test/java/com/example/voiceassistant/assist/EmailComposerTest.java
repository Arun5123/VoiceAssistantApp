package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Pure-JVM tests for how Jarvis writes emails: commands, addresses, subjects, greetings, bodies, signature. */
public class EmailComposerTest {

    // ---------------------------------------------------------------- recognising compose requests

    @Test
    public void recognisesComposeRequests() {
        String[] yes = {"send an email to ravi", "email ravi about the meeting saying i'll be late",
                "write a mail to ravi at gmail.com", "send ravi an email", "compose an email to hr", "mail ravi that i'm on leave",
                "send a mail", "draft an email to priya", "reply to this email", "reply to ravi's email saying thanks",
                "send an email to ravi in gmail", "write an email", "email to ravi"};
        for (String c : yes) assertTrue(c, EmailComposer.isComposeRequest(c));
        String[] no = {"check my email", "read my emails", "emails from yesterday", "any email from ravi",
                "open gmail", "email from ravi", "what emails did i get today", "mail today", "send a message to ravi",
                "what is ravi's email id", "email id of ravi", "emails this week", "send me my emails"};
        for (String c : no) assertFalse(c, EmailComposer.isComposeRequest(c));
    }

    // ---------------------------------------------------------------- parsing

    @Test
    public void parsesRecipientTopicAndBody() {
        EmailComposer.Request r = EmailComposer.parse("email ravi about the meeting saying i'll be late");
        assertEquals("ravi", r.name);
        assertEquals("the meeting", r.about);
        assertEquals("i'll be late", r.body);

        r = EmailComposer.parse("send an email to ravi kumar");
        assertEquals("ravi kumar", r.name);
        assertEquals("", r.about);
        assertEquals("", r.body);

        r = EmailComposer.parse("send ravi an email regarding the invoice");
        assertEquals("ravi", r.name);
        assertEquals("the invoice", r.about);

        r = EmailComposer.parse("email priya that the files are uploaded");
        assertEquals("priya", r.name);
        assertEquals("the files are uploaded", r.body);

        r = EmailComposer.parse("send an email to ravi and tell him the meeting moved to 5");
        assertEquals("ravi", r.name);
        assertEquals("the meeting moved to 5", r.body);

        r = EmailComposer.parse("send a mail to my boss with subject budget review and say please check the numbers");
        assertEquals("boss", r.name);
        assertEquals("budget review", r.about);
        assertEquals("please check the numbers", r.body);

        r = EmailComposer.parse("email ravi and ask him to send the report by friday");
        assertEquals("ravi", r.name);
        assertEquals("could you please send the report by friday", r.body);

        // "about" inside the message belongs to the message.
        r = EmailComposer.parse("email ravi saying the call is about budgets");
        assertEquals("", r.about);
        assertEquals("the call is about budgets", r.body);
    }

    @Test
    public void parsesSpokenAddressesInCommands() {
        EmailComposer.Request r = EmailComposer.parse("write a mail to ravi at gmail.com");
        assertEquals("ravi@gmail.com", r.address);
        assertEquals("", r.name);

        r = EmailComposer.parse("send an email to ravi dot kumar at the rate yahoo.co.in about lunch");
        assertEquals("ravi.kumar@yahoo.co.in", r.address);
        assertEquals("lunch", r.about);

        r = EmailComposer.parse("send an email to ravi in outlook");
        assertEquals("ravi", r.name);
        assertEquals("outlook", r.app);

        r = EmailComposer.parse("write a mail to ravi at gmail.com");
        assertEquals("", r.app); // gmail is the address, not the app
    }

    @Test
    public void parsesReplies() {
        EmailComposer.Request r = EmailComposer.parse("reply to this email");
        assertTrue(r.reply);
        assertTrue(r.onScreen);
        assertEquals("", r.body);

        r = EmailComposer.parse("reply to ravi's email saying thanks i'll check");
        assertTrue(r.reply);
        assertFalse(r.onScreen);
        assertEquals("ravi", r.name);
        assertEquals("thanks i'll check", r.body);

        r = EmailComposer.parse("reply to the email from priya");
        assertEquals("priya", r.name);
    }

    @Test
    public void understandsSpokenAddresses() {
        assertEquals("ravi@gmail.com", EmailComposer.spokenAddress("ravi at gmail dot com"));
        assertEquals("ravi@gmail.com", EmailComposer.spokenAddress("ravi at gmail.com"));
        assertEquals("ravi@gmail.com", EmailComposer.spokenAddress("ravi at gmail"));
        assertEquals("ravi.kumar99@yahoo.co.in", EmailComposer.spokenAddress("ravi dot kumar nine 9 at the rate yahoo dot co dot in"));
        assertEquals("ravi_k@outlook.com", EmailComposer.spokenAddress("r a v i underscore k at outlook dot com"));
        assertEquals("aarun@certusone.in", EmailComposer.spokenAddress("double a r u n at certusone dot in"));
        assertEquals("ravi@gmail.com", EmailComposer.spokenAddress("it's ravi at gmail dot com"));
        assertEquals("ravi@gmail.com", EmailComposer.spokenAddress("Ravi@Gmail.com"));
        assertNull(EmailComposer.spokenAddress("ravi"));
        assertNull(EmailComposer.spokenAddress("ravi at the office"));
        assertNull(EmailComposer.spokenAddress(""));
    }

    // ---------------------------------------------------------------- subjects

    @Test
    public void subjectFromTopic() {
        assertEquals("Meeting", EmailComposer.subjectFrom("the meeting", "i'll be late"));
        assertEquals("Budget Review for Q3", EmailComposer.subjectFrom("budget review for q3", ""));
        assertEquals("Tomorrow's Trip to the Office", EmailComposer.subjectFrom("tomorrow's trip to the office", ""));
    }

    @Test
    public void subjectFromBody() {
        assertEquals("Running Late", EmailComposer.subjectFrom("", "I'll be late today"));
        assertEquals("Running Late for the Meeting", EmailComposer.subjectFrom("", "i will be late for the meeting"));
        assertEquals("Sick Leave", EmailComposer.subjectFrom("", "I'm not feeling well so I won't come to the office today"));
        assertEquals("Leave Request", EmailComposer.subjectFrom("", "I need to take leave on Friday"));
        assertEquals("Thank You for the Gift", EmailComposer.subjectFrom("", "thank you so much for the gift"));
        assertEquals("Send the Quarterly Report by Friday", EmailComposer.subjectFrom("", "please send me the quarterly report by friday"));
        assertEquals("Files Are Uploaded", EmailComposer.subjectFrom("", "the files are uploaded and ready"));
        assertEquals("Quick Note", EmailComposer.subjectFrom("", ""));
        String longOne = EmailComposer.subjectFrom("", "please arrange the projector chairs tables water bottles snacks notepads pens for everyone");
        assertTrue(longOne, longOne.split(" ").length <= 8);
    }

    @Test
    public void replySubjectsNeverDoubleUp() {
        assertEquals("Re: Budget", EmailComposer.replySubject("Budget"));
        assertEquals("Re: Budget", EmailComposer.replySubject("Re: Budget"));
        assertEquals("Re: Budget", EmailComposer.replySubject("RE: Re: budget".replace("budget", "Budget")));
        assertEquals("Re: Budget", EmailComposer.replySubject("Re[2]: Budget"));
        assertEquals("Re: Fwd: Budget", EmailComposer.replySubject("Fwd: Budget"));
        assertEquals("Re: Your Email", EmailComposer.replySubject(""));
    }

    @Test
    public void titleCaseKeepsSmallWordsAndAcronyms() {
        assertEquals("Report for the HR Team", EmailComposer.titleCase("report for the HR team"));
        assertEquals("Plan for Next Week", EmailComposer.titleCase("plan for next week and"));
    }

    // ---------------------------------------------------------------- greetings

    @Test
    public void greetsByFirstName() {
        assertEquals("Hi Ravi,", EmailComposer.greeting("Ravi Kumar", false));
        assertEquals("Dear Ravi,", EmailComposer.greeting("ravi kumar", true));
        assertEquals("Hi Ravi,", EmailComposer.greeting("ravi.kumar99@gmail.com", false));
        assertEquals("Hello,", EmailComposer.greeting("support@shop.com", false));
        assertEquals("Hello,", EmailComposer.greeting("hr@certusone.in", false));
        assertEquals("Hello,", EmailComposer.greeting("", false));
        assertEquals("Dear Dr. Kumar,", EmailComposer.greeting("Dr Ravi Kumar", true));
    }

    @Test
    public void cleansGmailSenderColumn() {
        assertEquals("Ravi Kumar", EmailComposer.cleanSender("Ravi Kumar"));
        assertEquals("Ravi", EmailComposer.cleanSender("me, Ravi 3"));
        assertEquals("Priya", EmailComposer.cleanSender("Priya, me (2)"));
        assertEquals("Ravi Kumar", EmailComposer.cleanSender("Ravi Kumar <ravi@x.com>"));
        assertEquals("", EmailComposer.cleanSender("me"));
    }

    // ---------------------------------------------------------------- bodies

    @Test
    public void polishesUpdatesAndRequests() {
        assertEquals("I wanted to let you know that I will be late.", EmailComposer.polishBody("i'll be late"));
        assertEquals("Could you please send me the report by Friday?\n\nThank you.",
                EmailComposer.polishBody("send me the report by friday"));
        assertEquals("Could you please check the numbers?\n\nThank you.", EmailComposer.polishBody("please check the numbers"));
        assertEquals("Thank you for the quick update.", EmailComposer.polishBody("thanks for the quick update"));
        assertEquals("I am sorry I missed your call.", EmailComposer.polishBody("sorry i missed your call"));
        assertEquals("The files are uploaded.", EmailComposer.polishBody("the files are uploaded"));
        assertEquals("Could you please come tomorrow?\n\nThank you.", EmailComposer.polishBody("can you come tomorrow"));
    }

    @Test
    public void editsKeepTheFacts() {
        String body = EmailComposer.polishBody("i'll be late");
        assertEquals("I would like to inform you that I will be late.\n\nThank you for your time.", EmailComposer.formal(body));
        assertEquals("I will be late.", EmailComposer.shorter(body));
        assertEquals("Please send me the report.", EmailComposer.shorter(EmailComposer.polishBody("send me the report")));
        String added = EmailComposer.addSentence(EmailComposer.polishBody("send me the report"), "that it's urgent");
        assertEquals("Could you please send me the report? It is urgent.\n\nThank you.", added);
    }

    // ---------------------------------------------------------------- the whole email

    @Test
    public void signatureGoesLastAfterABlankLine() {
        EmailComposer.Draft d = new EmailComposer.Draft();
        d.toName = "Ravi Kumar";
        d.subject = "Running Late";
        d.body = EmailComposer.polishBody("i'll be late");
        String sig = "Best regards,\nArun\n+91 98765 43210";
        assertEquals("Hi Ravi,\n\nI wanted to let you know that I will be late.\n\nBest regards,\nArun\n+91 98765 43210", d.text(sig));
        // Spoken: subject first, phone number skipped.
        assertEquals("Subject: Running Late. Hi Ravi, I wanted to let you know that I will be late. Best regards, Arun.",
                EmailComposer.spoken(d, sig));
        assertEquals("Hello,\n\nHi there.", EmailComposer.compose("Hello,", "Hi there.", ""));
    }

    @Test
    public void rejectsAiRewritesThatInventFacts() {
        String original = "I wanted to let you know that I will be late for the meeting.";
        assertEquals("I will be a little late for the meeting.",
                EmailComposer.safeRewrite(original, "Hi Ravi,\n\nI will be a little late for the meeting.\n\nBest regards,\nArun"));
        assertNull(EmailComposer.safeRewrite(original, "I will be 20 minutes late for the meeting."));
        assertNull(EmailComposer.safeRewrite(original, "I will be late for the meeting with Suresh."));
        assertNull(EmailComposer.safeRewrite(original, "I will be late for the meeting on Monday."));
        assertNull(EmailComposer.safeRewrite(original, ""));
        assertNull(EmailComposer.safeRewrite(original, "[Your name]"));
    }
}
