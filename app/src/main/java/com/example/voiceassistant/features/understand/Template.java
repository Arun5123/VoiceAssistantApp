package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One thing a person can ask, as the exact command the app already understands ({@link #canonical}, with {slots}) and several
 * natural ways of asking it. {@link #safe} templates only read or compute, so a very close match may run at once; everything
 * else (anything that sends, calls, pays, deletes, saves or changes something) is only ever proposed with "Did you mean".
 */
final class Template {
    private static final Pattern SLOT = Pattern.compile("\\{([a-z]+)\\}");

    /** The help-catalogue phrase this behaves like (for tests), or null. */
    final String ref;
    final String canonical;
    final boolean safe;
    /** Answered by the router's own built-in commands, not by a registered feature. */
    final boolean builtin;
    final List<Variant> variants = new ArrayList<>();

    static final class Tok {
        final String concept;
        final double weight;
        final boolean required;

        Tok(String concept, double weight, boolean required) {
            this.concept = concept;
            this.weight = weight;
            this.required = required;
        }
    }

    static final class Variant {
        final String text;
        final List<Tok> tokens = new ArrayList<>();
        final List<String> slots = new ArrayList<>();
        double weight;

        Variant(String text) {
            this.text = text;
            for (String raw : text.split("\\s+")) {
                Matcher m = SLOT.matcher(raw);
                if (m.matches()) {
                    slots.add(m.group(1));
                    continue;
                }
                boolean required = raw.startsWith("+");
                for (String w : Lexicon.words(raw.replace("+", ""))) {
                    double wt = Lexicon.weight(w);
                    if (wt <= 0) continue;
                    tokens.add(new Tok(Lexicon.concept(w), wt, required));
                    weight += wt;
                }
            }
        }
    }

    Template(String ref, String canonical, String flags, String... variants) {
        this.ref = ref;
        this.canonical = canonical;
        this.safe = flags.contains("s");
        this.builtin = flags.contains("b");
        for (String v : variants) this.variants.add(new Variant(v));
        // The canonical wording is itself one way of asking.
        this.variants.add(new Variant(canonical));
    }

    /** Fills the canonical command with the values found for its slots; null when one is missing. */
    String fill(Map<String, String> values) {
        Matcher m = SLOT.matcher(canonical);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String v = values.get(m.group(1));
            if (v == null || v.isEmpty()) return null;
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** The sample values tests use to build a command from a template. */
    static Map<String, String> samples() {
        Map<String, String> s = new LinkedHashMap<>();
        s.put("name", "ravi");
        s.put("co", "tcs");
        s.put("thing", "rice");
        s.put("place", "london");
        s.put("text", "i will be late");
        s.put("num", "10");
        s.put("amt", "5000");
        s.put("pct", "18");
        s.put("yrs", "10");
        s.put("time", "6 am");
        return s;
    }
}
