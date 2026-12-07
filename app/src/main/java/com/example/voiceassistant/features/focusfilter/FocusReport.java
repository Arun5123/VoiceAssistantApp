package com.example.voiceassistant.features.focusfilter;

import com.example.voiceassistant.features.sms.SmsParser;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What focus mode says when it ends: "Focus is over. You missed 3 important things: Amma messaged
 * twice, a debit of 2,400 rupees at Amazon and a missed call from Ravi. 12 others were promotions and
 * group chats." Pure text building.
 */
public final class FocusReport {
    private FocusReport() {}

    private static final int MAX_LISTED = 3;

    /** The spoken end-of-focus summary. */
    static String end(boolean tamil, List<Entry> entries) {
        String lead = tamil ? "ஃபோகஸ் முடிந்தது." : "Focus is over.";
        return lead + " " + body(tamil, entries, false);
    }

    /** "Anything important so far?" while focus is still on. */
    static String soFar(boolean tamil, List<Entry> entries) {
        return body(tamil, entries, true);
    }

    private static String body(boolean tamil, List<Entry> entries, boolean soFar) {
        List<String> things = importantThings(tamil, entries);
        int held = 0;
        boolean promo = false, groups = false, other = false;
        for (Entry e : entries) {
            if (e.important()) continue;
            held++;
            if (e.kind == Importance.Kind.PROMO) promo = true;
            else if (e.kind == Importance.Kind.GROUP) groups = true;
            else other = true;
        }
        StringBuilder sb = new StringBuilder();
        if (things.isEmpty()) {
            sb.append(tamil ? "முக்கியமானது எதுவும் வரவில்லை." : soFar ? "Nothing important so far." : "Nothing important came in.");
        } else {
            int n = things.size();
            String listed = join(tamil, limit(tamil, things));
            if (tamil) {
                sb.append(n).append(" முக்கியமான விஷயங்கள்: ").append(listed).append(".");
            } else if (soFar) {
                sb.append(n == 1 ? "One important thing so far: " : n + " important things so far: ").append(listed).append(".");
            } else {
                sb.append(n == 1 ? "You missed one important thing: " : "You missed " + n + " important things: ")
                        .append(listed).append(".");
            }
        }
        if (held > 0) sb.append(' ').append(heldLine(tamil, held, promo, groups, other));
        return sb.toString();
    }

    /** "12 others were promotions and group chats." */
    public static String heldLine(boolean tamil, int held, boolean promo, boolean groups, boolean other) {
        List<String> what = new ArrayList<>();
        if (promo) what.add(tamil ? "விளம்பரங்கள்" : "promotions");
        if (groups) what.add(tamil ? "குழு மெசேஜ்கள்" : "group chats");
        if (other || what.isEmpty()) what.add(tamil ? "மற்ற அறிவிப்புகள்" : "other notifications");
        String kinds = join(tamil, what);
        if (tamil) return "மற்ற " + held + " " + kinds + ", அவற்றை நிறுத்தி வைத்தேன்.";
        return held == 1 ? "One other was " + singular(kinds) + "." : held + " others were " + kinds + ".";
    }

    private static String singular(String kinds) {
        if (kinds.equals("promotions")) return "a promotion";
        if (kinds.equals("group chats")) return "a group chat";
        if (kinds.equals("other notifications")) return "another notification";
        return kinds;
    }

    static int countImportant(List<Entry> entries) {
        int n = 0;
        for (Entry e : entries) if (e.important()) n++;
        return n;
    }

    /** Urgent first, then people, calls, money, codes, calendar, email; one phrase per person. */
    static List<String> importantThings(boolean tamil, List<Entry> entries) {
        Map<String, List<Entry>> byKey = new LinkedHashMap<>();
        for (Importance.Level level : new Importance.Level[]{Importance.Level.URGENT, Importance.Level.IMPORTANT}) {
            for (Importance.Kind kind : ORDER) {
                for (Entry e : entries) {
                    if (e.level != level || e.kind != kind) continue;
                    String key = e.kind == Importance.Kind.BANK || e.kind == Importance.Kind.CALENDAR
                            ? e.kind + "|" + e.at + "|" + e.text : e.kind + "|" + e.sender.toLowerCase(Locale.ROOT);
                    byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(e);
                }
            }
        }
        List<String> out = new ArrayList<>();
        for (List<Entry> group : byKey.values()) out.add(phrase(tamil, group));
        return out;
    }

    private static final Importance.Kind[] ORDER = {Importance.Kind.REPEAT_CALL, Importance.Kind.PERSON,
            Importance.Kind.MISSED_CALL, Importance.Kind.BANK, Importance.Kind.OTP, Importance.Kind.CALENDAR, Importance.Kind.EMAIL};

    private static String phrase(boolean tamil, List<Entry> group) {
        Entry e = group.get(group.size() - 1);
        int n = group.size();
        String who = e.sender.isEmpty() ? (tamil ? "தெரியாத எண்" : "an unknown number") : e.sender;
        switch (e.kind) {
            case REPEAT_CALL:
                return tamil ? who + " மீண்டும் மீண்டும் அழைத்தார்" : who + " called again and again";
            case PERSON:
                if (e.level == Importance.Level.URGENT) {
                    return tamil ? who + " அவசரம் என்று எழுதினார்: \"" + e.shortText(8) + "\""
                            : who + " wrote it's urgent: \"" + e.shortText(8) + "\"";
                }
                return tamil ? who + " " + (n == 1 ? "மெசேஜ் அனுப்பினார்" : n + " மெசேஜ்கள் அனுப்பினார்")
                        : who + (n == 1 ? " messaged" : n == 2 ? " messaged twice" : " sent " + n + " messages");
            case MISSED_CALL:
                return tamil ? who + " இடமிருந்து " + (n == 1 ? "ஒரு மிஸ்டு கால்" : n + " மிஸ்டு கால்கள்")
                        : (n == 1 ? "a missed call from " : n + " missed calls from ") + who;
            case BANK:
                return money(tamil, e);
            case OTP:
                return tamil ? who + " இடமிருந்து OTP" : "an OTP from " + who;
            case CALENDAR:
                return tamil ? "காலண்டர்: " + e.shortText(8) : "a calendar alert: " + e.shortText(8);
            case EMAIL:
                return tamil ? who + " இடமிருந்து ஈமெயில்" + (n > 1 ? " (" + n + ")" : "")
                        : (n == 1 ? "an email from " : n + " emails from ") + who;
            default:
                return who;
        }
    }

    /** "a debit of 2,400 rupees at Amazon", "a credit of 5,000 rupees". */
    public static String money(boolean tamil, Entry e) {
        SmsParser.Transaction t = SmsParser.transaction(e.sender, e.text);
        if (t == null || t.amount <= 0) return tamil ? "ஒரு வங்கி பரிவர்த்தனை" : "a bank transaction";
        String amount = rupees(t.amount);
        String at = t.merchant == null || t.merchant.isEmpty() ? "" : t.merchant;
        if (tamil) return (at.isEmpty() ? "" : at + " ") + amount + " ரூபாய் " + (t.credit ? "வரவு" : "பற்று");
        return (t.credit ? "a credit of " : "a debit of ") + amount + " rupees" + (at.isEmpty() || t.credit ? "" : " at " + at);
    }

    static String rupees(double amount) {
        DecimalFormat f = new DecimalFormat(amount == Math.rint(amount) ? "#,##0" : "#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return f.format(amount);
    }

    private static List<String> limit(boolean tamil, List<String> things) {
        if (things.size() <= MAX_LISTED) return things;
        List<String> out = new ArrayList<>(things.subList(0, MAX_LISTED));
        int more = things.size() - MAX_LISTED;
        out.add(tamil ? "இன்னும் " + more : more + " more");
        return out;
    }

    /** "a", "a and b", "a, b and c". */
    public static String join(boolean tamil, List<String> items) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        String and = tamil ? " மற்றும் " : " and ";
        return String.join(", ", items.subList(0, items.size() - 1)) + and + items.get(items.size() - 1);
    }
}
