package com.example.voiceassistant.features.wishes;

import java.util.Collection;
import java.util.Locale;

/**
 * How the user is related to someone, from the nicknames they taught ("my wife is Priya", "Amma is
 * Lakshmi Kumar"), and what to call them in a wish: "Amma" for the mother saved as Amma, the first
 * name for a friend.
 */
public enum Relation {
    MOTHER(Tone.ELDER, "amma", "mom", "mother", "mum", "mummy"),
    FATHER(Tone.ELDER, "appa", "dad", "daddy", "father"),
    GRANDPARENT(Tone.ELDER, "paati", "patti", "thatha", "grandma", "grandpa", "grandmother", "grandfather"),
    ELDER(Tone.ELDER, "uncle", "aunty", "aunt", "chithi", "chithappa", "mama", "mami", "periyappa", "periyamma", "athai"),
    SPOUSE(Tone.SPOUSE, "wife", "wifey", "husband", "hubby", "girlfriend", "boyfriend"),
    ELDER_SIBLING(Tone.SIBLING, "anna", "akka", "elder brother", "elder sister"),
    SIBLING(Tone.SIBLING, "brother", "sister", "thambi", "thangai", "thangachi", "younger brother", "younger sister"),
    CHILD(Tone.CHILD, "son", "daughter", "kutty", "chellam"),
    BOSS(Tone.FORMAL, "boss", "manager", "teacher", "doctor", "sir", "madam"),
    FRIEND(Tone.FRIEND, "best friend", "friend", "buddy", "machan", "da", "nanba"),
    NONE(Tone.FRIEND);

    /** The register a wish is written in. */
    public enum Tone { ELDER, SPOUSE, SIBLING, CHILD, FRIEND, FORMAL }

    public final Tone tone;
    private final String[] words;

    Relation(Tone tone, String... words) {
        this.tone = tone;
        this.words = words;
    }

    /** Kin words people use as a name ("Amma, happy birthday!"); English role words aren't. */
    private static final String[] ADDRESS_WORDS = {"amma", "appa", "mom", "dad", "mummy", "daddy", "mum", "paati", "patti",
            "thatha", "grandma", "grandpa", "chithi", "chithappa", "mama", "mami", "periyappa", "periyamma", "athai",
            "anna", "akka", "thambi", "thangachi", "machan"};

    private static final String[][] TAMIL_ADDRESS = {{"amma", "அம்மா"}, {"appa", "அப்பா"}, {"mom", "அம்மா"}, {"mummy", "அம்மா"},
            {"mum", "அம்மா"}, {"dad", "அப்பா"}, {"daddy", "அப்பா"}, {"paati", "பாட்டி"}, {"patti", "பாட்டி"},
            {"grandma", "பாட்டி"}, {"thatha", "தாத்தா"}, {"grandpa", "தாத்தா"}, {"chithi", "சித்தி"}, {"chithappa", "சித்தப்பா"},
            {"mama", "மாமா"}, {"mami", "மாமி"}, {"periyappa", "பெரியப்பா"}, {"periyamma", "பெரியம்மா"}, {"athai", "அத்தை"},
            {"anna", "அண்ணா"}, {"akka", "அக்கா"}, {"thambi", "தம்பி"}, {"thangachi", "தங்கச்சி"}, {"machan", "மச்சான்"}};

    /** The relation one nickname shows ("amma" -> MOTHER, "my wife" -> SPOUSE), NONE when it's just a nickname. */
    public static Relation of(String alias) {
        String a = clean(alias);
        for (Relation r : values()) {
            for (String w : r.words) if (a.equals(w)) return r;
        }
        return NONE;
    }

    /** The closest relation among all the nicknames that point at one contact. */
    public static Relation best(Collection<String> aliases) {
        Relation best = NONE;
        if (aliases == null) return best;
        for (String alias : aliases) {
            Relation r = of(alias);
            if (r != NONE && (best == NONE || r.ordinal() < best.ordinal())) best = r;
        }
        return best;
    }

    /**
     * What to call the person: a kin nickname ("Amma", "Anna"), otherwise their first name.
     * Tamil keeps the kin word in Tamil script ("அம்மா").
     */
    public static String address(Collection<String> aliases, String firstName, boolean tamil) {
        if (aliases != null) {
            for (String word : ADDRESS_WORDS) {
                for (String alias : aliases) {
                    if (!clean(alias).equals(word)) continue;
                    if (tamil) {
                        for (String[] t : TAMIL_ADDRESS) if (t[0].equals(word)) return t[1];
                    }
                    return Character.toUpperCase(word.charAt(0)) + word.substring(1);
                }
            }
        }
        return firstName == null ? "" : firstName;
    }

    private static String clean(String alias) {
        return alias == null ? "" : alias.trim().toLowerCase(Locale.ROOT).replaceAll("^(?:my|en)\\s+", "").replaceAll("\\s+", " ");
    }
}
