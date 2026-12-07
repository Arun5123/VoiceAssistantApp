package com.example.voiceassistant.features.meds;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the medicine-refill commands (pure Java): "I have 30 tablets of Metformin", "I have 30
 * Metformin tablets left", "I refilled Metformin, 60 tablets", "I bought 60 tablets of Metformin",
 * "how many Metformin tablets are left", "when do I need to refill my Metformin", "my medicine
 * stock", "my pharmacy is Apollo, 98765 43210" ("... on WhatsApp"), "who is my pharmacy", "message
 * the pharmacy", "order my Metformin", "stop counting my Metformin tablets". Dosage, price and
 * safety questions ("how many tablets of Dolo can I take") stay with the web answers.
 */
final class RefillParser {
    private RefillParser() {}

    enum Kind { STOCK_SET, REFILL, STOCK_ASK, PHARMACY_SET, PHARMACY_ASK, ORDER, STOCK_STOP }

    static final class Cmd {
        final Kind kind;
        /** The medicine as said (or the saved name it matched), null when not said. */
        final String name;
        /** Tablets said, -1 when not said. */
        final int count;
        /** REFILL: "now I have 60" is the new total, not 60 more. */
        boolean total;
        /** PHARMACY_SET: the pharmacy's name, number ("" when not said) and whether it's on WhatsApp. */
        String pharmacy;
        String number = "";
        boolean whatsapp;

        Cmd(Kind kind, String name, int count) {
            this.kind = kind;
            this.name = name == null || name.trim().isEmpty() ? null : name.trim();
            this.count = count;
        }
    }

    private static final String UNIT = "(?:tablets?|pills?|capsules?|caps)";
    private static final String HAVE = "(?:i (?:have|got|still have|now have|have got)|i've got|ive got|i've|ive|there are|there're|"
            + "now i have|we have|i only have)";
    private static final String ABOUT = "(?:only |just |about |around |roughly )?";
    private static final String LEFT = "(?: (?:left|remaining|at home|with me|now))*";

    private static final Pattern NOT_OURS = Pattern.compile("\\b(?:should|can i|could i|safe|side effects?|dosage|overdose|price|cost|"
            + "how much does|remind|habit|expense|spent|rupees?)\\b");
    private static final Pattern PHARMACY_WORD = Pattern.compile("\\b(?:pharmacy|pharmacist|chemist|medical shop|medical store|medicals)\\b");

    private static final Pattern SET_OF = Pattern.compile("^" + HAVE + " " + ABOUT + "(\\d{1,4}) (?:more )?" + UNIT + LEFT
            + " of (?:my |the )?(.+?)" + LEFT + "$");
    private static final Pattern SET_NAMED = Pattern.compile("^" + HAVE + " " + ABOUT + "(\\d{1,4}) (?:of )?(?:my |the )?(.+?) " + UNIT + LEFT + "$");
    private static final Pattern SET_BARE = Pattern.compile("^" + HAVE + " " + ABOUT + "(\\d{1,4}) " + UNIT + LEFT + "$");
    private static final Pattern SET_STOCK = Pattern.compile("^(?:set |update |change )?(?:my |the )?(.+?) (?:stock|count|tablet count) "
            + "(?:is|to|as) (\\d{1,4})(?: " + UNIT + ")?$");

    private static final String REFILL_VERB = "(?:refilled|restocked|re-stocked|bought|got|picked up|purchased|collected|received)";
    private static final Pattern REFILL_COUNT_OF = Pattern.compile("^(?:i |i've |ive |i have |we )?(?:just )?" + REFILL_VERB
            + " (?:another |a new )?(\\d{1,4}) (?:more |new )?" + UNIT + " of (?:my |the )?(.+)$");
    private static final Pattern REFILL_NAME = Pattern.compile("^(?:i |i've |ive |i have |we )?(?:just )?" + REFILL_VERB
            + "(?: (?:a refill of|a new strip of|more|new|the|a fresh stock of))? (?:my |the )?(.+?)"
            + "(?: (?:with |and |now i have |i have |i've got |got |so )?(?:(now) )?(\\d{1,4}) (?:more |new )?" + UNIT + "(?: in total| total| now)?)?$");
    private static final Pattern REFILL_WORD = Pattern.compile("\\b(?:refill(?:ed)?|restock(?:ed)?)\\b");
    private static final Pattern TOTAL = Pattern.compile("\\b(?:now i have|now have|in total|total|altogether)\\b");

    private static final Pattern ASK_COUNT = Pattern.compile("\\bhow many (?:(.+?) )?" + UNIT + "(?: of (?:my |the )?(.+?))?"
            + " (?:do i have |have i got |are |is |do i still have |are there )?(?:left|remaining)\\b");
    private static final Pattern ASK_MUCH = Pattern.compile("\\bhow much (?:of )?(?:my |the )?(.+?) (?:do i have |is |have i got )?(?:left|remaining)\\b");
    private static final Pattern ASK_WHEN = Pattern.compile("\\bwhen (?:do|should|will|must) i (?:need to )?(?:refill|reorder|re-order|restock|buy more|"
            + "order more|run out of)(?: (?:my |the )?(.+?))?$");
    private static final Pattern ASK_LOW = Pattern.compile("\\b(?:(?:my |the )?(?:medicine|medicines|tablet|tablets|pill|pills) (?:stock|count|supply)|"
            + "which (?:medicines|tablets|pills) are (?:running )?low|am i running (?:low|out) (?:of|on) (?:my |the )?(.+)$|"
            + "(?:is|are) (?:my |the )?(.+?) running (?:low|out))\\b");

    private static final Pattern PHARMACY_SET = Pattern.compile("^(?:my |the )?(?:pharmacy|chemist|medical shop|medical store|medicals)"
            + "(?:'s)?(?: (?:name|number|contact|phone number|whatsapp number))? is (.+)$"
            + "|^(?:save|set|use|remember|add) (.+?) as my (?:pharmacy|chemist|medical shop|medical store)$");
    private static final Pattern PHARMACY_ASK = Pattern.compile("^(?:who|which|what) is my (?:pharmacy|chemist|medical shop|medical store)"
            + "(?: number)?$|^(?:what's|whats) my (?:pharmacy|chemist|medical shop)(?:'s)?(?: number)?$");
    private static final Pattern ORDER_PHARMACY = Pattern.compile("\\b(?:message|text|whatsapp|msg|sms|tell|ask|contact|write to)"
            + " (?:my |the )?(?:pharmacy|pharmacist|chemist|medical shop|medical store|medicals)(?: (?:for|about) (?:my |the )?(.+))?$");
    private static final Pattern ORDER = Pattern.compile("^(?:please )?(?:order|reorder|re-order)(?: more)? (?:my |the )?(.+?)"
            + "(?: from (?:my |the )?(?:pharmacy|chemist|medical shop|medical store|medicals))?$");
    private static final Pattern STOP = Pattern.compile("^(?:please )?(?:stop|don't|dont|no need to keep) (?:counting|tracking) (?:my |the )?(.+?)"
            + " (?:" + UNIT + "|stock|count|supply)$|^(?:please )?stop counting (?:my |the )?(.+)$");

    private static final Pattern NUMBER = Pattern.compile("\\+?\\d[\\d ]{6,16}\\d");
    private static final Pattern WHATSAPP = Pattern.compile("\\b(?:on|via|through|in|by) whatsapp\\b|\\bwhatsapp\\b");
    private static final Pattern MED = Pattern.compile("\\b(?:" + MedsParser.MED_WORDS + ")\\b");

    /** The command, or null when it isn't a refill command. {@code known}: the saved medicine names. */
    static Cmd parse(String command, Collection<String> known) {
        if (command == null) return null;
        String c = digits(command.toLowerCase(Locale.ROOT).trim().replaceAll("[,!?]", " ").replaceAll("\\s+", " ")).trim();
        if (c.isEmpty()) return null;

        Matcher m = PHARMACY_ASK.matcher(c);
        if (m.find()) return new Cmd(Kind.PHARMACY_ASK, null, -1);
        m = PHARMACY_SET.matcher(c);
        if (m.find()) return pharmacy(m.group(1) != null ? m.group(1) : m.group(2));
        m = ORDER_PHARMACY.matcher(c);
        if (m.find()) return new Cmd(Kind.ORDER, cleanName(m.group(1), known), -1);

        if (NOT_OURS.matcher(c).find()) return null;
        String knownName = MedsParser.knownIn(c, known);

        m = STOP.matcher(c);
        if (m.find()) {
            String n = name(m.group(1) != null ? m.group(1) : m.group(2), known);
            return n == null ? null : new Cmd(Kind.STOCK_STOP, n, -1);
        }
        m = SET_OF.matcher(c);
        if (m.find()) return named(Kind.STOCK_SET, m.group(2), number(m.group(1)), known);
        m = SET_NAMED.matcher(c);
        if (m.find()) return named(Kind.STOCK_SET, m.group(2), number(m.group(1)), known);
        m = SET_BARE.matcher(c);
        if (m.find()) return new Cmd(Kind.STOCK_SET, null, number(m.group(1)));
        m = SET_STOCK.matcher(c);
        if (m.find() && (knownName != null || MED.matcher(c).find())) return named(Kind.STOCK_SET, m.group(1), number(m.group(2)), known);

        m = REFILL_COUNT_OF.matcher(c);
        if (m.find()) {
            Cmd r = named(Kind.REFILL, m.group(2), number(m.group(1)), known);
            if (r != null) r.total = TOTAL.matcher(c).find();
            return r;
        }
        m = REFILL_NAME.matcher(c);
        if (m.find()) {
            boolean refillVerb = REFILL_WORD.matcher(c).find();
            // "I got my salary", "I bought milk": only a saved medicine, a refill word or a tablet count makes it ours
            if (knownName != null || refillVerb || m.group(3) != null) {
                Cmd r = named(Kind.REFILL, m.group(1), m.group(3) == null ? -1 : number(m.group(3)), known);
                if (r != null) {
                    r.total = m.group(2) != null || TOTAL.matcher(c).find();
                    return r;
                }
            }
        }

        m = ASK_COUNT.matcher(c);
        if (m.find()) return new Cmd(Kind.STOCK_ASK, cleanName(m.group(2) != null ? m.group(2) : m.group(1), known), -1);
        m = ASK_WHEN.matcher(c);
        if (m.find()) return new Cmd(Kind.STOCK_ASK, cleanName(m.group(1), known), -1);
        m = ASK_LOW.matcher(c);
        if (m.find()) {
            String said = m.group(1) != null ? m.group(1) : m.group(2);
            if (said != null && knownName == null && !MED.matcher(said).find()) return null; // "am I running out of milk"
            return new Cmd(Kind.STOCK_ASK, cleanName(said, known), -1);
        }
        m = ASK_MUCH.matcher(c);
        if (m.find() && (knownName != null || MED.matcher(m.group(1)).find())) {
            return new Cmd(Kind.STOCK_ASK, cleanName(m.group(1), known), -1);
        }
        m = ORDER.matcher(c);
        if (m.find() && (knownName != null || MED.matcher(m.group(1)).find())) {
            return new Cmd(Kind.ORDER, cleanName(m.group(1), known), -1);
        }
        return null;
    }

    private static Cmd pharmacy(String rest) {
        Cmd p = new Cmd(Kind.PHARMACY_SET, null, -1);
        String r = rest == null ? "" : rest;
        Matcher n = NUMBER.matcher(r);
        if (n.find()) {
            p.number = n.group().replace(" ", "");
            r = r.substring(0, n.start()) + " " + r.substring(n.end());
        }
        p.whatsapp = WHATSAPP.matcher(r).find();
        r = WHATSAPP.matcher(r).replaceAll(" ");
        r = r.replaceAll("\\b(?:and )?(?:their |the |its |his |her )?(?:phone |mobile |contact )?(?:number|no)(?: is)?\\b", " ")
                .replaceAll("\\b(?:called|named|the one|it's|its|is)\\b", " ")
                .replaceAll("\\s+", " ").trim()
                .replaceAll("^(?:and|at|on)\\s+|\\s+(?:and|at|on)$", "").trim();
        p.pharmacy = r.isEmpty() ? null : r;
        if (p.pharmacy == null && p.number.isEmpty()) return null;
        return p;
    }

    /** A command with a medicine name that must look like one (a saved name, or short and not a sentence). */
    private static Cmd named(Kind kind, String said, int count, Collection<String> known) {
        String n = name(said, known);
        if (n == null) return null;
        return new Cmd(kind, n, count);
    }

    /** The saved name the words mention, else the words cleaned up; null when it can't be a medicine name. */
    static String name(String said, Collection<String> known) {
        String n = cleanName(said, known);
        if (n == null) return null;
        if (MedsParser.knownIn(" " + n + " ", known) != null) return n;
        int words = n.split("\\s+").length;
        if (words > 4 || n.matches(".*\\b(?:i|you|we|they|is|are|was|for|to|from|money|salary|milk|food|groceries)\\b.*")) return null;
        return n;
    }

    private static String cleanName(String said, Collection<String> known) {
        if (said == null) return null;
        String s = said.toLowerCase(Locale.ROOT).trim();
        String k = MedsParser.knownIn(s, known);
        if (k != null) return k;
        s = s.replaceAll("\\b(?:left|remaining|more|today|now|please|again|from (?:my |the )?(?:pharmacy|chemist|medical shop)|"
                        + "do i have|have i got|for me)\\b", " ")
                .replaceAll("\\b(?:tablets?|pills?|capsules?|caps|medicines?|medications?|meds|stock|count|supply|strips?)\\b", " ")
                .replaceAll("\\s+", " ").trim()
                .replaceAll("^(?:my|the|of|of my|all my|all|some)\\s+", "").replaceAll("\\s+(?:of|and|with)$", "").trim();
        if (s.isEmpty() || s.matches("(?:my|the|all|of|them|it|these|those)")) return null;
        return s;
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (RuntimeException e) {
            return -1;
        }
    }

    // ------------------------------------------------------------------ number words

    private static final Map<String, Integer> SMALL = new HashMap<>();
    private static final Map<String, Integer> TENS = new HashMap<>();

    static {
        String[] u = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
                "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < u.length; i++) SMALL.put(u[i], i);
        String[] t = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < t.length; i++) TENS.put(t[i], 20 + 10 * i);
    }

    private static final Pattern WORDS = Pattern.compile("\\b(?:(?:a |one |two |three )?hundred(?: and)? )?"
            + "(?:(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)(?:[ -](one|two|three|four|five|six|seven|eight|nine))?|"
            + "(zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen))"
            + "(?= (?:more |new )?(?:tablets?|pills?|capsules?|caps)\\b)|\\b(?:a |one )?hundred(?= (?:tablets?|pills?|capsules?)\\b)");

    /** "thirty tablets" -> "30 tablets", "a hundred and twenty pills" -> "120 pills" (only before a tablet word). */
    static String digits(String c) {
        Matcher m = WORDS.matcher(c);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            String w = m.group();
            int value = 0;
            Matcher h = Pattern.compile("^(?:(a|one|two|three) )?hundred").matcher(w);
            if (h.find()) value = 100 * (h.group(1) == null || h.group(1).equals("a") ? 1 : SMALL.get(h.group(1)));
            if (m.group(1) != null) value += TENS.get(m.group(1)) + (m.group(2) == null ? 0 : SMALL.get(m.group(2)));
            else if (m.group(3) != null) value += SMALL.get(m.group(3));
            out.append(c, last, m.start()).append(value);
            last = m.end();
        }
        return out.append(c.substring(last)).toString();
    }
}
