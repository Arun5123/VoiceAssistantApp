package com.example.voiceassistant.features.shortcuts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands shortcut commands without Android (tested on the JVM):
 * <ul>
 *   <li>"when I say good night, turn on DND, set an alarm for 6 and tell me tomorrow's first meeting"
 *       -> trigger "good night", steps [turn on dnd, set an alarm for 6, tell me tomorrow's first meeting]</li>
 *   <li>"create a shortcut called movie time" -> trigger only (Jarvis asks for the steps)</li>
 *   <li>"what shortcuts do I have", "delete the good night shortcut", "change good night",
 *       "what does good night do", "stop the shortcut"</li>
 * </ul>
 */
final class ShortcutParser {
    private ShortcutParser() {}

    static final int MAX_STEPS = 8;
    static final int MAX_TRIGGER_WORDS = 6;

    enum Kind { DEFINE, LIST, DELETE, DELETE_ALL, CHANGE, SHOW, STOP }

    static final class Command {
        final Kind kind;
        /** Normalised trigger ("good night"), or null. */
        final String trigger;
        final List<String> steps;

        Command(Kind kind, String trigger, List<String> steps) {
            this.kind = kind;
            this.trigger = trigger;
            this.steps = steps == null ? new ArrayList<>() : steps;
        }
    }

    /** Words a step usually starts with: where the trigger ends and where "and" starts a new step. */
    private static final Set<String> STEP_VERBS = new HashSet<>(Arrays.asList((
            "turn switch set tell read open play call send start stop put give show check enable disable mute unmute lock "
                    + "launch text message remind wake dim increase decrease lower raise ask note add take "
                    + "pause resume close navigate find search announce activate silence make dial book order cancel "
                    + "clear do let keep go skip lights brightness volume").split(" ")));

    /**
     * Strong commands that start a new step even without "and" or a comma (speech has no commas):
     * "turn on dnd set an alarm for 6". Not after "to"/"me"/"and" ("remind me to call Amma").
     */
    private static final Set<String> NEW_STEP_VERBS = new HashSet<>(Arrays.asList((
            "turn switch set open play call send start stop enable disable mute unmute lock launch remind dim increase "
                    + "decrease lower raise put read give show tell").split(" ")));
    private static final Set<String> NO_SPLIT_AFTER = new HashSet<>(Arrays.asList((
            "to and me i you can will would please a an the not don't dont never or that who which let lets "
                    + "and then gonna wanna should could must might").split(" ")));

    private static final Pattern DEFINE = Pattern.compile(
            "^(?:jarvis )?(?:when(?:ever)?|if|each time|every time|any time|anytime) i (?:say|tell you)\\s+(.+)$");
    private static final Pattern CREATE = Pattern.compile(
            "^(?:create|make|add|set up|setup|teach you|new|save)(?: me)? (?:a |an |the )?(?:new )?(?:voice )?(?:shortcut|custom command)"
                    + "(?: called| named| for)?\\s+(.+)$");
    private static final Pattern LIST = Pattern.compile(
            "^(?:what|which|list|show|tell me|read)(?: me)?(?: are| all)?(?: the| my)? (?:my |all )?(?:voice )?shortcuts(?: do i have| have i made| have i got| i have| are there| you know)?$"
                    + "|^(?:list|show) (?:my|all) shortcuts$|^my shortcuts$|^do i have any shortcuts$");
    private static final Pattern DELETE_ALL = Pattern.compile("^(?:delete|remove|clear|forget|erase) (?:all )?(?:of )?(?:my |the )?(?:voice )?shortcuts$");
    private static final Pattern DELETE = Pattern.compile(
            "^(?:delete|remove|forget|erase|clear|get rid of)\\s+(?:the |my )?(.+?)\\s+(?:voice )?shortcut$"
                    + "|^(?:delete|remove|forget|erase|clear|get rid of)\\s+(?:the |my )?shortcut\\s+(?:called |named |for )?(.+)$");
    private static final Pattern CHANGE = Pattern.compile(
            "^(?:change|edit|update|modify|redo)\\s+(?:the |my )?(?:shortcut\\s+(?:called |named |for )?)?(.+?)(\\s+shortcut)?$");
    private static final Pattern SHOW = Pattern.compile(
            "^what (?:does|will) (?:the )?(.+?)(?: shortcut)? do$|^what happens when i say (.+)$|^what is in (?:the |my )?(.+?) shortcut$");
    private static final Pattern STOP = Pattern.compile(
            "^(?:stop|cancel|abort|halt|end)(?: the| my| this)? (?:shortcut|routine you're running|running shortcut)$");
    /** Between trigger and steps: "when I say good night then / you should / please / do ...". */
    private static final Pattern GAP = Pattern.compile(
            "\\s+(?:then you should|you should|i want you to|please|then|jarvis|do this|do these|do)\\s+");
    /** Step separators: "then", "and then", "after that", "also", "followed by". */
    private static final Pattern SEP = Pattern.compile(
            "\\s*,\\s*(?:and\\s+)?(?:then\\s+)?|\\s*;\\s*|\\s+(?:and then|after that|and after that|followed by|then|and also|also)\\s+");
    private static final Pattern QUOTED = Pattern.compile("[\"“‘']([^\"”’']{2,60})[\"”’']");

    /**
     * @param command  English, lower-case (commas may still be there or not)
     * @param original the words as spoken, for a quoted trigger ("when I say 'movie time' ..."); may be null
     */
    static Command parse(String command, String original) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (STOP.matcher(c).matches()) return new Command(Kind.STOP, null, null);
        if (LIST.matcher(c).matches()) return new Command(Kind.LIST, null, null);
        if (DELETE_ALL.matcher(c).matches()) return new Command(Kind.DELETE_ALL, null, null);
        Matcher m = DELETE.matcher(c);
        if (m.matches()) return new Command(Kind.DELETE, normalize(m.group(1) != null ? m.group(1) : m.group(2)), null);
        m = SHOW.matcher(c);
        if (m.matches()) {
            String t = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            return new Command(Kind.SHOW, normalize(t), null);
        }
        m = DEFINE.matcher(c);
        if (m.matches()) return define(m.group(1), quoted(original));
        m = CREATE.matcher(c);
        if (m.matches()) return define(m.group(1), quoted(original));
        m = CHANGE.matcher(c);
        if (m.matches()) return new Command(Kind.CHANGE, normalize(m.group(1)), null);
        return null;
    }

    /** "good night, turn on dnd and set an alarm for 6" -> trigger + steps; steps may be empty. */
    private static Command define(String body, String quotedTrigger) {
        String b = body.trim();
        String trigger;
        String rest;
        if (quotedTrigger != null && b.startsWith(normalize(quotedTrigger))) {
            trigger = normalize(quotedTrigger);
            rest = b.substring(Math.min(b.length(), trigger.length()));
        } else {
            int comma = b.indexOf(',');
            Matcher gap = GAP.matcher(b);
            int gapAt = gap.find() ? gap.start() : -1;
            int cut = comma >= 0 && (gapAt < 0 || comma < gapAt) ? comma : gapAt;
            if (cut > 0 && wordCount(b.substring(0, cut)) <= MAX_TRIGGER_WORDS) {
                trigger = b.substring(0, cut);
                rest = b.substring(cut);
            } else {
                String[] w = b.split(" ");
                int k = 1;
                while (k < w.length && !STEP_VERBS.contains(w[k])) k++;
                if (k >= w.length) {
                    trigger = b;
                    rest = "";
                } else {
                    trigger = String.join(" ", Arrays.copyOfRange(w, 0, k));
                    rest = String.join(" ", Arrays.copyOfRange(w, k, w.length));
                }
            }
        }
        trigger = normalize(trigger);
        rest = rest.replaceFirst("^[\\s,:;]*(?:then you should |you should |i want you to |please |then |jarvis |do this |do these |do )?", "");
        if (trigger.isEmpty() || wordCount(trigger) > MAX_TRIGGER_WORDS) return null;
        return new Command(Kind.DEFINE, trigger, splitSteps(rest));
    }

    /**
     * "turn on dnd, set an alarm for 6 and tell me tomorrow's first meeting" -> three steps. "and"
     * splits only before a step verb, so "tell me the weather and news" stays one step.
     */
    static List<String> splitSteps(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String part : SEP.split(text.trim())) {
            String[] w = part.trim().split(" ");
            StringBuilder cur = new StringBuilder();
            int words = 0;
            for (int i = 0; i < w.length; i++) {
                if (w[i].equals("and") && i + 1 < w.length && STEP_VERBS.contains(w[i + 1]) && cur.length() > 0) {
                    add(out, cur.toString());
                    cur.setLength(0);
                    words = 0;
                    continue;
                }
                if (words >= 2 && NEW_STEP_VERBS.contains(w[i]) && !NO_SPLIT_AFTER.contains(w[i - 1])) {
                    add(out, cur.toString());
                    cur.setLength(0);
                    words = 0;
                }
                words++;
                if (cur.length() > 0) cur.append(' ');
                cur.append(w[i]);
            }
            add(out, cur.toString());
        }
        return out.size() > MAX_STEPS ? new ArrayList<>(out.subList(0, MAX_STEPS)) : out;
    }

    private static void add(List<String> out, String step) {
        String s = step.trim().replaceAll("^(?:and |also |please |then )+", "").replaceAll("[\\s.!,;]+$", "").trim();
        if (!s.isEmpty() && !s.equals("and")) out.add(s);
    }

    /** "Good night, Jarvis!" -> "good night". The same form for saving and for matching what's said. */
    static String normalize(String text) {
        if (text == null) return "";
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'')
                .replaceAll("[\"“”‘.,!?;:]", " ")
                .replaceAll("(?:^|\\s)'|'(?=\\s|$)", " ")
                .replaceAll("\\b(?:hey |ok |okay )?jarvis\\b", " ")
                .replaceAll("\\bplease\\b", " ")
                .replaceAll("\\s+", " ").trim();
        return t.replaceAll("^(?:the |my )", "").replaceAll(" shortcut$", "").trim();
    }

    private static String quoted(String original) {
        if (original == null) return null;
        Matcher m = QUOTED.matcher(original);
        return m.find() ? m.group(1) : null;
    }

    static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /**
     * Phrases Jarvis already answers itself (greetings, time, battery, device switches...): a
     * shortcut on one of these takes them over, so Jarvis asks first. Feature commands are checked
     * separately against the registry.
     */
    static boolean looksBuiltIn(String trigger) {
        return trigger.matches(".*\\b(?:good night|goodnight|good morning|good afternoon|good evening|hello|hi|hey|thanks|thank you|"
                + "stop|cancel|never mind|time|date|battery|wifi|wi-fi|bluetooth|torch|flashlight|volume|mute|alarm|timer|"
                + "reminder|remind|note|notes|call|message|text|email|notifications|weather|news|joke|help|repeat|open|"
                + "mobile data|hotspot|navigate|play|pause|next|previous)\\b.*");
    }

    /** "1, turn on dnd; 2, set an alarm for 6; and 3, tell me ..." for reading back. */
    static String readBack(List<String> steps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) sb.append(i == steps.size() - 1 ? "; and " : "; ");
            sb.append(i + 1).append(", ").append(steps.get(i));
        }
        return sb.toString();
    }
}
