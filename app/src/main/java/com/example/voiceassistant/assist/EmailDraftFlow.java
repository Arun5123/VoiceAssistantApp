package com.example.voiceassistant.assist;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writing an email by voice, like a PA: who it's for -> what to say -> a draft with a proper subject,
 * greeting, polished body and the owner's signature, read back -> edits -> one clear "yes" sends it.
 *
 * <p>What the user can say:
 * <ul>
 *   <li>"send an email to Ravi", "email Ravi about the meeting saying I'll be late",
 *       "write a mail to ravi at gmail dot com", "send Ravi an email in Outlook";</li>
 *   <li>after Jarvis reads an email: "reply" / "yes" -> "What should I say?";
 *       "reply to this email" with an email open in Gmail or Outlook;</li>
 *   <li>while reviewing: "change the subject to Budget", "add that it's urgent", "make it more formal",
 *       "make it shorter", "make it friendly", "rephrase", "change the message", "read it again",
 *       "send it" / "yes", "no" / "cancel".</li>
 * </ul>
 * Nothing is sent without a yes. Replies use the mail app's own Reply button, so the thread and the
 * recipient stay right. Without the accessibility permission the draft is left open to tap Send.
 */
public final class EmailDraftFlow {
    private static final String TAG = "EmailDraftFlow";
    static final String GMAIL = "com.google.android.gm";
    static final String OUTLOOK = "com.microsoft.office.outlook";

    private static final Pattern SUBJECT_TO = Pattern.compile("^(?:please )?(?:(?:change|set|make|update|replace|edit|rename)\\s+"
            + "(?:the\\s+)?subject(?:\\s+line)?\\s+(?:to|as|into|with)\\s+|(?:the\\s+)?subject(?:\\s+line)?\\s+(?:should be|is|as|to|will be)\\s+"
            + "|(?:new|make the)\\s+subject\\s+)(.+)$");
    private static final Pattern SUBJECT_ASK = Pattern.compile("\\b(?:change|edit|update|different|new|fix)\\s+(?:the\\s+)?subject\\b");
    private static final Pattern ADD = Pattern.compile("^(?:also |and |please )?(?:add|append|also say|and say|also mention|"
            + "mention|include|also tell (?:him|her|them)|and tell (?:him|her|them)|tell (?:him|her|them))\\s+(?:that\\s+)?(.+)$");
    private static final Pattern FORMAL = TextMatcher.keywords("formal", "professional", "polite", "respectful", "official",
            "மரியாதையாக");
    private static final Pattern SHORT = TextMatcher.keywords("shorter", "short", "brief", "briefer", "concise", "shorten",
            "cut it down", "சுருக்கமாக");
    private static final Pattern CASUAL = TextMatcher.keywords("casual", "friendly", "informal", "relaxed", "warmer",
            "சாதாரணமாக");
    private static final Pattern READ_AGAIN = TextMatcher.keywords("read it again", "read again", "read it back", "read back",
            "repeat", "say it again", "once more", "read it", "read the email", "read the mail", "how does it look",
            "மீண்டும் படி", "திரும்ப சொல்");
    private static final Pattern REPHRASE = TextMatcher.keywords("rephrase", "reword", "rewrite it", "improve", "improve it",
            "better", "polish", "polish it", "மாற்றி எழுது");
    private static final Pattern NEW_BODY = TextMatcher.keywords("change the message", "change the body", "change the content",
            "change the text", "change what it says", "new message", "start over", "different message", "rewrite the message",
            "மாற்று");
    private static final Pattern UNDO = TextMatcher.keywords("undo", "original", "as i said", "my words", "my own words",
            "பழையபடி");
    private static final Pattern SEND = TextMatcher.keywords("send", "send it", "send now", "go ahead", "shoot it",
            "அனுப்பு", "அனுப்புங்க");
    private static final Pattern CANCEL = Pattern.compile("^(?:no|nope|no thanks|cancel|cancel it|stop|never mind|nevermind|"
            + "forget it|don't send|don't send it|do not send|do not send it|discard|discard it|drop it|leave it|"
            + "வேண்டாம்|ரத்து)$");
    /** "don't send it yet", "no, do not send it", "not yet": contains "send" but is never a yes. */
    private static final Pattern NOT_SEND = Pattern.compile("(?i)\\b(?:don'?t|do not|never)\\b[^.?!]*\\bsend\\b|"
            + "\\bnot (?:yet|now)\\b|\\bsend (?:it )?later\\b|அனுப்ப வேண்டாம்");
    /** "send it to Priya", "yes, send it to Priya instead": names who it should go to. */
    private static final Pattern SEND_TO = Pattern.compile("(?i)^(?:yes|yeah|ok|okay)?[, ]*(?:please\\s+)?(?:send|mail|email)"
            + "\\s+(?:it|this|that|the (?:e-?mail|mail))\\s+to\\s+(.+?)(?:\\s+instead)?[.!]?$");
    private static final Pattern GMAIL_WORD = TextMatcher.keywords("gmail", "google", "ஜிமெயில்");
    private static final Pattern OUTLOOK_WORD = TextMatcher.keywords("outlook", "microsoft", "hotmail", "அவுட்லுக்");

    /** One contact's email address. */
    static final class Candidate {
        final String name;
        final String email;

        Candidate(String name, String email) {
            this.name = name;
            this.email = email;
        }
    }

    /** Everything the flow needs from the phone, so the conversation can be tested on the JVM. */
    interface Env {
        String signature();

        /** Installed mail apps among Gmail and Outlook. */
        List<String> mailApps();

        String savedApp();

        void saveApp(String pkg);

        boolean contactsAllowed();

        /** Contacts with an email whose name matches; calls back on the main thread. */
        void findContacts(String name, Consumer<List<Candidate>> found);

        /** Whether the accessibility service can press Send / Reply. */
        boolean canDriveScreen();

        /** Opens the app's compose screen prefilled; false when it couldn't be opened. */
        boolean openCompose(String pkg, String to, String subject, String text);

        /**
         * Presses Send once the compose screen shows {@code text} (typing it, and an empty subject,
         * in if the app dropped them). {@code subject} is null for replies.
         */
        void pressSend(String pkg, String subject, String text, AssistantAccessibilityService.Result sent);

        /** Presses Reply in the opened email and types {@code text} (does not send). */
        void replyInApp(String pkg, String text, AssistantAccessibilityService.Result typed);

        void copyToClipboard(String text);

        boolean aiReady();

        /** The on-device AI's polished version of {@code body}, on a background thread; null when it has none. */
        void rewrite(String body, Consumer<String> result);

        /** Opens {@code pkg} and reads the accounts signed in to it (main thread; empty when unknown). */
        void listAccounts(String pkg, Consumer<List<String>> accounts);

        /** The accounts seen in {@code pkg} last time (no screen work). */
        List<String> cachedAccounts(String pkg);

        /** Opens {@code pkg} and switches it to {@code email}, so the new email is sent from it. */
        void switchAccount(String pkg, String email, AssistantAccessibilityService.Result switched);
    }

    private final Conversation c;
    private final Env env;
    private final EmailComposer.Draft d = new EmailComposer.Draft();
    /** Package of the mail app to send from; null = any email app (can't press Send then). */
    private String app;
    /** The account to send from (null: the app's current one), and the one named in the request. */
    private String account;
    String accountHint = "";
    private String about = "";
    /** What the user dictated, for "undo". */
    private String dictated = "";
    private boolean reviewedOnce;
    private int unclear;
    private boolean aiTried;
    private int nextVariant;

    EmailDraftFlow(Conversation c, Env env) {
        this.c = c;
        this.env = env;
    }

    // ------------------------------------------------------------------ entry points

    /** "send an email to Ravi ...", "reply to this email", "reply to Ravi's email". */
    public static void start(Conversation c, String command) {
        String hint = MailAccounts.hint(command);
        EmailComposer.Request r = EmailComposer.parse(MailAccounts.strip(command));
        if (r.reply && !r.onScreen) {
            // "reply to Ravi's email": find it in the inbox and read it first; the reply is offered after.
            EmailFlow.replyTo(c, r.name, r.body, appPackage(r.app));
            return;
        }
        EmailDraftFlow flow = new EmailDraftFlow(c, new AndroidEnv(c.context()));
        flow.accountHint = hint;
        flow.begin(r);
    }

    /**
     * After Jarvis read an email open in {@code mailPackage}: asks what to say (unless {@code body}
     * was already said), drafts it and replies through the app's Reply button.
     */
    public static void reply(Conversation c, String mailPackage, String sender, String subject, String body) {
        new EmailDraftFlow(c, new AndroidEnv(c.context())).beginReply(mailPackage, sender, subject, body);
    }

    static String appPackage(String name) {
        if ("gmail".equals(name)) return GMAIL;
        if ("outlook".equals(name)) return OUTLOOK;
        return null;
    }

    void begin(EmailComposer.Request r) {
        app = appPackage(r.app);
        if (r.reply) {
            String front = AssistantAccessibilityService.foregroundPackage();
            if (!env.canDriveScreen() || front == null || !(front.equals(GMAIL) || front.equals(OUTLOOK))
                    || !AssistantAccessibilityService.showsOpenEmail(front)) {
                c.reply(c.t("முதலில் அந்த மெயிலைத் திறங்கள், பிறகு 'இதற்கு பதில் அனுப்பு' என்று சொல்லுங்கள். அல்லது 'என் மெயில்களைப் படி' என்று சொல்லுங்கள்.",
                        "Open the email first, then say 'reply to this email'. Or say 'check my email' and I'll read them to you."));
                return;
            }
            beginReply(front, "", "", r.body);
            return;
        }
        about = r.about;
        dictated = r.body;
        if (!r.address.isEmpty()) {
            d.toAddress = r.address;
            afterRecipient();
        } else if (!r.name.isEmpty()) {
            findRecipient(r.name);
        } else {
            askRecipient();
        }
    }

    void beginReply(String mailPackage, String sender, String subject, String body) {
        d.reply = true;
        app = mailPackage;
        d.toName = EmailComposer.cleanSender(sender);
        d.subject = subject == null || subject.trim().isEmpty() ? "" : EmailComposer.replySubject(subject);
        dictated = body == null ? "" : body;
        afterRecipient();
    }

    // ------------------------------------------------------------------ who it's for

    private void askRecipient() {
        c.ask(c.t("யாருக்கு மெயில் அனுப்ப வேண்டும்? பெயரைச் சொல்லுங்கள், அல்லது முகவரியை 'ravi at gmail dot com' என்பது போல் சொல்லுங்கள்.",
                "Who's it for? Say a name, or spell out the address, like ravi at gmail dot com."), reply -> {
            if (isCancel(reply)) return cancelled();
            String address = EmailComposer.spokenAddress(reply);
            if (address != null) {
                d.toAddress = address;
                afterRecipient();
                return true;
            }
            String name = EmailComposer.cleanName(reply.trim().replaceFirst("^(?:to|it's for|it is for|for|send it to)\\s+", ""));
            if (name.isEmpty() || TextMatcher.wordCount(name) > 4) return false;
            findRecipient(name);
            return true;
        });
    }

    private void findRecipient(String name) {
        if (!env.contactsAllowed()) {
            askAddress(name, c.t("தொடர்புகள் அனுமதி இல்லாததால் முகவரியைப் பார்க்க முடியவில்லை. ",
                    "I can't look in your contacts without the contacts permission. "));
            return;
        }
        env.findContacts(name, found -> chooseCandidate(name, found));
    }

    private void chooseCandidate(String name, List<Candidate> found) {
        if (found.isEmpty()) {
            askAddress(name, "");
            return;
        }
        Map<String, List<String>> byName = new LinkedHashMap<>();
        for (Candidate cand : found) {
            List<String> emails = byName.computeIfAbsent(cand.name, k -> new ArrayList<>());
            if (!emails.contains(cand.email)) emails.add(cand.email);
        }
        List<String> names = strongest(name, new ArrayList<>(byName.keySet()));
        boolean exact = names.get(0).equalsIgnoreCase(name.trim());
        if (names.size() > 1 && !exact) {
            List<String> options = names.subList(0, Math.min(3, names.size()));
            c.ask(c.t(joinOr(options) + " — யாருக்கு?", "Which " + EmailComposer.capitalize(name.split(" ")[0]) + ": "
                    + joinOr(options) + "?"), reply -> {
                if (isCancel(reply)) return cancelled();
                String picked = pickOption(reply, options);
                if (picked == null) return false;
                chooseAddress(picked, byName.get(picked));
                return true;
            });
            return;
        }
        chooseAddress(names.get(0), byName.get(names.get(0)));
    }

    private void chooseAddress(String name, List<String> emails) {
        d.toName = name;
        if (emails.size() == 1) {
            d.toAddress = emails.get(0);
            afterRecipient();
            return;
        }
        List<String> options = emails.subList(0, Math.min(3, emails.size()));
        c.ask(c.t(name + " க்கு " + options.size() + " முகவரிகள் உள்ளன: " + joinOr(options) + ". எதற்கு?",
                name + " has " + options.size() + " email addresses: " + joinOr(options) + ". Which one?"), reply -> {
            if (isCancel(reply)) return cancelled();
            String picked = EmailFlow.matchAccount(reply, options);
            if (picked == null) return false;
            d.toAddress = picked;
            afterRecipient();
            return true;
        });
    }

    private int addressTries;

    private void askAddress(String name, String lead) {
        String who = EmailComposer.firstName(name).isEmpty() ? name : EmailComposer.firstName(name);
        c.ask(lead + c.t(who + " அவர்களின் மெயில் முகவரி என்னிடம் இல்லை. முகவரி என்ன? 'ravi at gmail dot com' என்பது போல் சொல்லுங்கள்.",
                "I don't have an email address for " + who + ". What's the address? You can spell it out, like ravi at gmail dot com."),
                reply -> {
                    if (isCancel(reply)) return cancelled();
                    String address = EmailComposer.spokenAddress(reply);
                    if (address == null) {
                        if (addressTries++ > 0) return false;
                        askAddress(name, c.t("மன்னிக்கவும், முழு முகவரி கேட்கவில்லை. ", "Sorry, I didn't catch a full address. "));
                        return true;
                    }
                    d.toName = name;
                    d.toAddress = address;
                    afterRecipient();
                    return true;
                });
    }

    // ------------------------------------------------------------------ what to say

    private void afterRecipient() {
        if (dictated != null && !dictated.trim().isEmpty()) {
            draft(dictated);
            return;
        }
        String who = EmailComposer.firstName(d.toName.isEmpty() ? d.toAddress : d.toName);
        String question = d.reply
                ? c.t("என்ன பதில் சொல்லட்டும்?", "What should I say?")
                : who.isEmpty()
                ? c.t("மெயிலில் என்ன சொல்ல வேண்டும்?", "What would you like to say?")
                : c.t(who + " அவர்களுக்கு என்ன சொல்ல வேண்டும்?", "What would you like to say to " + who + "?");
        c.ask(question, reply -> {
            if (isCancel(reply)) return cancelled();
            if (reply.trim().isEmpty()) return false;
            // BUG-B14-1 (P2): a feature's command said here is not the email body; ask which it is first.
            if (Confirm.commandOrDraft(c, reply, reply, t -> {
                dictated = t;
                draft(t);
            })) return true;
            dictated = reply;
            draft(reply);
            return true;
        });
    }

    private void draft(String text) {
        d.body = EmailComposer.polishBody(text);
        if (!d.reply) d.subject = EmailComposer.subjectFrom(about, text);
        chooseAppThenReview();
    }

    private void chooseAppThenReview() {
        if (d.reply) {
            review(c.t("இதோ வரைவு. ", "Here's the draft. "));
            return;
        }
        if (app != null) {
            chooseAccount();
            return;
        }
        List<String> apps = env.mailApps();
        if (!accountHint.isEmpty()) {
            // "from my office mail": the app that has that account, when Jarvis has seen it before.
            for (String pkg : apps) {
                if (MailAccounts.match(accountHint, env.cachedAccounts(pkg)) != null) {
                    app = pkg;
                    chooseAccount();
                    return;
                }
            }
        }
        if (apps.size() > 1) {
            c.ask(c.t("ஜிமெயிலிலா அவுட்லுக்கிலா அனுப்பட்டும்?", "Shall I send it from Gmail or Outlook?"), reply -> {
                if (isCancel(reply)) return cancelled();
                if (TextMatcher.contains(reply, GMAIL_WORD)) app = GMAIL;
                else if (TextMatcher.contains(reply, OUTLOOK_WORD)) app = OUTLOOK;
                else return false;
                env.saveApp(app);
                chooseAccount();
                return true;
            });
            return;
        } else if (apps.size() == 1) {
            app = apps.get(0);
            chooseAccount();
            return;
        }
        review(c.t("இதோ வரைவு. ", "Here's the draft. "));
    }

    /**
     * Which signed-in account to send from: the one named in the request, the only one, or asked
     * ("You're signed in to Gmail with 4 accounts: ... Which one should I send it from?").
     */
    private void chooseAccount() {
        if (!env.canDriveScreen()) {
            // Without the accessibility service Jarvis can't see or switch accounts; the app's current one is used.
            review(c.t("இதோ வரைவு. ", "Here's the draft. "));
            return;
        }
        ScreenGate.whenUnlocked(c, appName(), this::listAccounts);
    }

    private void listAccounts() {
        c.progress(c.t(appName() + " கணக்குகளைப் பார்க்கிறேன்...", "Checking which accounts are in " + appName() + "..."), null);
        env.listAccounts(app, accounts -> {
            if (accounts.size() == 1) account = accounts.get(0);
            if (accounts.size() < 2) {
                review(c.t("இதோ வரைவு. ", "Here's the draft. "));
                return;
            }
            String named = accountHint.isEmpty() ? null : MailAccounts.match(accountHint, accounts);
            if (named != null) {
                account = named;
                review(c.t("இதோ வரைவு. ", "Here's the draft. "));
                return;
            }
            String lead = accountHint.isEmpty() ? ""
                    : c.t("'" + accountHint + "' என்ற கணக்கு கிடைக்கவில்லை. ", "I couldn't find an account matching " + accountHint + ". ");
            askAccount(lead, accounts);
        });
    }

    private void askAccount(String lead, List<String> accounts) {
        c.ask(lead + MailAccounts.describe(appName(), accounts, c.tamil())
                + c.t(" எதிலிருந்து அனுப்பட்டும்?", " Which one should I send it from?"), reply -> {
            if (isCancel(reply)) return cancelled();
            String chosen = MailAccounts.match(reply, accounts);
            if (chosen == null) return false;
            account = chosen;
            review(c.t("இதோ வரைவு. ", "Here's the draft. "));
            return true;
        });
    }

    // ------------------------------------------------------------------ review and edits

    private void review(String lead) {
        String question;
        if (!reviewedOnce) {
            question = c.t(" அனுப்பட்டுமா? தலைப்பை மாற்ற, ஏதாவது சேர்க்க, அல்லது மரியாதையாக மாற்றச் சொல்லலாம்.",
                    " Shall I send it? You can also change the subject, add something, or make it more formal.");
            reviewedOnce = true;
        } else {
            question = c.t(" அனுப்பட்டுமா?", " Shall I send it?");
        }
        String spoken = EmailComposer.spoken(d, env.signature());
        if (account != null && !d.reply) spoken = c.t(account + " இலிருந்து. ", "From " + account + ". ") + spoken;
        if (d.reply && d.subject.isEmpty()) spoken = c.t("அதே திரியில் பதிலாகச் செல்லும். ", "It goes as a reply in the same thread. ") + spoken;
        String amounts = com.example.voiceassistant.utils.ReadBack.amountsNote(d.subject + " " + d.body, c.tamil());
        c.ask(lead + spoken + amounts + question, this::onReview, confirmClaim());
    }

    boolean onReview(String reply) {
        String r = reply.trim().toLowerCase(Locale.ROOT);
        Matcher m;
        // Edits first: "no, make it formal" is an edit, not a cancel.
        if ((m = SUBJECT_TO.matcher(r)).matches()) {
            if (d.reply) {
                review(c.t("பதில்கள் அதே தலைப்பில் செல்லும், அதனால் தலைப்பை மாற்றவில்லை. ",
                        "Replies keep the thread's subject, so I've left it as it is. "));
            } else {
                d.subject = EmailComposer.titleCase(m.group(1));
                review(c.t("தலைப்பை மாற்றினேன். ", "Subject changed. "));
            }
        } else if (SUBJECT_ASK.matcher(r).find() && !d.reply) {
            c.ask(c.t("புதிய தலைப்பு என்ன?", "What should the subject be?"), s -> {
                if (isCancel(s)) {
                    review("");
                    return true;
                }
                d.subject = EmailComposer.titleCase(s.replaceFirst("(?i)^(?:make it|it's|it is|call it)\\s+", ""));
                review(c.t("தலைப்பை மாற்றினேன். ", "Subject changed. "));
                return true;
            });
        } else if ((m = ADD.matcher(r)).matches()) {
            d.body = EmailComposer.addSentence(d.body, m.group(1));
            review(c.t("சேர்த்தேன். ", "Added. "));
        } else if (TextMatcher.contains(r, SHORT)) {
            String shorter = EmailComposer.shorter(d.body);
            if (MessageFlow.sameWords(shorter, d.body)) {
                review(c.t("இது ஏற்கனவே சுருக்கமாக உள்ளது. ", "It's already as short as it can be without losing anything. "));
            } else {
                d.body = shorter;
                review(c.t("சுருக்கினேன். ", "I've made it shorter. "));
            }
        } else if (TextMatcher.contains(r, FORMAL)) {
            d.formal = true;
            d.body = EmailComposer.formal(d.body);
            review(c.t("மரியாதையான வடிவம். ", "Here's a more formal version. "));
        } else if (TextMatcher.contains(r, CASUAL)) {
            d.formal = false;
            d.body = EmailComposer.casual(d.body);
            review(c.t("நட்பான வடிவம். ", "Here's a friendlier version. "));
        } else if (TextMatcher.contains(r, NEW_BODY)) {
            c.ask(c.t("சரி, என்ன சொல்ல வேண்டும்?", "Okay, what would you like it to say?"), again -> {
                if (isCancel(again)) {
                    review("");
                    return true;
                }
                if (Confirm.commandOrDraft(c, again, again, t -> {
                    dictated = t;
                    draft(t);
                })) return true;
                dictated = again;
                draft(again);
                return true;
            });
        } else if (TextMatcher.contains(r, UNDO)) {
            d.formal = false;
            d.body = EmailComposer.expandContractions(TextPolisher.correct(dictated));
            review(c.t("நீங்கள் சொன்னபடி: ", "Back to your own words: "));
        } else if (TextMatcher.contains(r, REPHRASE)) {
            rephrase();
        } else if (TextMatcher.contains(r, READ_AGAIN) && !TextMatcher.contains(r, SEND)) {
            review("");
        } else if (isCancel(r)) {
            return cancelled();
        } else if ((m = SEND_TO.matcher(r)).matches() && !sameRecipient(m.group(1))) {
            // "send it to Priya" while the draft is for Ravi: never send it to Ravi on that "send".
            if (d.reply) {
                review(c.t("பதில் அதே திரியில் உள்ளவருக்குத்தான் செல்லும். ",
                        "A reply goes to the person in that thread, so I can't change who it's for. "));
            } else {
                String target = m.group(1).trim();
                String address = EmailComposer.spokenAddress(target);
                d.toName = "";
                d.toAddress = "";
                if (address != null) {
                    d.toAddress = address;
                    afterRecipient();
                } else {
                    String name = EmailComposer.cleanName(target);
                    if (name.isEmpty()) askRecipient();
                    else findRecipient(name);
                }
            }
        } else if (NOT_SEND.matcher(r).find()) {
            // "don't send it yet": hold the draft; never treat the word "send" in it as a yes.
            c.ask(c.t("சரி, இப்போது அனுப்பவில்லை. தயாரானதும் 'அனுப்பு' என்று சொல்லுங்கள், அல்லது 'வேண்டாம்'.",
                    "Okay, I'll hold it. Say send when you're ready, or cancel."), this::onReview, confirmClaim());
        } else if (isCancel(r) || (c.isNo(r) && !TextMatcher.contains(r, SEND))) {
            return cancelled();
        } else if (c.isYes(r) || TextMatcher.contains(r, SEND)) {
            send();
        } else if (unclear++ == 0) {
            c.ask(c.t("மன்னிக்கவும், அனுப்பட்டுமா? 'அனுப்பு', 'தலைப்பை மாற்று', 'சேர்' அல்லது 'வேண்டாம்' என்று சொல்லுங்கள்.",
                    "Sorry, shall I send it? You can say send, change the subject, add something, or cancel."), this::onReview, confirmClaim());
        } else {
            return false;
        }
        return true;
    }

    /** The on-device AI's version when installed (checked for invented facts), else the rule-based variants. */
    private void rephrase() {
        if (!aiTried && env.aiReady() && !TextMatcher.isMostlyTamil(d.body)) {
            aiTried = true;
            c.progress(c.t("மாற்றி எழுதுகிறேன்...", "Let me polish that..."), null);
            String before = d.body;
            env.rewrite(before, better -> {
                String safe = EmailComposer.safeRewrite(before, better);
                if (safe != null && !MessageFlow.sameWords(safe, before)) {
                    d.body = safe;
                    review(c.t("மாற்றி எழுதினேன். ", "Here's a polished version. "));
                } else {
                    ruleRephrase();
                }
            });
            return;
        }
        ruleRephrase();
    }

    private void ruleRephrase() {
        for (int tries = 0; tries < 2; tries++) {
            String variant = nextVariant++ % 2 == 0 ? EmailComposer.formal(d.body) : EmailComposer.shorter(d.body);
            if (!MessageFlow.sameWords(variant, d.body)) {
                d.body = variant;
                review(c.t("மாற்றி எழுதினேன். ", "Here's another way to put it. "));
                return;
            }
        }
        review(c.t("இது ஏற்கனவே நன்றாக உள்ளது. ", "It already reads well. "));
    }

    // ------------------------------------------------------------------ sending (after a yes)

    /** Batch 12 (decisions 5, 6): the read-back is a confirm claim of owner "email"; only a fresh spoken yes to it sends. */
    static final String OWNER = "email";

    private static com.example.voiceassistant.utils.ConversationState.Spec confirmClaim() {
        return com.example.voiceassistant.utils.ConversationState.Spec.confirm(OWNER)
                // The review also takes edits ("change the subject", "make it formal"); any other sentence is a new request.
                .leaves(w -> !reviewWords(w))
                .onStop("சரி, மெயில் அனுப்பவில்லை.", "Okay, I won't send the email.");
    }

    /** The review's own vocabulary (edits, send words, a new recipient), or a one-word answer it re-asks about. */
    static boolean reviewWords(String reply) {
        String r = reply == null ? "" : reply.trim().toLowerCase(Locale.ROOT);
        if (TextMatcher.wordCount(r) <= 1) return true;
        if (SUBJECT_TO.matcher(r).matches() || ADD.matcher(r).matches() || SEND_TO.matcher(r).matches() || NOT_SEND.matcher(r).find()) return true;
        if (TextMatcher.wordCount(r) > 6) return false;
        return SUBJECT_ASK.matcher(r).find() || TextMatcher.contains(r, FORMAL) || TextMatcher.contains(r, SHORT)
                || TextMatcher.contains(r, CASUAL) || TextMatcher.contains(r, READ_AGAIN) || TextMatcher.contains(r, REPHRASE)
                || TextMatcher.contains(r, NEW_BODY) || TextMatcher.contains(r, UNDO) || TextMatcher.contains(r, SEND)
                || CANCEL.matcher(r).matches();
    }

    private void send() {
        // Decision 6: the permit is taken at the yes; it is spent right before the send (after any unlock wait), and a stop, lock,
        // call, new request or 30 s since the yes revoke it.
        com.example.voiceassistant.utils.ConversationState.Permit permit = com.example.voiceassistant.utils.ConversationState.get().permit(OWNER);
        if (permit == null) {
            c.reply(com.example.voiceassistant.utils.ConversationState.noPermitLine().in(c.tamil()));
            return;
        }
        Runnable go = () -> {
            if (!permit.use()) {
                c.reply(c.t("மெயில் அனுப்பவில்லை: நீங்கள் 'ஆம்' சொன்ன பிறகு நிறைய நேரம் ஆகிவிட்டது அல்லது நிறுத்தச் சொன்னீர்கள். மீண்டும் 'அனுப்பு' என்று கேளுங்கள்.",
                        "I didn't send the email: too much happened since your yes. Ask me to send it again."));
                return;
            }
            sendNow();
        };
        if (env.canDriveScreen()) ScreenGate.whenUnlocked(c, appName(), go);
        else go.run();
    }

    private void sendNow() {
        String text = d.text(env.signature());
        if (d.reply) {
            sendReply(text);
            return;
        }
        if (account != null && app != null && env.canDriveScreen()) {
            c.progress(c.t(account + " கணக்குக்கு மாற்றுகிறேன்...", "Switching to " + account + "..."), null);
            env.switchAccount(app, account, switched -> {
                if (!switched) {
                    // Never send from a different account than the one the user chose.
                    env.openCompose(app, d.toAddress, d.subject, text);
                    c.say(c.t(account + " கணக்குக்கு மாற்ற முடியவில்லை. வரைவு திறந்துள்ளது; 'From' இல் கணக்கைச் சரிபார்த்து அனுப்புங்கள்.",
                            "I couldn't switch " + appName() + " to " + account + ". The draft is open: check the From address and tap send."),
                            false, null);
                    return;
                }
                compose(text);
            });
            return;
        }
        compose(text);
    }

    private void compose(String text) {
        String appName = appName();
        if (!env.openCompose(app, d.toAddress, d.subject, text)) {
            c.reply(c.t("மெயில் ஆப்பைத் திறக்க முடியவில்லை.", "I couldn't open an email app to send it."));
            return;
        }
        String who = EmailComposer.firstName(d.toName.isEmpty() ? d.toAddress : d.toName);
        if (who.isEmpty()) who = d.toAddress;
        if (app == null) {
            c.say(c.t("வரைவு தயார். அனுப்பு பட்டனை அழுத்துங்கள்.", "It's ready in your email app, just tap send."), false, null);
            return;
        }
        if (!env.canDriveScreen()) {
            c.say(c.t(appName + " இல் தயார், அனுப்பு பட்டனை மட்டும் அழுத்துங்கள். அமைப்புகளில் ஜார்விஸ் Accessibility-ஐ இயக்கினால் அடுத்த முறை நானே அனுப்புவேன்.",
                    "It's ready in " + appName + ", just tap send. If you turn on Jarvis under Accessibility in Settings, "
                            + "I can press send for you next time."), false, null);
            return;
        }
        c.progress(c.t("அனுப்புகிறேன்...", "Sending it now..."), null);
        String finalWho = who;
        env.pressSend(app, d.subject, text, sent -> c.say(sent
                ? c.t(finalWho + " அவர்களுக்கு மெயில் அனுப்பப்பட்டது.", "Done. Your email to " + finalWho + " is on its way.")
                : c.t(appName + " இல் தயார், ஆனால் அனுப்பு பட்டன் கிடைக்கவில்லை. நீங்களே அழுத்துங்கள்.",
                "It's ready in " + appName + ", but I couldn't find the send button. Just tap send."), false, null));
    }

    private void sendReply(String text) {
        String who = EmailComposer.firstName(d.toName);
        String appName = appName();
        if (!env.canDriveScreen()) {
            env.copyToClipboard(text);
            c.say(c.t("பதிலை நகலெடுத்தேன். " + appName + " இல் Reply அழுத்தி ஒட்டுங்கள்.",
                    "I've copied your reply. Tap Reply in " + appName + " and paste it."), false, null);
            return;
        }
        c.progress(c.t("பதில் எழுதுகிறேன்...", "Writing your reply..."), null);
        env.replyInApp(app, text, typed -> {
            if (!typed) {
                env.copyToClipboard(text);
                c.say(c.t("Reply பட்டனை அழுத்த முடியவில்லை. பதிலை நகலெடுத்தேன், Reply அழுத்தி ஒட்டுங்கள்.",
                        "I couldn't open the reply in " + appName + ", so I've copied it. Tap Reply and paste it."), false, null);
                return;
            }
            env.pressSend(app, null, text, sent -> c.say(sent
                    ? (who.isEmpty() ? c.t("பதில் அனுப்பப்பட்டது.", "Done, your reply is sent.")
                    : c.t(who + " அவர்களுக்கு பதில் அனுப்பப்பட்டது.", "Done, I've replied to " + who + "."))
                    : c.t("பதில் தட்டச்சு செய்யப்பட்டுள்ளது. அனுப்பு பட்டனை அழுத்துங்கள்.",
                    "Your reply is typed in " + appName + ". Just tap send."), false, null));
        });
    }

    private String appName() {
        return GMAIL.equals(app) ? "Gmail" : OUTLOOK.equals(app) ? "Outlook" : c.t("மெயில் ஆப்", "your email app");
    }

    // ------------------------------------------------------------------ helpers

    /** "him", "her", "them", or the current recipient's name or address. */
    private boolean sameRecipient(String target) {
        String t = target.trim().toLowerCase(Locale.ROOT);
        if (t.matches("(?:him|her|them|the same person|same person)")) return true;
        String addr = EmailComposer.spokenAddress(t);
        if (addr != null) return addr.equalsIgnoreCase(d.toAddress);
        String name = d.toName.toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return false;
        String first = EmailComposer.firstName(d.toName).toLowerCase(Locale.ROOT);
        return t.equals(name) || (!first.isEmpty() && t.equals(first)) || name.startsWith(t + " ");
    }

    private boolean isCancel(String reply) {
        String r = reply == null ? "" : reply.trim().toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "");
        return CANCEL.matcher(r).matches();
    }

    private boolean cancelled() {
        c.reply(c.t("சரி, மெயிலை அனுப்பவில்லை.", "Okay, I've dropped it. Nothing was sent."));
        return true;
    }

    private String joinOr(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(i == items.size() - 1 ? c.t(" அல்லது ", " or ") : ", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    /**
     * When some names match well ("Ravi" -> "Ravi Kumar"), only those; weaker phonetic matches
     * ("Ravindran") are dropped so the user isn't asked to choose between unlikely names.
     */
    static List<String> strongest(String query, List<String> names) {
        float best = 0f;
        for (String n : names) best = Math.max(best, nameScore(query, n));
        if (best < 0.9f) return names;
        List<String> out = new ArrayList<>();
        for (String n : names) if (nameScore(query, n) >= Math.min(best, 0.95f)) out.add(n);
        out.sort((a, b) -> Float.compare(nameScore(query, b), nameScore(query, a)));
        return out;
    }

    /** The option the reply names (a word only it has, or "first"/"second"), or null. */
    static String pickOption(String reply, List<String> options) {
        String r = " " + reply.toLowerCase(Locale.ROOT) + " ";
        String best = null;
        int bestScore = 0;
        for (String o : options) {
            int score = 0;
            if (r.contains(" " + o.toLowerCase(Locale.ROOT) + " ")) score += 5;
            for (String w : o.toLowerCase(Locale.ROOT).split("\\s+")) {
                if (w.length() < 2 || !r.contains(" " + w + " ")) continue;
                boolean shared = true;
                for (String other : options) {
                    if (!other.equals(o) && !(" " + other.toLowerCase(Locale.ROOT) + " ").contains(" " + w + " ")) shared = false;
                }
                score += shared ? 0 : 2;
            }
            if (score > bestScore) {
                bestScore = score;
                best = o;
            }
        }
        if (best != null) return best;
        // Ordinals before numbers: "the second one" is the second, not "one".
        String[][] ordinals = {{"first", "முதல்"}, {"second", "இரண்டாவது"}, {"third", "மூன்றாவது"}};
        String[][] numbers = {{"one", "1"}, {"two", "2"}, {"three", "3"}};
        for (String[][] words : new String[][][]{ordinals, numbers}) {
            for (int i = 0; i < Math.min(words.length, options.size()); i++) {
                if (TextMatcher.contains(reply, TextMatcher.keywords(words[i]))) return options.get(i);
            }
        }
        return null;
    }

    /**
     * Contact name match for email lookup: 1 for the full name, 0.95 for the first name, 0.9 when
     * every spoken word starts a word of the name, 0.85 when the name contains it; else 0.
     */
    static float nameScore(String query, String name) {
        if (query == null || name == null) return 0f;
        String q = query.trim().toLowerCase(Locale.ROOT);
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty() || n.isEmpty()) return 0f;
        if (q.equals(n)) return 1f;
        String[] nameWords = n.split("\\s+");
        if (nameWords[0].equals(q)) return 0.95f;
        boolean all = true;
        for (String w : q.split("\\s+")) {
            boolean found = false;
            for (String nw : nameWords) if (nw.startsWith(w)) found = true;
            if (!found) all = false;
        }
        if (all) return 0.9f;
        return q.length() >= 3 && n.contains(q) ? 0.85f : 0f;
    }

    // ------------------------------------------------------------------ the phone

    /** The real phone: contacts, Gmail/Outlook intents, the accessibility service, the on-device AI. */
    static final class AndroidEnv implements Env {
        private static final String PREFS = "JarvisEmail";
        private final Context ctx;

        AndroidEnv(Context context) {
            this.ctx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        }

        @Override
        public String signature() {
            return OwnerProfile.signature(ctx);
        }

        @Override
        public List<String> mailApps() {
            List<String> out = new ArrayList<>();
            for (String pkg : new String[]{GMAIL, OUTLOOK}) {
                if (ctx.getPackageManager().getLaunchIntentForPackage(pkg) != null) out.add(pkg);
            }
            return out;
        }

        @Override
        public String savedApp() {
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("app", null);
        }

        @Override
        public void saveApp(String pkg) {
            rememberApp(ctx, pkg);
        }

        @Override
        public boolean contactsAllowed() {
            return ContactHelper.hasPermission(ctx);
        }

        @Override
        public void findContacts(String name, Consumer<List<Candidate>> found) {
            new Thread(() -> {
                List<Candidate> list = lookup(ctx, name);
                MainThread.get().post(() -> found.accept(list));
            }, "email-contacts").start();
        }

        @Override
        public boolean canDriveScreen() {
            return AssistantAccessibilityService.isRunning();
        }

        @Override
        public void listAccounts(String pkg, Consumer<List<String>> accounts) {
            if (!launch(pkg)) {
                accounts.accept(new ArrayList<>());
                return;
            }
            MainThread.get().postDelayed(() -> AssistantAccessibilityService.listMailAccounts(pkg, found -> {
                MailAccounts.save(ctx, pkg, found);
                accounts.accept(found);
            }), 2500);
        }

        @Override
        public List<String> cachedAccounts(String pkg) {
            return MailAccounts.cached(ctx, pkg);
        }

        @Override
        public void switchAccount(String pkg, String email, AssistantAccessibilityService.Result switched) {
            if (!launch(pkg)) {
                switched.done(false);
                return;
            }
            MainThread.get().postDelayed(() -> AssistantAccessibilityService.switchMailAccount(pkg, email, switched), 2000);
        }

        private boolean launch(String pkg) {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) return false;
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(launch);
                return true;
            } catch (ActivityNotFoundException | SecurityException e) {
                return false;
            }
        }

        @Override
        public boolean openCompose(String pkg, String to, String subject, String text) {
            Intent intent = composeIntent(to, subject, text);
            if (pkg != null) intent.setPackage(pkg);
            try {
                ctx.startActivity(intent);
                return true;
            } catch (ActivityNotFoundException | SecurityException e) {
                if (pkg == null) return false;
                try {
                    ctx.startActivity(composeIntent(to, subject, text));
                    return true;
                } catch (ActivityNotFoundException | SecurityException again) {
                    Log.w(TAG, "No email app", again);
                    return false;
                }
            }
        }

        @Override
        public void pressSend(String pkg, String subject, String text, AssistantAccessibilityService.Result sent) {
            if (!AssistantAccessibilityService.pressEmailSendWhenReady(pkg, subject, text, sent)) sent.done(false);
        }

        @Override
        public void replyInApp(String pkg, String text, AssistantAccessibilityService.Result typed) {
            AssistantAccessibilityService.replyInMailApp(pkg, text, typed);
        }

        @Override
        public void copyToClipboard(String text) {
            ClipboardManager cm = ctx.getSystemService(ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Email reply", text));
        }

        @Override
        public boolean aiReady() {
            return LocalAi.isReady(ctx);
        }

        @Override
        public void rewrite(String body, Consumer<String> result) {
            new Thread(() -> {
                String out = LocalAi.generate(ctx, "You polish emails. Rewrite the text as a clear, warm, professional "
                        + "email body. Keep every fact exactly as given. Do not add names, dates, times, numbers or promises. "
                        + "No greeting and no sign-off. Reply with only the rewritten body.", body);
                MainThread.get().post(() -> result.accept(out));
            }, "email-rewrite").start();
        }

        private static Intent composeIntent(String to, String subject, String text) {
            Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (to == null ? "" : Uri.encode(to, "@.+"))));
            if (to != null && !to.isEmpty()) intent.putExtra(Intent.EXTRA_EMAIL, new String[]{to});
            intent.putExtra(Intent.EXTRA_SUBJECT, subject);
            intent.putExtra(Intent.EXTRA_TEXT, text);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return intent;
        }

        /** Contacts with an email address whose name matches, best first (READ_CONTACTS must be granted). */
        static List<Candidate> lookup(Context ctx, String name) {
            // Phone contacts matched the way calls are (phonetic, Tamil-aware), then any contact by name.
            List<String> ranked = new ArrayList<>();
            for (Contact contact : ContactHelper.searchContacts(ctx, name)) ranked.add(contact.getId());
            List<Candidate> phonetic = new ArrayList<>();
            List<float[]> scored = new ArrayList<>();
            List<Candidate> all = new ArrayList<>();
            List<String> ids = new ArrayList<>();
            String[] projection = {ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY,
                    ContactsContract.CommonDataKinds.Email.ADDRESS,
                    ContactsContract.CommonDataKinds.Email.IS_SUPER_PRIMARY};
            try (Cursor cursor = ctx.getContentResolver().query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                    projection, null, null, ContactsContract.CommonDataKinds.Email.IS_SUPER_PRIMARY + " DESC")) {
                if (cursor == null) return new ArrayList<>();
                while (cursor.moveToNext()) {
                    String id = cursor.getString(0);
                    String display = cursor.getString(1);
                    String email = cursor.getString(2);
                    if (id == null || display == null || email == null || !email.contains("@")) continue;
                    all.add(new Candidate(display, email.trim()));
                    ids.add(id);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't read contact emails", e);
                return new ArrayList<>();
            }
            for (String id : ranked) {
                for (int i = 0; i < all.size(); i++) if (ids.get(i).equals(id)) phonetic.add(all.get(i));
            }
            for (int i = 0; i < all.size(); i++) {
                float s = nameScore(name, all.get(i).name);
                if (s > 0 && !phonetic.contains(all.get(i))) scored.add(new float[]{s, i});
            }
            scored.sort((a, b) -> Float.compare(b[0], a[0]));
            List<Candidate> out = new ArrayList<>(phonetic);
            for (float[] s : scored) out.add(all.get((int) s[1]));
            return out;
        }
    }

    /** The mail app the owner used last (EmailFlow records it when reading too). */
    static void rememberApp(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return;
        ctx.getSharedPreferences("JarvisEmail", Context.MODE_PRIVATE).edit().putString("app", pkg).apply();
    }
}
