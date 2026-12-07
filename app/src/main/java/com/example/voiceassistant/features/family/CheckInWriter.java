package com.example.voiceassistant.features.family;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What Jarvis says for check-ins, and the warm messages it drafts. Pure Java. */
final class CheckInWriter {
    private CheckInWriter() {}

    private static final Set<String> SHE = new HashSet<>(Arrays.asList("amma", "mom", "mum", "mummy", "mommy", "mother", "ma", "akka",
            "paati", "patti", "ammamma", "aaya", "grandma", "granny", "grandmother", "wife", "sister", "aunty", "auntie", "chithi",
            "periyamma", "athai", "atthai", "anni", "thangai", "thangachi", "daughter", "அம்மா", "அக்கா", "பாட்டி", "மனைவி", "சித்தி",
            "பெரியம்மா", "அத்தை", "அண்ணி", "தங்கை"));
    private static final Set<String> HE = new HashSet<>(Arrays.asList("appa", "dad", "daddy", "father", "pa", "anna", "thatha", "thaatha",
            "grandpa", "grandfather", "husband", "brother", "uncle", "mama", "maama", "chithappa", "periyappa", "thambi", "son",
            "அப்பா", "அண்ணா", "தாத்தா", "கணவர்", "மாமா", "சித்தப்பா", "பெரியப்பா", "தம்பி"));
    /** Parents and grandparents get the "have you eaten?" kind of message. */
    private static final Set<String> ELDERS = new HashSet<>(Arrays.asList("amma", "mom", "mum", "mummy", "mommy", "mother", "ma", "appa",
            "dad", "daddy", "father", "pa", "paati", "patti", "ammamma", "aaya", "grandma", "granny", "grandmother", "thatha", "thaatha",
            "grandpa", "grandfather", "அம்மா", "அப்பா", "பாட்டி", "தாத்தா"));

    private static String key(String alias) {
        return alias == null ? "" : alias.toLowerCase(Locale.ROOT).replaceAll("^my ", "").trim();
    }

    /** "her", "him", or null when the nickname doesn't say. */
    static String pronoun(String alias) {
        String k = key(alias);
        if (SHE.contains(k)) return "her";
        if (HE.contains(k)) return "him";
        return null;
    }

    static boolean isElder(String alias) {
        return ELDERS.contains(key(alias));
    }

    /** "Ravi Kumar" -> "Ravi"; a nickname stays as said. */
    static String address(CheckInRule r) {
        if (!r.alias.isEmpty()) {
            String[] w = r.alias.split("\\s+");
            return w.length > 1 && w[0].length() > 2 ? w[0] : r.alias;
        }
        return r.contactName;
    }

    /** "3 days", "a week", "2 weeks", "about a month", "3 months". */
    static String span(int days, boolean tamil) {
        if (tamil) {
            if (days < 7) return days + " நாட்களாக";
            if (days < 14) return "ஒரு வாரமாக";
            if (days < 30) return (days / 7) + " வாரங்களாக";
            if (days < 60) return "ஒரு மாதமாக";
            return (days / 30) + " மாதங்களாக";
        }
        if (days == 1) return "a day";
        if (days < 7) return days + " days";
        if (days < 14) return "a week";
        if (days < 30) return (days / 7) + " weeks";
        if (days < 60) return "about a month";
        return (days / 30) + " months";
    }

    /**
     * "You haven't called Amma in 3 days. Shall I call her, or send her a message?" {@code days} is
     * -1 when the call log doesn't go back that far.
     */
    static String nudge(CheckInRule r, int days, boolean tamil) {
        String who = address(r);
        String p = pronoun(r.alias);
        if (tamil) {
            String gap = days < 0 ? r.days + " நாட்களுக்கும் மேலாக" : span(days, true);
            return who + " உடன் " + gap + " பேசவில்லை. அழைக்கட்டுமா, அல்லது ஒரு மெசேஜ் அனுப்பட்டுமா?";
        }
        String gap = days < 0 ? "over " + span(r.days, false) : span(days, false);
        String verb = r.callsOnly ? "called " : "been in touch with ";
        String ask = p == null ? "Shall I call " + who + ", or send a message?" : "Shall I call " + p + ", or send " + p + " a message?";
        return "You haven't " + verb + who + " in " + gap + ". " + ask;
    }

    /** "Amma every 3 days, Appa every week and Ravi every 2 weeks." */
    static String list(List<CheckInRule> rules, boolean tamil) {
        if (rules.isEmpty()) {
            return tamil ? "யாருக்கும் செக்-இன் நினைவூட்டல் இல்லை. 'அம்மாவை 3 நாள் அழைக்கவில்லை என்றால் நினைவூட்டு' என்று சொல்லுங்கள்."
                    : "You don't have any check-ins yet. Say \"remind me if I haven't called Amma in 3 days\".";
        }
        List<String> parts = new ArrayList<>();
        for (CheckInRule r : rules) {
            parts.add(tamil ? r.alias + " (" + every(r.days, true) + ")" : r.alias + " " + every(r.days, false));
        }
        return tamil ? "நீங்கள் தொடர்பில் இருக்க விரும்புவோர்: " + String.join(", ", parts) + "."
                : "You're keeping in touch with " + join(parts) + ".";
    }

    static String every(int days, boolean tamil) {
        if (tamil) {
            if (days == 1) return "தினமும்";
            if (days % 7 == 0) return days == 7 ? "வாரம் ஒருமுறை" : (days / 7) + " வாரத்துக்கு ஒருமுறை";
            return days + " நாளுக்கு ஒருமுறை";
        }
        if (days == 1) return "every day";
        if (days == 7) return "every week";
        if (days == 14) return "every two weeks";
        if (days == 30) return "every month";
        if (days % 7 == 0) return "every " + (days / 7) + " weeks";
        return "every " + days + " days";
    }

    /** "Done. I'll remind you if you haven't called Amma in 3 days." */
    static String added(CheckInRule r, boolean replaced, boolean tamil) {
        String who = address(r);
        if (tamil) {
            return (replaced ? "மாற்றினேன். " : "சரி. ") + who + " உடன் " + r.days + " நாள் பேசவில்லை என்றால் மாலையில் நினைவூட்டுவேன்.";
        }
        String what = r.callsOnly ? "called " + who : "been in touch with " + who;
        return (replaced ? "Updated. " : "Done. ") + "If you haven't " + what + " in " + span(r.days, false)
                + ", I'll remind you in the evening.";
    }

    /** "You last spoke 2 days ago." / "You spoke today." */
    static String lastSpoke(int days, boolean tamil) {
        if (days < 0) return "";
        if (tamil) return days == 0 ? "இன்று பேசியிருக்கிறீர்கள்." : days == 1 ? "நேற்று பேசினீர்கள்." : days + " நாட்களுக்கு முன் பேசினீர்கள்.";
        return days == 0 ? "You spoke today." : days == 1 ? "You last spoke yesterday." : "You last spoke " + days + " days ago.";
    }

    /** "You haven't called Amma in 5 days, and Ravi in 3 weeks." */
    static String lately(List<CheckInLogic.Quiet> quiet, boolean tamil) {
        if (quiet.isEmpty()) {
            return tamil ? "நீங்கள் வழக்கமாகப் பேசும் எல்லோருடனும் சமீபத்தில் பேசியிருக்கிறீர்கள்."
                    : "You've been in touch with everyone you usually call. Nice.";
        }
        List<String> parts = new ArrayList<>();
        for (CheckInLogic.Quiet q : quiet) {
            String gap = q.days < 0 ? (tamil ? "நீண்ட நாட்களாக" : "a while") : span(q.days, tamil);
            parts.add(tamil ? q.name + " (" + gap + ")" : q.name + " in " + gap);
        }
        return tamil ? "நீங்கள் சமீபத்தில் பேசாதவர்கள்: " + String.join(", ", parts) + "."
                : "You haven't called " + join(parts) + ".";
    }

    static String join(List<String> items) {
        if (items.size() <= 1) return items.isEmpty() ? "" : items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
    }

    // ------------------------------------------------------------------ the message

    /** Two or three warm, short messages in the user's voice. */
    static List<String> drafts(CheckInRule r, boolean tamil) {
        String who = address(r);
        boolean elder = isElder(r.alias);
        if (tamil) {
            if (elder) {
                return Arrays.asList(who + ", எப்படி இருக்கீங்க? சாப்பிட்டீங்களா? உடம்பைப் பார்த்துக்கோங்க, சீக்கிரம் கூப்பிடறேன்.",
                        who + ", உங்க ஞாபகம் வந்தது. எல்லாம் நல்லா இருக்கா? விரைவில் பேசலாம்.",
                        who + ", கொஞ்சம் பிஸியா இருந்தேன், மன்னிச்சுக்கோங்க. நீங்க நலமா? இன்னைக்கு பேசலாம்.");
            }
            return Arrays.asList("ஹாய் " + who + ", எப்படி இருக்கீங்க? ரொம்ப நாளாச்சு, சீக்கிரம் பேசலாம்.",
                    who + ", உங்க ஞாபகம் வந்தது. எல்லாம் நல்லா போகுதா?",
                    "ஹாய் " + who + ", சும்மா விசாரிக்கத்தான் மெசேஜ் பண்ணேன். நலமா?");
        }
        if (elder) {
            return Arrays.asList("Hi " + who + ", just thinking of you. How are you doing? Have you eaten? I'll call you soon.",
                    who + ", how are you? Sorry I haven't called in a few days, it's been a busy week. Talk soon. Take care.",
                    "Hi " + who + ", hope you're keeping well. Missing you. Let's talk this evening if you're free.");
        }
        return Arrays.asList("Hey " + who + ", it's been a few days! How are you doing? Let's catch up soon.",
                "Hi " + who + ", just checking in. Hope all is well with you.",
                "Hey " + who + ", was just thinking about you. How's everything going?");
    }
}
