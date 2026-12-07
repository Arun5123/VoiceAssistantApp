package com.example.voiceassistant.features.comms;

import com.example.voiceassistant.utils.TimeParser;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Driving / busy mode: what is on, until when, who messaged and who already got an auto-reply.
 * Pure Java (stored as a small text blob by {@link CommsModes}) so the rules are unit-tested.
 */
final class ModeState {
    static final String DRIVING = "driving";
    static final String BUSY = "busy";

    /** Driving mode switches itself off after this long in case the user forgets. */
    static final long DRIVING_MAX_MS = 3 * 3_600_000L;
    /** Busy mode without a spoken end time. */
    static final long BUSY_DEFAULT_MS = 3_600_000L;
    /** One auto-reply per sender per hour. */
    static final long REPLY_GAP_MS = 3_600_000L;

    static final class Sender {
        final String name;
        final String app;
        int count;
        boolean replied;

        Sender(String name, String app) {
            this.name = name;
            this.app = app;
        }
    }

    /** "" when off, else DRIVING or BUSY. */
    String mode = "";
    /** For BUSY: "meeting", "class", "call" or "busy". */
    String reason = "";
    long started;
    long until;
    /** Whether the user gave the end time (so the auto-reply can mention it). */
    boolean untilSpoken;
    final Map<String, Long> repliedAt = new LinkedHashMap<>();
    final Map<String, Sender> senders = new LinkedHashMap<>();

    boolean isOn() {
        return !mode.isEmpty();
    }

    boolean isActive(long now) {
        return isOn() && now < until;
    }

    boolean isExpired(long now) {
        return isOn() && now >= until;
    }

    void start(String mode, String reason, long now, long until, boolean untilSpoken) {
        this.mode = mode;
        this.reason = reason == null ? "" : reason;
        this.started = now;
        this.until = until;
        this.untilSpoken = untilSpoken;
        repliedAt.clear();
        senders.clear();
    }

    void clear() {
        mode = "";
        reason = "";
        started = 0;
        until = 0;
        untilSpoken = false;
        repliedAt.clear();
        senders.clear();
    }

    // ---------------------------------------------------------------- end time

    private static final Pattern HOUR_ONLY = Pattern.compile("^(?:about |around )?(\\d{1,2})(?: o'?clock)?$");

    /**
     * When the mode should end. {@code phrase} is what followed until/till/for ("4 pm", "4",
     * "2 hours", "an hour", "half an hour"). Returns -1 when the phrase holds no time.
     */
    static long resolveEnd(String phrase, long now, TimeZone tz) {
        if (phrase == null || phrase.trim().isEmpty()) return -1;
        String p = phrase.trim().toLowerCase(Locale.ROOT);
        if (p.matches(".*\\bhalf an? hour\\b.*")) return now + 30 * 60_000L;
        if (p.matches("(?:the next |next )?(?:an?|one) hour")) return now + 3_600_000L;
        if (p.matches("(?:the next |next )?(?:a )?couple of hours")) return now + 2 * 3_600_000L;
        if (p.matches(".*\\b(?:hours?|minutes?|mins?|hrs?)\\b.*") && !p.matches(".*\\d.*(?:[ap]\\.?m\\b).*")) {
            long seconds = TimeParser.parseDurationSeconds(words(p));
            if (seconds > 0) return now + seconds * 1000;
        }
        int[] clock = TimeParser.parseClockTime(p);
        Matcher bare = HOUR_ONLY.matcher(p);
        if (clock == null && bare.matches()) {
            // "until 4": the next 4 o'clock, morning or afternoon, whichever comes first.
            int h = Integer.parseInt(bare.group(1));
            if (h > 23) return -1;
            long a = nextAt(h, 0, now, tz);
            if (h >= 1 && h <= 12) a = Math.min(a, nextAt((h % 12) + 12, 0, now, tz));
            return a;
        }
        if (p.matches("(?:the )?evening")) return nextAt(18, 0, now, tz);
        if (p.matches("(?:the )?afternoon|lunch|lunch time")) return nextAt(14, 0, now, tz);
        if (p.matches("(?:the )?night|tonight")) return nextAt(21, 0, now, tz);
        if (clock == null) return -1;
        return nextAt(clock[0], clock[1], now, tz);
    }

    private static String words(String p) {
        return p.replaceAll("\\b(an?|one) (hour|minute)", "1 $2").replaceAll("\\btwo\\b", "2").replaceAll("\\bthree\\b", "3")
                .replaceAll("\\bfour\\b", "4").replaceAll("\\bfive\\b", "5").replaceAll("\\bten\\b", "10")
                .replaceAll("\\bfifteen\\b", "15").replaceAll("\\btwenty\\b", "20").replaceAll("\\bthirty\\b", "30")
                .replaceAll("\\bforty five\\b", "45").replaceAll("\\bforty\\b", "40");
    }

    static long nextAt(int hour, int minute, long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    // ---------------------------------------------------------------- auto-reply rules

    /** Group chats: WhatsApp titles them "Family: Ravi" or "Ravi @ Family". */
    static boolean isGroupChat(String title) {
        return title != null && (title.contains(":") || title.contains(" @ "));
    }

    /** "Ravi (2 messages)" -> "Ravi"; also drops the "2 new messages" style summaries. */
    static String cleanSender(String title) {
        if (title == null) return "";
        return title.replaceAll("\\s*\\(\\d+ (?:new )?messages?\\)\\s*$", "").trim();
    }

    /** Messaging summaries rather than a person ("WhatsApp", "3 new messages"). */
    static boolean isSummaryTitle(String title, String appName) {
        String t = cleanSender(title).toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return true;
        if (appName != null && t.equals(appName.toLowerCase(Locale.ROOT))) return true;
        return t.matches("\\d+ (?:new )?(?:messages?|chats?).*") || t.matches("(?:new )?messages?");
    }

    /**
     * Newer chat apps title a group notification with just the group name and put "Sender: text" in
     * the body. Skipping a 1:1 message that happens to start "Note: ..." is the safe mistake.
     */
    static boolean looksLikeGroupText(String text) {
        return text != null && text.trim().matches("(?s)[^:\\n]{1,30}: \\S.*");
    }

    /**
     * Bank / shop SMS headers ("VM-HDFCBK-S", "AD-AMAZON") and short codes ("56161"): no person to
     * answer, and an SMS reply to them can fail or cost money.
     */
    static boolean isServiceSender(String title) {
        String t = cleanSender(title);
        if (t.matches("[A-Za-z]{2}-[A-Za-z0-9]{3,}(?:-[A-Za-z])?")) return true;
        String digits = t.replaceAll("[^0-9]", "");
        return !digits.isEmpty() && t.matches("[+0-9 -]+") && digits.length() <= 6;
    }

    /** Our own auto-reply echoed back by the chat app's updated notification. */
    static boolean isOwnAutoReply(String text) {
        return text != null && text.trim().endsWith("- Jarvis");
    }

    /** E-mail apps are never auto-replied to: a mail reply goes far wider than a chat. */
    static boolean isEmailApp(String pkg) {
        return "com.google.android.gm".equals(pkg) || "com.microsoft.office.outlook".equals(pkg)
                || "com.samsung.android.email.provider".equals(pkg) || "com.yahoo.mobile.client.android.mail".equals(pkg);
    }

    static String senderKey(String pkg, String title) {
        return pkg + "|" + cleanSender(title).toLowerCase(Locale.ROOT);
    }

    /** Records a message from a person; returns the sender entry. */
    Sender recordMessage(String pkg, String title, String appName) {
        String key = senderKey(pkg, title);
        Sender s = senders.get(key);
        if (s == null) {
            s = new Sender(cleanSender(title), appName == null ? "" : appName);
            senders.put(key, s);
        }
        s.count++;
        return s;
    }

    /** Whether this person should get an auto-reply now (not a group, not already within the hour). */
    boolean shouldAutoReply(String pkg, String title, String appName, boolean canReply, long now) {
        if (!isActive(now) || !canReply || isEmailApp(pkg)) return false;
        if (isGroupChat(title) || isSummaryTitle(title, appName)) return false;
        Long last = repliedAt.get(senderKey(pkg, title));
        return last == null || now - last >= REPLY_GAP_MS;
    }

    void recordReply(String pkg, String title, long now) {
        String key = senderKey(pkg, title);
        repliedAt.put(key, now);
        Sender s = senders.get(key);
        if (s != null) s.replied = true;
    }

    /** The text sent back, e.g. "Sorry, I'm in a meeting until 4 PM. I'll reply soon. - Jarvis". */
    String autoReplyText(TimeZone tz) {
        String doing;
        if (DRIVING.equals(mode)) doing = "I'm driving right now";
        else if ("meeting".equals(reason)) doing = "I'm in a meeting";
        else if ("class".equals(reason)) doing = "I'm in a class";
        else if ("call".equals(reason)) doing = "I'm on a call";
        else doing = "I'm busy right now";
        if (BUSY.equals(mode) && untilSpoken) {
            doing = doing.replace(" right now", "") + " until " + TimeWords.clock(until, tz, false);
        }
        return "Sorry, " + doing + ". I'll reply soon. - Jarvis";
    }

    /** "driving" / "in a meeting" / "busy", for spoken summaries. */
    String doingWords(boolean tamil) {
        if (DRIVING.equals(mode)) return tamil ? "வண்டி ஓட்டிக்கொண்டிருந்தபோது" : "driving";
        if ("meeting".equals(reason)) return tamil ? "மீட்டிங்கில் இருந்தபோது" : "in the meeting";
        if ("class".equals(reason)) return tamil ? "வகுப்பில் இருந்தபோது" : "in class";
        if ("call".equals(reason)) return tamil ? "அழைப்பில் இருந்தபோது" : "on the call";
        return tamil ? "பிஸியாக இருந்தபோது" : "busy";
    }

    /** Spoken when the mode ends: who messaged and who got an auto-reply. */
    String summary(boolean tamil) {
        String doing = doingWords(tamil);
        if (senders.isEmpty()) {
            return tamil ? "நீங்கள் " + doing + " யாரும் மெசேஜ் அனுப்பவில்லை."
                    : "Nobody messaged you while you were " + doing + ".";
        }
        List<String> people = new ArrayList<>();
        int replied = 0;
        for (Sender s : senders.values()) {
            String part = s.name;
            if (s.count > 1) part += tamil ? " (" + s.count + " மெசேஜ்)" : " (" + s.count + " messages)";
            if (!s.app.isEmpty() && people.size() < 6) part += tamil ? " " + s.app + "-இல்" : " on " + s.app;
            people.add(part);
            if (s.replied) replied++;
        }
        if (people.size() > 6) {
            int more = people.size() - 6;
            people = new ArrayList<>(people.subList(0, 6));
            people.add(tamil ? "இன்னும் " + more + " பேர்" : more + " more");
        }
        String who = TimeWords.join(people, tamil);
        if (tamil) {
            return "நீங்கள் " + doing + " " + who + " மெசேஜ் அனுப்பினார்கள். " + replied
                    + " பேருக்கு நான் தானாக பதில் அனுப்பினேன்.";
        }
        return "While you were " + doing + ", " + who + " messaged you. I sent an auto-reply to "
                + (replied == 1 ? "1 person" : replied + " people") + ".";
    }

    // ---------------------------------------------------------------- storage

    String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append("mode\t").append(mode).append('\n');
        sb.append("reason\t").append(reason).append('\n');
        sb.append("started\t").append(started).append('\n');
        sb.append("until\t").append(until).append('\n');
        sb.append("spoken\t").append(untilSpoken).append('\n');
        for (Map.Entry<String, Long> e : repliedAt.entrySet()) {
            sb.append("r\t").append(safe(e.getKey())).append('\t').append(e.getValue()).append('\n');
        }
        for (Map.Entry<String, Sender> e : senders.entrySet()) {
            Sender s = e.getValue();
            sb.append("s\t").append(safe(e.getKey())).append('\t').append(safe(s.name)).append('\t').append(safe(s.app))
                    .append('\t').append(s.count).append('\t').append(s.replied).append('\n');
        }
        return sb.toString();
    }

    static ModeState decode(String text) {
        ModeState st = new ModeState();
        if (text == null) return st;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            try {
                switch (f[0]) {
                    case "mode": st.mode = f[1]; break;
                    case "reason": st.reason = f[1]; break;
                    case "started": st.started = Long.parseLong(f[1]); break;
                    case "until": st.until = Long.parseLong(f[1]); break;
                    case "spoken": st.untilSpoken = Boolean.parseBoolean(f[1]); break;
                    case "r": st.repliedAt.put(f[1], Long.parseLong(f[2])); break;
                    case "s": {
                        Sender s = new Sender(f[2], f[3]);
                        s.count = Integer.parseInt(f[4]);
                        s.replied = Boolean.parseBoolean(f[5]);
                        st.senders.put(f[1], s);
                        break;
                    }
                    default: break;
                }
            } catch (RuntimeException ignored) {
                // A damaged line only loses that entry.
            }
        }
        return st;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
