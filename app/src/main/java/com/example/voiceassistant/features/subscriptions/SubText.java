package com.example.voiceassistant.features.subscriptions;

import com.example.voiceassistant.features.money.Rupees;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The spoken subscription answers, in English or Tamil. Pure Java. */
public final class SubText {
    private SubText() {}

    /** At most this many are named one by one. */
    static final int MAX_NAMED = 6;

    static String money(double amount, boolean ta) {
        return Rupees.speak(Math.round(amount), ta);
    }

    /** "649 rupees a month", "1,300 rupees a year", "349 rupees every 28 days". */
    static String price(Subscription s, boolean ta) {
        String m = money(s.amount, ta);
        if (s.planDays > 0) return ta ? s.planDays + " நாளுக்கு " + m : m + " every " + s.planDays + " days";
        switch (s.cadence) {
            case WEEKLY: return ta ? "வாரம் " + m : m + " a week";
            case QUARTERLY: return ta ? "மூன்று மாதத்திற்கு " + m : m + " every three months";
            case YEARLY: return ta ? "வருடம் " + m : m + " a year";
            default: return ta ? "மாதம் " + m : m + " a month";
        }
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String and = ta ? " மற்றும் " : " and ";
        return String.join(", ", parts.subList(0, parts.size() - 1)) + and + parts.get(parts.size() - 1);
    }

    static double monthly(List<Subscription> subs) {
        double t = 0;
        for (Subscription s : subs) if (s.isSubscriptionLike()) t += s.perMonth();
        return t;
    }

    /** "What subscriptions do I have?" */
    public static String list(List<Subscription> all, LocalDate today, boolean ta) {
        List<Subscription> subs = new ArrayList<>();
        List<Subscription> apart = new ArrayList<>();
        for (Subscription s : all) (s.isSubscriptionLike() ? subs : apart).add(s);
        if (subs.isEmpty() && apart.isEmpty()) return none(ta);
        StringBuilder sb = new StringBuilder();
        if (!subs.isEmpty()) {
            List<String> named = new ArrayList<>();
            for (int i = 0; i < subs.size() && i < MAX_NAMED; i++) {
                Subscription s = subs.get(i);
                named.add(s.name + " " + price(s, ta) + (s.guessed ? (ta ? " (இருக்கலாம்)" : " (probably)") : ""));
            }
            int more = subs.size() - named.size();
            if (more > 0) named.add(ta ? "இன்னும் " + more : more + " more");
            sb.append(ta ? subs.size() + " சப்ஸ்கிரிப்ஷன்கள் தெரிகின்றன: " : subs.size() == 1 ? "I can see one subscription: "
                    : "I can see " + subs.size() + " subscriptions: ").append(join(named, ta)).append(". ");
            if (subs.size() > 1) {
                sb.append(ta ? "மொத்தம் மாதம் சுமார் " + money(monthly(subs), true) + ". "
                        : "That's about " + money(monthly(subs), false) + " a month. ");
            }
            Subscription soon = null;
            for (Subscription s : subs) if (!s.next.isBefore(today) && (soon == null || s.next.isBefore(soon.next))) soon = s;
            if (soon != null && !soon.next.isAfter(today.plusDays(10))) {
                sb.append(ta ? "அடுத்து " + soon.name + " " + Dates.when(soon.next, today, true) + " புதுப்பிக்கப்படும். "
                        : "Next up is " + soon.name + ", " + Dates.when(soon.next, today, false) + ". ");
            }
        }
        if (!apart.isEmpty()) {
            List<String> named = new ArrayList<>();
            for (Subscription s : apart) named.add(s.name + " " + price(s, ta));
            sb.append(ta ? "தனியாக வைத்தவை: " + join(named, true) + "."
                    : (subs.isEmpty() ? "No subscriptions, but I kept these apart: " : "Kept separately: ") + join(named, false) + ".");
        }
        return sb.toString().trim();
    }

    /** "How much do I spend on subscriptions?" */
    public static String total(List<Subscription> all, boolean ta) {
        List<Subscription> subs = new ArrayList<>();
        double apartMonthly = 0;
        for (Subscription s : all) {
            if (s.isSubscriptionLike()) subs.add(s);
            else apartMonthly += s.perMonth();
        }
        if (subs.isEmpty()) {
            return apartMonthly > 0
                    ? (ta ? "சப்ஸ்கிரிப்ஷன் எதுவும் இல்லை. SIP, EMI, காப்பீடு சேர்த்து மாதம் சுமார் " + money(apartMonthly, true) + "."
                    : "No subscriptions as such. Your SIPs, EMIs and premiums come to about " + money(apartMonthly, false) + " a month.")
                    : none(ta);
        }
        double month = monthly(subs);
        Subscription top = subs.get(0);
        String s = ta ? "சப்ஸ்கிரிப்ஷன்களுக்கு மாதம் சுமார் " + money(month, true) + ", வருடத்திற்கு சுமார் " + money(month * 12, true) + "."
                : "Your subscriptions come to about " + money(month, false) + " a month, around " + money(month * 12, false) + " a year.";
        if (subs.size() > 1) {
            s += ta ? " அதிகம் " + top.name + ", " + price(top, true) + "."
                    : " The biggest is " + top.name + " at " + price(top, false) + ".";
        }
        if (apartMonthly > 0) {
            s += ta ? " SIP, EMI, காப்பீடு இதில் சேர்க்கவில்லை." : " That's not counting SIPs, EMIs or insurance.";
        }
        return s;
    }

    /** "When does Netflix renew?" */
    public static String next(Subscription s, LocalDate today, boolean ta) {
        if (s.next.isBefore(today)) {
            return ta ? s.name + " " + Dates.day(s.next, today, true) + " அன்று புதுப்பிக்க வேண்டியது; அந்தக் கட்டண மெசேஜ் இன்னும் வரவில்லை."
                    : s.name + " was due to renew on " + Dates.day(s.next, today, false) + ", but I haven't seen that charge yet.";
        }
        String guess = s.guessed ? (ta ? " (ஒரே ஒரு கட்டணத்தை வைத்துச் சொல்கிறேன்)" : ", going by the one charge I've seen") : "";
        return ta ? s.name + " " + money(s.amount, true) + " " + Dates.when(s.next, today, true) + " புதுப்பிக்கப்படும்" + guess + "."
                : s.name + " " + money(s.amount, false) + " renews " + Dates.when(s.next, today, false) + guess + ".";
    }

    /** "Any renewals this week?" */
    public static String upcoming(List<Subscription> soon, int days, LocalDate today, boolean ta) {
        if (soon.isEmpty()) {
            return ta ? "அடுத்த " + days + " நாட்களில் எந்த சப்ஸ்கிரிப்ஷனும் புதுப்பிக்கப்படவில்லை."
                    : "Nothing renews in the next " + days + " days.";
        }
        List<String> parts = new ArrayList<>();
        for (Subscription s : soon) {
            parts.add(ta ? s.name + " " + money(s.amount, true) + " " + Dates.when(s.next, today, true)
                    : s.name + " " + money(s.amount, false) + " " + Dates.when(s.next, today, false));
        }
        return ta ? "வரவிருக்கும் புதுப்பிப்புகள்: " + join(parts, true) + "." : "Coming up: " + join(parts, false) + ".";
    }

    /** The heads-up two days before: "Netflix ₹649 renews on Friday." */
    public static String alert(List<Subscription> due, LocalDate today, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (Subscription s : due) {
            parts.add(s.name + " ₹" + Rupees.format(Math.round(s.amount)) + (ta ? " " + Dates.when(s.next, today, true) + " புதுப்பிக்கப்படும்"
                    : " renews " + Dates.when(s.next, today, false)));
        }
        String body = join(parts, ta) + ".";
        return ta ? "நினைவூட்டல்: " + body + " வேண்டாம் என்றால் இப்போதே ரத்து செய்யலாம்."
                : "Heads up: " + body + " If you don't want it, now's the time to cancel.";
    }

    static String none(boolean ta) {
        return ta ? "உங்கள் வங்கி மெசேஜ்களில் தொடர்ந்து வரும் கட்டணம் எதுவும் தெரியவில்லை."
                : "I couldn't find any recurring charges in your bank messages.";
    }
}
