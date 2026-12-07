package com.example.voiceassistant.features.dialer;

import java.util.Locale;

/** Words for the phone screens and replies, English and Tamil. Pure. No placeholder tokens. */
public final class DialerText {
    private DialerText() {}

    static String t(boolean ta, String en, String tamil) {
        return ta ? tamil : en;
    }

    public static String status(CallKind k, boolean incoming, boolean ta) {
        if (k == null) return "";
        switch (k) {
            case RINGING:
                return t(ta, "Incoming call", "உள்வரும் அழைப்பு");
            case DIALING:
                return t(ta, "Calling...", "அழைக்கிறது...");
            case HOLDING:
                return t(ta, "On hold", "காத்திருப்பில்");
            case DISCONNECTING:
            case DISCONNECTED:
                return t(ta, "Call ended", "அழைப்பு முடிந்தது");
            case PICK_SIM:
                return t(ta, "Choose a SIM", "சிம்மைத் தேர்ந்தெடுங்கள்");
            case ACTIVE:
                return "";
            default:
                return t(ta, "Connecting...", "இணைக்கிறது...");
        }
    }

    /** 5 -> "0:05", 65 -> "1:05", 3700 -> "1:01:40". */
    public static String duration(long seconds) {
        long s = Math.max(0, seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long r = s % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, r);
        return String.format(Locale.ROOT, "%d:%02d", m, r);
    }

    public static String unknownCaller(boolean ta) {
        return t(ta, "Unknown caller", "தெரியாத அழைப்பாளர்");
    }

    // ------------------------------------------------------------------ the phone-app role

    public static String roleAlready(boolean ta) {
        return t(ta, "Jarvis is already your phone app.", "Jarvis ஏற்கனவே உங்கள் போன் ஆப்.");
    }

    public static String roleAsking(boolean ta) {
        return t(ta, "Okay. The phone will ask you to confirm. Tap Set as default, and Jarvis becomes your phone app.",
                "சரி. போன் உறுதிப்படுத்தக் கேட்கும். \"இயல்புநிலையாக அமை\" என்பதைத் தொடுங்கள்.");
    }

    public static String roleUnavailable(boolean ta) {
        return t(ta, "This phone doesn't offer Jarvis as a phone app. Open Settings, Apps, Default apps, Phone app and choose Jarvis there.",
                "இந்த போன் Jarvis-ஐ போன் ஆப்பாகத் தரவில்லை. அமைப்புகள், ஆப்ஸ், இயல்புநிலை ஆப்ஸ், போன் ஆப் என்பதில் Jarvis-ஐத் தேர்ந்தெடுங்கள்.");
    }

    public static String roleStatus(boolean held, boolean ta) {
        return held
                ? t(ta, "Yes, Jarvis is your phone app. Say \"switch back to Samsung phone\" to go back.", "ஆம், Jarvis தான் உங்கள் போன் ஆப். திரும்பப் போக \"சாம்சங் போனுக்கு மாறு\" என்று சொல்லுங்கள்.")
                : t(ta, "No, another app is your phone app. Say \"make Jarvis my phone app\" to change it.", "இல்லை, வேறு ஆப் தான் உங்கள் போன் ஆப். மாற்ற \"Jarvis-ஐ என் போன் ஆப் ஆக்கு\" என்று சொல்லுங்கள்.");
    }

    public static String switchBackSteps(boolean held, boolean ta) {
        if (!held) {
            return t(ta, "Jarvis isn't your phone app right now, so there's nothing to switch back.", "Jarvis இப்போது உங்கள் போன் ஆப் இல்லை, மாற்ற ஒன்றும் இல்லை.");
        }
        return t(ta, "Opening the default apps screen. Tap Phone app, then choose Samsung Phone. Calls go back to it straight away.",
                "இயல்புநிலை ஆப்ஸ் திரையைத் திறக்கிறேன். போன் ஆப் என்பதைத் தொட்டு, Samsung Phone-ஐத் தேர்ந்தெடுங்கள்.");
    }

    public static String openFailed(boolean ta) {
        return t(ta, "I couldn't open that screen.", "அந்தத் திரையைத் திறக்க முடியவில்லை.");
    }

    public static String openDialer(boolean ta) {
        return t(ta, "Opening the keypad.", "கீபேடைத் திறக்கிறேன்.");
    }

    // ------------------------------------------------------------------ decline with message

    /** The quick texts offered on an incoming call. English or Tamil per the reply language. */
    public static String[] quickReplies(boolean ta) {
        if (ta) {
            return new String[]{"இப்போது பேச முடியாது, பிறகு அழைக்கிறேன்.", "கூட்டத்தில் இருக்கிறேன், பிறகு அழைக்கிறேன்.",
                    "வண்டி ஓட்டுகிறேன், பிறகு அழைக்கிறேன்.", "தயவுசெய்து மெசேஜ் அனுப்புங்கள்."};
        }
        return new String[]{"Can't talk right now, I'll call you back.", "I'm in a meeting, I'll call you later.",
                "I'm driving, I'll call you back.", "Please text me."};
    }

    public static String messageSent(boolean ta) {
        return t(ta, "Message sent.", "செய்தி அனுப்பப்பட்டது.");
    }

    public static String messageNotSent(boolean ta) {
        return t(ta, "Call declined, but the message couldn't be sent.", "அழைப்பு நிராகரிக்கப்பட்டது, ஆனால் செய்தி அனுப்ப முடியவில்லை.");
    }

    public static String noNumberToText(boolean ta) {
        return t(ta, "Call declined. There is no number to text.", "அழைப்பு நிராகரிக்கப்பட்டது. செய்தி அனுப்ப எண் இல்லை.");
    }

    // ------------------------------------------------------------------ labels

    public static String label(String key, boolean ta) {
        switch (key) {
            case "answer": return t(ta, "Answer", "எடு");
            case "decline": return t(ta, "Decline", "நிராகரி");
            case "message": return t(ta, "Decline with message", "செய்தியுடன் நிராகரி");
            case "jarvis": return t(ta, "Let Jarvis answer", "Jarvis எடுக்கட்டும்");
            case "mute": return t(ta, "Mute", "ஒலியடக்கு");
            case "unmute": return t(ta, "Unmute", "ஒலி இயக்கு");
            case "keypad": return t(ta, "Keypad", "கீபேட்");
            case "hide": return t(ta, "Hide", "மறை");
            case "hold": return t(ta, "Hold", "நிறுத்து");
            case "resume": return t(ta, "Resume", "தொடர்");
            case "swap": return t(ta, "Swap", "மாற்று");
            case "end": return t(ta, "End call", "முடி");
            case "speaker": return t(ta, "Speaker", "ஸ்பீக்கர்");
            case "route": return t(ta, "Audio", "ஒலி");
            case "call": return t(ta, "Call", "அழை");
            case "favourites": return t(ta, "Favourites", "பிடித்தவை");
            case "recents": return t(ta, "Recents", "சமீபத்தியவை");
            case "contacts": return t(ta, "Contacts", "தொடர்புகள்");
            case "keypadTab": return t(ta, "Keypad", "கீபேட்");
            case "search": return t(ta, "Search contacts", "தொடர்பைத் தேடு");
            case "waitingAnswer": return t(ta, "Answer and hold the current call", "எடு, தற்போதைய அழைப்பை நிறுத்து");
            case "jarvisAnswering": return t(ta, "Jarvis is answering this call", "Jarvis இந்த அழைப்பை எடுக்கிறது");
            case "emergency": return t(ta, "Emergency call", "அவசர அழைப்பு");
            case "waiting": return t(ta, "Waiting call", "காத்திருக்கும் அழைப்பு");
            case "onHold": return t(ta, "On hold: ", "காத்திருப்பில்: ");
            case "cancel": return t(ta, "Cancel", "ரத்து");
            case "noContacts": return t(ta, "No contacts to show. Allow Contacts for Jarvis.", "காட்ட தொடர்புகள் இல்லை. Jarvis-க்கு தொடர்புகள் அனுமதி கொடுங்கள்.");
            case "noRecents": return t(ta, "No recent calls.", "சமீபத்திய அழைப்புகள் இல்லை.");
            case "noFavourites": return t(ta, "No favourites yet. Star a contact in Contacts.", "பிடித்தவை இல்லை. தொடர்பை நட்சத்திரமிடுங்கள்.");
            case "missed": return t(ta, "Missed", "தவறியது");
            case "incoming": return t(ta, "Incoming", "வந்த அழைப்பு");
            case "outgoing": return t(ta, "Outgoing", "செய்த அழைப்பு");
            case "noFavTitle": return t(ta, "No favourites yet", "பிடித்தவை இன்னும் இல்லை");
            case "noFavHint": return t(ta, "Star your main contacts for quick access", "விரைவாக அழைக்க முக்கிய தொடர்புகளை நட்சத்திரமிடுங்கள்");
            case "browseContacts": return t(ta, "Browse contacts", "தொடர்புகளைப் பார்");
            case "pickSim": return t(ta, "Call with which SIM?", "எந்த சிம்மில் அழைக்க வேண்டும்?");
            default: return key;
        }
    }
}
