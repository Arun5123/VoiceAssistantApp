package com.example.voiceassistant.features.autoreply;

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
 * One auto-reply session: who is on the allow-list, until when, and who already got a reply (at
 * most once per person per session). Pure Java, stored as a small text blob, so the rules are
 * unit-tested: never groups, never e-mail, never banks/shops/OTP senders, only allow-listed people.
 */
final class AutoReplySession {
    /** Driving: the session ends itself after this long if no end was said. */
    static final long DRIVING_DEFAULT_MS = 3 * 3_600_000L;
    static final long BUSY_DEFAULT_MS = 3_600_000L;
    static final long MAX_MS = 12 * 3_600_000L;
    /** A failed send may be tried again on the person's next message, this many times in all. */
    static final int MAX_TRIES = 2;

    /** A person on the allow-list: as spoken, the matching contact's name and number (both may be ""). */
    static final class Person {
        final String spoken;
        final String contact;
        final String number;

        Person(String spoken, String contact, String number) {
            this.spoken = spoken == null ? "" : spoken.trim();
            this.contact = contact == null ? "" : contact.trim();
            this.number = number == null ? "" : number.trim();
        }

        /** The name to say: the contact's when known ("Ravi Kumar"), else as spoken, title-cased. */
        String label() {
            return contact.isEmpty() ? titleCase(spoken) : contact;
        }

        String key() {
            return norm(spoken.isEmpty() ? contact : spoken);
        }
    }

    /** What happened when someone on the list messaged. */
    static final class Reply {
        final String person;
        String app;
        long at;
        boolean sent;
        int tries;

        Reply(String person) {
            this.person = person;
        }
    }

    /** "driving", "busy", "meeting", "class", "call"; "" when off. */
    String state = "";
    long started;
    long until;
    boolean untilSpoken;
    final List<Person> people = new ArrayList<>();
    /** By person key, in the order they messaged. */
    final Map<String, Reply> replies = new LinkedHashMap<>();
    /** The exact texts sent this session, so their echo in the chat notification is ignored. */
    final List<String> sentTexts = new ArrayList<>();

    boolean isOn() {
        return !state.isEmpty();
    }

    boolean isActive(long now) {
        return isOn() && now < until;
    }

    boolean isExpired(long now) {
        return isOn() && now >= until;
    }

    void start(String state, List<Person> people, long now, long until, boolean untilSpoken) {
        this.state = state == null || state.isEmpty() ? "busy" : state;
        this.started = now;
        this.until = until;
        this.untilSpoken = untilSpoken;
        this.people.clear();
        this.people.addAll(people);
        replies.clear();
        sentTexts.clear();
    }

    // ---------------------------------------------------------------- end time

    private static final Pattern HOUR_ONLY = Pattern.compile("^(?:about |around )?(\\d{1,2})(?: o'?clock)?$");

    /** When the session should end for the spoken phrase ("2 hours", "6 pm", "hour"); -1 when it holds no time. */
    static long resolveEnd(String phrase, long now, TimeZone tz) {
        if (phrase == null || phrase.trim().isEmpty()) return -1;
        String p = phrase.trim().toLowerCase(Locale.ROOT);
        if (p.matches("hours?")) return now + 3_600_000L;
        if (p.matches(".*\\b(?:hours?|hrs?|minutes?|mins?)\\b.*") && !p.matches(".*\\d.*[ap]\\.? ?m\\b.*")) {
            long seconds = TimeParser.parseDurationSeconds(p.replaceAll("^(?:a )?couple of ", "2 ").replaceAll("^half an? hour", "30 minutes")
                    .replaceAll("\\bhrs?\\b", "hours").replaceAll("\\bmins?\\b", "minutes"));
            return seconds > 0 ? now + seconds * 1000 : -1;
        }
        Matcher bare = HOUR_ONLY.matcher(p);
        if (bare.matches()) {
            int h = Integer.parseInt(bare.group(1));
            if (h > 23) return -1;
            long a = nextAt(h, 0, now, tz);
            if (h >= 1 && h <= 12) a = Math.min(a, nextAt((h % 12) + 12, 0, now, tz));
            return a;
        }
        if (p.matches("(?:the )?evening")) return nextAt(18, 0, now, tz);
        if (p.matches("(?:the )?afternoon|lunch(?: time)?")) return nextAt(14, 0, now, tz);
        if (p.matches("(?:the )?night|tonight")) return nextAt(21, 0, now, tz);
        int[] clock = TimeParser.parseClockTime(p.replaceAll("(\\d) ?([ap])\\.? ?m\\.?", "$1 $2m"));
        return clock == null ? -1 : nextAt(clock[0], clock[1], now, tz);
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

    // ---------------------------------------------------------------- who gets a reply

    /** Lower case, letters/digits/spaces only ("Amma ❤️" -> "amma", "Ravi (2 messages)" -> "ravi"). */
    static String norm(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s*\\(\\d+ (?:new )?messages?\\)\\s*$", "").toLowerCase(Locale.ROOT);
        return t.replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    static String digits(String s) {
        String d = s == null ? "" : s.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    /** The allow-listed person this notification sender is, or null. */
    Person match(String sender) {
        String s = norm(sender);
        if (s.isEmpty()) return null;
        String sd = digits(sender);
        boolean senderIsNumber = sd.length() >= 6 && sender.replaceAll("[+0-9 ()-]", "").isEmpty();
        for (Person p : people) {
            if (senderIsNumber) {
                if (!p.number.isEmpty() && digits(p.number).equals(sd)) return p;
                continue;
            }
            String contact = norm(p.contact);
            String spoken = norm(p.spoken);
            if (!contact.isEmpty() && s.equals(contact)) return p;
            if (!spoken.isEmpty() && s.equals(spoken)) return p;
            // "Ravi" on the list and no contact found: "Ravi Kumar" in WhatsApp is the same person.
            if (contact.isEmpty() && !spoken.isEmpty() && !spoken.contains(" ") && s.startsWith(spoken + " ")) return p;
        }
        return null;
    }

    /** Group chats: WhatsApp titles them "Family: Ravi" or "Ravi @ Family". */
    static boolean looksLikeGroup(String sender) {
        return sender != null && (sender.contains(": ") || sender.contains(" @ "));
    }

    /** Bank / shop headers ("VM-HDFCBK", "AD-AMAZON") and short codes ("56161"). */
    static boolean isServiceSender(String sender) {
        String t = sender == null ? "" : sender.trim();
        if (t.matches("[A-Za-z]{2}-[A-Za-z0-9]{3,}(?:-[A-Za-z])?")) return true;
        String d = t.replaceAll("[^0-9]", "");
        return !d.isEmpty() && t.matches("[+0-9 -]+") && d.length() <= 6;
    }

    /** Promotions and codes: offers, OTPs, "unsubscribe". Skipping a real message here is the safe mistake. */
    static boolean looksPromotional(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        return t.matches("(?s).*\\b(otp|one time password|verification code|unsubscribe|offer|% off|cashback|discount|sale ends|"
                + "limited time|click here|t&c|recharge now|apply now|win a|congratulations you)\\b.*");
    }

    static boolean isEmailApp(String pkg) {
        return "com.google.android.gm".equals(pkg) || "com.microsoft.office.outlook".equals(pkg)
                || "com.samsung.android.email.provider".equals(pkg) || "com.yahoo.mobile.client.android.mail".equals(pkg);
    }

    /** Chat apps and SMS apps auto-replies may go to. */
    static boolean isChatApp(String pkg) {
        if (pkg == null) return false;
        switch (pkg) {
            case "com.whatsapp": case "com.whatsapp.w4b": case "org.telegram.messenger": case "org.thoughtcrime.securesms":
            case "com.google.android.apps.messaging": case "com.samsung.android.messaging": case "com.android.mms":
            case "com.microsoft.teams": case "com.facebook.orca": case "com.instagram.android":
                return true;
            default:
                return false;
        }
    }

    /**
     * The person to auto-reply to for this message, or null: off, a group, e-mail, a business or a
     * promotion, someone not on the list, our own reply echoed back, or already replied this session.
     */
    Person shouldReply(String pkg, String sender, String text, boolean group, long now) {
        if (!isActive(now) || group || looksLikeGroup(sender)) return null;
        if (isEmailApp(pkg) || !isChatApp(pkg)) return null;
        if (isServiceSender(sender) || looksPromotional(text)) return null;
        if (text != null && sentTexts.contains(text.trim())) return null;
        Person p = match(sender);
        if (p == null) return null;
        Reply r = replies.get(p.key());
        if (r != null && (r.sent || r.tries >= MAX_TRIES)) return null;
        return p;
    }

    /** Marks a send as started, so a second message arriving meanwhile doesn't send twice. */
    Reply begin(Person p, String appName, long now) {
        Reply r = replies.get(p.key());
        if (r == null) {
            r = new Reply(p.label());
            replies.put(p.key(), r);
        }
        r.app = appName == null ? "" : appName;
        r.at = now;
        r.tries++;
        return r;
    }

    void finished(Person p, boolean sent, String text) {
        Reply r = replies.get(p.key());
        if (r == null) return;
        r.sent = sent;
        if (sent && text != null && !sentTexts.contains(text.trim())) sentTexts.add(text.trim());
    }

    // ---------------------------------------------------------------- spoken text

    /** "Amma and Ravi Kumar". */
    String peopleWords(boolean tamil) {
        List<String> names = new ArrayList<>();
        for (Person p : people) names.add(p.label());
        return join(names, tamil);
    }

    /** "who did you reply to?": the replies so far (or of the session that ended). */
    String summary(boolean tamil) {
        List<String> sent = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        for (Reply r : replies.values()) {
            String part = r.person + (r.app == null || r.app.isEmpty() ? "" : (tamil ? " (" + r.app + ")" : " on " + r.app));
            if (r.sent) sent.add(part);
            else failed.add(r.person);
        }
        if (sent.isEmpty() && failed.isEmpty()) {
            return tamil ? "பட்டியலில் உள்ள யாரும் இதுவரை மெசேஜ் அனுப்பவில்லை, அதனால் யாருக்கும் பதில் அனுப்பவில்லை."
                    : "Nobody on your list has messaged yet, so I haven't replied to anyone.";
        }
        StringBuilder sb = new StringBuilder();
        if (!sent.isEmpty()) {
            sb.append(tamil ? join(sent, true) + " அவர்களுக்கு பதில் அனுப்பினேன்." : "I replied to " + join(sent, false) + ".");
        }
        if (!failed.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(tamil ? join(failed, true) + " மெசேஜ் அனுப்பினார்கள், ஆனால் பதில் அனுப்ப முடியவில்லை."
                    : join(failed, false) + " messaged too, but I couldn't send the reply, so please get back to them.");
        }
        return sb.toString();
    }

    static String join(List<String> parts, boolean tamil) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String last = parts.get(parts.size() - 1);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (tamil ? " மற்றும் " : " and ") + last;
    }

    static String titleCase(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- storage

    String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append("state\t").append(state).append('\n');
        sb.append("started\t").append(started).append('\n');
        sb.append("until\t").append(until).append('\n');
        sb.append("spoken\t").append(untilSpoken).append('\n');
        for (Person p : people) sb.append("p\t").append(safe(p.spoken)).append('\t').append(safe(p.contact)).append('\t').append(safe(p.number)).append('\n');
        for (Map.Entry<String, Reply> e : replies.entrySet()) {
            Reply r = e.getValue();
            sb.append("r\t").append(safe(e.getKey())).append('\t').append(safe(r.person)).append('\t').append(safe(r.app)).append('\t')
                    .append(r.at).append('\t').append(r.sent).append('\t').append(r.tries).append('\n');
        }
        for (String t : sentTexts) sb.append("t\t").append(safe(t)).append('\n');
        return sb.toString();
    }

    static AutoReplySession decode(String text) {
        AutoReplySession s = new AutoReplySession();
        if (text == null) return s;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            try {
                switch (f[0]) {
                    case "state": s.state = f[1]; break;
                    case "started": s.started = Long.parseLong(f[1]); break;
                    case "until": s.until = Long.parseLong(f[1]); break;
                    case "spoken": s.untilSpoken = Boolean.parseBoolean(f[1]); break;
                    case "p": s.people.add(new Person(f[1], f[2], f[3])); break;
                    case "r": {
                        Reply r = new Reply(f[2]);
                        r.app = f[3];
                        r.at = Long.parseLong(f[4]);
                        r.sent = Boolean.parseBoolean(f[5]);
                        r.tries = Integer.parseInt(f[6]);
                        s.replies.put(f[1], r);
                        break;
                    }
                    case "t": s.sentTexts.add(f[1]); break;
                    default: break;
                }
            } catch (RuntimeException ignored) {
                // A damaged line only loses that entry.
            }
        }
        return s;
    }

    /** People as stored for the saved list and groups: one "spoken\tcontact\tnumber" per line. */
    static String encodePeople(List<Person> people) {
        StringBuilder sb = new StringBuilder();
        for (Person p : people) sb.append(safe(p.spoken)).append('\t').append(safe(p.contact)).append('\t').append(safe(p.number)).append('\n');
        return sb.toString();
    }

    static List<Person> decodePeople(String text) {
        List<Person> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length >= 3 && !(f[0].isEmpty() && f[1].isEmpty())) out.add(new Person(f[0], f[1], f[2]));
        }
        return out;
    }

    /**
     * Whether features.comms driving/busy mode (which replies to everyone) is on, read from its
     * stored state blob ("mode\tdriving\n...until\t123\n"). Used so two replies never go out.
     */
    static boolean commsModeActive(String blob, long now) {
        if (blob == null || blob.isEmpty()) return false;
        String mode = "";
        long until = 0;
        for (String line : blob.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2) continue;
            if (f[0].equals("mode")) mode = f[1];
            if (f[0].equals("until")) {
                try {
                    until = Long.parseLong(f[1]);
                } catch (NumberFormatException ignored) {
                    until = 0;
                }
            }
        }
        return !mode.isEmpty() && now < until;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
