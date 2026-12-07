package com.example.voiceassistant.features.wishes;

import java.util.Locale;
import java.util.regex.Pattern;

/** What a wish or a voice note is for. Shared by the wishes and the voice-note features. */
public enum Occasion {
    BIRTHDAY("birthday", "பிறந்தநாள்", "\\b(?:birthday|birth day|bday|b'day)\\b|பிறந்த ?நாள்"),
    ANNIVERSARY("anniversary", "திருமண நாள்", "\\b(?:anniversary|wedding day)\\b|திருமண நாள்"),
    GOOD_MORNING("good morning", "காலை வணக்கம்", "\\bgood ?morning\\b|காலை வணக்கம்"),
    GOOD_NIGHT("good night", "இரவு வணக்கம்", "\\bgood ?night\\b|இனிய இரவு|இரவு வணக்கம்"),
    CONGRATS("congratulations", "வாழ்த்து", "\\b(?:congratulations?|congrats|congratulate)\\b|வாழ்த்துகள்"),
    GET_WELL("get well", "உடல்நலம்", "\\b(?:get well(?: soon)?|feel better|speedy recovery)\\b"),
    THANKS("thank you", "நன்றி", "\\b(?:thank you|thanks|thanking|thankyou)\\b|நன்றி"),
    MISS_YOU("miss you", "மிஸ் யூ", "\\b(?:miss(?:ing)? you)\\b"),
    LOVE("love you", "லவ் யூ", "\\b(?:i love you|love you)\\b");

    public final String english;
    public final String tamil;
    private final Pattern words;

    Occasion(String english, String tamil, String regex) {
        this.english = english;
        this.tamil = tamil;
        this.words = Pattern.compile(regex);
    }

    public String label(boolean inTamil) {
        return inTamil ? tamil : english;
    }

    /** The occasion named in a command ("a good-night voice message"), or null. */
    public static Occasion in(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).replace('-', ' ');
        for (Occasion o : values()) {
            if (o.words.matcher(c).find()) return o;
        }
        return null;
    }
}
