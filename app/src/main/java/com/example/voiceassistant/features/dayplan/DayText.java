package com.example.voiceassistant.features.dayplan;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The spoken day plan, "what's next", recap and "anything I forgot" (pure Java, English and Tamil). */
public final class DayText {
    private DayText() {}

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    /** "4 PM", "4:30 PM" / "மாலை 4:30 மணி". */
    public static String clock(int minute, boolean ta) {
        int hour = minute / 60 % 24, m = minute % 60;
        int h = hour % 12 == 0 ? 12 : hour % 12;
        String mm = m == 0 ? "" : String.format(Locale.ROOT, ":%02d", m);
        if (ta) {
            String period = hour >= 4 && hour < 12 ? "காலை" : hour >= 12 && hour < 16 ? "மதியம்" : hour >= 16 && hour < 19 ? "மாலை" : "இரவு";
            return period + " " + h + mm + " மணி";
        }
        if (m == 0 && hour == 12) return "12 noon";
        return h + mm + (hour < 12 ? " AM" : " PM");
    }

    /** "in 40 minutes", "in 2 hours 10 minutes". */
    public static String inMinutes(int diff, boolean ta) {
        if (diff < 2) return t(ta, "இப்போதே", "right now");
        if (diff < 60) return ta ? diff + " நிமிடத்தில்" : "in " + diff + " minutes";
        int h = diff / 60, m = diff % 60;
        if (ta) return h + " மணி" + (m == 0 ? "" : " " + m + " நிமிடத்தில்");
        return "in " + h + (h == 1 ? " hour" : " hours") + (m == 0 ? "" : " " + m + " minutes");
    }

    public static String join(List<String> items, boolean ta) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        String and = ta ? " மற்றும் " : " and ";
        return String.join(", ", items.subList(0, items.size() - 1)) + and + items.get(items.size() - 1);
    }

    /** Upcoming timed things (not done), earliest first. */
    static List<Slot> upcoming(List<Slot> day, int now) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : day) if (s.timed() && !s.done && s.minute >= now && s.kind != Slot.Kind.CELEBRATION) out.add(s);
        out.sort((a, b) -> Integer.compare(a.minute, b.minute));
        return out;
    }

    private static String item(Slot s, boolean ta) {
        String what = s.text(ta);
        if (!s.timed()) return what;
        return ta ? clock(s.minute, true) + ", " + what : "at " + clock(s.minute, false) + ", " + what;
    }

    private static String unavailable(DayFacts f, boolean ta) {
        if (f.unavailable.isEmpty()) return "";
        List<String> names = new ArrayList<>();
        for (String n : f.unavailable) names.add(ta ? tamilSource(n) : n);
        return t(ta, " (" + join(names, true) + " என்னால் பார்க்க முடியவில்லை.)", " (I couldn't read your " + join(f.unavailable, false) + ".)");
    }

    private static String tamilSource(String n) {
        switch (n) {
            case "calendar": return "காலெண்டரை";
            case "messages": return "செய்திகளை";
            default: return n;
        }
    }

    private static List<Slot> untimed(DayFacts f) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : f.today) if (!s.timed() && !s.done) out.add(s);
        out.addAll(f.anytime);
        out.sort((a, b) -> Boolean.compare(b.urgent, a.urgent));
        return out;
    }

    /** "Plan the rest of my day" (tomorrow=false) or "plan tomorrow". */
    public static String plan(DayFacts f, boolean tomorrow, int now, boolean ta) {
        List<Slot> timed = tomorrow ? upcoming(f.tomorrow, 0) : upcoming(f.today, now);
        List<Slot> loose = untimed(f);
        StringBuilder sb = new StringBuilder();
        sb.append(tomorrow ? t(ta, "நாளைக்கான திட்டம்.", "Here's tomorrow.") : t(ta, "இன்றைய மீதி நாளுக்கான திட்டம்.", "Here's the rest of your day."));
        String weather = ta ? f.weatherTa : f.weatherEn;
        if (!tomorrow && weather != null && !weather.isEmpty()) sb.append(' ').append(weather);
        if (timed.isEmpty() && loose.isEmpty()) {
            sb.append(' ').append(tomorrow
                    ? t(ta, "நாளைக்கு எதுவும் குறிக்கப்படவில்லை.", "Nothing is lined up yet.")
                    : t(ta, "மீதி நாளில் நேரம் குறித்த எதுவும் இல்லை.", "Nothing is lined up for the rest of today."));
            return sb.append(unavailable(f, ta)).toString();
        }
        if (!tomorrow && !timed.isEmpty() && timed.get(0).minute - now >= 90) {
            sb.append(' ').append(t(ta, clock(timed.get(0).minute, true) + " வரை நீங்கள் ஃப்ரீ.", "You're free until " + clock(timed.get(0).minute, false) + "."));
        }
        int shown = Math.min(5, timed.size());
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < shown; i++) lines.add(capitalize(item(timed.get(i), ta)));
        if (!lines.isEmpty()) sb.append(' ').append(String.join(". ", lines)).append('.');
        if (timed.size() > shown) {
            int more = timed.size() - shown;
            sb.append(' ').append(t(ta, "இன்னும் " + more + " உள்ளன.", "And " + more + " more after that."));
        }
        if (!loose.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < Math.min(3, loose.size()); i++) names.add(loose.get(i).text(ta));
            sb.append(' ').append(t(ta, "நேரம் இல்லாதவை: " + join(names, true) + ".", "Whenever you can: " + join(names, false) + "."));
            if (loose.size() > 3) sb.append(' ').append(t(ta, "இன்னும் " + (loose.size() - 3) + " உள்ளன.", (loose.size() - 3) + " more on the list."));
        }
        return sb.append(unavailable(f, ta)).toString();
    }

    /** "What's next" (askNow=false) and "what should I do now" (askNow=true). */
    public static String next(DayFacts f, int now, boolean askNow, boolean ta) {
        List<Slot> up = upcoming(f.today, now);
        List<Slot> loose = untimed(f);
        if (up.isEmpty()) {
            if (!loose.isEmpty()) {
                return t(ta, "இன்று நேரம் குறித்து எதுவும் மீதமில்லை. பட்டியலில் முதலில்: " + loose.get(0).ta + ".",
                        "Nothing timed is left today. Top of your list: " + loose.get(0).en + ".") + unavailable(f, ta);
            }
            return t(ta, "இன்றைக்கு இனி எதுவும் இல்லை. நீங்கள் ஃப்ரீ.", "You're clear for the rest of today.") + unavailable(f, ta);
        }
        Slot first = up.get(0);
        int diff = first.minute - now;
        StringBuilder sb = new StringBuilder();
        if (askNow && diff >= 30 && !loose.isEmpty()) {
            sb.append(t(ta, clock(first.minute, true) + " வரை, அதாவது " + inMinutes(diff, true) + ", நேரம் இருக்கிறது. இப்போது செய்ய: " + loose.get(0).ta + ". அதன் பிறகு " + first.ta + ".",
                    "You have time until " + clock(first.minute, false) + ", " + inMinutes(diff, false) + ". A good use of it: " + loose.get(0).en + ". Then " + first.en + "."));
            return sb.append(unavailable(f, ta)).toString();
        }
        sb.append(t(ta, "அடுத்து: " + first.ta + ", " + clock(first.minute, true) + ", " + inMinutes(diff, true) + ".",
                "Next is " + first.en + " at " + clock(first.minute, false) + ", " + inMinutes(diff, false) + "."));
        if (up.size() > 1) {
            Slot second = up.get(1);
            sb.append(' ').append(t(ta, "அதன் பிறகு " + second.ta + ", " + clock(second.minute, true) + ".",
                    "After that, " + second.en + " at " + clock(second.minute, false) + "."));
        }
        return sb.append(unavailable(f, ta)).toString();
    }

    /** "Recap my day". */
    public static String recap(DayFacts f, int now, boolean ta) {
        List<String> parts = new ArrayList<>();
        List<Slot> events = new ArrayList<>();
        int meds = 0, taken = 0;
        List<Slot> missed = new ArrayList<>();
        List<Slot> bills = new ArrayList<>();
        for (Slot s : f.today) {
            if (s.kind == Slot.Kind.EVENT && s.timed() && s.minute < now) events.add(s);
            if (s.kind == Slot.Kind.MED) {
                meds++;
                if (s.done) taken++;
                else if (s.minute < now) missed.add(s);
            }
            if (s.kind == Slot.Kind.BILL && !s.done) bills.add(s);
        }
        events.sort((a, b) -> Integer.compare(a.minute, b.minute));
        if (!events.isEmpty()) {
            Slot last = events.get(events.size() - 1);
            parts.add(events.size() == 1
                    ? t(ta, "இன்று ஒரு நிகழ்வு இருந்தது: " + last.ta + ".", "You had one event today: " + last.en + ".")
                    : t(ta, "இன்று " + events.size() + " நிகழ்வுகள் இருந்தன, கடைசி: " + last.ta + ".", "You had " + events.size() + " events today, the last was " + last.en + "."));
        }
        if (meds > 0) {
            String s = t(ta, meds + " மருந்தில் " + taken + " எடுத்தீர்கள்.", "You took " + taken + " of " + meds + " medicines.");
            if (!missed.isEmpty()) {
                s += " " + t(ta, "எடுக்காதது: " + missed.get(0).ta + ".", "Not marked: " + missed.get(0).en + ".");
            }
            parts.add(s);
        }
        if (f.tasksDoneToday > 0 || hasOpenTasks(f)) {
            int open = openTasks(f);
            String s = f.tasksDoneToday > 0
                    ? t(ta, f.tasksDoneToday + " வேலைகளை முடித்தீர்கள்.", "You finished " + f.tasksDoneToday + (f.tasksDoneToday == 1 ? " task." : " tasks."))
                    : "";
            if (open > 0) s += (s.isEmpty() ? "" : " ") + t(ta, open + " இன்னும் திறந்திருக்கின்றன.", open + (open == 1 ? " is" : " are") + " still open.");
            parts.add(s);
        }
        if (!bills.isEmpty()) {
            parts.add(t(ta, "இன்று கட்டவேண்டிய பில்: " + bills.get(0).ta + ".", "A bill was due today: " + bills.get(0).en + "."));
        }
        List<Slot> tom = upcoming(f.tomorrow, 0);
        String tomorrow = "";
        if (!tom.isEmpty()) {
            Slot s = tom.get(0);
            tomorrow = t(ta, "நாளை முதலில்: " + s.ta + ", " + clock(s.minute, true) + ".", "Tomorrow starts with " + s.en + " at " + clock(s.minute, false) + ".");
        }
        if (parts.isEmpty() && tomorrow.isEmpty()) {
            return t(ta, "இன்றைக்குப் பதிவான எதுவும் என்னிடம் இல்லை, அதனால் சொல்ல அதிகம் இல்லை. நாள் எப்படி இருந்தது என்று சொல்லுங்கள், கேட்கிறேன்.",
                    "I don't have much on record for today, so there's little to recap. Tell me how it went, I'm listening.") + unavailable(f, ta);
        }
        StringBuilder sb = new StringBuilder(t(ta, "இன்றைய சுருக்கம். ", "Your day in short. "));
        sb.append(String.join(" ", parts));
        if (!tomorrow.isEmpty()) sb.append(' ').append(tomorrow);
        return sb.append(unavailable(f, ta)).toString();
    }

    private static boolean hasOpenTasks(DayFacts f) {
        return openTasks(f) > 0;
    }

    private static int openTasks(DayFacts f) {
        int n = 0;
        for (Slot s : f.anytime) if (s.kind == Slot.Kind.TASK && !s.done) n++;
        for (Slot s : f.today) if (s.kind == Slot.Kind.TASK && !s.done) n++;
        return n;
    }

    /** "Anything I forgot". */
    public static String forgot(DayFacts f, int now, boolean ta) {
        List<String> lines = new ArrayList<>();
        List<String> missed = new ArrayList<>();
        List<String> bills = new ArrayList<>();
        List<String> tasks = new ArrayList<>();
        List<String> later = new ArrayList<>();
        for (Slot s : f.today) {
            if (s.kind == Slot.Kind.MED && !s.done && s.minute < now) missed.add(s.text(ta) + " (" + clock(s.minute, ta) + ")");
            else if (s.kind == Slot.Kind.BILL && !s.done) bills.add(s.text(ta));
            else if (s.kind == Slot.Kind.TASK && !s.done) tasks.add(s.text(ta));
            else if ((s.kind == Slot.Kind.REMINDER || s.kind == Slot.Kind.EVENT) && s.timed() && s.minute >= now && !s.done) later.add(item(s, ta));
        }
        for (Slot s : f.anytime) if (s.kind == Slot.Kind.TASK && s.urgent) tasks.add(s.text(ta));
        for (Slot s : f.tomorrow) if (s.kind == Slot.Kind.BILL && !s.done) bills.add(s.text(ta));
        if (!missed.isEmpty()) lines.add(t(ta, "மருந்து குறிக்கப்படவில்லை: " + join(missed, true) + ".", "Medicine not marked as taken: " + join(missed, false) + "."));
        if (!bills.isEmpty()) lines.add(t(ta, "பில்: " + join(bills, true) + ".", "Bills coming up: " + join(bills, false) + "."));
        if (!tasks.isEmpty()) lines.add(t(ta, "முடிக்காத முக்கிய வேலை: " + join(tasks, true) + ".", "Tasks that can't wait: " + join(tasks, false) + "."));
        if (!later.isEmpty()) lines.add(t(ta, "இன்னும் வரவிருப்பது: " + join(later.subList(0, Math.min(3, later.size())), true) + ".", "Still to come today: " + join(later.subList(0, Math.min(3, later.size())), false) + "."));
        List<Slot> early = new ArrayList<>();
        for (Slot s : f.tomorrow) if (s.timed() && s.minute < 10 * 60 && !s.done && s.kind != Slot.Kind.BILL) early.add(s);
        early.sort((a, b) -> Integer.compare(a.minute, b.minute));
        if (!early.isEmpty()) lines.add(t(ta, "நாளை காலை: " + item(early.get(0), true) + ".", "Tomorrow morning: " + item(early.get(0), false) + "."));
        if (lines.isEmpty()) {
            return t(ta, "எனக்குத் தெரிந்தவரை எதுவும் விடுபடவில்லை: மருந்து, பில், வேலை எல்லாம் சரி. மனதில் ஏதாவது இருந்தால் சொல்லுங்கள், நினைவூட்டுகிறேன்.",
                    "Nothing that I can see: no medicine, bill or task is hanging. If something is in your head, tell me and I'll remind you.") + unavailable(f, ta);
        }
        return t(ta, "விடுபட்டிருக்கலாம்: ", "Worth a look before you wind down. ") + String.join(" ", lines) + unavailable(f, ta);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
