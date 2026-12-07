package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The people in the user's sentences: "my wife", "amma", "my boss", "with Ravi". Pure. */
final class People {
    private People() {}

    /** Relation as said -> {Tamil word, group}. Longest first, so "mother in law" wins over "mother". */
    private static final String[][] RELATIONS = {
            {"mother in law", "மாமியார்", "family"}, {"father in law", "மாமனார்", "family"}, {"best friend", "நெருங்கிய நண்பர்", "friend"},
            {"team lead", "டீம் லீட்", "work"}, {"grandmother", "பாட்டி", "family"}, {"grandfather", "தாத்தா", "family"},
            {"girlfriend", "காதலி", "partner"}, {"boyfriend", "காதலர்", "partner"}, {"colleagues", "சக ஊழியர்கள்", "work"},
            {"colleague", "சக ஊழியர்", "work"}, {"roommate", "அறைத் தோழர்", "friend"}, {"neighbour", "பக்கத்து வீட்டுக்காரர்", "friend"},
            {"neighbor", "பக்கத்து வீட்டுக்காரர்", "friend"}, {"landlord", "வீட்டு உரிமையாளர்", "other"}, {"daughter", "மகள்", "family"},
            {"children", "குழந்தைகள்", "family"}, {"husband", "கணவர்", "partner"}, {"manager", "மேலாளர்", "work"},
            {"teacher", "ஆசிரியர்", "work"}, {"professor", "பேராசிரியர்", "work"}, {"partner", "துணைவர்", "partner"},
            {"fiancee", "வருங்கால மனைவி", "partner"}, {"fiance", "வருங்காலத் துணை", "partner"}, {"parents", "பெற்றோர்", "family"},
            {"brother", "சகோதரர்", "family"}, {"sister", "சகோதரி", "family"}, {"friends", "நண்பர்கள்", "friend"}, {"friend", "நண்பர்", "friend"},
            {"mother", "அம்மா", "family"}, {"father", "அப்பா", "family"}, {"family", "குடும்பம்", "family"}, {"client", "கிளையன்ட்", "work"},
            {"thangai", "தங்கை", "family"}, {"thambi", "தம்பி", "family"}, {"thatha", "தாத்தா", "family"}, {"paati", "பாட்டி", "family"},
            {"uncle", "மாமா", "family"}, {"aunt", "அத்தை", "family"}, {"wife", "மனைவி", "partner"}, {"amma", "அம்மா", "family"},
            {"appa", "அப்பா", "family"}, {"anna", "அண்ணா", "family"}, {"akka", "அக்கா", "family"}, {"kids", "குழந்தைகள்", "family"},
            {"boss", "பாஸ்", "work"}, {"baby", "குழந்தை", "family"}, {"mom", "அம்மா", "family"}, {"mum", "அம்மா", "family"},
            {"dad", "அப்பா", "family"}, {"son", "மகன்", "family"}, {"kid", "குழந்தை", "family"}, {"dog", "நாய்", "pet"}, {"cat", "பூனை", "pet"},
            {"pet", "செல்லப்பிராணி", "pet"},
    };
    private static final String REL;

    static {
        StringBuilder sb = new StringBuilder();
        for (String[] r : RELATIONS) sb.append(sb.length() == 0 ? "" : "|").append(r[0].replace(" ", "[ -]"));
        REL = sb.toString();
    }

    /** "my wife", "our son", bare "amma" / "appa" (said without "my" in Tamil homes). */
    private static final Pattern MY = Pattern.compile("\\b(?:my|our) (?:own |dear |little |elder |younger |old |ex[ -]?)?(" + REL + ")(?:'s)?\\b");
    private static final Pattern BARE = Pattern.compile("\\b(amma|appa|anna|akka|thambi|thangai|thatha|paati)(?:'s)?\\b");
    /** "with ravi", "to priya": a first name after a preposition (not "with work", "with everything"). */
    private static final Pattern NAMED = Pattern.compile("\\b(?:with|to|from|at|by|miss|missing) ([a-z]{3,14})\\b");
    private static final Pattern NOT_NAME = Pattern.compile("^(?:work|office|everything|everyone|everybody|anyone|anybody|someone|somebody|"
            + "nobody|people|life|myself|me|you|him|her|them|this|that|these|those|the|all|what|how|home|school|college|money|"
            + "today|tomorrow|tonight|now|some|any|his|its|our|your|their|one|two|being|not|having|getting|talk|sleep|"
            + "sleeping|bed|time|times|studies|study|exams?|results?|marks|job|jobs|health|pain|fever|traffic|it|"
            + "things|stuff|nothing|something|anything|jarvis|god|myself|yourself|pressure|stress|tension|deadlines?)$");

    /** A person found in a sentence. */
    static final class Person {
        /** As said, lower case: "wife", "boss", "ravi". */
        final String word;
        /** "family", "partner", "friend", "work", "pet", or "name" for a first name. */
        final String group;
        /** For a first name: said as "Ravi's ..." (a person who owns the thing), not "to Ooty". */
        boolean possessive;

        Person(String word, String group) {
            this.word = word;
            this.group = group;
        }

        /** "your wife", "Amma", "Ravi". */
        String en() {
            if (group.equals("name")) return cap(word);
            if (BARE.matcher(word).matches()) return cap(word);
            return "your " + word;
        }

        /** "உங்கள் மனைவி", "அம்மா", "Ravi". */
        String ta() {
            if (group.equals("name")) return cap(word);
            String t = tamil(word);
            return BARE.matcher(word).matches() || t.equals("அம்மா") || t.equals("அப்பா") ? t : "உங்கள் " + t;
        }

        String in(boolean tamil) {
            return tamil ? ta() : en();
        }

        /** How to ask the phone to call them: "amma", "my wife" -> "wife" (contact nicknames resolve these). */
        String callName() {
            return word;
        }
    }

    /** The first person mentioned, or null. */
    static Person find(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT);
        Matcher m = MY.matcher(t);
        if (m.find()) return relation(m.group(1).replace('-', ' '));
        m = BARE.matcher(t);
        if (m.find()) return relation(m.group(1));
        m = NAMED.matcher(t);
        while (m.find()) {
            if (!NOT_NAME.matcher(m.group(1)).matches() && !m.group(1).matches(REL)) {
                Person p = new Person(m.group(1), "name");
                p.possessive = t.contains(m.group(1) + "'s");
                return p;
            }
        }
        return null;
    }

    private static Person relation(String word) {
        for (String[] r : RELATIONS) if (r[0].equals(word)) return new Person(word, r[2]);
        return new Person(word, "other");
    }

    static String tamil(String relation) {
        for (String[] r : RELATIONS) if (r[0].equals(relation)) return r[1];
        return relation;
    }

    /** "he", "she" or "they" for the follow-up question ("How is she doing?"). */
    static String pronoun(String relation) {
        String r = relation == null ? "" : relation;
        if (r.matches("mother|mom|mum|amma|wife|daughter|sister|akka|thangai|grandmother|paati|aunt|girlfriend|mother in law|fiancee")) return "she";
        if (r.matches("father|dad|appa|husband|son|brother|anna|thambi|grandfather|thatha|uncle|boyfriend|father in law")) return "he";
        return "they";
    }

    static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The relation alternation, for other patterns in this package. */
    static String relationRegex() {
        return REL;
    }
}
