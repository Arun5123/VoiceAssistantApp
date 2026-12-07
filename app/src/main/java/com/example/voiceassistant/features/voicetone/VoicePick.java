package com.example.voiceassistant.features.voicetone;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ranks installed voices: offline only (nothing leaves the phone), right language, wanted gender. Pure JVM. */
public final class VoicePick {
    private VoicePick() {}

    public enum Gender { MALE, FEMALE, UNKNOWN }

    /** What we need to know about one engine voice. */
    public static final class Info {
        public final String name;
        public final String language;
        public final String country;
        public final int quality;
        public final boolean network;
        public final boolean notInstalled;
        public final String features; // space-joined, lower-case

        public Info(String name, String language, String country, int quality, boolean network, boolean notInstalled,
                    String features) {
            this.name = name == null ? "" : name;
            this.language = language == null ? "" : language;
            this.country = country == null ? "" : country;
            this.quality = quality;
            this.network = network;
            this.notInstalled = notInstalled;
            this.features = features == null ? "" : features.toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Gender from the voice's own labels. Many engines do not say; Google's codes (en-in-x-ena) are a best guess,
     * so UNKNOWN is a normal answer.
     */
    public static Gender genderOf(Info v) {
        String n = v.name.toLowerCase(Locale.ROOT);
        String f = v.features;
        if (n.contains("female") || f.contains("female")) return Gender.FEMALE;
        if (n.matches(".*\\bmale\\b.*") || n.contains("_male") || n.contains("-male") || f.matches(".*\\bmale\\b.*")) {
            return Gender.MALE;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("-x-([a-z]{3})(?:-|$)").matcher(n);
        if (m.find()) {
            String code = m.group(1);
            // Google TTS: the third letter of the code is the voice id; these pairs are the commonly reported genders.
            switch (v.language) {
                case "en":
                    if (code.equals("ena") || code.equals("enc") || code.equals("sfg") || code.equals("iob")) return Gender.FEMALE;
                    if (code.equals("end") || code.equals("enb") || code.equals("iom") || code.equals("tpd")) return Gender.MALE;
                    break;
                case "ta":
                    if (code.equals("taa") || code.equals("tac")) return Gender.FEMALE;
                    if (code.equals("tab") || code.equals("tad")) return Gender.MALE;
                    break;
                default:
                    break;
            }
        }
        return Gender.UNKNOWN;
    }

    /** Installed, offline voices for a language, best first. */
    public static List<Info> offlineFor(List<Info> all, String language, String country) {
        List<Info> out = new ArrayList<>();
        if (all == null) return out;
        for (Info v : all) {
            if (v.network || v.notInstalled || !v.language.equals(language)) continue;
            out.add(v);
        }
        out.sort((a, b) -> {
            int d = score(b, country) - score(a, country);
            return d != 0 ? d : a.name.compareTo(b.name);
        });
        return out;
    }

    static int score(Info v, String country) {
        int s = v.quality;
        if (!country.isEmpty() && country.equals(v.country)) s += 200;
        return s;
    }

    /** The best offline voice of the wanted gender, or null when none is labelled that way. */
    public static Info best(List<Info> all, String language, String country, Gender want) {
        for (Info v : offlineFor(all, language, country)) if (genderOf(v) == want) return v;
        return null;
    }

    /** Pitch shift to fake a gender when no voice is labelled for it (male lower, female higher). */
    public static float genderShift(Gender g) {
        return g == Gender.MALE ? 0.85f : g == Gender.FEMALE ? 1.12f : 1.0f;
    }
}
