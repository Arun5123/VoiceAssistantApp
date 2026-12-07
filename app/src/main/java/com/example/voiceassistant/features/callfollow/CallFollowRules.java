package com.example.voiceassistant.features.callfollow;

import java.util.Locale;
import java.util.regex.Pattern;

/** The pure decisions and words of the unknown-caller follow-up. */
public final class CallFollowRules {
    private CallFollowRules() {}

    /** "Skip" silences that number for this long. */
    public static final long SKIP_MS = 7L * 24 * 60 * 60 * 1000;

    public enum Action { NONE, ASK_VOICE, NOTIFY }

    public enum Choice { SAVE, BLOCK, SKIP, UNKNOWN }

    /** Everything the table needs, gathered by the caller. */
    public static final class Input {
        public boolean incoming = true;
        public long seconds;
        /** The contact's name, or "" when the number is not saved. */
        public String name = "";
        /** False when contacts could not be read: then nothing is known about "unknown", so nothing is asked. */
        public boolean contactsChecked = true;
        public String number = "";
        public boolean enabled = true;
        /** Driving or busy mode, or Do Not Disturb. */
        public boolean quiet;
        /** Jarvis auto-declined this call itself. */
        public boolean declinedByJarvis;
        public boolean blocked;
        public boolean skipActive;
        /** Call notes would also ask about this call. */
        public boolean notesWouldAsk;
    }

    public static final class Decision {
        public final Action action;
        /** Voice question, and the call-notes question follows in the same sequence (call notes stays quiet for this call). */
        public final boolean mergeNotes;
        public final String why;

        Decision(Action action, boolean mergeNotes, String why) {
            this.action = action;
            this.mergeNotes = mergeNotes;
            this.why = why;
        }
    }

    /** The decision table: answered unknown -> voice; missed or unanswered unknown -> notification; everything else nothing. */
    public static Decision decide(Input in) {
        if (!in.incoming) return no("outgoing");
        if (!in.enabled) return no("off");
        if (!in.contactsChecked) return no("contacts unreadable");
        if (in.name != null && !in.name.trim().isEmpty()) return no("known contact");
        if (key(in.number).length() < 6) return no("hidden or short number");
        if (in.declinedByJarvis) return no("declined by Jarvis");
        if (in.blocked) return no("already blocked");
        if (in.skipActive) return no("skipped lately");
        if (in.seconds > 0) {
            if (in.quiet) return new Decision(Action.NOTIFY, false, "answered, quiet");
            return new Decision(Action.ASK_VOICE, in.notesWouldAsk, "answered");
        }
        return new Decision(Action.NOTIFY, false, "missed");
    }

    private static Decision no(String why) {
        return new Decision(Action.NONE, false, why);
    }

    // ------------------------------------------------------------------ numbers

    /** Last ten digits, so "+91 98765 43210" and "098765 43210" are one number. */
    public static String key(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    /** "98765 43210" for a ten-digit number, otherwise the digits in groups. */
    public static String spoken(String number) {
        String k = key(number);
        String raw = number == null ? "" : number.trim();
        if (k.length() == 10 && !raw.replaceAll("[^0-9]", "").startsWith("00")) return k.substring(0, 5) + " " + k.substring(5);
        return raw.isEmpty() ? k : raw;
    }

    /** TRAI's 140 telemarketing series (the call-guard feature adds what the user marked as spam). */
    public static boolean localSpamLook(String number) {
        String k = key(number);
        return k.length() == 10 && k.startsWith("140");
    }

    // ------------------------------------------------------------------ the owner's words

    private static final Pattern SAVE = Pattern.compile("^(?:(?:yes |yeah )?(?:please )?)(?:save|save it|save that|save this|save number|save the number|"
            + "save that number|save this number|add it|add to contacts|add it to contacts|add contact|save contact|save it please|"
            + "save pannu|save panna|save pannunga|சேவ்|சேமி|சேமிக்கவும்)(?: please)?$");
    private static final Pattern BLOCK = Pattern.compile("^(?:please )?(?:block|block it|block that|block this|block number|block the number|"
            + "block that number|block this number|block them|block him|block her|it is spam|its spam|it's spam|spam|mark as spam|"
            + "block pannu|block panna|block pannunga|பிளாக்|தடு|தடை செய்)(?: please)?$");
    private static final Pattern SKIP = Pattern.compile("^(?:skip|skip it|skip that|skip this|ignore|ignore it|ignore that|leave it|"
            + "leave it alone|not now|later|no|nope|no thanks|no thank you|nothing|neither|don't|dont|never mind|nevermind|forget it|"
            + "vendam|venam|vendaam|illa|illai|வேண்டாம்|வேணாம்|இல்லை|விடு)(?: please)?$");

    /** Parses the answer to "Save it, block it, or skip?". */
    public static Choice parseChoice(String reply) {
        String w = norm(reply);
        if (w.isEmpty() || w.split(" ").length > 6) return Choice.UNKNOWN;
        if (SAVE.matcher(w).matches()) return Choice.SAVE;
        if (BLOCK.matcher(w).matches()) return Choice.BLOCK;
        if (SKIP.matcher(w).matches()) return Choice.SKIP;
        return Choice.UNKNOWN;
    }

    private static final Pattern NAME_LEAD = Pattern.compile("^(?:(?:it'?s|its|it is|his name is|her name is|their name is|the name is|name is|"
            + "save (?:it |him |her |them )?as|call (?:him|her|them|it)|name (?:him|her|it)|put|he is|she is|this is|that is|that's|"
            + "it was|his name|her name|just)\\s+)+");
    private static final Pattern NAME_NO = Pattern.compile("^(?:stop|cancel|never ?mind|forget it|skip|no|nope|nothing|not now|later|"
            + "i don'?t know|dont know|no idea)$");

    /** The name from a spoken answer ("it's Ravi from the bank" -> "Ravi From The Bank"), or "" when there is none. */
    public static String cleanName(String reply) {
        String w = norm(reply);
        if (w.isEmpty() || NAME_NO.matcher(w).matches()) return "";
        w = NAME_LEAD.matcher(w).replaceFirst("").trim();
        w = w.replaceAll("[^\\p{L}\\p{M}\\p{N} .'-]", "").trim();
        if (w.isEmpty() || w.split(" ").length > 5) return "";
        StringBuilder sb = new StringBuilder();
        for (String p : w.split("\\s+")) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ comms mode (driving / busy)

    /** Whether driving or busy mode stored as {@code ModeState.encode()} ("mode\tdriving\nuntil\t...") is on at {@code now}. */
    public static boolean commsModeOn(String encoded, long now) {
        if (encoded == null || encoded.isEmpty()) return false;
        String mode = "";
        long until = 0;
        for (String line : encoded.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2) continue;
            if ("mode".equals(f[0])) mode = f[1].trim();
            else if ("until".equals(f[0])) {
                try {
                    until = Long.parseLong(f[1].trim());
                } catch (NumberFormatException ignored) {
                    until = 0;
                }
            }
        }
        return !mode.isEmpty() && now < until;
    }

    // ------------------------------------------------------------------ lines

    /** "That was 98765 43210. Save it, block it, or skip?" (+ spam note). */
    public static String question(String number, boolean spam, boolean tamil) {
        String n = spoken(number);
        if (tamil) return n + " என்ற தெரியாத எண்ணிலிருந்து அழைப்பு." + (spam ? " ஸ்பேம் போல் தெரிகிறது." : "")
                + " சேமிக்கவா, பிளாக் செய்யவா, அல்லது விட்டுவிடவா?";
        return "That was " + n + "." + (spam ? " It looks like spam." : "") + " Save it, block it, or skip?";
    }

    /** The notification text for a missed call, and the pop-up question (the same words). */
    public static String missedText(String number, boolean spam, boolean answeredButUnanswered, boolean tamil) {
        String n = spoken(number);
        if (tamil) return (answeredButUnanswered ? "அழைப்பு " : "தவறிய அழைப்பு ") + n + (spam ? " (ஸ்பேம் போல்)" : "")
                + " — சேமிக்கவா, பிளாக் செய்யவா, அல்லது விடவா?";
        return (answeredButUnanswered ? "Call from " : "Missed call from ") + n + (spam ? " (looks like spam)" : "")
                + " — save, block or skip?";
    }

    public static String missedTitle(boolean answered, boolean tamil) {
        if (tamil) return answered ? "தெரியாத எண்ணுடன் அழைப்பு" : "தெரியாத எண்ணிலிருந்து தவறிய அழைப்பு";
        return answered ? "Call from an unknown number" : "Missed call from an unknown number";
    }

    public static String askName(boolean tamil) {
        return tamil ? "சரி. என்ன பெயரில் சேமிக்க வேண்டும்?" : "Okay. What name should I save it under?";
    }

    public static String confirmSave(String name, String number, boolean tamil) {
        return tamil ? name + " என்ற பெயரில் " + spoken(number) + " எண்ணைச் சேமிக்கட்டுமா? சேமிக்க 'ஆம்' என்று சொல்லுங்கள்."
                : "Save " + name + " with the number " + spoken(number) + "? Say yes to save.";
    }

    public static String saved(String name, boolean tamil) {
        return tamil ? name + " என்ற பெயரில் சேமித்துவிட்டேன்." : "Saved as " + name + ".";
    }

    public static String openForm(String name, boolean tamil) {
        return tamil ? "அறிவிப்பைத் தொடுங்கள்; " + name + " என்ற பெயருடன் தொடர்புப் படிவம் திறக்கும். அங்கே சேமி என்பதை அழுத்துங்கள்."
                : "Tap the notification and the add-contact form opens with " + name + " filled in. Press Save there.";
    }

    public static String skipped(boolean tamil) {
        return tamil ? "சரி, 7 நாட்களுக்கு இந்த எண்ணைப் பற்றிக் கேட்க மாட்டேன்." : "Okay. I won't ask about this number for 7 days.";
    }

    /**
     * What blocking really did. {@code enforced}: Jarvis can reject the call (it is the call-screening app, or may end calls).
     * Android gives a normal app no way to write the phone's own block list, so this says which list was used.
     */
    public static String blocked(boolean enforced, boolean tamil) {
        if (tamil) {
            return enforced
                    ? "இந்த எண்ணை Jarvis-இன் சொந்த தடைப் பட்டியலில் சேர்த்தேன்; இனி இதிலிருந்து வரும் அழைப்புகளை நிராகரிப்பேன். போனின் சொந்த தடைப் பட்டியல் வேறு. அங்கேயும் தடுக்க அழைப்புப் பதிவைத் திறக்கவா?"
                    : "இந்த எண்ணை Jarvis-இன் சொந்த தடைப் பட்டியலில் குறித்தேன். ஆனால் Jarvis அழைப்பு வடிகட்டும் ஆப்பாக இல்லாததால் இப்போதைக்கு அழைப்பு ஒலிக்கும். போனில் தடுக்க அழைப்புப் பதிவைத் திறக்கவா?";
        }
        return enforced
                ? "I added it to Jarvis's own block list and I'll reject calls from it. The phone app's block list is separate. Shall I open your call log so you can block it there too?"
                : "I added it to Jarvis's own block list, but I can only reject calls if Jarvis is your call screening app, so for now it will still ring. Shall I open your call log so you can block it in the phone app?";
    }

    public static String openLogNote(boolean tamil) {
        return tamil ? "அறிவிப்பைத் தொடுங்கள், அழைப்புப் பதிவு திறக்கும். அந்த எண்ணைத் தொட்டு 'Block' தேர்ந்தெடுங்கள்."
                : "Tap the notification to open your call log, then tap the number and choose Block.";
    }

    public static String left(boolean tamil) {
        return tamil ? "சரி, அப்படியே விடுகிறேன்." : "Okay, I'll leave it.";
    }

    public static String stoppedAsking(boolean tamil) {
        return tamil ? "சரி, தெரியாத எண்களைப் பற்றி இனி கேட்க மாட்டேன்." : "Okay, I won't ask about unknown callers any more.";
    }

    public static String startedAsking(boolean tamil) {
        return tamil ? "சரி, தெரியாத எண்ணிலிருந்து அழைப்பு வந்தால் சேமிக்கவா, பிளாக்கா என்று கேட்பேன்."
                : "Okay. After a call from an unknown number I'll ask whether to save, block or skip it.";
    }
}
