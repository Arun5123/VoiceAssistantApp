package com.example.voiceassistant.features.lists;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contact nickname phrasings: "my wife is Priya", "Amma is Lakshmi Kumar", "call Lakshmi Kumar as
 * Amma", "who is my wife", "forget the nickname Amma", "what nicknames do you know".
 */
public final class NicknameParser {
    public enum Kind { SET, WHO, FORGET, LIST }

    public static final class Parsed {
        public final Kind kind;
        /** The nickname, lower case ("wife", "amma"). */
        public final String alias;
        /** The contact name as spoken (SET only). */
        public final String name;

        Parsed(Kind kind, String alias, String name) {
            this.kind = kind;
            this.alias = alias;
            this.name = name;
        }

        @Override
        public String toString() {
            return kind + ":" + alias + "=" + name;
        }
    }

    /** Relation words that can be nicknames without "call ... as". Longest first for the regex. */
    public static final List<String> RELATIONS = Collections.unmodifiableList(Arrays.asList(
            "best friend", "elder brother", "younger brother", "elder sister", "younger sister",
            "girlfriend", "boyfriend", "grandmother", "grandfather", "grandma", "grandpa",
            "wife", "husband", "mom", "mother", "mum", "mummy", "amma", "dad", "daddy", "father", "appa",
            "brother", "anna", "thambi", "sister", "akka", "thangai", "thangachi", "son", "daughter",
            "boss", "manager", "friend", "uncle", "aunty", "aunt", "chithi", "chithappa", "mama", "mami",
            "paati", "thatha", "patti", "wifey", "hubby", "doctor", "driver", "landlord", "teacher"));

    /** Groups of words that mean the same person, so "call my mother" works after "my amma is ...". */
    private static final List<Set<String>> SYNONYMS = Arrays.asList(
            new HashSet<>(Arrays.asList("mom", "mother", "amma", "mum", "mummy")),
            new HashSet<>(Arrays.asList("dad", "father", "appa", "daddy")),
            new HashSet<>(Arrays.asList("wife", "wifey")),
            new HashSet<>(Arrays.asList("husband", "hubby")),
            new HashSet<>(Arrays.asList("grandmother", "grandma", "paati", "patti")),
            new HashSet<>(Arrays.asList("grandfather", "grandpa", "thatha")),
            new HashSet<>(Arrays.asList("thangai", "thangachi")));

    /** Words that show "my wife is ..." is a statement about her, not her name ("my wife is at home"). */
    private static final Set<String> NOT_NAME = new HashSet<>(Arrays.asList(
            "a", "an", "the", "at", "in", "on", "not", "very", "so", "too", "also", "going", "coming", "sick",
            "ill", "angry", "here", "there", "home", "busy", "calling", "gone", "out", "asking", "telling",
            "upset", "happy", "sad", "tired", "working", "sleeping", "fine", "ok", "okay", "well", "late",
            "waiting", "hungry", "away", "back", "outside", "inside", "with", "from", "to", "who", "what",
            "where", "how", "why", "when", "is", "was", "pregnant", "travelling", "traveling", "driving",
            "cooking", "angry", "mad", "doing", "feeling", "my", "your", "our", "his", "her", "their",
            "and", "or", "but", "because", "still", "already", "getting", "having", "visiting", "staying",
            "called", "named", "you", "me", "him", "them", "it", "this", "that", "of", "for", "about", "sir",
            "he", "she", "they", "we", "i", "alarm", "timer", "reminder", "note", "file", "photo", "picture",
            // R5: a description, not a name ("my boss is difficult" must not save "difficult" as the boss).
            "difficult", "hard", "easy", "kind", "nice", "great", "strict", "lazy", "smart", "clever", "stupid",
            "silly", "funny", "serious", "calm", "quiet", "noisy", "loud", "rude", "polite", "friendly",
            "helpful", "supportive", "generous", "greedy", "selfish", "humble", "arrogant", "annoying",
            "irritating", "boring", "interesting", "lovely", "sweet", "mean", "cruel", "honest", "dishonest",
            "patient", "impatient", "tall", "short", "old", "young", "rich", "poor", "strong", "weak",
            "beautiful", "handsome", "pretty", "ugly", "crazy", "weird", "strange", "wonderful", "amazing",
            "awesome", "terrible", "horrible", "proud", "jealous", "worried", "afraid", "loving", "caring",
            "blessed", "lucky", "unlucky", "right", "wrong", "ok", "okay", "fine", "good"));

    /** Things that follow "call X as" but aren't a nickname ("call mom as soon as possible"). */
    private static final Pattern NOT_ALIAS = Pattern.compile(
            "^(?:soon|quick|quickly|fast|early|possible|usual|well|always|before|planned|discussed|promised|per|a|an|the|"
                    + "i|we|you|he|she|they|it|agreed|requested|told|said|asked|instructed|mentioned|needed|required|scheduled)\\b.*");

    private static final String REL;

    static {
        StringBuilder sb = new StringBuilder();
        for (String r : RELATIONS) {
            if (sb.length() > 0) sb.append('|');
            sb.append(Pattern.quote(r));
        }
        REL = "(" + sb + ")";
    }

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please )?";
    private static final String TAIL = "(?: please| sir)*$";
    private static final String NAME = "([\\p{L}][\\p{L}\\p{N}'. ]{0,40}?)";

    private static final Pattern MY_REL_IS = Pattern.compile(LEAD
            + "(?:my |en )?" + REL + "(?:'s|s)?(?: name)? (?:is|=|is called|is named|name is) " + NAME + TAIL);
    private static final Pattern NAME_IS_MY_REL = Pattern.compile(LEAD
            + NAME + " is my " + REL + TAIL);
    private static final Pattern CALL_AS = Pattern.compile(LEAD
            + "(?:call|save|remember|store|name) (?!me\\b|you\\b)" + NAME + " as (?:my |the )?([\\p{L}][\\p{L}' ]{0,25}?)" + TAIL);
    private static final Pattern WHO = Pattern.compile(LEAD
            + "(?:who is|who's|whos|what is the name of|what's the name of|tell me who is) (?:my )?" + REL + TAIL
            + "|" + LEAD + "what is my " + REL + "(?:'s|s) name" + TAIL);
    private static final Pattern FORGET = Pattern.compile(LEAD
            + "(?:forget|remove|delete|clear|unset|drop) (?:the )?(?:nickname|nick name|alias|contact nickname) (?:for |of )?(?:my )?([\\p{L}][\\p{L}' ]{0,25}?)" + TAIL);
    private static final Pattern FORGET_WHO = Pattern.compile(LEAD
            + "forget (?:who )?(?:is )?my " + REL + "(?: is)?" + TAIL);
    private static final Pattern LIST = Pattern.compile(LEAD
            + "(?:what|which) (?:nicknames|nick names|aliases) (?:do you know|have i set|are saved|do i have)" + TAIL
            + "|" + LEAD + "(?:list|show|read|tell me)(?: me)?(?: all)? my (?:nicknames|nick names|aliases|contact nicknames)" + TAIL);

    private NicknameParser() {}

    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        Matcher m;
        if (LIST.matcher(c).matches()) return new Parsed(Kind.LIST, null, null);
        if ((m = WHO.matcher(c)).matches()) {
            String rel = m.group(1) != null ? m.group(1) : m.group(2);
            // "who is my boss" yes; "who is boss" only for Tamil kin words ("who is amma").
            if (!c.matches(".*\\bmy\\b.*") && !isTamilKinship(rel)) return null;
            return new Parsed(Kind.WHO, rel, null);
        }
        if ((m = FORGET.matcher(c)).matches()) return new Parsed(Kind.FORGET, m.group(1).trim(), null);
        if ((m = FORGET_WHO.matcher(c)).matches()) return new Parsed(Kind.FORGET, m.group(1), null);
        if ((m = CALL_AS.matcher(c)).matches()) {
            String name = m.group(1).trim();
            String alias = m.group(2).trim();
            if (NOT_ALIAS.matcher(alias).matches() || words(alias) > 3 || !looksLikeName(name)) return null;
            return new Parsed(Kind.SET, alias, name);
        }
        if ((m = MY_REL_IS.matcher(c)).matches() && looksLikeName(m.group(2))) {
            return new Parsed(Kind.SET, m.group(1), m.group(2).trim());
        }
        if ((m = NAME_IS_MY_REL.matcher(c)).matches() && looksLikeName(m.group(1))) {
            return new Parsed(Kind.SET, m.group(2), m.group(1).trim());
        }
        return null;
    }

    /** 1-4 words, none of them a word that shows a statement rather than a name. */
    static boolean looksLikeName(String name) {
        if (name == null) return false;
        String n = name.trim();
        if (n.isEmpty() || words(n) > 4) return false;
        for (String w : n.split("\\s+")) if (NOT_NAME.contains(w)) return false;
        return true;
    }

    private static int words(String s) {
        return s.trim().isEmpty() ? 0 : s.trim().split("\\s+").length;
    }

    /** The alias and the words that mean the same ("amma" -> amma, mom, mother, mum, mummy). */
    public static Set<String> withSynonyms(String alias) {
        String a = alias.toLowerCase(Locale.ROOT).trim();
        for (Set<String> group : SYNONYMS) {
            if (group.contains(a)) return new HashSet<>(group);
        }
        return new HashSet<>(Collections.singletonList(a));
    }

    /** "wife" -> "your wife", "amma" -> "Amma", for speaking. */
    public static String spokenAlias(String alias) {
        String a = alias.toLowerCase(Locale.ROOT).trim();
        if (RELATIONS.contains(a) && !isTamilKinship(a)) return "your " + a;
        return capitalize(a);
    }

    static boolean isTamilKinship(String a) {
        return Arrays.asList("amma", "appa", "anna", "thambi", "akka", "thangai", "thangachi", "chithi",
                "chithappa", "mama", "mami", "paati", "patti", "thatha").contains(a);
    }

    /**
     * Which option the user picked from "Which one: A, B or C?": "the second one", "B", a close
     * spelling of a name. -1 when the reply doesn't pick one.
     */
    public static int pickOption(String reply, List<String> options) {
        if (reply == null) return -1;
        String r = reply.toLowerCase(Locale.ROOT).trim();
        String[][] ordinals = {{"first", "1st", "one", "1"}, {"second", "2nd", "two", "2"}, {"third", "3rd", "three", "3"},
                {"fourth", "4th", "four", "4"}, {"fifth", "5th", "five", "5"}};
        int best = -1;
        float bestScore = 0f;
        for (int i = 0; i < options.size(); i++) {
            String o = options.get(i).toLowerCase(Locale.ROOT);
            if (r.contains(o)) return i;
            float s = TextSim.similarity(r.replaceAll("^(?:the |it's |its |it is )", ""), o);
            for (String token : o.split("\\s+")) {
                if (token.length() >= 3 && r.matches(".*\\b" + Pattern.quote(token) + "\\b.*")) s = Math.max(s, 0.8f);
            }
            if (s > bestScore) {
                bestScore = s;
                best = i;
            }
        }
        if (bestScore >= 0.7f) return best;
        for (int i = 0; i < Math.min(options.size(), ordinals.length); i++) {
            for (String w : ordinals[i]) {
                if (r.matches("(?:the )?" + w + "(?: one)?") || r.matches(".*\\b" + w + " one\\b.*")
                        || (w.length() > 3 && r.matches(".*\\b" + w + "\\b.*"))) return i;
            }
        }
        if (r.matches("(?:the )?last(?: one)?")) return options.size() - 1;
        return -1;
    }

    public static String capitalize(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
