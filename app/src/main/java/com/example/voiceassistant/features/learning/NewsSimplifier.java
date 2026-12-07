package com.example.voiceassistant.features.learning;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Explain today's news simply" without the on-device model: headline-speak turned into plain
 * words ("RBI hikes repo rate amid inflation concerns" -> "The Reserve Bank of India raises the
 * repo rate during worries about rising prices"), short forms spelled out, publishers and
 * "live updates" dropped. With the model installed, {@link #aiPrompt} asks it for the same. Pure Java.
 */
public final class NewsSimplifier {
    private NewsSimplifier() {}

    /** Short forms Indian headlines use, spelled out the first time. */
    private static final Map<String, String> SHORT = new LinkedHashMap<>();
    /** Headline words and their everyday equivalents. */
    private static final Map<String, String> PLAIN = new LinkedHashMap<>();

    static {
        SHORT.put("RBI", "the Reserve Bank of India");
        SHORT.put("SC", "the Supreme Court");
        SHORT.put("HC", "the High Court");
        SHORT.put("PM", "the Prime Minister");
        SHORT.put("CM", "the Chief Minister");
        SHORT.put("EC", "the Election Commission");
        SHORT.put("ECI", "the Election Commission");
        SHORT.put("GDP", "the size of the economy");
        SHORT.put("GST", "the goods and services tax");
        SHORT.put("ISRO", "ISRO, India's space agency");
        SHORT.put("IMD", "the weather department");
        SHORT.put("UN", "the United Nations");
        SHORT.put("US", "the US");
        SHORT.put("UK", "the UK");
        SHORT.put("EV", "electric vehicle");
        SHORT.put("EVs", "electric vehicles");
        SHORT.put("IPO", "share sale");
        SHORT.put("FIR", "police complaint");
        SHORT.put("MLA", "state legislator");
        SHORT.put("Sensex", "the Sensex share index");
        SHORT.put("Nifty", "the Nifty share index");

        PLAIN.put("hikes", "raises");
        PLAIN.put("hike", "rise");
        PLAIN.put("slashes", "cuts");
        PLAIN.put("slams", "criticises");
        PLAIN.put("slam", "criticise");
        PLAIN.put("raps", "scolds");
        PLAIN.put("mulls", "is thinking about");
        PLAIN.put("eyes", "aims for");
        PLAIN.put("nod", "approval");
        PLAIN.put("nods", "approves");
        PLAIN.put("probe", "investigation");
        PLAIN.put("probes", "investigates");
        PLAIN.put("curbs", "limits");
        PLAIN.put("amid", "during");
        PLAIN.put("amidst", "during");
        PLAIN.put("vows", "promises");
        PLAIN.put("pledges", "promises");
        PLAIN.put("bags", "wins");
        PLAIN.put("clinches", "wins");
        PLAIN.put("sweeps", "wins everything in");
        PLAIN.put("ousts", "removes");
        PLAIN.put("ousted", "removed");
        PLAIN.put("quits", "resigns from");
        PLAIN.put("spat", "argument");
        PLAIN.put("feud", "long fight");
        PLAIN.put("tussle", "fight");
        PLAIN.put("blaze", "fire");
        PLAIN.put("mishap", "accident");
        PLAIN.put("polls", "elections");
        PLAIN.put("poll", "election");
        PLAIN.put("bypoll", "by-election");
        PLAIN.put("guv", "the Governor");
        PLAIN.put("govt", "the government");
        PLAIN.put("inflation", "rising prices");
        PLAIN.put("plummets", "falls sharply");
        PLAIN.put("plunges", "falls sharply");
        PLAIN.put("soars", "goes up sharply");
        PLAIN.put("surges", "goes up sharply");
        PLAIN.put("rallies", "goes up");
        PLAIN.put("slumps", "falls");
        PLAIN.put("unveils", "shows for the first time");
        PLAIN.put("unveiled", "shown for the first time");
        PLAIN.put("bolsters", "strengthens");
        PLAIN.put("lauds", "praises");
        PLAIN.put("hails", "praises");
        PLAIN.put("nabbed", "caught");
        PLAIN.put("booked", "charged by police");
        PLAIN.put("ink", "sign");
        PLAIN.put("inks", "signs");
        PLAIN.put("pact", "agreement");
        PLAIN.put("deal", "agreement");
        PLAIN.put("sops", "benefits");
        PLAIN.put("fiscal", "government money");
        PLAIN.put("headwinds", "difficulties");
        PLAIN.put("downpour", "heavy rain");
        PLAIN.put("deluge", "flood");
    }

    private static final Pattern PUBLISHER = Pattern.compile("\\s+[-|–—]\\s+[^-|–—]{2,40}$");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\s*[:|-]?\\s*\\b(?:live updates?|live|latest updates?|top updates|watch video|watch|photos|in pics|explained|exclusive|breaking(?: news)?)\\b\\s*[:|-]?\\s*");
    private static final Pattern WORD = Pattern.compile("[A-Za-z][A-Za-z']*");

    /** One headline in plain words, ending in a full stop; "" for an empty one. */
    public static String simplify(String headline) {
        if (headline == null) return "";
        String h = headline.trim();
        h = PUBLISHER.matcher(h).replaceAll("");
        Matcher noise = NOISE.matcher(h);
        StringBuffer sb = new StringBuffer();
        while (noise.find()) noise.appendReplacement(sb, noise.group().matches(".*[:|\\-].*") ? ": " : " ");
        noise.appendTail(sb);
        h = sb.toString().trim();
        h = h.replaceAll("^[:|,\\-\\s]+|[:|,\\-\\s]+$", "");
        h = h.replace("Rs.", "rupees ").replace("Rs ", "rupees ").replace("₹", "rupees ");
        h = h.replaceAll("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*cr\\b", "$1 crore").replaceAll("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*bn\\b", "$1 billion");
        h = h.replaceAll("\\s*:\\s*", ": ").replaceAll("'([^']+)'", "$1").replaceAll("\\s+", " ").trim();
        StringBuilder out = new StringBuilder();
        Matcher m = WORD.matcher(h);
        int last = 0;
        java.util.Set<String> expanded = new java.util.HashSet<>();
        while (m.find()) {
            out.append(h, last, m.start());
            String w = m.group();
            String r = w;
            if (SHORT.containsKey(w) && expanded.add(w)) {
                r = SHORT.get(w);
                // "the" already said before it: "The RBI" -> "The Reserve Bank of India".
                if (r.startsWith("the ") && out.toString().toLowerCase(Locale.ROOT).endsWith("the ")) r = r.substring(4);
            } else if (PLAIN.containsKey(w.toLowerCase(Locale.ROOT))) {
                r = PLAIN.get(w.toLowerCase(Locale.ROOT));
                if (Character.isUpperCase(w.charAt(0)) && m.start() == 0) r = capitalise(r);
            }
            out.append(r);
            last = m.end();
        }
        out.append(h.substring(last));
        String s = capitalise(out.toString().replaceAll("\\s+", " ").trim());
        if (s.isEmpty()) return "";
        return s.matches(".*[.!?]$") ? s : s + ".";
    }

    /** Headlines worth reading: real sentences, no duplicates, at most {@code max}. */
    public static List<String> pick(List<String> headlines, int max) {
        List<String> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String h : headlines) {
            if (h == null || h.split("\\s+").length < 4) continue;
            if (h.toLowerCase(Locale.ROOT).matches(".*\\b(?:quiz|horoscope|photos|watch:|full list|how to)\\b.*")) continue;
            String key = h.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "");
            key = key.length() > 30 ? key.substring(0, 30) : key;
            if (!seen.add(key)) continue;
            out.add(h);
            if (out.size() >= max) break;
        }
        return out;
    }

    /** The spoken English lesson: "Here's today's news, simply. One: ... Two: ...". */
    public static String english(List<String> simple) {
        if (simple.isEmpty()) return "";
        String[] n = {"One", "Two", "Three", "Four"};
        StringBuilder sb = new StringBuilder("Here's today's news in simple words. ");
        for (int i = 0; i < simple.size() && i < n.length; i++) sb.append(n[i]).append(": ").append(simple.get(i)).append(' ');
        return sb.toString().trim();
    }

    public static final String AI_SYSTEM = "You explain news headlines to a busy adult in very simple English, like a kind teacher. "
            + "For each headline write one or two short sentences: what happened and why it matters. No jargon, no opinions, "
            + "do not invent facts that are not in the headline. Number them 1, 2, 3.";

    public static String aiPrompt(List<String> headlines) {
        StringBuilder sb = new StringBuilder("Headlines:\n");
        for (int i = 0; i < headlines.size(); i++) sb.append(i + 1).append(". ").append(headlines.get(i)).append('\n');
        return sb.toString();
    }

    /** The model's numbered answer as separate lines, or empty when it doesn't look right. */
    public static List<String> parseAi(String answer, int expected) {
        List<String> out = new ArrayList<>();
        if (answer == null) return out;
        Matcher m = Pattern.compile("(?m)^\\s*\\d[.)]\\s*(.+?)\\s*$").matcher(answer);
        while (m.find()) {
            String line = m.group(1).replaceAll("\\*+", "").trim();
            if (line.split("\\s+").length >= 4) out.add(line.matches(".*[.!?]$") ? line : line + ".");
        }
        if (out.size() < Math.min(expected, 2)) out.clear();
        return out;
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
