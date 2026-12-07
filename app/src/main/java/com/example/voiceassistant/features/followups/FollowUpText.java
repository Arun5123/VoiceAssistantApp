package com.example.voiceassistant.features.followups;

import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** What Jarvis says about follow-ups, and the polite reminder it drafts. Pure Java. */
public final class FollowUpText {
    private FollowUpText() {}

    private static final String[] TAMIL_DAYS = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    // ------------------------------------------------------------------ when

    /**
     * The deadline as the promise put it: "today", "by 5 PM", "by tomorrow", "by Friday", "by the
     * 5th", "soon". Relative to when it was made, because that is how the person said it.
     */
    public static String due(Promise p, boolean tamil) {
        LocalDateTime made = p.madeAt != null ? p.madeAt : p.dueAt;
        if (p.vague) return tamil ? "சீக்கிரம்" : "soon";
        LocalDate day = p.dueAt.toLocalDate();
        long days = ChronoUnit.DAYS.between(made.toLocalDate(), day);
        String time = p.timed ? clock(p.dueAt, tamil) : "";
        if (days <= 0) {
            if (tamil) return p.timed ? "இன்று " + time + "க்குள்" : "இன்றைக்குள்";
            return p.timed ? "by " + time : "today";
        }
        if (days == 1) {
            if (tamil) return "நாளை" + (p.timed ? " " + time + "க்குள்" : "க்குள்");
            return "by tomorrow" + (p.timed ? " " + time : "");
        }
        if (days < 7) {
            DayOfWeek d = day.getDayOfWeek();
            if (tamil) return TAMIL_DAYS[d.getValue() - 1] + "க்குள்";
            return "by " + d.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        }
        if (tamil) return day.getDayOfMonth() + "ஆம் தேதிக்குள்";
        return "by the " + ordinal(day.getDayOfMonth()) + (day.getMonthValue() != made.getMonthValue() && days > 31
                ? " of " + day.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) : "");
    }

    /** "5 PM", "6:30 PM", "11 AM"; Tamil "மாலை 5 மணி". */
    static String clock(LocalDateTime at, boolean tamil) {
        int h = at.getHour();
        int m = at.getMinute();
        int h12 = h % 12 == 0 ? 12 : h % 12;
        String hm = m == 0 ? String.valueOf(h12) : h12 + ":" + (m < 10 ? "0" : "") + m;
        if (tamil) {
            String part = h < 12 ? "காலை" : h < 16 ? "மதியம்" : h < 19 ? "மாலை" : "இரவு";
            return part + " " + hm + " மணி";
        }
        return hm + (h < 12 ? " AM" : " PM");
    }

    static String ordinal(int n) {
        if (n % 100 >= 11 && n % 100 <= 13) return n + "th";
        switch (n % 10) {
            case 1: return n + "st";
            case 2: return n + "nd";
            case 3: return n + "rd";
            default: return n + "th";
        }
    }

    // ------------------------------------------------------------------ lines

    /** "Ravi promised to send the document by Friday" / "you told Ravi you'd call him tomorrow". */
    public static String promise(Promise p, boolean tamil) {
        String name = p.firstName().isEmpty() ? p.who : p.firstName();
        if (tamil) {
            if (p.side == Side.MINE) return name + "இடம் " + due(p, true) + " " + tamilWhat(p) + "ச் சொன்னீர்கள்";
            return name + " " + due(p, true) + " " + tamilWhat(p) + "ச் சொன்னார்";
        }
        if (p.side == Side.MINE) return "you told " + name + " you'd " + p.what + " " + due(p, false);
        return name + " promised to " + p.what + " " + due(p, false);
    }

    /** "ஆவணத்தை அனுப்புவதாக": the promise in Tamil, keeping the English thing name. */
    static String tamilWhat(Promise p) {
        String thing = p.thing.replaceAll("^(the|a|an|your|their) ", "");
        switch (p.kind) {
            case CALL: return "கால் பண்ணுவதாக";
            case PAY: return (thing.isEmpty() || thing.equals("money") ? "பணம்" : thing) + " தருவதாக";
            case REPLY: return "பதில் சொல்வதாக";
            case SEND: return (thing.isEmpty() ? "அதை" : thing) + " அனுப்புவதாக";
            default: return (thing.isEmpty() ? "அதை" : thing) + " முடிப்பதாக";
        }
    }

    /** The alert: "Ravi promised to send the document by Friday, and nothing's come yet. Shall I send Ravi a polite reminder?" */
    public static String alert(Promise p, boolean tamil) {
        String name = p.firstName().isEmpty() ? p.who : p.firstName();
        if (p.side == Side.MINE) {
            String line = capitalize(promise(p, tamil));
            return tamil ? line + ". முடிந்ததா?" : line + ". Is it done?";
        }
        String nothing;
        if (tamil) {
            nothing = p.kind == Kind.CALL ? "இன்னும் கால் வரவில்லை" : p.heardAt != null ? "அதன் பிறகு மெசேஜ் வந்தது, ஆனால் இதைப் பற்றி இல்லை"
                    : "இன்னும் எதுவும் வரவில்லை";
            return capitalize(promise(p, true)) + ", " + nothing + ". " + name + "க்கு ஒரு மென்மையான நினைவூட்டல் அனுப்பவா?";
        }
        if (p.kind == Kind.CALL) nothing = "and I haven't seen a call from " + name + " yet";
        else if (p.heardAt != null) nothing = name + " has messaged since, but not about this";
        else if (p.kind == Kind.REPLY) nothing = "and you haven't heard back yet";
        else nothing = "and nothing's come yet";
        String join = p.heardAt != null && p.kind != Kind.CALL ? ". " : ", ";
        return capitalize(promise(p, false)) + join + (join.equals(". ") ? capitalize(nothing) : nothing)
                + ". Shall I send " + name + " a polite reminder?";
    }

    /** One line per open promise for "what am I waiting for". */
    public static String list(List<Promise> open, Side side, boolean tamil) {
        if (open.isEmpty()) {
            if (side == Side.MINE) return tamil ? "நீங்கள் யாருக்கும் எதுவும் வாக்குக் கொடுத்ததாக என்னிடம் இல்லை." : "You don't have any promises to keep that I know of.";
            return tamil ? "நீங்கள் யாரிடமிருந்தும் எதற்கும் காத்திருக்கவில்லை." : "You're not waiting on anyone right now.";
        }
        StringBuilder b = new StringBuilder();
        if (tamil) b.append(open.size() == 1 ? "ஒன்று உள்ளது: " : open.size() + " உள்ளன: ");
        else if (side == Side.MINE) b.append(open.size() == 1 ? "One thing: " : open.size() + " things: ");
        else b.append(open.size() == 1 ? "Just one: " : "You're waiting on " + open.size() + " things. ");
        int n = 0;
        for (Promise p : open) {
            if (n == 5) {
                b.append(tamil ? " இன்னும் " + (open.size() - 5) + " உள்ளன." : " And " + (open.size() - 5) + " more.");
                break;
            }
            b.append(capitalize(promise(p, tamil))).append(". ");
            n++;
        }
        return b.toString().trim();
    }

    // ------------------------------------------------------------------ drafts

    /**
     * The polite reminder to send them, in the language they wrote in: "Hi Ravi, just a gentle
     * reminder about the document you mentioned. Could you send it when you get a chance? Thanks!"
     */
    public static String draft(Promise p) {
        String name = p.firstName().isEmpty() ? p.who : p.firstName();
        String thing = p.thing.replaceAll("^(their|your) ", "the ");
        if (p.tamilScript) return tamilDraft(p, name, thing);
        if (p.tanglish) return tanglishDraft(p, name, thing);
        String text;
        switch (p.kind) {
            case PAY:
                text = "Hi " + name + ", hope you're doing well. Just a gentle reminder about "
                        + (thing.isEmpty() || thing.equals("the money") ? "the payment" : thing.startsWith("Rs ") ? "the " + thing : thing)
                        + " you mentioned. Thanks!";
                break;
            case CALL:
                text = "Hi " + name + ", you'd mentioned you'd call. Give me a ring whenever you're free.";
                break;
            case REPLY:
                text = "Hi " + name + ", just checking in. Any update when you get a moment? Thanks!";
                break;
            case SEND:
                text = thing.isEmpty()
                        ? "Hi " + name + ", just a gentle reminder. Could you send it across when you get a chance? Thanks!"
                        : "Hi " + name + ", just a gentle reminder about " + thing + " you mentioned. Could you send it when you get a chance? Thanks!";
                break;
            default:
                text = "Hi " + name + ", just checking how it's going" + (thing.isEmpty() ? "" : " with " + thing) + ". Any update? Thanks!";
        }
        return TextPolisher.correct(text, name.toLowerCase(Locale.ROOT));
    }

    private static String tanglishDraft(Promise p, String name, String thing) {
        String t = thing.replaceAll("^the ", "");
        switch (p.kind) {
            case PAY: return "Hi " + name + ", " + (t.isEmpty() || t.equals("money") ? "payment" : t) + " pathi oru chinna reminder. Mudinja podhu anuppunga, thanks!";
            case CALL: return "Hi " + name + ", call panren nu sonneenga. Free aana podhu call pannunga.";
            case REPLY: return "Hi " + name + ", edhavadhu update irukka? Free aana podhu sollunga, thanks!";
            case SEND: return "Hi " + name + ", " + (t.isEmpty() ? "adhu" : t) + " pathi oru chinna reminder. Free aana podhu anuppunga, thanks!";
            default: return "Hi " + name + ", " + (t.isEmpty() ? "adhu" : t) + " eppadi poitu irukku? Update sollunga, thanks!";
        }
    }

    private static String tamilDraft(Promise p, String name, String thing) {
        String t = thing.replaceAll("^the ", "");
        switch (p.kind) {
            case PAY: return "வணக்கம் " + name + ", " + (t.isEmpty() || t.equals("money") ? "பணம்" : t) + " பற்றி ஒரு சின்ன நினைவூட்டல். முடிந்தபோது அனுப்புங்கள், நன்றி!";
            case CALL: return "வணக்கம் " + name + ", கால் பண்றேன்னு சொன்னீங்க. நேரம் கிடைக்கும்போது கால் பண்ணுங்க.";
            case REPLY: return "வணக்கம் " + name + ", ஏதாவது அப்டேட் இருக்கா? நேரம் கிடைக்கும்போது சொல்லுங்க, நன்றி!";
            case SEND: return "வணக்கம் " + name + ", " + (t.isEmpty() ? "அது" : t) + " பற்றி ஒரு சின்ன நினைவூட்டல். நேரம் கிடைக்கும்போது அனுப்புங்க, நன்றி!";
            default: return "வணக்கம் " + name + ", " + (t.isEmpty() ? "அது" : t) + " எப்படி போகுது? அப்டேட் சொல்லுங்க, நன்றி!";
        }
    }

    static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
