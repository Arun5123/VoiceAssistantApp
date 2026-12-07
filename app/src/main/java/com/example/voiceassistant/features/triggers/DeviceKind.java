package com.example.voiceassistant.features.triggers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a Bluetooth device is ("MH Car Kit" is a car, "Galaxy Buds2 Pro" are earbuds) and which paired
 * device a spoken name means ("my earbuds", "the car Bluetooth", "JBL Flip"). Pure Java.
 */
enum DeviceKind {
    CAR, EARBUDS, WATCH, SPEAKER, OTHER;

    // BluetoothClass.Device values (kept as numbers so this stays pure Java).
    static final int CLASS_CAR_AUDIO = 0x0420;
    static final int CLASS_HANDSFREE = 0x0408;
    static final int CLASS_HEADSET = 0x0404;
    static final int CLASS_HEADPHONES = 0x0418;
    static final int CLASS_LOUDSPEAKER = 0x0414;
    static final int CLASS_PORTABLE_AUDIO = 0x041C;
    static final int CLASS_WRIST_WATCH = 0x0704;

    private static final Pattern CAR_NAME = Pattern.compile("\\b(?:car|carkit|car kit|car audio|car stereo|car multimedia|hands ?free"
            + "|vehicle|hyundai|maruti|suzuki|toyota|honda|tata|mahindra|kia|ford|skoda|volkswagen|vw|renault|nissan|jeep|bmw"
            + "|audi|mercedes|benz|creta|i20|swift|baleno|dzire|brezza|ertiga|nexon|punch|harrier|xuv|xuv700|scorpio|thar|seltos"
            + "|sonet|innova|amaze|polo|kwid|uconnect|mylink|bluelink|smartplay|carplay|android auto|mg astor|hector|carens|venue)\\b");
    private static final Pattern BUDS_NAME = Pattern.compile("\\b(?:buds\\d*|buds\\d* pro|earbuds|airpods|pods|earphones?|headphones?|headset"
            + "|neckband|rockerz|airdopes|tws|wf ?\\d+\\w*|wh ?\\d+\\w*|ear|ears|tune\\s?\\d+\\w*)\\b");
    private static final Pattern WATCH_NAME = Pattern.compile("\\b(?:watch\\d*|band\\s?\\d*|fit\\s?\\d*|gear\\s?s?\\d*|fitbit|amazfit)\\b");
    private static final Pattern SPEAKER_NAME = Pattern.compile("\\b(?:speaker|soundbar|sound bar|flip\\s?\\d*|charge\\s?\\d*|boom\\w*|echo|stone\\w*|party\\w*)\\b");

    /** @param deviceClass BluetoothClass.getDeviceClass(), or -1 when unknown */
    static DeviceKind classify(String name, int deviceClass) {
        if (deviceClass == CLASS_CAR_AUDIO || deviceClass == CLASS_HANDSFREE) return CAR;
        String n = normalise(name);
        if (CAR_NAME.matcher(n).find()) return CAR;
        if (deviceClass == CLASS_WRIST_WATCH || WATCH_NAME.matcher(n).find()) return WATCH;
        if (deviceClass == CLASS_HEADSET || deviceClass == CLASS_HEADPHONES || BUDS_NAME.matcher(n).find()) return EARBUDS;
        if (deviceClass == CLASS_LOUDSPEAKER || deviceClass == CLASS_PORTABLE_AUDIO || SPEAKER_NAME.matcher(n).find()) return SPEAKER;
        return OTHER;
    }

    /** "the car bluetooth" → CAR, "my earbuds" → EARBUDS; null when the words name a particular device instead. */
    static DeviceKind spoken(String words) {
        String w = cleanSpoken(words);
        if (w.matches("(?:car|car stereo|car audio|car system|car kit|car speaker|vehicle|my car)")) return CAR;
        if (w.matches("(?:earbuds|ear buds|buds|earphones|earphone|headphones|headphone|headset|airpods|air pods|neckband|ear pods)")) return EARBUDS;
        if (w.matches("(?:watch|smartwatch|smart watch|band|fitness band)")) return WATCH;
        if (w.matches("(?:speaker|speakers|bluetooth speaker|soundbar|sound bar)")) return SPEAKER;
        return null;
    }

    /** Drops "the", "my", "bluetooth", "'s": "my car's Bluetooth" → "car". */
    static String cleanSpoken(String words) {
        String w = normalise(words);
        String before;
        do {
            before = w;
            w = w.replaceFirst("^(?:the|my|our|a|to|with|from)\\s+", "")
                    .replaceFirst("(?:'s|s')?\\s+(?:bluetooth|blue tooth|device|connection)$", "")
                    .replaceFirst("^(?:bluetooth|blue tooth)\\s+(?:of\\s+)?(?:the\\s+|my\\s+)?", "")
                    .trim();
        } while (!w.equals(before));
        return w.replaceFirst("'s$", "");
    }

    /** The paired devices a spoken name means: by kind for "earbuds", by words for "galaxy buds". */
    static List<String> resolve(String spoken, List<String> pairedNames, List<Integer> classes) {
        List<String> out = new ArrayList<>();
        if (pairedNames == null) return out;
        DeviceKind kind = spoken(spoken);
        String w = cleanSpoken(spoken);
        for (int i = 0; i < pairedNames.size(); i++) {
            String name = pairedNames.get(i);
            int cls = classes != null && i < classes.size() ? classes.get(i) : -1;
            if (kind != null ? classify(name, cls) == kind : nameMatches(w, name)) out.add(name);
        }
        return out;
    }

    /** "jbl flip" matches "JBL Flip 5"; every spoken word must be in the name (digits may be left out). */
    static boolean nameMatches(String spokenWords, String deviceName) {
        String n = " " + normalise(deviceName).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ") + " ";
        String s = normalise(spokenWords).replaceAll("[^a-z0-9 ]", " ").trim();
        if (s.isEmpty()) return false;
        if (n.replace(" ", "").contains(s.replace(" ", ""))) return true;
        for (String word : s.split("\\s+")) {
            if (!n.contains(" " + word)) return false;
        }
        return true;
    }

    /** How Jarvis says the kind: "the car", "your earbuds". */
    String label(boolean tamil) {
        switch (this) {
            case CAR: return tamil ? "காரின் ப்ளூடூத்" : "the car";
            case EARBUDS: return tamil ? "இயர்பட்ஸ்" : "your earbuds";
            case WATCH: return tamil ? "வாட்ச்" : "your watch";
            case SPEAKER: return tamil ? "ஸ்பீக்கர்" : "the speaker";
            default: return tamil ? "சாதனம்" : "the device";
        }
    }

    static String normalise(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}&&[^']]", " ").replaceAll("\\s+", " ").trim();
    }
}
