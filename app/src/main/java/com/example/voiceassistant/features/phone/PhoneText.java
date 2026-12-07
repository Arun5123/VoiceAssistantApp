package com.example.voiceassistant.features.phone;

import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;

/** Spoken wording for the phone tasks (pure Java, unit-tested). Warm, short, Tamil and English. */
final class PhoneText {
    private PhoneText() {}

    /** Display name of a toggle, as said in a sentence. */
    static String toggleName(Conversation c, PhoneCommand.Toggle t) {
        switch (t) {
            case HOTSPOT: return c.t("ஹாட்ஸ்பாட்", "the hotspot");
            case NFC: return c.t("NFC", "NFC");
            case AIRPLANE: return c.t("விமானப் பயன்முறை (Airplane mode)", "airplane mode");
            case BATTERY_SAVER: return c.t("பேட்டரி சேமிப்பு (Battery saver)", "battery saver");
            case DARK_MODE: return c.t("டார்க் மோட்", "dark mode");
            case LOCATION: return c.t("லொகேஷன்", "location");
            case CAST: return c.t("ஸ்கிரீன் காஸ்ட் (Smart View)", "screen casting");
            case VPN: return c.t("VPN", "the VPN");
            default: return t.name().toLowerCase(Locale.ROOT);
        }
    }

    /** The name with a capital first letter, for the start of a sentence. */
    static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "Location is already on." */
    static String already(Conversation c, PhoneCommand.Toggle t, boolean on) {
        String name = toggleName(c, t);
        return on ? c.t(name + " ஏற்கனவே இயக்கத்தில் உள்ளது.", cap(name) + " is already on.")
                : c.t(name + " ஏற்கனவே அணைந்துதான் உள்ளது.", cap(name) + " is already off.");
    }

    /** Status answer: "Yes, airplane mode is on." / "No, location is off." / unknown. */
    static String status(Conversation c, PhoneCommand.Toggle t, Boolean on) {
        String name = toggleName(c, t);
        if (on == null) {
            return c.t(name + " நிலையை Android எனக்குக் காட்டுவதில்லை. \"" + name + " settings திற\" என்று சொன்னால் திறக்கிறேன்.",
                    "Android doesn't show me whether " + name + " is on. Say \"open " + plain(name) + " settings\" and I'll open it for you.");
        }
        return on ? c.t("ஆம், " + name + " இயக்கத்தில் உள்ளது.", "Yes, " + name + " is on.")
                : c.t("இல்லை, " + name + " அணைந்துள்ளது.", "No, " + name + " is off.");
    }

    private static String plain(String name) {
        return name.startsWith("the ") ? name.substring(4) : name;
    }

    /** Said while the switch screen opens: Android won't let apps flip these. */
    static String opened(Conversation c, PhoneCommand.Toggle t, Boolean on) {
        String name = toggleName(c, t);
        if (on == null) return c.t(name + " அமைப்பைத் திறந்துள்ளேன்.", "Here are the " + plain(name) + " settings.");
        String tamilVerb = on ? "இயக்க" : "அணைக்க";
        String verb = on ? "turn it on" : "turn it off";
        if (t == PhoneCommand.Toggle.CAST) {
            return c.t("ஸ்கிரீன் காஸ்ட் திரையைத் திறந்துள்ளேன். உங்கள் டிவியைத் தேர்ந்தெடுங்கள்.",
                    "I've opened screen casting. Pick your TV from the list.");
        }
        return c.t(name + " " + tamilVerb + ", திறந்துள்ள திரையில் சுவிட்சைத் தொடுங்கள். அதை ஆப்கள் தானாக மாற்ற Android அனுமதிப்பதில்லை.",
                "I've opened the " + plain(name) + " switch. Just tap it to " + verb + "; Android doesn't let apps flip that one themselves.");
    }

    /** Settings page names. */
    static String pageName(Conversation c, PhoneCommand.Page p) {
        switch (p) {
            case DISPLAY: return c.t("டிஸ்ப்ளே", "display");
            case SOUND: return c.t("ஒலி", "sound");
            case BATTERY: return c.t("பேட்டரி", "battery");
            case STORAGE: return c.t("சேமிப்பகம்", "storage");
            case APPS: return c.t("ஆப்ஸ்", "apps");
            case SECURITY: return c.t("பாதுகாப்பு", "security");
            case PRIVACY: return c.t("தனியுரிமை", "privacy");
            case ACCESSIBILITY: return c.t("அணுகல்தன்மை", "accessibility");
            case DEVELOPER: return c.t("டெவலப்பர்", "developer");
            case DATE_TIME: return c.t("தேதி மற்றும் நேரம்", "date and time");
            case LANGUAGE: return c.t("மொழி", "language");
            case KEYBOARD: return c.t("கீபோர்டு", "keyboard");
            case ACCOUNTS: return c.t("கணக்குகள்", "accounts");
            case ABOUT: return c.t("போன் விவரம்", "about phone");
            case DATA_USAGE: return c.t("டேட்டா பயன்பாடு", "data usage");
            case NETWORK: return c.t("மொபைல் நெட்வொர்க்", "mobile network");
            case DEFAULT_APPS: return c.t("இயல்புநிலை ஆப்ஸ்", "default apps");
            case WALLPAPER: return c.t("வால்பேப்பர்", "wallpaper");
            default: return p.name().toLowerCase(Locale.ROOT);
        }
    }

    static String pageOpened(Conversation c, PhoneCommand.Page p) {
        if (p == PhoneCommand.Page.WALLPAPER) {
            return c.t("வால்பேப்பர் தேர்வைத் திறந்துள்ளேன். பிடித்ததைத் தேர்ந்தெடுங்கள்.", "Here's the wallpaper picker. Choose one you like.");
        }
        if (p == PhoneCommand.Page.DEVELOPER) {
            return c.t("டெவலப்பர் அமைப்புகளைத் திறக்கிறேன். அவை தெரியவில்லை என்றால், About phone-இல் Build number-ஐ ஏழு முறை தொடுங்கள்.",
                    "Opening developer options. If they aren't there yet, tap Build number seven times under About phone, Software information.");
        }
        return c.t(pageName(c, p) + " அமைப்புகள் இதோ.", "Here are your " + pageName(c, p) + " settings.");
    }

    // ------------------------------------------------------------------ timeout

    /** 30 -> "30 seconds", 60 -> "1 minute", 600 -> "10 minutes", 90 -> "1 minute 30 seconds". */
    static String duration(Conversation c, int seconds) {
        if (seconds < 60) return c.t(seconds + " விநாடிகள்", seconds + (seconds == 1 ? " second" : " seconds"));
        int min = seconds / 60;
        int sec = seconds % 60;
        if (min >= 60 && min % 60 == 0 && sec == 0) {
            int h = min / 60;
            return c.t(h + " மணி நேரம்", h + (h == 1 ? " hour" : " hours"));
        }
        String m = c.t(min + " நிமிடம்", min + (min == 1 ? " minute" : " minutes"));
        return sec == 0 ? m : m + c.t(" " + sec + " விநாடிகள்", " " + sec + " seconds");
    }

    /** Android accepts any value, but Samsung's menu has these; keep within 15 s .. 30 min. */
    static int clampTimeout(int seconds) {
        return Math.max(15, Math.min(30 * 60, seconds));
    }

    // ------------------------------------------------------------------ volume

    static String streamName(Conversation c, PhoneCommand.Stream s) {
        switch (s) {
            case RING: return c.t("ரிங்டோன்", "ringtone");
            case ALARM: return c.t("அலாரம்", "alarm");
            case CALL: return c.t("அழைப்பு", "call");
            case NOTIFICATION: return c.t("அறிவிப்பு", "notification");
            default: return c.t("மீடியா", "media");
        }
    }

    /** The target step for a percent (rounded) or a step count, within [min, max]. */
    static int targetStep(boolean percent, int value, int min, int max) {
        int step = percent ? Math.round(max * value / 100f) : value;
        return Math.max(min, Math.min(max, step));
    }

    /** Step as a percent of max, rounded. */
    static int percentOf(int step, int max) {
        return max <= 0 ? 0 : Math.round(step * 100f / max);
    }

    static String volumeLevel(Conversation c, int step, int max) {
        if (step >= max) return c.t("அதிகபட்சம்", "maximum");
        if (step <= 0) return c.t("பூஜ்ஜியம்", "zero");
        return c.t(percentOf(step, max) + " சதவீதம்", percentOf(step, max) + " percent");
    }

    // ------------------------------------------------------------------ data usage

    /** 1536 MB -> "1.5 GB", 230 MB -> "230 MB", 0.4 MB -> "less than 1 MB". */
    static String bytes(Conversation c, long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        if (mb < 1) return c.t("1 MB-க்கும் குறைவு", "less than 1 MB");
        if (mb < 1000) return Math.round(mb) + " MB";
        double gb = mb / 1024.0;
        String s = gb >= 10 ? String.valueOf(Math.round(gb)) : String.format(Locale.ROOT, "%.1f", gb);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + " GB";
    }

    static String periodName(Conversation c, PhoneCommand.Period p) {
        switch (p) {
            case TODAY: return c.t("இன்று", "today");
            case YESTERDAY: return c.t("நேற்று", "yesterday");
            case WEEK: return c.t("கடந்த 7 நாட்களில்", "in the last 7 days");
            default: return c.t("இந்த மாதம்", "this month");
        }
    }

    // ------------------------------------------------------------------ apps

    /** "Uber or Ola?", "Uber, Ola or Rapido?" */
    static String orList(Conversation c, List<String> names) {
        if (names.isEmpty()) return "";
        if (names.size() == 1) return names.get(0);
        String head = String.join(", ", names.subList(0, names.size() - 1));
        return head + c.t(" அல்லது ", " or ") + names.get(names.size() - 1);
    }

    /** Clipboard text to read aloud: trimmed, long text cut at a word. */
    static String clipForSpeech(String text, int max) {
        if (text == null) return "";
        String t = text.replaceAll("\\s+", " ").trim();
        if (t.length() <= max) return t;
        int cut = t.lastIndexOf(' ', max);
        return t.substring(0, cut > max / 2 ? cut : max) + "…";
    }
}
