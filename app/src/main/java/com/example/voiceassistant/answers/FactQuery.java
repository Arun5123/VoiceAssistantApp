package com.example.voiceassistant.answers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises factual questions that Wikidata can answer exactly, such as
 * "who is the prime minister of India", "capital of Australia", "how old is Sundar Pichai",
 * "தமிழ்நாட்டின் முதல்வர் யார்", and splits them into an entity and a Wikidata property.
 */
public final class FactQuery {
    public enum Kind { ENTITY, QUANTITY, DATE, AGE }

    public final String entity;
    public final String[] properties; // tried in order
    public final Kind kind;
    public final String relationEn;
    public final String relationTa;
    /** The relation words as spoken ("age", "chief minister", "author"), lower case. */
    public final String spoken;

    private FactQuery(String entity, Relation r, String spoken) {
        this.entity = entity;
        this.spoken = spoken;
        this.properties = r.properties;
        this.kind = r.kind;
        // Answer with the user's own words: "chief minister", "முதல்வர்", not "head of government".
        boolean tamilWord = spoken.matches(".*[\\u0B80-\\u0BFF].*");
        boolean phrase = spoken.split(" ").length <= 3 && r.kind == Kind.ENTITY
                && !r.properties[0].matches("P112|P61|P50|P57");
        this.relationEn = phrase && !tamilWord ? spoken : r.en;
        this.relationTa = phrase && tamilWord ? spoken : tamilFor(spoken, r.ta);
    }

    /** Tamil word for an English role, so Tamil replies say "முதல்வர்", not a generic "தலைவர்". */
    private static String tamilFor(String english, String fallback) {
        switch (english.toLowerCase(Locale.ROOT)) {
            case "chief minister": return "முதல்வர்";
            case "prime minister": return "பிரதமர்";
            case "president": return "குடியரசுத் தலைவர்";
            case "mayor": return "மேயர்";
            case "king": return "அரசர்";
            case "queen": return "அரசி";
            default: return fallback;
        }
    }

    private static final class Relation {
        final Pattern pattern;
        final String[] properties;
        final Kind kind;
        final String en;
        final String ta;

        Relation(String regex, Kind kind, String en, String ta, String... properties) {
            this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            this.properties = properties;
            this.kind = kind;
            this.en = en;
            this.ta = ta;
        }
    }

    // Order matters: more specific phrases first.
    private static final List<Relation> RELATIONS = new ArrayList<>();

    static {
        RELATIONS.add(new Relation("\\b(prime minister|chief minister|premier|head of government|mayor)\\b|பிரதமர்|முதலமைச்சர்|முதல்வர்|மேயர்",
                Kind.ENTITY, "head of government", "தலைவர்", "P6"));
        RELATIONS.add(new Relation("\\b(president|head of state|king|queen|monarch)\\b|குடியரசுத் தலைவர்|குடியரசு தலைவர்|ஜனாதிபதி|அரசர்",
                Kind.ENTITY, "head of state", "தலைவர்", "P35"));
        RELATIONS.add(new Relation("\\b(ceo|chief executive( officer)?)\\b|தலைமை நிர்வாக அதிகாரி|சிஇஓ",
                Kind.ENTITY, "CEO", "தலைமை நிர்வாக அதிகாரி", "P169"));
        RELATIONS.add(new Relation("\\bcapital\\b|தலைநகரம்|தலைநகர்", Kind.ENTITY, "capital", "தலைநகரம்", "P36"));
        RELATIONS.add(new Relation("\\bpopulation\\b|மக்கள் ?தொகை", Kind.QUANTITY, "population", "மக்கள் தொகை", "P1082"));
        RELATIONS.add(new Relation("\\bcurrency\\b|நாணயம்", Kind.ENTITY, "currency", "நாணயம்", "P38"));
        RELATIONS.add(new Relation("\\b(official language|language)\\b|அலுவல் மொழி|மொழி", Kind.ENTITY, "official language", "அலுவல் மொழி", "P37"));
        RELATIONS.add(new Relation("\\b(founded|founder|started|established)\\b|நிறுவனர்|தோற்றுவித்தவர்|நிறுவியவர்",
                Kind.ENTITY, "founder", "நிறுவனர்", "P112"));
        RELATIONS.add(new Relation("\\b(invented|inventor)\\b|கண்டுபிடித்தவர்|கண்டுபிடித்தது", Kind.ENTITY, "inventor", "கண்டுபிடித்தவர்", "P61"));
        RELATIONS.add(new Relation("\\b(wrote|written|author|writer)\\b|எழுதியவர்|ஆசிரியர்", Kind.ENTITY, "author", "எழுதியவர்", "P50"));
        RELATIONS.add(new Relation("\\b(directed|director)\\b|இயக்குநர்|இயக்கியவர்|இயக்குனர்", Kind.ENTITY, "director", "இயக்குநர்", "P57"));
        RELATIONS.add(new Relation("\\b(wife|husband|spouse|married to)\\b|மனைவி|கணவர்", Kind.ENTITY, "spouse", "வாழ்க்கைத் துணை", "P26"));
        RELATIONS.add(new Relation("\\bfather\\b|தந்தை|அப்பா", Kind.ENTITY, "father", "தந்தை", "P22"));
        RELATIONS.add(new Relation("\\bmother\\b|தாய்|அம்மா", Kind.ENTITY, "mother", "தாய்", "P25"));
        RELATIONS.add(new Relation("\\b(how old|age)\\b|வயது", Kind.AGE, "age", "வயது", "P569", "P571"));
        RELATIONS.add(new Relation("\\b(born|birthday|birth date|date of birth)\\b|பிறந்த நாள்|பிறந்த தேதி|பிறந்தநாள்",
                Kind.DATE, "date of birth", "பிறந்த தேதி", "P569"));
        RELATIONS.add(new Relation("\\b(height|how tall|elevation|how high)\\b|உயரம்", Kind.QUANTITY, "height", "உயரம்", "P2044", "P2048"));
        RELATIONS.add(new Relation("\\barea\\b|பரப்பளவு", Kind.QUANTITY, "area", "பரப்பளவு", "P2046"));
    }

    private static final Pattern QUESTION_WORDS = Pattern.compile(
            "\\b(who|whom|what|which|when|where|how|is|are|was|were|the|of|current|currently|present|now|today|tell me|please|do you know|"
                    + "s|did|does|do|by|a|an|in|for)\\b|'s|’s|யார்|என்ன|எது|எப்போது|எவ்வளவு|எத்தனை|தற்போதைய|இப்போதைய|இப்போது|சொல்லு|சொல்லுங்க|\\?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Returns null when the question isn't a recognised "relation of entity" question. */
    public static FactQuery parse(String question) {
        String q = question.toLowerCase(Locale.ROOT).trim();
        for (Relation r : RELATIONS) {
            Matcher m = r.pattern.matcher(q);
            if (!m.find()) continue;
            String rest = (q.substring(0, m.start()) + " " + q.substring(m.end()));
            rest = QUESTION_WORDS.matcher(rest).replaceAll(" ").replaceAll("[^\\p{L}\\p{M}\\p{N} .-]", " ")
                    .replaceAll("\\s+", " ").trim();
            if (rest.isEmpty()) rest = defaultEntity(q, r);
            if (rest == null || rest.split(" ").length > 5) return null;
            return new FactQuery(rest, r, m.group().trim());
        }
        return null;
    }

    /** "Who is the chief minister?" with no place named means Tamil Nadu; PM/president mean India. */
    private static String defaultEntity(String q, Relation r) {
        boolean tamil = q.matches(".*[\\u0B80-\\u0BFF].*");
        if (r.properties[0].equals("P6")) {
            boolean state = q.contains("chief minister") || q.contains("முதல்வர்") || q.contains("முதலமைச்சர்");
            if (state) return tamil ? "தமிழ்நாடு" : "tamil nadu";
            if (q.contains("prime minister") || q.contains("பிரதமர்")) return tamil ? "இந்தியா" : "india";
        }
        if (r.properties[0].equals("P35")) return tamil ? "இந்தியா" : "india";
        return null;
    }

    /**
     * Spellings to search for: the entity as spoken, then with Tamil case endings removed
     * ("தமிழ்நாட்டின்" -> "தமிழ்நாடு", "இந்தியாவின்" -> "இந்தியா").
     */
    public List<String> searchForms() {
        List<String> forms = new ArrayList<>();
        String[][] endings = {{"ட்டின்", "டு"}, {"ற்றின்", "று"}, {"வின்", ""}, {"யின்", ""}, {"த்தின்", "ம்"},
                {"ின்", "்"}, {"இன்", ""}, {"ுடைய", "்"}, {"உடைய", ""}};
        for (String[] e : endings) {
            if (entity.endsWith(e[0]) && entity.length() > e[0].length() + 1) {
                forms.add(entity.substring(0, entity.length() - e[0].length()) + e[1]);
                break;
            }
        }
        // Base form first: Wikidata's prefix search matches "தமிழ்நாட்டின் ..." list articles.
        forms.add(entity);
        return forms;
    }

    /** Pronouns a follow-up question uses for the previous subject ("how old is he"). */
    private static final Pattern PRONOUN = Pattern.compile(
            "\\b(he|she|him|his|her|it|its|they|their|them|that person|this person)\\b|அவர்|அவருடைய|அவரது|அவள்|அவன்|அது|அதன்|அதனுடைய",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static boolean hasPronoun(String question) {
        return PRONOUN.matcher(question).find();
    }

    private static final Pattern PERSON_PRONOUN = Pattern.compile(
            "\\b(he|she|him|his|her|that person|this person)\\b|அவர்|அவருடைய|அவரது|அவள்|அவன்",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Replaces a pronoun with the last subject so follow-ups work; returns the question unchanged otherwise. */
    public static String resolvePronouns(String question, String lastSubject) {
        return resolvePronouns(question, lastSubject, null);
    }

    /**
     * "he/she" refers to the last person mentioned (the PM in "who is the PM of India"), "it/its"
     * to the last thing asked about (India).
     */
    public static String resolvePronouns(String question, String lastThing, String lastPerson) {
        Matcher person = PERSON_PRONOUN.matcher(question);
        if (person.find()) {
            String subject = lastPerson != null ? lastPerson : lastThing;
            return subject == null ? question : person.replaceFirst(Matcher.quoteReplacement(subject));
        }
        if (lastThing == null || lastThing.isEmpty()) return question;
        Matcher m = PRONOUN.matcher(question);
        return m.find() ? m.replaceFirst(Matcher.quoteReplacement(lastThing)) : question;
    }

    /** Relations whose answer is a person, who then becomes "he/she" for follow-ups. */
    public boolean answerIsPerson() {
        return properties[0].matches("P6|P35|P169|P112|P61|P50|P57|P26|P22|P25");
    }

    /** Relations that can have several current values (co-founders, co-authors). */
    public boolean allowsMultiple() {
        return properties[0].matches("P112|P61|P50|P57|P37");
    }

    /** Questions about a person's age or birth: the entity itself is a person. */
    public boolean entityIsPerson() {
        return kind == Kind.DATE || (kind == Kind.AGE && properties[0].equals("P569"));
    }
}
