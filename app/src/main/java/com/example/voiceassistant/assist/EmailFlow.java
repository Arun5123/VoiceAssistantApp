package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "What emails did I get today / yesterday / this week / this month?": opens Gmail or Outlook
 * (asking which), reads the inbox from the screen, lists sender and subject five at a time, and
 * reads one email in full on request ("open number two"). After reading one it offers to reply
 * ({@link EmailDraftFlow}).
 *
 * <p>Also: "any emails from Ravi?", "read my latest email", "reply to Ravi's email" (finds Ravi's
 * newest email, reads it, then offers the reply).
 */
public final class EmailFlow {
    private static final String GMAIL = "com.google.android.gm";
    private static final String OUTLOOK = "com.microsoft.office.outlook";
    private static final Pattern MORE = TextMatcher.keywords("more", "next", "continue", "இன்னும்", "அடுத்து");
    private static final Pattern STOP = TextMatcher.keywords("stop", "enough", "cancel", "போதும்", "நிறுத்து");
    private static final Pattern NUMBER = Pattern.compile("\\b(\\d{1,2})\\b");
    private static final String[][] ORDINALS = {{"first", "one", "முதல்", "ஒன்று"}, {"second", "two", "இரண்டு"},
            {"third", "three", "மூன்று"}, {"fourth", "four", "நான்கு"}, {"fifth", "five", "ஐந்து"}};

    private final Conversation c;
    private final int fromDaysAgo;
    private final int toDaysAgo;
    private final String rangeLabel;
    private String mailPackage;
    private List<AssistantAccessibilityService.EmailRow> rows = new ArrayList<>();
    /** The account each row came from, when several accounts were read (else empty). */
    private final List<String> rowAccounts = new ArrayList<>();
    /** The account the mail app is showing now. */
    private String shownAccount;
    private static final Pattern ALL = TextMatcher.keywords("all", "all of them", "every", "everything", "both",
            "எல்லாம்", "இரண்டும்", "அனைத்தும்");
    private static final Pattern REPLY_WORDS = TextMatcher.keywords("reply", "respond", "answer", "write back", "reply to it",
            "பதில்", "ரிப்ளை");
    private static final Pattern BACK = TextMatcher.keywords("back", "list", "go back", "other emails", "the rest", "more",
            "next", "பட்டியல்", "அடுத்து");
    private static final Pattern REPLY_BODY = Pattern.compile("^(?:yes )?(?:please )?(?:reply|respond|answer|write back)"
            + "(?: to (?:him|her|them|it|this))?(?: saying| that| and say| with)? (.+)$");
    private static final Pattern FROM_SENDER = Pattern.compile("\\b(?:e-?mails?|mails?|anything|something|messages?)\\s+from\\s+(.+)$");
    private static final Pattern NOT_A_SENDER = Pattern.compile("^(?:today|yesterday|this|last|the past|past|gmail|outlook|my inbox|"
            + "inbox|\\d+ days|the last).*");
    private static final Pattern NEWEST = TextMatcher.keywords("latest", "last", "newest", "most recent", "recent one",
            "கடைசி", "சமீபத்திய");

    /** Only emails whose sender matches this ("Ravi"), or null for all. */
    private String senderFilter;
    /** Open the newest matching email straight away instead of listing. */
    private boolean newestOnly;
    /** A reply already dictated ("reply to Ravi's email saying ..."), or null. */
    private String replyBody;
    /** The user asked to reply: offer it right after reading. */
    private boolean replyWanted;
    /** The account named in the request ("my office mail", "arun@gmail.com"), or "". */
    private String accountHint = "";

    private EmailFlow(Conversation c, int fromDaysAgo, int toDaysAgo, String rangeLabel) {
        this.c = c;
        this.fromDaysAgo = fromDaysAgo;
        this.toDaysAgo = toDaysAgo;
        this.rangeLabel = rangeLabel;
    }

    /** True for "check my email", "emails from yesterday", "இன்றைய மெயில்", ... */
    public static boolean isEmailListRequest(String command) {
        return TextMatcher.contains(command, TextMatcher.keywords("email", "emails", "mail", "mails", "inbox", "gmail",
                "outlook", "மெயில்", "ஈமெயில்", "மின்னஞ்சல்"));
    }

    public static void start(Conversation c, String command) {
        String hint = MailAccounts.hint(command);
        String cmd = MailAccounts.strip(command).toLowerCase(Locale.ROOT);
        String sender = senderIn(cmd);
        boolean newest = TextMatcher.contains(cmd, NEWEST) && !cmd.matches(".*\\blast (?:week|month|\\d+ days).*");
        boolean ranged = cmd.matches(".*\\b(?:today|yesterday|week|month|days)\\b.*")
                || cmd.contains("இன்று") || cmd.contains("நேற்று") || cmd.contains("வாரம்") || cmd.contains("மாதம்");
        if ((sender != null || newest) && !ranged) {
            // "any emails from Ravi?", "read my latest email": look back a month.
            EmailFlow flow = new EmailFlow(c, 0, 31, c.t("கடந்த ஒரு மாதத்தில்", "in the past month"));
            flow.senderFilter = sender;
            flow.newestOnly = newest;
            flow.accountHint = hint;
            flow.begin(cmd);
            return;
        }
        int from = 0, to = 0;
        String label = c.t("இன்று", "today");
        if (cmd.contains("yesterday") || cmd.contains("நேற்று")) {
            from = 1; to = 1; label = c.t("நேற்று", "yesterday");
        } else if (cmd.matches(".*\\b(week|7 days|seven days)\\b.*") || cmd.contains("வாரம்")) {
            to = 7; label = c.t("இந்த வாரம்", "in the past week");
        } else if (cmd.matches(".*\\b(month|30 days|thirty days)\\b.*") || cmd.contains("மாதம்")) {
            to = 31; label = c.t("கடந்த ஒரு மாதத்தில்", "in the past month");
        } else {
            Matcher m = Pattern.compile("(\\d+)\\s*days").matcher(cmd);
            if (m.find()) {
                to = Integer.parseInt(m.group(1));
                label = c.t("கடந்த " + to + " நாட்களில்", "in the past " + to + " days");
            }
        }
        EmailFlow flow = new EmailFlow(c, from, to, label);
        flow.senderFilter = sender;
        flow.accountHint = hint;
        flow.begin(cmd);
    }

    /**
     * "reply to Ravi's email [saying ...]": finds Ravi's newest email in the past month, reads it,
     * then offers the reply. {@code app} is Gmail's/Outlook's package when named, else null.
     */
    public static void replyTo(Conversation c, String sender, String body, String app) {
        EmailFlow flow = new EmailFlow(c, 0, 31, c.t("கடந்த ஒரு மாதத்தில்", "in the past month"));
        flow.senderFilter = sender == null || sender.isEmpty() ? null : sender;
        flow.newestOnly = true;
        flow.replyWanted = true;
        flow.replyBody = body == null || body.trim().isEmpty() ? null : body;
        flow.begin(GMAIL.equals(app) ? "gmail" : OUTLOOK.equals(app) ? "outlook" : "");
    }

    /** The sender in "emails from Ravi today", or null ("emails from yesterday" is a date). */
    static String senderIn(String cmd) {
        Matcher m = FROM_SENDER.matcher(cmd);
        if (!m.find()) return null;
        String who = m.group(1).trim()
                .replaceAll("\\s+(?:today|yesterday|this week|this month|last week|last month|in the past.*|in the last.*|"
                        + "on gmail|on outlook|in gmail|in outlook)$", "")
                .replaceFirst("^(?:my |the )", "").trim();
        if (who.isEmpty() || NOT_A_SENDER.matcher(who).matches() || TextMatcher.wordCount(who) > 4) return null;
        return who;
    }

    private void begin(String cmd) {
        if (!AssistantAccessibilityService.isRunning()) {
            c.reply(c.t("மெயில்களைப் படிக்க, அமைப்புகளில் 'திரை படித்தல்' (Accessibility) அனுமதியை இயக்குங்கள்.",
                    "To read your emails I need the accessibility permission. Turn on Jarvis under Accessibility in the app's Settings."));
            return;
        }
        if (cmd.contains("gmail") || cmd.contains("ஜிமெயில்")) open(GMAIL);
        else if (cmd.contains("outlook") || cmd.contains("அவுட்லுக்")) open(OUTLOOK);
        else if (!accountHint.isEmpty() && MailAccounts.match(accountHint, MailAccounts.cached(c.context(), GMAIL)) != null) open(GMAIL);
        else if (!accountHint.isEmpty() && MailAccounts.match(accountHint, MailAccounts.cached(c.context(), OUTLOOK)) != null) open(OUTLOOK);
        else chooseApp();
    }

    /** True when the inbox row's sender matches {@link #senderFilter} (any word of three letters or more). */
    static boolean senderMatches(String sender, String filter) {
        if (filter == null) return true;
        String s = sender == null ? "" : sender.toLowerCase(Locale.ROOT);
        for (String w : filter.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (w.length() >= 3 && s.matches("(?s).*\\b" + Pattern.quote(w) + ".*")) return true;
        }
        return false;
    }

    private void chooseApp() {
        Context ctx = c.context();
        boolean gmail = ctx.getPackageManager().getLaunchIntentForPackage(GMAIL) != null;
        boolean outlook = ctx.getPackageManager().getLaunchIntentForPackage(OUTLOOK) != null;
        if (gmail && outlook) {
            c.ask(c.t("ஜிமெயிலா அவுட்லுக்கா?", "Gmail or Outlook?"), reply -> {
                String r = reply.toLowerCase();
                if (r.contains("gmail") || r.contains("ஜிமெயில்") || r.contains("google")) open(GMAIL);
                else if (r.contains("outlook") || r.contains("அவுட்லுக்")) open(OUTLOOK);
                else return false;
                return true;
            });
        } else if (gmail || outlook) {
            open(gmail ? GMAIL : OUTLOOK);
        } else {
            c.reply(c.t("ஜிமெயில் அல்லது அவுட்லுக் ஆப் இல்லை.", "Neither Gmail nor Outlook is installed."));
        }
    }

    private void open(String pkg) {
        ScreenGate.whenUnlocked(c, GMAIL.equals(pkg) ? "Gmail" : "Outlook", () -> openNow(pkg));
    }

    private void openNow(String pkg) {
        mailPackage = pkg;
        EmailDraftFlow.rememberApp(c.context(), pkg);
        Intent launch = c.context().getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            c.reply(c.t("அந்த ஆப் இல்லை.", "That app isn't installed."));
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.context().startActivity(launch);
        c.progress(senderFilter != null
                ? c.t(senderFilter + " அனுப்பிய மெயில்களைத் தேடுகிறேன்...", "Looking for emails from " + senderFilter + "...")
                : c.t("மெயில்களைப் பார்க்கிறேன்...", "Checking your inbox..."), null);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!pkg.equals(AssistantAccessibilityService.foregroundPackage())) {
                // Gmail never came on screen (locked phone, another app on top): don't claim "no emails".
                c.reply(c.t(appName() + " திரையில் வரவில்லை. போன் லாக் ஆக இருந்தால் அன்லாக் செய்து மீண்டும் கேளுங்கள்.",
                        "I couldn't get " + appName() + " on the screen, so I can't read it right now. "
                                + "If your phone is locked, unlock it and ask me again."));
                return;
            }
            listAccountsThenRead(pkg);
        }, 2500);
    }

    private void listAccountsThenRead(String pkg) {
        AssistantAccessibilityService.listMailAccounts(pkg, accounts -> {
            shownAccount = accounts.isEmpty() ? null : accounts.get(0);
            MailAccounts.save(c.context(), pkg, accounts);
            if (accounts.size() >= 2 && !accountHint.isEmpty()) {
                String named = MailAccounts.match(accountHint, accounts);
                if (named != null) {
                    readAccounts(java.util.Collections.singletonList(named), false);
                    return;
                }
                c.say(c.t("'" + accountHint + "' என்ற கணக்கு கிடைக்கவில்லை.", "I couldn't find an account matching " + accountHint + "."), false,
                        () -> askAccount(accounts));
                return;
            }
            if (accounts.size() < 2) {
                readAccounts(new ArrayList<>(accounts.isEmpty() ? java.util.Collections.singletonList((String) null) : accounts), false);
                return;
            }
            askAccount(accounts);
        });
    }

    /** "You're signed in to Gmail with 2 accounts: a@gmail.com and b@work.com. Which one, or all?" */
    private void askAccount(List<String> accounts) {
        StringBuilder q = new StringBuilder(MailAccounts.describe(appName(), accounts, c.tamil()));
        q.append(c.t(" எதைப் பார்க்கட்டும்? எல்லாம் என்றும் சொல்லலாம்.", " Which one shall I check? Or say all."));
        c.ask(q.toString(), reply -> {
            if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            String chosen = MailAccounts.match(reply, accounts);
            if (chosen != null) {
                readAccounts(java.util.Collections.singletonList(chosen), false);
                return true;
            }
            if (TextMatcher.contains(reply, ALL) || c.isYes(reply)) {
                readAccounts(accounts, true);
                return true;
            }
            return false;
        });
    }

    /** The account named in the reply: by the name before @, the domain ("the work one" can't), or "second". */
    static String matchAccount(String reply, List<String> accounts) {
        String r = reply.toLowerCase(Locale.ROOT);
        String squeezed = r.replaceAll("[^a-z0-9]", "");
        String best = null;
        int bestScore = 0;
        for (String a : accounts) {
            int score = 0;
            String local = a.substring(0, a.indexOf('@'));
            String domain = a.substring(a.indexOf('@') + 1).replaceAll("\\.[a-z.]+$", "");
            if (squeezed.contains(local.replaceAll("[^a-z0-9]", ""))) score += 3;
            for (String part : local.split("[._\\-+0-9]+")) if (part.length() >= 3 && r.contains(part)) score++;
            if (domain.length() >= 3 && squeezed.contains(domain.replaceAll("[^a-z0-9]", ""))) score += 2;
            if (score > bestScore) {
                bestScore = score;
                best = a;
            }
        }
        if (best != null) return best;
        if (TextMatcher.wordCount(reply) <= 4) {
            String[][] ordinals = {{"first", "முதல்"}, {"second", "இரண்டாவது"}, {"third", "மூன்றாவது"}};
            for (int i = 0; i < Math.min(ordinals.length, accounts.size()); i++) {
                if (TextMatcher.contains(r, TextMatcher.keywords(ordinals[i]))) return accounts.get(i);
            }
        }
        return null;
    }

    private String appName() {
        return GMAIL.equals(mailPackage) ? "Gmail" : "Outlook";
    }

    /** Reads each account's inbox in turn (switching to it first), then lists what was found. */
    private void readAccounts(List<String> accounts, boolean several) {
        rows = new ArrayList<>();
        rowAccounts.clear();
        readAccount(accounts, 0, several);
    }

    private void readAccount(List<String> accounts, int i, boolean several) {
        if (i >= accounts.size()) {
            listFrom(0);
            return;
        }
        String account = accounts.get(i);
        if (account == null || account.equals(shownAccount)) {
            readRows(accounts, i, several);
            return;
        }
        c.progress(c.t(account + " பார்க்கிறேன்...", "Checking " + account + "..."), null);
        AssistantAccessibilityService.switchMailAccount(mailPackage, account, switched -> {
            if (switched) {
                shownAccount = account;
                readRows(accounts, i, several);
            } else {
                // Couldn't switch: skip it rather than read the wrong inbox under its name.
                readAccount(accounts, i + 1, several);
            }
        });
    }

    private void readRows(List<String> accounts, int i, boolean several) {
        Calendar today = Calendar.getInstance();
        boolean started = AssistantAccessibilityService.readInbox(mailPackage, 60,
                oldest -> {
                    int age = EmailDates.daysAgo(oldest.date, today);
                    return age < 0 || age <= toDaysAgo;
                },
                found -> {
                    for (AssistantAccessibilityService.EmailRow r : found) {
                        int age = EmailDates.daysAgo(r.date, today);
                        if (age >= fromDaysAgo && age <= toDaysAgo && senderMatches(r.sender, senderFilter)) {
                            rows.add(r);
                            rowAccounts.add(several ? accounts.get(i) : null);
                        }
                    }
                    readAccount(accounts, i + 1, several);
                });
        if (!started) readAccount(accounts, i + 1, several);
    }

    private void listFrom(int start) {
        if (rows.isEmpty()) {
            c.reply(senderFilter != null
                    ? c.t(rangeLabel + " " + senderFilter + " அனுப்பிய மெயில் எதுவும் இல்லை.",
                            "I couldn't find any email from " + senderFilter + " " + rangeLabel + ".")
                    : c.t(rangeLabel + " மெயில்கள் எதுவும் இல்லை.", "You have no emails " + rangeLabel + "."));
            return;
        }
        if (start == 0 && newestOnly) {
            // The inbox lists the newest first.
            readFull(0, Math.min(rows.size(), 5));
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (start == 0) sb.append(c.t(rangeLabel + " " + rows.size() + " மெயில்கள். ",
                "You have " + rows.size() + " email" + (rows.size() == 1 ? "" : "s") + " " + rangeLabel + ". "));
        int end = Math.min(rows.size(), start + 5);
        for (int i = start; i < end; i++) {
            AssistantAccessibilityService.EmailRow r = rows.get(i);
            String account = i < rowAccounts.size() ? rowAccounts.get(i) : null;
            sb.append(i + 1).append(". ");
            if (account != null) sb.append(c.t(account + " இல், ", "In " + account + ", "));
            sb.append(c.t(r.sender + ": " + r.subject, "From " + r.sender + ": " + r.subject)).append(". ");
        }
        sb.append(end < rows.size()
                ? c.t("இன்னும் வேண்டுமா? அல்லது ஒரு எண்ணைச் சொல்லி முழுதாகப் படிக்கச் சொல்லுங்கள்.", "Say more, or say a number to hear that email in full.")
                : c.t("ஒரு எண்ணைச் சொன்னால் அந்த மெயிலை முழுதாகப் படிப்பேன்.", "Say a number to hear that email in full."));
        c.ask(sb.toString(), reply -> handleListReply(reply, end));
    }

    private boolean handleListReply(String reply, int nextStart) {
        if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) {
            c.reply(c.t("சரி.", "Okay."));
            return true;
        }
        int index = pickIndex(reply);
        if (index >= 0 && index < rows.size()) {
            readFull(index, nextStart);
            return true;
        }
        if (TextMatcher.contains(reply, MORE)) {
            if (nextStart < rows.size()) {
                listFrom(nextStart);
            } else {
                c.ask(c.t("அவ்வளவுதான். ஒரு எண்ணைச் சொன்னால் அந்த மெயிலைப் படிப்பேன்.",
                        "That's all of them. Say a number if you'd like to hear one in full."), r -> handleListReply(r, nextStart));
            }
            return true;
        }
        if (index >= rows.size() && index < 100) {
            c.ask(c.t("அந்த எண்ணில் மெயில் இல்லை. 1 முதல் " + rows.size() + " வரை சொல்லுங்கள்.",
                    "There's no email with that number. Say a number from 1 to " + rows.size() + "."), r -> handleListReply(r, nextStart));
            return true;
        }
        return false;
    }

    private static int pickIndex(String reply) {
        Matcher m = NUMBER.matcher(reply);
        if (m.find()) return Integer.parseInt(m.group(1)) - 1;
        for (int i = 0; i < ORDINALS.length; i++) {
            if (TextMatcher.contains(reply, TextMatcher.keywords(ORDINALS[i]))) return i;
        }
        return -1;
    }

    private void readFull(int index, int nextStart) {
        String account = index < rowAccounts.size() ? rowAccounts.get(index) : null;
        if (account != null && !account.equals(shownAccount)) {
            // The email is in another account: show that inbox first.
            c.progress(c.t(account + " க்கு மாறுகிறேன்...", "Switching to " + account + "..."), null);
            AssistantAccessibilityService.switchMailAccount(mailPackage, account, switched -> {
                if (switched) shownAccount = account;
                openFull(index, nextStart);
            });
            return;
        }
        openFull(index, nextStart);
    }

    private void openFull(int index, int nextStart) {
        AssistantAccessibilityService.EmailRow row = rows.get(index);
        c.progress(c.t("திறக்கிறேன்...", "Opening it..."), null);
        boolean started = AssistantAccessibilityService.readEmail(row.subject.isEmpty() ? row.sender : row.subject, body -> {
            String text = body.isEmpty() ? row.snippet : body;
            com.example.voiceassistant.features.mailsweep.MailSweepHooks.acted(c.context(), row.sender, row.subject); // read through Jarvis: forget the saved copy
            if (text.length() > 1500) text = text.substring(0, 1500) + "...";
            String sender = EmailComposer.cleanSender(row.sender).isEmpty() ? row.sender : EmailComposer.cleanSender(row.sender);
            String subject = row.subject.isEmpty() ? "" : c.t(", தலைப்பு " + row.subject, ", subject " + row.subject);
            String offer = replyBody != null
                    ? c.t(" உங்கள் பதிலை அனுப்பட்டுமா?", " Shall I reply with your message?")
                    : rows.size() > 1 && !replyWanted
                    ? c.t(" பதில் அனுப்ப வேண்டுமா? அல்லது பட்டியலுக்குத் திரும்ப 'பின்' என்று சொல்லுங்கள்.",
                            " Would you like to reply? Or say back for the list.")
                    : c.t(" பதில் அனுப்ப வேண்டுமா?", " Would you like to reply?");
            String spokenText = text.trim().isEmpty() ? "" : " " + text.trim().replaceAll("[.!?]*$", ".");
            c.ask(c.t(sender + " அனுப்பிய மெயில்" + subject + "." + spokenText, "Email from " + sender + subject + "." + spokenText)
                    + offer, reply -> afterReading(reply, row, nextStart));
        });
        if (!started) {
            c.reply(c.t("அந்த மெயிலைத் திறக்க முடியவில்லை. சுருக்கம்: ", "I couldn't open that email. Here's the preview: ") + row.snippet);
        }
    }

    /** After an email was read: reply (EmailDraftFlow), back to the list, another number, or done. */
    private boolean afterReading(String reply, AssistantAccessibilityService.EmailRow row, int nextStart) {
        String r = reply.trim().toLowerCase(Locale.ROOT);
        Matcher said = REPLY_BODY.matcher(r);
        if (said.matches() && TextMatcher.wordCount(said.group(1)) >= 2 && !c.isNo(r)) {
            EmailDraftFlow.reply(c, mailPackage, row.sender, row.subject, said.group(1));
            return true;
        }
        boolean back = TextMatcher.contains(r, BACK) && !r.contains("write back");
        if (back && !newestOnly) {
            AssistantAccessibilityService.goBack();
            listFrom(Math.max(0, nextStart - 5));
            return true;
        }
        // "no", "no need to reply", "stop": done (checked before "reply" so "don't reply" isn't a reply).
        if (TextMatcher.contains(r, STOP) || c.isNo(r)) {
            AssistantAccessibilityService.goBack();
            c.reply(c.t("சரி.", "Okay."));
            return true;
        }
        if (TextMatcher.contains(r, REPLY_WORDS) || c.isYes(r)) {
            EmailDraftFlow.reply(c, mailPackage, row.sender, row.subject, replyBody);
            return true;
        }
        int other = pickIndex(r);
        if (other >= 0 && other < rows.size() && !newestOnly) {
            AssistantAccessibilityService.goBack();
            readFull(other, nextStart);
            return true;
        }
        return false;
    }

}
