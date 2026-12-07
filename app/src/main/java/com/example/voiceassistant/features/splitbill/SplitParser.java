package com.example.voiceassistant.features.splitbill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads split-bill requests: "split 2,400 between Ravi, Priya and me", "split 1,500 dinner, I paid,
 * Ravi had extra 300", "divide 900 among Ravi Kumar, Priya and me", "split 2400 four ways", "Ravi's
 * share is 500", "Ravi had 200 less", "Ravi paid" (someone else paid). Works on the normalized
 * command (no commas: each word is a name) or the original words (commas separate full names).
 * Pure Java.
 */
public final class SplitParser {
    private SplitParser() {}

    /** One person in the split. */
    public static final class Part {
        public final String name;
        public final boolean me;
        /** On top of the equal share (negative: less). */
        public double extra;
        /** A set share instead of the equal one; NaN when none. */
        public double fixed = Double.NaN;

        Part(String name, boolean me) {
            this.name = name;
            this.me = me;
        }

        boolean hasFixed() {
            return !Double.isNaN(fixed);
        }
    }

    /** A split request; {@link #total} is 0 and {@link #parts} empty when not said. */
    public static final class Request {
        public double total;
        public String label = "";
        public final List<Part> parts = new ArrayList<>();
        /** "split 2400 four ways": people counted, not named (me included). */
        public int count;
        /** Who paid: null for the user. */
        public String payer;

        public boolean hasPeople() {
            return count > 1 || namedOthers() > 0;
        }

        int namedOthers() {
            int n = 0;
            for (Part p : parts) if (!p.me) n++;
            return n;
        }

        Part find(String name) {
            for (Part p : parts) if (SplitLedger.same(p.name, name)) return p;
            return null;
        }

        Part me() {
            for (Part p : parts) if (p.me) return p;
            return null;
        }
    }

    private static final Pattern TRIGGER = Pattern.compile("^(?:(?:can|could|would) you |please |hey jarvis |jarvis )*"
            + "(?:split|divide|share)\\b(.*)$");
    /** "split screen", "share my location": not money. */
    private static final Pattern NOT_MONEY = Pattern.compile("\\b(?:screen|location|photo|photos|picture|file|files|link|contact|"
            + "video|videos|document|wifi|password|apps?|view)\\b");
    private static final Pattern MONEY_WORDS = Pattern.compile("\\b(?:bill|cost|costs|amount|expense|expenses|check|total|"
            + "dinner|lunch|breakfast|trip|rent|tickets?|taxi|cab|it)\\b");
    private static final Pattern NUMBER = Pattern.compile("(?:rs\\.?\\s*|₹\\s*|inr\\s*)?(\\d+(?:\\.\\d{1,2})?)\\s*(k\\b|thousand\\b)?");
    private static final Pattern COUNT = Pattern.compile("\\b(\\d+|two|three|four|five|six|seven|eight|nine|ten) "
            + "(?:ways|way|people|persons|of us|friends)\\b");
    private static final Pattern LIST = Pattern.compile("\\b(?:between|among|amongst|with)\\s+(.+)$");
    private static final Pattern LIST_END = Pattern.compile("\\s*(?:,\\s*)?(?:\\b(?:i|[a-z]+) (?:paid|had|has|ate|ordered|took|owes?|pays?|share)\\b"
            + "|\\b[a-z]+'s share\\b|\\b(?:equally|evenly|for|but|except|where|since|because|on)\\b|\\d|[.;:!?])");
    private static final Pattern EXTRA = Pattern.compile("\\b([a-z]+) (?:had|has|ate|ordered|took|owes|drank|got) (?:an |a )?"
            + "(?:extra|additional) (?:of )?(?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?)"
            + "|\\b([a-z]+) (?:had|ate|ordered|took|drank|got) (?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?) (?:extra|more)\\b"
            + "|\\bextra (?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?) (?:for|on|to) ([a-z]+)");
    private static final Pattern LESS = Pattern.compile("\\b([a-z]+) (?:had|has|ate|ordered|took|pays?) (?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?) less\\b");
    private static final Pattern FIXED = Pattern.compile("\\b([a-z]+)(?:'s|s)? share (?:is|was|of|=) (?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?)"
            + "|\\b([a-z]+) (?:only pays|pays only|will pay|should pay|pays just) (?:only )?(?:rs\\.? ?|₹ ?)?(\\d+(?:\\.\\d{1,2})?)");
    private static final Pattern PAYER = Pattern.compile("\\b([a-z]+) paid\\b(?! (?:extra|only|back|me|less|more))");
    private static final Pattern LABEL_FOR = Pattern.compile("\\b(?:for|on) (?:the |our |a |my )?([a-z]+(?: [a-z]+)?)(?=\\s*(?:,|$|\\b(?:between|among|amongst|with|i |and|split|equally|evenly)\\b))");
    private static final Pattern LABEL_AFTER_AMOUNT = Pattern.compile("^\\s*(?:rupees |rs |bucks )?(?:for )?(?:the |our )?([a-z]+)\\b");

    private static final Set<String> ME = new HashSet<>(Arrays.asList("me", "myself", "i", "us", "self", "நான்", "என்னையும்"));
    private static final Set<String> NOT_NAMES = new HashSet<>(Arrays.asList("the", "my", "our", "a", "an", "and", "friends",
            "people", "of", "us", "all", "bill", "it", "them", "everyone", "equally", "evenly", "who", "has", "already",
            "also", "just", "then", "so", "that", "this", "between", "among", "with", "rest", "remaining", "others",
            "rupees", "rs", "inr", "each", "both", "guys", "family", "dinner", "lunch", "share", "split", "half"));
    private static final Set<String> NOT_LABELS = new HashSet<>(Arrays.asList("between", "among", "amongst", "with", "equally",
            "evenly", "ways", "way", "people", "persons", "rupees", "and", "i", "me", "us", "it", "each", "split", "among",
            "the", "of", "bill", "amount", "total"));
    private static final String[] WORD_NUMBERS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    /** Whether this is a split request at all (amount or not). */
    public static boolean isSplit(String text) {
        String t = prep(text);
        Matcher m = TRIGGER.matcher(t);
        if (!m.matches()) return false;
        String rest = m.group(1);
        if (NOT_MONEY.matcher(rest).find()) return false;
        boolean number = Pattern.compile("\\d").matcher(rest).find();
        return number || (MONEY_WORDS.matcher(rest).find() && (LIST.matcher(rest).find() || COUNT.matcher(rest).find()
                || rest.matches("\\s*(?:the |this |that )?(?:bill|cost|check|amount)\\s*")));
    }

    public static Request parse(String text) {
        String t = prep(text);
        Request r = new Request();
        Matcher trig = TRIGGER.matcher(t);
        String body = trig.matches() ? trig.group(1) : t;
        Matcher c = COUNT.matcher(body);
        if (c.find()) r.count = count(c.group(1));
        r.total = total(body);
        r.label = label(body);
        boolean commas = body.contains(",");
        Matcher list = LIST.matcher(body);
        if (list.find()) {
            String names = list.group(1);
            Matcher end = LIST_END.matcher(names);
            if (end.find()) names = names.substring(0, end.start());
            addNames(r, names, commas);
        }
        Matcher pay = PAYER.matcher(body);
        while (pay.find()) {
            String who = pay.group(1);
            if (ME.contains(who)) {
                r.payer = null;
                break;
            }
            if (!NOT_NAMES.contains(who) && !who.equals("already")) {
                r.payer = cap(who);
                break;
            }
        }
        boolean listed = !r.parts.isEmpty();
        Matcher m = EXTRA.matcher(body);
        while (m.find()) {
            String who = m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(6);
            String amount = m.group(2) != null ? m.group(2) : m.group(4) != null ? m.group(4) : m.group(5);
            Part p = partFor(r, who);
            if (p != null) p.extra += number(amount);
        }
        m = LESS.matcher(body);
        while (m.find()) {
            Part p = partFor(r, m.group(1));
            if (p != null) p.extra -= number(m.group(2));
        }
        m = FIXED.matcher(body);
        while (m.find()) {
            String who = m.group(1) != null ? m.group(1) : m.group(3);
            String amount = m.group(2) != null ? m.group(2) : m.group(4);
            Part p = partFor(r, who);
            if (p != null) p.fixed = number(amount);
        }
        if (r.payer != null && r.find(r.payer) == null && !listed) r.parts.add(new Part(r.payer, false));
        // No list: the people named plus the user ("split 1500 dinner, I paid, Ravi had extra 300").
        if (!listed && r.count <= 1 && r.namedOthers() > 0 && r.me() == null) r.parts.add(0, new Part("", true));
        return r;
    }

    /** Names from the user's answer to "who's sharing it?". */
    public static void addNames(Request r, String names, boolean keepFullNames) {
        String n = prep(names).replaceAll("\\b(?:between|among|amongst|with|it's|its|it is|just)\\b", " ");
        String[] chunks = n.split("\\s*(?:,|&|\\band\\b|\\bplus\\b)\\s*");
        for (String chunk : chunks) {
            String ch = chunk.trim();
            if (ch.isEmpty()) continue;
            List<String> words = new ArrayList<>(Arrays.asList(ch.split("\\s+")));
            if (keepFullNames && words.size() > 1 && words.stream().noneMatch(ME::contains)) {
                words.removeIf(NOT_NAMES::contains);
                if (!words.isEmpty() && words.stream().allMatch(w -> w.matches("[\\p{L}.']+"))) add(r, String.join(" ", words));
                continue;
            }
            for (String w : words) add(r, w);
        }
    }

    private static void add(Request r, String word) {
        String w = word.trim();
        if (w.isEmpty()) return;
        if (ME.contains(w)) {
            if (r.me() == null) r.parts.add(new Part("", true));
            return;
        }
        if (NOT_NAMES.contains(w) || !w.matches("[\\p{L}][\\p{L}.' ]*") || w.length() < 2) return;
        if (r.find(w) == null) r.parts.add(new Part(cap(w), false));
    }

    /** The person an adjustment names, added when not listed yet; null for words that aren't names. */
    private static Part partFor(Request r, String who) {
        if (who == null) return null;
        if (ME.contains(who)) {
            Part me = r.me();
            if (me == null) {
                me = new Part("", true);
                r.parts.add(me);
            }
            return me;
        }
        if (NOT_NAMES.contains(who)) return null;
        Part p = r.find(who);
        if (p == null) {
            p = new Part(cap(who), false);
            r.parts.add(p);
        }
        return p;
    }

    /** The bill: the first amount that isn't an extra, a share or a head count. */
    static double total(String body) {
        Matcher m = NUMBER.matcher(body);
        while (m.find()) {
            String before = body.substring(Math.max(0, m.start() - 14), m.start());
            String after = body.substring(m.end());
            if (before.matches("(?s).*\\b(?:extra|additional|more|less|only|share (?:is|was|of)|pays?)\\s*(?:rs\\.?\\s*|₹\\s*)?$")) continue;
            if (after.matches("(?s)^\\s*(?:ways?|people|persons|of us|friends|extra|more|less)\\b.*")) continue;
            double v = number(m.group(1));
            if (m.group(2) != null) v *= 1000;
            if (v > 0) return v;
        }
        return 0;
    }

    static String label(String body) {
        Matcher m = LABEL_FOR.matcher(body);
        if (m.find()) {
            String l = m.group(1).replaceAll("\\s+(?:between|among|with|and|i)$", "").trim();
            String first = l.split(" ")[0];
            if (!NOT_LABELS.contains(first) && !l.matches("\\d.*")) return l;
        }
        Matcher n = NUMBER.matcher(body);
        if (n.find()) {
            Matcher a = LABEL_AFTER_AMOUNT.matcher(body.substring(n.end()));
            if (a.find() && !NOT_LABELS.contains(a.group(1)) && !ME.contains(a.group(1))) return a.group(1);
        }
        return "";
    }

    /** An amount in a reply: "1500", "rs 1,500", "2.4k". 0 when none. */
    public static double amountIn(String reply) {
        return total(prep(reply));
    }

    private static int count(String w) {
        for (int i = 0; i < WORD_NUMBERS.length; i++) if (WORD_NUMBERS[i].equals(w)) return i;
        try {
            return Integer.parseInt(w);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replace(",", ""));
        } catch (NumberFormatException | NullPointerException e) {
            return 0;
        }
    }

    static String prep(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("(?<=\\d),(?=\\d)", "")
                .replaceAll("\\brupees?\\b", "rupees").replaceAll("[\"!?;]", " ").replaceAll("\\s+", " ").trim();
    }

    static String cap(String name) {
        StringBuilder out = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }
}
