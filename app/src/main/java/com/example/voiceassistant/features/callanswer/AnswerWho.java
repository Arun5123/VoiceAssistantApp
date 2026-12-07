package com.example.voiceassistant.features.callanswer;

/** Whose calls Jarvis may answer. */
public enum AnswerWho {
    UNKNOWN_ONLY("unknown", "numbers that are not in your contacts", "உங்கள் தொடர்புகளில் இல்லாத எண்கள்"),
    EXCEPT_FAVOURITES("nonfav", "everyone except your favourite contacts", "பிடித்த தொடர்புகளைத் தவிர மற்ற அனைவரும்"),
    EVERYONE("everyone", "everyone", "அனைவரும்");

    final String key;
    final String english;
    final String tamil;

    AnswerWho(String key, String english, String tamil) {
        this.key = key;
        this.english = english;
        this.tamil = tamil;
    }

    /** The "when ..." clause for the confirmation: who must call. Reads naturally in both languages. */
    String trigger(boolean ta) {
        switch (this) {
            case EXCEPT_FAVOURITES:
                return ta ? "பிடித்த தொடர்புகளைத் தவிர யாராவது அழைத்து" : "anyone except your favourites calls";
            case EVERYONE:
                return ta ? "யாராவது அழைத்து" : "anyone calls";
            default:
                return ta ? "உங்கள் தொடர்புகளில் இல்லாத ஒருவர் அழைத்து" : "someone who isn't in your contacts calls";
        }
    }

    public String label(boolean ta) {
        return ta ? tamil : english;
    }

    /** The saved key back to a value; an unknown or empty key means the safest one. */
    static AnswerWho fromKey(String key) {
        for (AnswerWho w : values()) if (w.key.equals(key)) return w;
        return UNKNOWN_ONLY;
    }
}
