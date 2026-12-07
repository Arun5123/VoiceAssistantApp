package com.example.voiceassistant.features.meds;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads medicine-tracker commands (pure Java). Only its own phrasings: "add my BP tablet at 8 am
 * every day", "I take vitamin D at 9 pm daily", "list my medicines", "remove the vitamin D medicine",
 * "did I take my medicines today", "I took my BP tablet", "how regular have I been with my medicines
 * this week". Anything with "remind" belongs to the reminders ("remind me to take my BP tablet
 * every day at 8 am"), and "add ... to my shopping list" to the lists.
 */
final class MedsParser {
    private MedsParser() {}

    enum Kind { ADD, LIST, REMOVE, STATUS, TAKEN, ADHERENCE }

    static final class Cmd {
        final Kind kind;
        /** The medicine as spoken ("bp tablet"), or null for all / not said. */
        final String name;
        final List<int[]> times;
        final boolean all;
        /** "did I take my BP tablet yesterday", "I took my medicines yesterday". */
        boolean yesterday;

        Cmd(Kind kind, String name, List<int[]> times, boolean all) {
            this.kind = kind;
            this.name = name == null || name.isEmpty() ? null : name;
            this.times = times == null ? new ArrayList<>() : times;
            this.all = all;
        }

        Cmd yesterday(boolean y) {
            yesterday = y;
            return this;
        }
    }

    static final String MED_WORDS = "medicines?|medications?|medicine list|meds|tablets?|pills?|capsules?|multivitamins?|vitamins?|"
            + "supplements?|insulin|inhalers?|syrups?|tonics?|eye drops|ear drops|drops|doses?";
    private static final Pattern MED = Pattern.compile("\\b(?:" + MED_WORDS + ")\\b");
    /** Words that don't tell medicines apart ("vitamin d medicine" = "vitamin d"). */
    private static final Pattern GENERIC = Pattern.compile(
            "\\b(?:medicines?|medications?|meds|tablets?|pills?|capsules?|doses?|my|the|a|an|all|of|both|daily)\\b");

    private static final Pattern REMIND = Pattern.compile("\\bremind(?:er|ers|ing)?\\b");
    /**
     * Other features' nouns: habits ("track a new habit: vitamins", "my vitamin streak"), named lists
     * ("add paracetamol to my medicine list" is ListsFeature's), money ("add expense 500 for tablets"),
     * notes, and a tablet computer or a photo of a tablet.
     */
    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:habits?|streaks?|medicines? list|medications? list|"
            + "expenses?|spen[dt]|spending|rupees?|rs|bills?|paid|pay|payments?|budget|notes?|"
            + "photos?|pictures?|pics?|selfies?|screenshots?|videos?|charg(?:e|er|ed|ing)|battery|screen|wi-?fi|bluetooth|keyboard)\\b");
    private static final Pattern OTHER_LIST = Pattern.compile("\\b(?:to|from|in|on)\\s+(?:my|the)\\s+(?!medicines?\\b|medications?\\b|meds\\b)"
            + "(?:\\w+\\s+)?list\\b|\\bshopping\\b|\\bgrocery\\b|\\bcart\\b|\\bcalendar\\b");
    private static final Pattern DAILY = Pattern.compile("\\b(?:daily|every ?day|each day|every (?:morning|night|evening|afternoon)"
            + "|(?:once|twice|thrice|two times|three times) (?:a|per) day|morning and night|at night|in the (?:morning|evening|afternoon)"
            + "|(?:before|after|with) (?:breakfast|lunch|dinner|food|meals?|bed)|at bedtime)\\b");

    private static final Pattern ADHERENCE = Pattern.compile("\\bhow (?:regular|regularly|consistent|consistently|good|well|"
            + "many (?:times|doses|days))\\b|\\b(?:adherence|track record|report|history|summary|score)\\b"
            + "|\\bdid i miss\\b.*\\b(?:week|days|month)\\b|\\bhow many\\b.*\\bmiss");
    private static final Pattern ME = Pattern.compile("\\b(?:i|my|i've|ive|me)\\b");
    /** A question about medicines in general ("how often should I take vitamin D"): the web's, not ours. */
    private static final Pattern GENERAL = Pattern.compile("\\b(?:should|can|could|is it|safe|side effects?|what is|what are the|"
            + "how much|dosage|good for|for (?:fever|cold|cough|headache|pain)|price|cost|buy|order|pharmacy|near me|"
            + "how (?:well|good) (?:does|do|is|are))\\b");
    private static final Pattern LIST = Pattern.compile("\\b(?:list|show|read|tell me|what are|which are|say)\\s+(?:me\\s+)?(?:all\\s+)?(?:of\\s+)?"
            + "my\\s+(?:medicines|medications|meds|tablets|pills)\\b|\\bwhat (?:medicines|medications|tablets|pills|meds) "
            + "(?:do|should|must) i (?:take|have)\\b|^(?:my )?(?:medicines|medications|meds)$"
            + "|\\bwhat do i take (?:every ?day|daily)\\b");
    /** "when do I take my BP tablet", "what time is my vitamin D": its times. */
    private static final Pattern WHEN = Pattern.compile("^(?:when|what time|at what time|how often|how many times a day)"
            + " do i (?:take|have)\\s+(my .+)$|^(?:when|what time) is my\\s+(?!next\\b)(.+)$");
    private static final Pattern STATUS = Pattern.compile("^(?:did i (?:take|have|took|miss|forget)|have i (?:taken|had|missed|forgotten)"
            + "|had i taken)\\b\\s*(.*)$|^(?:is|are|was|were) (?:my |the )?(.+?) (?:taken|done)\\b.*$");
    private static final Pattern TAKEN = Pattern.compile("^(?:i(?:'ve|ve| have)?\\s+)?(?:just\\s+|already\\s+)?(?:took|taken|had|finished|swallowed)\\s+(.+)$"
            + "|^(?:mark|log|record)\\s+(.+?)\\s+(?:as\\s+)?taken(?: today| yesterday)?$|^(?:i(?:'ve|ve| have)?\\s+)?(?:taken|took)\\s+(?:it|them)\\b.*$");
    private static final Pattern TAKE_VERB = Pattern.compile("\\b(?:take|took|taken)\\b");
    private static final Pattern REMOVE = Pattern.compile("^(?:please\\s+)?(?:remove|delete|drop|erase|stop tracking|untrack|take off|clear)\\s+(.+)$"
            + "|^i(?:'ve|ve| have|'m|m| am)?\\s+(?:stopped|no longer take|no longer taking|don't take|dont take|do not take|not taking)"
            + "\\s+(?:taking\\s+)?(.+)$");
    private static final Pattern ADD = Pattern.compile("^(?:please\\s+)?(?:add|save|track|set up|setup|start tracking|register|put|new)\\s+(.+)$");
    private static final Pattern I_TAKE = Pattern.compile("^i(?:'m| am|m)?\\s+(?:take|taking|have to take|need to take|must take|should take)\\s+(.+)$");
    private static final Pattern YESTERDAY = Pattern.compile("\\b(?:yesterday|last night)\\b");

    /** The command, or null when it isn't the medicine tracker's. {@code known}: the saved medicine names. */
    static Cmd parse(String command, Collection<String> known) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        if (c.isEmpty() || REMIND.matcher(c).find() || NOT_OURS.matcher(c).find()) return null;
        String knownName = knownIn(c, known);
        boolean med = MED.matcher(c).find() || knownName != null;
        if (!med) return null;
        boolean yesterday = YESTERDAY.matcher(c).find();

        if (LIST.matcher(c).find()) return new Cmd(Kind.LIST, null, null, true);
        Matcher m = WHEN.matcher(c);
        if (m.find()) {
            String rest = m.group(1) != null ? m.group(1) : m.group(2);
            if (!aboutMedicine(rest, knownName, name(rest), true)) return null;
            String name = knownName != null ? knownName : name(rest);
            return new Cmd(Kind.LIST, name, null, name == null);
        }
        if (GENERAL.matcher(c).find()) return null;
        if (ADHERENCE.matcher(c).find() && ME.matcher(c).find() && !c.startsWith("add ")) {
            // without a medicine word, the saved name must be said in full ("how good is my bp" is a health question)
            if (!MED.matcher(c).find() && !said(c, knownName)) return null;
            return new Cmd(Kind.ADHERENCE, knownName, null, knownName == null);
        }

        m = STATUS.matcher(c);
        if (m.find()) {
            String rest = m.group(1) != null ? m.group(1) : m.group(2);
            if (!aboutMedicine(rest, knownName, name(rest), TAKE_VERB.matcher(c).find())) return null;
            String name = knownName != null ? knownName : name(rest);
            return new Cmd(Kind.STATUS, name, null, name == null).yesterday(yesterday);
        }
        if (OTHER_LIST.matcher(c).find()) return null;
        m = TAKEN.matcher(c);
        if (m.find()) {
            String rest = m.group(1) != null ? m.group(1) : m.group(2);
            // "i had bp 140 over 90" is a reading, not a tablet: a saved name alone counts only after took/taken
            if (rest != null && !aboutMedicine(rest, knownName, name(rest), TAKE_VERB.matcher(c).find())) return null;
            String name = knownName != null ? knownName : rest == null ? null : name(rest);
            return new Cmd(Kind.TAKEN, name, null, name == null).yesterday(yesterday);
        }
        m = REMOVE.matcher(c);
        if (m.find()) {
            String rest = m.group(1) != null ? m.group(1) : m.group(2);
            if (!aboutMedicine(rest, knownName, name(rest), false)) return null;
            boolean all = rest.matches("^(?:all|every|each|both)\\b.*") && knownName == null;
            String name = all ? null : knownName != null ? knownName : name(rest);
            return new Cmd(Kind.REMOVE, name, null, all);
        }
        m = ADD.matcher(c);
        if (m.find() && aboutMedicine(m.group(1), knownName, addName(m.group(1)), false)) return add(m.group(1));
        m = I_TAKE.matcher(c);
        if (m.find() && aboutMedicine(m.group(1), knownName, addName(m.group(1)), false)
                && (DAILY.matcher(c).find() || !MedsTime.parseTimes(m.group(1)).isEmpty())) {
            return add(m.group(1));
        }
        return null;
    }

    /** The saved name said in full, as whole words. */
    private static boolean said(String c, String knownName) {
        return knownName != null && (" " + c + " ").contains(" " + knownName + " ");
    }

    /**
     * The words after the verb name a medicine, in a short phrase ("my bp tablet today", not a whole
     * story): a medicine word, or exactly a saved medicine ({@code spoken}, the name read from them,
     * is its full name, or with {@code keyOk} its distinctive words: "did I take my bp" for "bp
     * tablet"). So "add sugar" isn't the saved "sugar tablet", and "i had bp 140" isn't "bp tablet".
     */
    private static boolean aboutMedicine(String rest, String knownName, String spoken, boolean keyOk) {
        if (rest == null) return false;
        if (rest.trim().split("\\s+").length > 10) return false;
        if (MED.matcher(rest).find()) return true;
        if (knownName == null || spoken == null) return false;
        String n = spoken.trim();
        return n.equals(knownName) || keyOk && !key(n).isEmpty() && key(n).equals(key(knownName));
    }

    /** "my bp tablet at 8 am every day" -> name "bp tablet", times [8:00]. Also reads an answer to "which medicine?". */
    static Cmd add(String rest) {
        List<int[]> times = MedsTime.parseTimes(rest);
        return new Cmd(Kind.ADD, addName(rest), times, false);
    }

    /** The medicine's name in an add command, without times, "every day" or "to my medicines". */
    static String addName(String rest) {
        String s = MedsTime.digits(rest.toLowerCase(Locale.ROOT));
        Matcher called = Pattern.compile("\\b(?:called|named)\\s+(.+)$").matcher(s);
        if (called.find()) s = called.group(1);
        s = s.replaceAll("\\b(?:to|in|into|on)\\s+(?:my|the)\\s+(?:medicines?|medicine list|medications?|meds)(?:\\s+list)?\\b", " ")
                .replaceAll("\\bas (?:a|my) (?:medicine|medication|daily medicine)\\b", " ");
        s = MedsTime.AMPM.matcher(s).replaceAll(" ");
        s = MedsTime.H24.matcher(s).replaceAll(" ");
        s = s.replaceAll("\\b(?:at|by|around|@)\\s+\\d{1,2}\\b(?!\\s*(?:minutes?|mins?|hours?|days?))", " ");
        s = DAILY.matcher(s).replaceAll(" ");
        s = s.replaceAll("\\b(?:every|each|in the|at|and|also|too|then|on|from|today|tomorrow|starting|"
                + "morning|night|evening|afternoon|bedtime|for me|please|o'?clock)\\b", " ");
        s = s.replaceAll("^\\s*(?:a new|new|a|an|the|my|our)\\s+", " ").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^(?:a new|new|a|an|the|my)\\s+", "");
        // "vitamin d medicine" -> "vitamin d"; "medicine" alone -> not said
        String withoutGeneric = s.replaceAll("\\s*\\b(?:medicines?|medications?)\\b\\s*$", "").trim();
        if (s.matches("(?:medicines?|medications?|meds|tablets?|pills?|capsules?|doses?)")) return "";
        return withoutGeneric.isEmpty() ? s : withoutGeneric;
    }

    /** The medicine named in a query ("my bp tablet today" -> "bp tablet"); null for "my medicines" (all of them). */
    static String name(String rest) {
        if (rest == null) return null;
        String s = rest.toLowerCase(Locale.ROOT)
                .replaceAll("\\b(?:from|to|in|off)\\s+(?:my|the)\\s+(?:medicines?|medicine list|medications?|meds)(?:\\s+list)?\\b", " ")
                .replaceAll("\\b(?:today|yesterday|last night|yet|now|just now|already|this (?:morning|evening|afternoon|week)|tonight|"
                        + "at all|properly|on time|as taken|taken|done|please|it|them|taking|anymore|any more|any longer|"
                        + "from now on|from today|every ?day|daily)\\b", " ")
                .replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^(?:my|the|all my|all of my|all the|both|a|an)\\s+", "").trim();
        if (s.isEmpty() || s.matches("(?:all\\s+)?(?:(?:my|the|of)\\s+)*(?:medicines|medications|meds|tablets|pills|capsules|doses|"
                + "medicine|medication|tablet|pill|dose|vitamins|supplements)")) {
            return null;
        }
        String trimmed = s.replaceAll("\\s*\\b(?:medicines?|medications?)\\b\\s*$", "").trim();
        return trimmed.isEmpty() ? s : trimmed;
    }

    /** The comparison key of a medicine name: lower case, without the words every medicine shares. */
    static String key(String name) {
        if (name == null) return "";
        return GENERIC.matcher(name.toLowerCase(Locale.ROOT)).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    /** The longest saved medicine name mentioned in {@code c}, or null. */
    static String knownIn(String c, Collection<String> known) {
        if (known == null) return null;
        String best = null;
        String padded = " " + c + " ";
        for (String n : known) {
            String k = key(n);
            if (k.isEmpty()) continue;
            if (padded.contains(" " + k + " ") && (best == null || key(best).length() < k.length())) best = n;
        }
        return best;
    }
}
