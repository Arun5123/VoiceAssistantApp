package com.example.voiceassistant.features.chatread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the text of a WhatsApp / Telegram / Messages chat screen (top to bottom, as the
 * accessibility service collects it) into messages. The header name comes first; timestamps, date
 * chips, ticks and status words, "typing…", the encryption notice, unread banners and input hints
 * are dropped. Group senders are recognised by "~ name", phone numbers or known contact names.
 */
final class ChatParser {
    private ChatParser() {}

    private static final String TIME = "\\d{1,2}[:.]\\d{2}(?:\\s*[ap]\\.?\\s?m\\.?)?";
    private static final Pattern TIME_LINE = Pattern.compile("(?i)^(?:edited\\s*)?" + TIME + "(?:\\s*edited)?$");
    private static final Pattern RELATIVE_TIME = Pattern.compile("(?i)^(?:just now|now|\\d+\\s*(?:min|mins|minutes?|hr|hrs|hours?)(?: ago)?)$");
    private static final Pattern STATUS = Pattern.compile(
            "(?i)^(?:read|seen|delivered|sent|sending\\W*|not sent.*|not delivered.*|failed to send.*|tap to retry|edited"
                    + "|forwarded(?: many times)?|pinned|starred|you)$");
    private static final Pattern OWN_STATUS = Pattern.compile("(?i)^(?:read|seen|delivered|sent)$");
    private static final Pattern PRESENCE = Pattern.compile(
            "(?i)^(?:online|offline|typing\\W*|.{1,40} is typing\\W*|recording(?: audio)?\\W*"
                    + "|last seen.*|tap here for (?:contact|group) info|click here for (?:contact|group) info"
                    + "|\\d+ (?:members|participants|subscribers)(?:, \\d+ online)?|business account)$");
    private static final Pattern GROUP_SUBTITLE = Pattern.compile(
            "(?i)^(?:tap here for group info|click here for group info|\\d+ (?:members|participants).*|(?:[^,]{1,30}, )+you|you(?:, [^,]{1,30})+)$");
    /** App notices; anchored so a message that only mentions "security code" or "unread messages" is kept. */
    private static final Pattern NOTICE = Pattern.compile(
            "(?i)^\\d+ unread messages?$|.*(?:end-to-end encrypted|security code (?:with .{1,40} )?(?:has )?changed|disappearing messages"
                    + "|messages and calls are|this business uses|joined using this group's invite link|tap to learn more"
                    + "|new messages below).*");
    private static final Set<String> LABELS = new HashSet<>(Arrays.asList(
            "message", "type a message", "text message", "rcs message", "enter message", "chat message", "sms", "mms",
            "write a message", "write a message...", "write a message…", "send", "search", "voice call", "video call", "call",
            "attach", "camera", "emoji", "sim 1", "sim 2", "back", "more options", "menu", "scroll to bottom", "view contact",
            "tap to load", "broadcast", "mute", "unmute", "join", "add to contacts", "block", "report", "chats"));
    private static final Set<String> TABS = new HashSet<>(Arrays.asList("chats", "calls", "updates", "status", "communities"));
    private static final Set<String> DATE_WORDS = new HashSet<>(Arrays.asList(
            "today", "yesterday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
            "mon", "tue", "tues", "wed", "thu", "thur", "thurs", "fri", "sat", "sun",
            "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november",
            "december", "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec"));
    /** WhatsApp names group members who aren't in contacts by "+91 98765 43210"; a bare number is a message. */
    private static final Pattern PHONE = Pattern.compile("^\\+[\\d\\s()-]{8,}$");
    /** Spaces Android's time formatting uses ("9:05\u202fpm" on Android 14+) and invisible direction marks. */
    private static final Pattern ODD_SPACE = Pattern.compile("[\\u00a0\\u2007\\u2009\\u202f]");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200b\\u200e\\u200f\\u2066-\\u2069\\ufeff]");
    /** "Hello, 9:30 PM, Seen": a message line that carries its own time and status (Telegram). */
    private static final Pattern TRAILING_TIME = Pattern.compile(
            "(?i)^(.+?)\\s*,\\s*" + TIME + "(?:\\s*,?\\s*(read|seen|delivered|sent|edited))?$");
    private static final Pattern TRAILING_STATUS = Pattern.compile("(?i)^(.+?)\\s*,\\s*(read|seen|delivered|sent)$");

    static ChatScreen parse(List<String> screen) {
        return parse(screen, Collections.emptySet());
    }

    static ChatScreen parse(List<String> screen, Set<String> knownNames) {
        return parse(screen, knownNames, ChatScreen.App.UNKNOWN);
    }

    /**
     * @param knownNames contact names (any case) that mark a sender line in group chats; may be empty
     * @param appHint    the app when it is already known (Jarvis opened WhatsApp, or "read this WhatsApp chat"),
     *                   else UNKNOWN to guess it from the screen words
     */
    static ChatScreen parse(List<String> screen, Set<String> knownNames, ChatScreen.App appHint) {
        List<String> lines = new ArrayList<>();
        if (screen != null) {
            for (String s : screen) {
                if (s == null) continue;
                for (String part : s.split("\\r?\\n")) {
                    String p = clean(part);
                    if (!p.isEmpty()) lines.add(p);
                }
            }
        }
        Set<String> names = new HashSet<>();
        if (knownNames != null) for (String n : knownNames) if (n != null && !n.trim().isEmpty()) names.add(lower(n.trim()));

        ChatScreen.App guessed = guessApp(lines);
        ChatScreen.App app = appHint != null && appHint != ChatScreen.App.UNKNOWN ? appHint : guessed;
        // WhatsApp shows ticks as images, never as words: there "Sent" or "Read" is something a person wrote.
        boolean statusWords = app != ChatScreen.App.WHATSAPP;
        boolean notOnApp = false;
        int tabs = 0;
        for (String l : lines) {
            String low = lower(l);
            if (TABS.contains(low)) tabs++;
            if (low.contains("isn't on whatsapp") || low.contains("is not on whatsapp") || low.contains("shared via url is invalid")) {
                notOnApp = true;
            }
        }
        if (tabs >= 2) return new ChatScreen(null, app, false, true, notOnApp, Collections.emptyList());

        String title = null;
        int start = 0;
        if (!lines.isEmpty() && isTitle(lines.get(0))) {
            title = lines.get(0);
            start = 1;
        }
        boolean group = start < lines.size() && title != null && GROUP_SUBTITLE.matcher(lines.get(start)).matches()
                && !TIME_LINE.matcher(lines.get(start)).matches();

        List<ChatMessage> messages = new ArrayList<>();
        String pendingSender = null;
        for (int i = start; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == start && group) continue; // the member list under a group's name
            boolean ownStatus = OWN_STATUS.matcher(line).matches();
            if (ownStatus && !statusWords) {
                messages.add(new ChatMessage(pendingSender, line, false));
                pendingSender = null;
                continue;
            }
            if (isNoise(line)) {
                if (ownStatus && !messages.isEmpty()) {
                    ChatMessage lastMsg = messages.get(messages.size() - 1);
                    if (lastMsg.sender == null) messages.set(messages.size() - 1, lastMsg.mine());
                }
                continue;
            }
            boolean mine = false;
            Matcher tt = TRAILING_TIME.matcher(line);
            Matcher ts = TRAILING_STATUS.matcher(line);
            if (tt.matches()) {
                line = tt.group(1).trim();
                mine = statusWords && tt.group(2) != null && OWN_STATUS.matcher(tt.group(2)).matches();
            } else if (app == ChatScreen.App.TELEGRAM && ts.matches()) {
                // Only Telegram joins the status to the text; elsewhere "Ok, sent" is a message.
                line = ts.group(1).trim();
                mine = true;
            }
            if (!mine && isSender(line, title, names) && hasMessageAfter(lines, i, title, names)) {
                String name = senderName(line);
                // WhatsApp shows "+91 98765 43210" and then "~ Ravi" for people not in contacts: keep the name.
                if (pendingSender == null || line.startsWith("~") || PHONE.matcher(pendingSender).matches()) pendingSender = name;
                group = true;
                continue;
            }
            messages.add(new ChatMessage(mine ? null : pendingSender, line, mine));
            pendingSender = null;
        }
        return new ChatScreen(title, app, group, false, notOnApp, messages);
    }

    /** A timestamp, date chip, status word, presence line, notice, button label or badge count. */
    static boolean isNoise(String line) {
        String low = lower(clean(line));
        if (low.isEmpty() || low.matches("\\d{1,3}") || low.matches("[\\p{Punct}\\s✓✔•·]+")) return true;
        return LABELS.contains(low) || TIME_LINE.matcher(low).matches() || RELATIVE_TIME.matcher(low).matches()
                || STATUS.matcher(low).matches() || PRESENCE.matcher(low).matches() || NOTICE.matcher(low).matches()
                || isDate(low);
    }

    /** "Today", "Yesterday 9:30 PM", "Friday, 31 October 2026", "Oct 31", "31/10/2026". */
    static boolean isDate(String line) {
        String low = lower(clean(line));
        if (low.matches("\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}")) return true;
        String[] tokens = low.replaceAll("[,•·]", " ").trim().split("\\s+");
        boolean dateWord = false;
        for (String tok : tokens) {
            String t = tok.replaceAll("\\.$", "");
            if (DATE_WORDS.contains(t)) {
                dateWord = true;
            } else if (!(t.matches("\\d{1,4}(?:st|nd|rd|th)?") || t.matches("\\d{1,2}[:.]\\d{2}") || t.matches("[ap]\\.?m")
                    || t.equals("at"))) {
                return false;
            }
        }
        return dateWord;
    }

    private static boolean isTitle(String line) {
        if (isNoise(line) || line.length() > 40) return false;
        if (line.matches(".*[.?!:]$")) return false;
        return line.trim().split("\\s+").length <= 5;
    }

    private static boolean isSender(String line, String title, Set<String> names) {
        if (line.length() > 40) return false;
        if (line.startsWith("~")) return true;
        if (PHONE.matcher(line).matches()) return true;
        String low = lower(line);
        return names.contains(low) && (title == null || !lower(title).equals(low));
    }

    /** A sender line only counts when a real message follows it. */
    private static boolean hasMessageAfter(List<String> lines, int i, String title, Set<String> names) {
        for (int j = i + 1; j < lines.size(); j++) {
            String next = lines.get(j);
            if (isNoise(next)) continue;
            if (isSender(next, title, names) && !(PHONE.matcher(lines.get(i)).matches() && next.startsWith("~"))) return false;
            return true;
        }
        return false;
    }

    private static String senderName(String line) {
        return line.replaceFirst("^~\\s*", "").trim();
    }

    static ChatScreen.App guessApp(List<String> lines) {
        for (String l : lines) {
            String low = lower(l);
            if (low.contains("whatsapp")) return ChatScreen.App.WHATSAPP;
            if (low.contains("telegram") || low.equals("last seen recently") || low.equals("last seen within a week")) {
                return ChatScreen.App.TELEGRAM;
            }
            if (low.equals("text message") || low.equals("rcs message") || low.equals("enter message") || low.equals("sim 1")
                    || low.equals("sim 2") || low.equals("chat message")) {
                return ChatScreen.App.SMS;
            }
        }
        return ChatScreen.App.UNKNOWN;
    }

    /** Plain spaces instead of narrow/no-break ones, without direction marks, trimmed. */
    static String clean(String s) {
        return INVISIBLE.matcher(ODD_SPACE.matcher(s).replaceAll(" ")).replaceAll("").trim();
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
