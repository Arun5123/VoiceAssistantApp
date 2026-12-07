package com.example.voiceassistant.features.cards;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The generic rule: a long reply, or one the user asked for "in detail" / "show me" / "full details", also
 * appears as a card. SpeechProcessor feeds it every spoken reply ({@link #setCommand}, {@link #offer}). The decision
 * and the layout of the text (label: value lines become rows) are pure and tested.
 */
public final class ReplyCards {
    /** Replies at least this long get a card on their own. */
    static final int LONG = 320;
    /** With a detail word in the request, replies at least this long get one. */
    static final int DETAIL_MIN = 60;

    private static volatile String command = "";
    private static volatile String lastText = "";
    private static volatile String lastTitle = "";
    private static volatile long lastTextAt;

    private ReplyCards() {}

    // ------------------------------------------------------------------ feed from SpeechProcessor

    /** The English command being answered (call at the start of SpeechProcessor.route). */
    public static void setCommand(String english) {
        command = english == null ? "" : english;
    }

    /** Called with every spoken reply (from SpeechProcessor.speak); never throws, never blocks. */
    public static void offer(Context context, String reply, boolean tamil) {
        try {
            if (context == null || reply == null) return;
            String cmd = command;
            if (CardsIntent.parse(cmd) != null) return; // "show that again" must not replace what it shows again
            String body = stripFollowUp(reply);
            if (body.isEmpty()) return;
            lastText = body;
            lastTextAt = System.currentTimeMillis();
            lastTitle = title(cmd, tamil);
            if (!shouldShow(cmd, body)) return;
            if (StockCards.shownWithin(25_000L)) return; // the stock card already carries the details
            if (!CardPrefs.enabled(context)) return;
            DetailCard.show(context, toCard(lastTitle, body, tamil));
        } catch (RuntimeException ignored) {
        }
    }

    /** True when the open or last pop-up is at least as recent as the last spoken reply, so "show that again" means the pop-up. */
    static boolean cardIsLatest() {
        return CardWindow.lastShownAt() > 0 && CardWindow.lastShownAt() > lastTextAt - 60_000L;
    }

    /** The last spoken reply as a card; null when none yet. */
    public static Card last(boolean tamil) {
        String t = lastText;
        return t.isEmpty() ? null : toCard(lastTitle, t, tamil);
    }

    // ------------------------------------------------------------------ decisions

    private static final Pattern DETAIL = Pattern.compile(
            "\\b(?:in detail|detailed|details?|full details|all the details|show me|break ?down|step by step|elaborate|in full|explain)\\b");
    /** Requests whose reply is private or personal text read out: no pop-up unless the user asked for details. */
    private static final Pattern QUIET = Pattern.compile(
            "\\b(?:read|messages?|whatsapp|telegram|emails?|mails?|otp|sms|texts?|call|calls|notifications?)\\b");

    public static boolean wantsDetail(String command) {
        return command != null && DETAIL.matcher(command.toLowerCase(Locale.ROOT)).find();
    }

    public static boolean shouldShow(String command, String reply) {
        if (reply == null) return false;
        int n = reply.trim().length();
        String c = command == null ? "" : command.toLowerCase(Locale.ROOT);
        boolean detail = wantsDetail(c);
        boolean quiet = QUIET.matcher(c).find();
        if (quiet && !detail) return false;
        if (detail && n >= DETAIL_MIN) return true;
        if (quiet) return false;
        return n >= LONG;
    }

    /** Drops the trailing "Anything else?" style question Jarvis appends. */
    static String stripFollowUp(String reply) {
        String r = reply.trim();
        Matcher m = Pattern.compile("(?:^|(?<=[.!?\\u0964]))\\s*([^.!?\\u0964]{2,48}\\?)\\s*$").matcher(r);
        if (m.find() && m.start() > 0) r = r.substring(0, m.start()).trim();
        return r;
    }

    /** True when the card must be hidden on the lock screen. */
    static boolean sensitive(String text) {
        return Pattern.compile("(?i)\\b(?:balance|account|holdings?|portfolio|salary|debited|credited|passbook|password|passcode|otp|pin)\\b|\\u0B87\\u0BB0\\u0BC1\\u0BAA\\u0BCD\\u0BAA\\u0BC1")
                .matcher(text).find();
    }

    // ------------------------------------------------------------------ title and layout

    static String title(String command, boolean ta) {
        String c = command == null ? "" : command.toLowerCase(Locale.ROOT);
        String[][] map = {
                {"portfolio|holdings|my stocks", "Your portfolio", "உங்கள் போர்ட்ஃபோலியோ"},
                {"watch ?list", "Your watchlist", "உங்கள் கண்காணிப்புப் பட்டியல்"},
                {"market|nifty|sensex|brief me|morning brief", "Market", "சந்தை"},
                {"bills?|due|emi", "Bills", "பில்கள்"},
                {"plan (?:my|the|tomorrow)|schedule|what's next|day plan|rest of my day", "Your plan", "உங்கள் திட்டம்"},
                {"scheme|interest rate|ppf|fixed deposit|\\bfd\\b|rd rate", "Interest schemes", "வட்டித் திட்டங்கள்"},
                {"sip|gst|tip on|discount|percent|calculat|per cent|loan", "Calculation", "கணக்கீடு"},
                {"git |stack ?overflow|cron|http|regex|hex|docker|sql|linux|chmod|cheat", "Developer help", "டெவலப்பர் உதவி"},
                {"what can you do|help|catalogue|catalog|features|tour", "What Jarvis can do", "ஜார்விஸ் என்ன செய்யும்"},
                {"weather|rain|forecast", "Weather", "வானிலை"},
                {"news|headlines", "News", "செய்திகள்"},
                {"balance|spent|expense|credited|debited", "Money", "பணம்"},
        };
        for (String[] m : map) if (Pattern.compile(m[0]).matcher(c).find()) return ta ? m[2] : m[1];
        return ta ? "ஜார்விஸ்" : "Jarvis";
    }

    private static final Pattern LABEL = Pattern.compile("^([A-Za-z\\u0B80-\\u0BFF][^:\\n]{1,26}):\\s+(\\S.*)$");
    private static final Pattern BULLET = Pattern.compile("^(?:[-\\u2022*]|\\d{1,2}[.)])\\s+(.*)$");

    /** Text to card: "Label: value" lines become rows, bullets and sentences become notes. */
    public static Card toCard(String title, String text, boolean tamil) {
        Card.Builder b = Card.builder(title == null || title.isEmpty() ? "Jarvis" : title).tamil(tamil).sensitive(sensitive(text));
        for (String para : text.replace("\r", "").split("\n+")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            Matcher m = LABEL.matcher(p);
            if (m.matches() && m.group(1).trim().split("\\s+").length <= 4 && !m.group(2).matches("^//.*")) {
                b.row(m.group(1), m.group(2));
                continue;
            }
            Matcher bm = BULLET.matcher(p);
            if (bm.matches()) {
                b.note("• " + bm.group(1));
                continue;
            }
            if (p.length() > 200) {
                for (String s : p.split("(?<=[.!?\\u0964])\\s+")) b.note(s);
            } else {
                b.note(p);
            }
        }
        return b.build();
    }

    /** All rows and notes as one list of strings (for tests). */
    static List<String> flatten(Card c) {
        List<String> out = new ArrayList<>();
        for (Card.Item i : c.items) out.add(i.kind + ":" + i.a + (i.b.isEmpty() ? "" : "=" + i.b));
        return out;
    }
}
