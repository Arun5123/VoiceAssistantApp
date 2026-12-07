package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/**
 * What Jarvis says about saved documents: numbers spelled out so they're read character by
 * character, Aadhaar masked to its last four digits unless the full number was asked for, dates
 * with how far away they are. Pure Java.
 */
public final class VaultSpeech {
    private VaultSpeech() {}

    /** Picks the Tamil or English line (Conversation::t fits). */
    public interface Lang {
        String t(String tamil, String english);
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    public static String date(LocalDate d) {
        return d == null ? "" : DAY.format(d);
    }

    /** "ABCDE1234F" -> "A B C D E 1 2 3 4 F"; a space or slash in the number becomes a short pause or "slash". */
    public static String spell(String number) {
        if (number == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : number.toCharArray()) {
            if (ch == ' ') {
                if (b.length() > 0 && b.charAt(b.length() - 1) != ',') b.append(',');
                continue;
            }
            if (b.length() > 0) b.append(' ');
            if (ch == '/') b.append("slash");
            else if (ch == '-') b.append("dash");
            else b.append(Character.toUpperCase(ch));
        }
        return b.toString();
    }

    /** "234567890123" -> "2 3 4 5, 6 7 8 9, 0 1 2 3". */
    public static String aadhaarFull(String digits) {
        if (digits == null || digits.length() != 12) return spell(digits);
        return spell(digits.substring(0, 4) + " " + digits.substring(4, 8) + " " + digits.substring(8));
    }

    public static String last4(String number) {
        if (number == null) return "";
        String n = number.replaceAll("[^A-Za-z0-9]", "");
        return n.length() <= 4 ? n : n.substring(n.length() - 4);
    }

    /** How a number is said: Aadhaar masked unless {@code full}. */
    public static String spokenNumber(VaultDoc d, boolean full) {
        if (d.type == DocType.AADHAAR && (!full || d.masked)) return "ending " + spell(last4(d.number));
        if (d.type == DocType.AADHAAR) return aadhaarFull(d.number);
        return spell(d.number);
    }

    static String your(Lang L, VaultDoc d) {
        return L.t("உங்கள் " + tamilLabel(d), "your " + d.label);
    }

    static String tamilLabel(VaultDoc d) {
        return d.type.single ? d.type.tamil : d.label;
    }

    static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "in 45 days", "tomorrow", "3 days ago", "in about 5 months". */
    public static String relative(Lang L, LocalDate when, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, when);
        if (days == 0) return L.t("இன்று", "today");
        if (days == 1) return L.t("நாளை", "tomorrow");
        if (days == -1) return L.t("நேற்று", "yesterday");
        if (days > 1 && days <= 60) return L.t(days + " நாட்களில்", "in " + days + " days");
        if (days < -1 && days >= -60) return L.t(-days + " நாட்களுக்கு முன்", -days + " days ago");
        long months = Math.round(Math.abs(days) / 30.4);
        if (months >= 24) {
            long years = Math.round(Math.abs(days) / 365.25);
            return days > 0 ? L.t("சுமார் " + years + " ஆண்டுகளில்", "in about " + years + " years")
                    : L.t("சுமார் " + years + " ஆண்டுகளுக்கு முன்", "about " + years + " years ago");
        }
        return days > 0 ? L.t("சுமார் " + months + " மாதங்களில்", "in about " + months + " months")
                : L.t("சுமார் " + months + " மாதங்களுக்கு முன்", "about " + months + " months ago");
    }

    public static String number(Lang L, VaultDoc d, boolean full) {
        if (d.number == null || d.number.isEmpty()) {
            return L.t(tamilLabel(d) + " எண்ணை என்னால் படிக்க முடியவில்லை. மீண்டும் ஸ்கேன் செய்யலாமா?",
                    "I couldn't read the number on " + your(L, d) + ". You could scan it again.");
        }
        String said = spokenNumber(d, full);
        if (d.type == DocType.AADHAAR) {
            if (d.masked) {
                return L.t("உங்கள் ஆதார் " + said + ". கடைசி நான்கு எண்கள் மட்டுமே என்னிடம் உள்ளன.",
                        "Your Aadhaar is " + said + ". I only have the last four digits.");
            }
            return full ? L.t("உங்கள் ஆதார் எண்: " + said + ".", "Your Aadhaar number is " + said + ".")
                    : L.t("உங்கள் ஆதார் " + said + ".", "Your Aadhaar is " + said + ".");
        }
        String name = d.type == DocType.INSURANCE ? d.label + " policy number" : d.type == DocType.WARRANTY ? d.label + " serial number"
                : d.type == DocType.PAN ? "PAN" : d.type.numberName.equals("registration number") ? d.label.replace(" RC", "") + " registration number"
                : d.type.english + " number";
        return L.t("உங்கள் " + tamilLabel(d) + " எண்: " + said + ".", "Your " + name + " is " + said + ".");
    }

    public static String expiry(Lang L, VaultDoc d, LocalDate today) {
        if (d.expiry == null) {
            return L.t(tamilLabel(d) + " காலாவதி தேதி என்னிடம் இல்லை. உதாரணமாக 'my " + d.label + " expires on 14 March 2027' என்று சொல்லுங்கள்.",
                    "I don't have an expiry date for " + your(L, d) + ". Tell me, for example, \"my " + d.label + " expires on 14 March 2027\".");
        }
        long days = ChronoUnit.DAYS.between(today, d.expiry);
        String when = date(d.expiry);
        String rel = relative(L, d.expiry, today);
        String with = d.field(VaultDoc.INSURER) == null ? "" : " with " + d.field(VaultDoc.INSURER);
        if (d.type == DocType.WARRANTY) {
            return days >= 0
                    ? L.t("ஆம், உங்கள் " + d.label + " " + when + " வரை உள்ளது (" + rel + ").",
                    "Yes, your " + d.label + " runs till " + when + ", " + rel + ".")
                    : L.t("இல்லை, உங்கள் " + d.label + " " + when + " அன்று முடிந்தது.",
                    "No, your " + d.label + " ended on " + when + ", " + rel + ".");
        }
        if (days < 0) {
            return L.t(cap(your(L, d)) + " " + when + " அன்று காலாவதியானது (" + rel + "). விரைவில் புதுப்பியுங்கள்.",
                    cap(your(L, d)) + with + " expired on " + when + ", " + rel + ". Please renew it soon.");
        }
        String nudge = days <= 30 ? L.t(" புதுப்பிக்கும் நேரம்.", " Time to renew it.") : "";
        return L.t(cap(your(L, d)) + " " + when + " அன்று காலாவதியாகிறது (" + rel + ")." + nudge,
                cap(your(L, d)) + with + " expires on " + when + ", " + rel + "." + nudge);
    }

    public static String details(Lang L, VaultDoc d, VaultCommand.Detail detail, LocalDate today) {
        switch (detail == null ? VaultCommand.Detail.ALL : detail) {
            case PREMIUM: {
                String p = d.field(VaultDoc.PREMIUM);
                return p == null ? L.t(d.label + " பிரீமியம் தொகை என்னிடம் இல்லை.", "I couldn't find the premium on your " + d.label + ".")
                        : L.t("உங்கள் " + d.label + " பிரீமியம் ₹" + rupees(p) + ".", "Your " + d.label + " premium is ₹" + rupees(p) + ".");
            }
            case INSURER: {
                String i = d.field(VaultDoc.INSURER);
                return i == null ? L.t("காப்பீட்டு நிறுவனத்தின் பெயர் தெரியவில்லை.", "I couldn't read the insurer's name on your " + d.label + ".")
                        : L.t("உங்கள் " + d.label + " " + i + " நிறுவனத்தில் உள்ளது.", "Your " + d.label + " is with " + i + ".");
            }
            case SUM: {
                String s = d.field(VaultDoc.SUM);
                return s == null ? L.t("காப்பீட்டுத் தொகை தெரியவில்லை.", "I couldn't find the sum insured on your " + d.label + ".")
                        : L.t("காப்பீட்டுத் தொகை ₹" + rupees(s) + ".", "Your " + d.label + " covers ₹" + rupees(s) + ".");
            }
            case DOB: {
                String b = d.field(VaultDoc.DOB);
                return b == null ? L.t("பிறந்த தேதி அதில் இல்லை.", "I didn't find a date of birth on your " + d.label + ".")
                        : L.t("அதில் பிறந்த தேதி " + dateText(b) + ".", "The date of birth on your " + d.label + " is " + dateText(b) + ".");
            }
            case NAME:
                return d.name == null ? L.t("பெயரைப் படிக்க முடியவில்லை.", "I couldn't read the name on your " + d.label + ".")
                        : L.t("அதில் உள்ள பெயர் " + d.name + ".", "The name on your " + d.label + " is " + d.name + ".");
            case PURCHASE: {
                String p = d.field(VaultDoc.PURCHASE);
                return p == null ? L.t("வாங்கிய தேதி தெரியவில்லை.", "I don't know when you bought it.")
                        : L.t(dateText(p) + " அன்று வாங்கினீர்கள்.", "You bought it on " + dateText(p) + ".");
            }
            case SERIAL:
                return d.number == null ? L.t("சீரியல் எண் தெரியவில்லை.", "I couldn't read a serial number on your " + d.label + ".")
                        : L.t("சீரியல் எண்: " + spell(d.number) + ".", "The serial number is " + spell(d.number) + ".");
            case VEHICLE: {
                String v = d.field(VaultDoc.VEHICLE);
                return v == null ? L.t("வாகன எண் அதில் இல்லை.", "I didn't find a vehicle number on your " + d.label + ".")
                        : L.t("வாகன எண்: " + spell(v) + ".", "The vehicle on your " + d.label + " is " + spell(v) + ".");
            }
            default:
                return summary(L, d, today, false);
        }
    }

    /** One or two sentences with everything useful (Aadhaar masked unless {@code full}). */
    public static String summary(Lang L, VaultDoc d, LocalDate today, boolean full) {
        StringBuilder en = new StringBuilder(cap(d.label));
        StringBuilder ta = new StringBuilder(tamilLabel(d));
        if (d.field(VaultDoc.INSURER) != null) {
            en.append(" with ").append(d.field(VaultDoc.INSURER));
            ta.append(", ").append(d.field(VaultDoc.INSURER));
        }
        if (d.name != null) {
            en.append(", ").append(d.name);
            ta.append(", ").append(d.name);
        }
        if (d.number != null) {
            String n = spokenNumber(d, full);
            en.append(d.type == DocType.AADHAAR ? ", " + n : ", number " + n);
            ta.append(", எண் ").append(n);
        }
        if (d.field(VaultDoc.VEHICLE) != null) {
            en.append(", for ").append(spell(d.field(VaultDoc.VEHICLE)));
        }
        if (d.field(VaultDoc.PREMIUM) != null) {
            en.append(", premium ₹").append(rupees(d.field(VaultDoc.PREMIUM)));
            ta.append(", பிரீமியம் ₹").append(rupees(d.field(VaultDoc.PREMIUM)));
        }
        if (d.field(VaultDoc.PURCHASE) != null && d.type == DocType.WARRANTY) {
            en.append(", bought ").append(dateText(d.field(VaultDoc.PURCHASE)));
        }
        if (d.expiry != null) {
            boolean past = d.expiry.isBefore(today);
            String verb = d.type == DocType.WARRANTY ? (past ? "warranty ended " : "warranty till ") : (past ? "expired " : "valid till ");
            en.append(", ").append(verb).append(date(d.expiry));
            ta.append(", ").append(date(d.expiry)).append(past ? " காலாவதியானது" : " வரை செல்லும்");
        }
        return L.t(ta + ".", en + ".");
    }

    public static String list(Lang L, List<VaultDoc> docs) {
        if (docs.isEmpty()) {
            return L.t("இன்னும் எந்த ஆவணமும் சேமிக்கவில்லை. 'save my PAN card' என்று சொன்னால் ஸ்கேன் செய்கிறேன்.",
                    "You haven't saved any documents yet. Say \"save my PAN card\" and I'll scan it.");
        }
        StringBuilder names = new StringBuilder();
        StringBuilder tnames = new StringBuilder();
        for (int i = 0; i < docs.size(); i++) {
            if (i > 0) {
                names.append(i == docs.size() - 1 ? " and " : ", ");
                tnames.append(", ");
            }
            names.append(docs.get(i).label);
            tnames.append(tamilLabel(docs.get(i)));
        }
        int n = docs.size();
        return L.t(n + " ஆவணங்கள் சேமித்துள்ளீர்கள்: " + tnames + ".",
                n == 1 ? "You've saved one document: your " + names + "." : "You've saved " + n + " documents: " + names + ".");
    }

    /** "12345" -> "12,345"; Indian grouping ("1,23,456"). */
    public static String rupees(String amount) {
        String a = amount.replace(",", "");
        String paise = "";
        int dot = a.indexOf('.');
        if (dot >= 0) {
            paise = a.substring(dot);
            a = a.substring(0, dot);
            if (paise.matches("\\.0+")) paise = "";
        }
        if (a.length() <= 3) return a + paise;
        String last3 = a.substring(a.length() - 3);
        String rest = a.substring(0, a.length() - 3);
        StringBuilder b = new StringBuilder();
        while (rest.length() > 2) {
            b.insert(0, "," + rest.substring(rest.length() - 2));
            rest = rest.substring(0, rest.length() - 2);
        }
        b.insert(0, rest);
        return b + "," + last3 + paise;
    }

    /** A stored "2026-03-14" or "1990" as spoken text. */
    static String dateText(String stored) {
        try {
            return date(LocalDate.parse(stored));
        } catch (RuntimeException e) {
            return stored;
        }
    }
}
