package com.example.voiceassistant.features.knowledge;

/** US AQI categories, health advice and the spoken reply. Pure Java. */
public final class AirQuality {
    public enum Level { GOOD, MODERATE, SENSITIVE, UNHEALTHY, VERY_UNHEALTHY, HAZARDOUS }

    private AirQuality() {}

    /** EPA US AQI breakpoints. */
    public static Level level(int aqi) {
        if (aqi <= 50) return Level.GOOD;
        if (aqi <= 100) return Level.MODERATE;
        if (aqi <= 150) return Level.SENSITIVE;
        if (aqi <= 200) return Level.UNHEALTHY;
        if (aqi <= 300) return Level.VERY_UNHEALTHY;
        return Level.HAZARDOUS;
    }

    public static String category(Level l, boolean tamil) {
        switch (l) {
            case GOOD: return tamil ? "நல்ல நிலையில் உள்ளது" : "good";
            case MODERATE: return tamil ? "மிதமான நிலையில் உள்ளது" : "moderate";
            case SENSITIVE: return tamil ? "உணர்திறன் உள்ளவர்களுக்கு ஆரோக்கியமற்றது" : "unhealthy for sensitive groups";
            case UNHEALTHY: return tamil ? "ஆரோக்கியமற்றது" : "unhealthy";
            case VERY_UNHEALTHY: return tamil ? "மிகவும் ஆரோக்கியமற்றது" : "very unhealthy";
            default: return tamil ? "அபாயகரமானது" : "hazardous";
        }
    }

    public static String advice(Level l, boolean tamil) {
        switch (l) {
            case GOOD:
                return tamil ? "வெளியே நடக்கவோ உடற்பயிற்சி செய்யவோ நல்ல நேரம்."
                        : "It's a lovely time to be outdoors.";
            case MODERATE:
                return tamil ? "பெரும்பாலானோருக்குப் பிரச்சினை இல்லை; ஆஸ்துமா போன்ற பிரச்சினை உள்ளவர்கள் நீண்ட நேர வெளிப்புற உடற்பயிற்சியைக் குறைத்துக்கொள்ளலாம்."
                        : "It's fine for most people; if you have asthma or similar trouble, go easy on long outdoor exercise.";
            case SENSITIVE:
                return tamil ? "குழந்தைகள், முதியவர்கள், ஆஸ்துமா உள்ளவர்கள் நீண்ட நேர வெளிப்புறச் செயல்பாடுகளைக் குறைத்துக்கொள்வது நல்லது."
                        : "Children, elders and anyone with asthma should limit long or heavy outdoor activity.";
            case UNHEALTHY:
                return tamil ? "அனைவரும் வெளிப்புற உடற்பயிற்சியைக் குறைத்துக்கொள்ளுங்கள்; வெளியே சென்றால் முகக்கவசம் அணிவது நல்லது."
                        : "Everyone should cut down on outdoor exercise, and a mask helps if you head out.";
            case VERY_UNHEALTHY:
                return tamil ? "முடிந்தவரை வீட்டுக்குள்ளேயே இருங்கள், ஜன்னல்களை மூடி வையுங்கள்."
                        : "Please stay indoors as much as you can and keep the windows closed.";
            default:
                return tamil ? "வெளியே செல்வதைத் தவிர்க்கவும்; அவசியமென்றால் N95 முகக்கவசம் அணியுங்கள்."
                        : "Please avoid going outside; wear an N95 mask if you really must.";
        }
    }

    /**
     * The spoken answer.
     * @param place "Chennai", or null for the user's current location
     * @param yesNo the user asked "is the air clean?" so the reply opens with yes / not really
     * @param pm25 micrograms per cubic metre, or negative if unknown
     */
    public static String reply(int aqi, double pm25, String place, boolean yesNo, boolean tamil) {
        Level l = level(aqi);
        StringBuilder sb = new StringBuilder();
        if (yesNo) {
            if (tamil) sb.append(l == Level.GOOD ? "ஆம், காற்று சுத்தமாக உள்ளது. "
                    : l == Level.MODERATE ? "ஓரளவுக்கு சரி. " : "இல்லை, காற்று அவ்வளவு சுத்தமாக இல்லை. ");
            else sb.append(l == Level.GOOD ? "Yes, the air is clean. "
                    : l == Level.MODERATE ? "It's okay-ish. " : "Not really. ");
        }
        if (tamil) {
            sb.append(place == null ? "உங்கள் பகுதியில்" : place + " பகுதியில்")
                    .append(" காற்றுத் தரக் குறியீடு ").append(aqi).append(". இது ").append(category(l, true)).append('.');
            if (pm25 >= 0) sb.append(" PM 2.5 அளவு ").append(Math.round(pm25)).append(" மைக்ரோகிராம்.");
        } else {
            sb.append("The air quality index ").append(place == null ? "near you" : "in " + place)
                    .append(" is ").append(aqi).append(", which is ").append(category(l, false)).append('.');
            if (pm25 >= 0) sb.append(" PM 2.5 is ").append(Math.round(pm25)).append(" micrograms per cubic metre.");
        }
        sb.append(' ').append(advice(l, tamil));
        return sb.toString();
    }
}
