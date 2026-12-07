package com.example.voiceassistant.features.health;

import java.time.ZoneId;
import java.util.Map;

/** What the sleep / screen-time coach says (pure Java, English and Tamil). */
final class SleepText {
    private SleepText() {}

    private static final String[] DAYS_EN = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    /** "I can't see your sleep itself, only your phone." for "how did I sleep". */
    static String honest(boolean tamil) {
        return tamil ? "தூக்கத்தை என்னால் அளக்க முடியாது, போன் பயன்பாட்டை மட்டுமே பார்க்கிறேன். "
                : "I can't measure your sleep itself, only your phone use. ";
    }

    /**
     * "You were on your phone till 1:40 AM, mostly Instagram, about 2 hours after your 11:30 PM bedtime."
     * or "You were off your phone by your 11:30 PM bedtime last night. Nicely done!"
     */
    static String lastNight(SleepMath.Night n, Map<String, String> labels, int bedHour, int bedMinute, ZoneId zone, boolean tamil) {
        String bed = HealthText.clock(bedHour, bedMinute, tamil);
        if (!n.late()) {
            return tamil ? "நேற்று இரவு " + bed + " தூக்க நேரத்துக்குப் பிறகு போனை அதிகம் பயன்படுத்தவில்லை. அருமை!"
                    : "You were off your phone by your " + bed + " bedtime last night. Nicely done!";
        }
        int[] last = SleepMath.clock(n.lastUse, zone);
        String till = HealthText.clock(last[0], last[1], tamil);
        String app = label(n.topApp, labels);
        String late = ScreenTimeMath.duration(n.lastUse - n.bedAt, tamil);
        if (tamil) {
            return "நேற்று இரவு " + till + " வரை போனில் இருந்தீர்கள்" + (app == null ? "" : ", பெரும்பாலும் " + app)
                    + ". உங்கள் " + bed + " தூக்க நேரத்தை விட " + late + " தாமதம்.";
        }
        return "You were on your phone till " + till + (app == null ? "" : ", mostly " + app) + ", about " + late
                + " past your " + bed + " bedtime.";
    }

    /** " Want a wind-down reminder at 11 PM?" */
    static String windOffer(int hour, int minute, boolean tamil) {
        return tamil ? " தினமும் " + HealthText.clock(hour, minute, true) + "க்கு ஓய்வெடுக்க நினைவூட்டவா?"
                : " Want a wind-down reminder at " + HealthText.clock(hour, minute, false) + "?";
    }

    /** The last seven nights: how many were late, usually till when, the latest, the app. */
    static String week(SleepMath.Week w, Map<String, String> labels, int bedHour, int bedMinute, ZoneId zone, boolean tamil) {
        String bed = HealthText.clock(bedHour, bedMinute, tamil);
        if (w.lateNights == 0) {
            return tamil ? "கடந்த " + w.nights + " இரவுகளிலும் " + bed + " தூக்க நேரத்துக்குள் போனை வைத்துவிட்டீர்கள். அருமை!"
                    : "Over the last " + w.nights + " nights you were off your phone by your " + bed + " bedtime every night. Brilliant!";
        }
        int[] usual = SleepMath.plusMinutes(bedHour, bedMinute, w.avgMinutesLate);
        String usualAt = HealthText.clock(usual[0], usual[1], tamil);
        int[] latestAt = SleepMath.clock(w.latest.lastUse, zone);
        String latest = HealthText.clock(latestAt[0], latestAt[1], tamil);
        int dow = w.latest.evening.getDayOfWeek().getValue() - 1;
        String app = label(w.topApp, labels);
        if (tamil) {
            return "கடந்த " + w.nights + " இரவுகளில் " + w.lateNights + " இரவுகள் " + bed + " தூக்க நேரத்தைத் தாண்டி போனில் இருந்தீர்கள், "
                    + "பொதுவாக " + usualAt + " வரை. அதிக தாமதம் " + DAYS_TA[dow] + " இரவு, " + latest + " வரை."
                    + (app == null ? "" : " பெரும்பாலும் " + app + ".");
        }
        String nights = w.lateNights == 1 ? "1 night" : w.lateNights + " nights";
        return "Over the last " + w.nights + " nights you were on your phone past your " + bed + " bedtime on " + nights
                + (w.lateNights > 1 ? ", usually till about " + usualAt + ". The latest was " + DAYS_EN[dow] + ", till " + latest + "."
                : ", " + DAYS_EN[dow] + ", till " + latest + ".")
                + (app == null ? "" : " Mostly " + app + ".");
    }

    /** "To see late-night phone use, turn on Usage access for Jarvis..." */
    static String needAccess(boolean tamil) {
        return tamil ? "இரவு போன் பயன்பாட்டைப் பார்க்க, Settings > Apps > Special access > Usage access-ல் Jarvis-ஐ இயக்குங்கள்."
                : "To see your late-night phone use, please turn on Usage access for Jarvis in Settings, Apps, Special access, Usage access.";
    }

    static String label(String pkg, Map<String, String> labels) {
        if (pkg == null) return null;
        String l = labels == null ? null : labels.get(pkg);
        if (l == null || l.contains(".") && !l.contains(" ")) return null; // unnamed system package
        return l;
    }
}
