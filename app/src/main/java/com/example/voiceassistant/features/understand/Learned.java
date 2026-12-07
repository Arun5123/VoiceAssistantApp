package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The user's own ways of saying things: "buzz ravi" taught as "call ravi" (a confirmed "Did you mean" or "no, I meant ...").
 * A phrase that ends in the same words as its command also teaches the beginning ("buzz " -> "call "), so it works for other
 * names. Pure; the store behind it is a one-string interface so tests need no Android.
 */
final class Learned {
    interface Backing {
        String read();

        void write(String json);
    }

    private final Backing backing;
    /** Whole phrases, exact. */
    private final Map<String, String> exact = new LinkedHashMap<>();
    /** Beginnings ("buzz") to what they stand for ("call"). */
    private final Map<String, String> prefixes = new LinkedHashMap<>();
    /** Whole phrasings with open parts ("get {name} on the phone") to the command pattern they stand for ("call {name}"). */
    private final Map<String, String> patterns = new LinkedHashMap<>();

    Learned(Backing backing) {
        this.backing = backing;
        load();
    }

    /** One line per phrase: "E<TAB>phrase<TAB>command" (whole phrase) or "P<TAB>beginning<TAB>meaning". Phrases never contain tabs or newlines. */
    private void load() {
        try {
            String raw = backing == null ? null : backing.read();
            if (raw == null || raw.isEmpty()) return;
            for (String line : raw.split("\n")) {
                String[] f = line.split("\t");
                if (f.length != 3 || f[1].isEmpty() || f[2].isEmpty()) continue;
                if (f[0].equals("E")) exact.put(f[1], f[2]);
                else if (f[0].equals("P")) prefixes.put(f[1], f[2]);
                else if (f[0].equals("T")) patterns.put(f[1], f[2]);
            }
        } catch (RuntimeException e) {
            exact.clear();
            prefixes.clear();
            patterns.clear();
        }
    }

    private void save() {
        if (backing == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : exact.entrySet()) sb.append("E\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            for (Map.Entry<String, String> e : prefixes.entrySet()) sb.append("P\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            for (Map.Entry<String, String> e : patterns.entrySet()) sb.append("T\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
            backing.write(sb.toString());
        } catch (RuntimeException e) {
            // Learning is a convenience; losing a write is not worth a crash.
        }
    }

    static String key(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}'{} ]+", " ").replaceAll("\\s+", " ").trim();
    }

    private static final java.util.regex.Pattern OPEN = java.util.regex.Pattern.compile("\\{(\\w+)\\}");

    /** Remembers a phrasing with open parts: "get {name} on the phone" means "call {name}". */
    synchronized boolean learnPattern(String from, String to) {
        if (com.example.voiceassistant.utils.Secrets.isSecret(from) || com.example.voiceassistant.utils.Secrets.isSecret(to)) return false;
        String f = key(from);
        String t = key(to);
        if (f.isEmpty() || t.isEmpty() || f.equals(t) || !OPEN.matcher(f).find()) return false;
        // every open part of the command must come from the phrase, or it could not be filled
        java.util.regex.Matcher m = OPEN.matcher(t);
        while (m.find()) if (!f.contains("{" + m.group(1) + "}")) return false;
        // at least one fixed word besides the open parts, or it would swallow every sentence
        if (OPEN.matcher(f).replaceAll("").trim().isEmpty()) return false;
        patterns.put(f, t);
        save();
        return true;
    }

    private String applyPattern(String s) {
        for (Map.Entry<String, String> p : patterns.entrySet()) {
            List<String> names = new ArrayList<>();
            StringBuilder re = new StringBuilder("^");
            java.util.regex.Matcher m = OPEN.matcher(p.getKey());
            int at = 0;
            while (m.find()) {
                re.append(java.util.regex.Pattern.quote(p.getKey().substring(at, m.start())));
                re.append("(.+?)");
                names.add(m.group(1));
                at = m.end();
            }
            re.append(java.util.regex.Pattern.quote(p.getKey().substring(at))).append("$");
            java.util.regex.Matcher hit = java.util.regex.Pattern.compile(re.toString()).matcher(s);
            if (!hit.matches()) continue;
            String out = p.getValue();
            for (int i = 0; i < names.size(); i++) out = out.replace("{" + names.get(i) + "}", hit.group(i + 1));
            return out;
        }
        return null;
    }

    /** Remembers that this phrase means this command. Returns false when there is nothing to learn. */
    synchronized boolean learn(String phrase, String command) {
        // BUG-33: a card or login secret is never stored as a learned phrase.
        if (com.example.voiceassistant.utils.Secrets.isSecret(phrase) || com.example.voiceassistant.utils.Secrets.isSecret(command)) return false;
        String p = key(phrase);
        String c = key(command);
        if (p.isEmpty() || c.isEmpty() || p.equals(c) || p.length() > 120 || c.length() > 160) return false;
        String[] pw = p.split(" ");
        String[] cw = c.split(" ");
        int suffix = 0;
        while (suffix < pw.length - 1 && suffix < cw.length - 1 && pw[pw.length - 1 - suffix].equals(cw[cw.length - 1 - suffix])) suffix++;
        int pHead = pw.length - suffix;
        int cHead = cw.length - suffix;
        if (suffix >= 1 && pHead <= 3 && cHead <= 3) {
            prefixes.put(String.join(" ", java.util.Arrays.copyOfRange(pw, 0, pHead)), String.join(" ", java.util.Arrays.copyOfRange(cw, 0, cHead)));
        } else {
            exact.put(p, c);
        }
        save();
        return true;
    }

    /** What the sentence was taught to mean, or null. */
    synchronized String apply(String sentence) {
        String s = key(sentence);
        if (s.isEmpty()) return null;
        String e = exact.get(s);
        if (e != null) return e;
        for (Map.Entry<String, String> p : prefixes.entrySet()) {
            if (s.startsWith(p.getKey() + " ")) return p.getValue() + s.substring(p.getKey().length());
        }
        return applyPattern(s);
    }

    synchronized int size() {
        return exact.size() + prefixes.size() + patterns.size();
    }

    synchronized List<String> examples(int max) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> e : exact.entrySet()) if (out.size() < max) out.add(e.getKey() + " means " + e.getValue());
        for (Map.Entry<String, String> e : prefixes.entrySet()) if (out.size() < max) out.add(e.getKey() + " means " + e.getValue());
        for (Map.Entry<String, String> e : patterns.entrySet()) if (out.size() < max) out.add(e.getKey().replace("{", "").replace("}", "") + " means " + e.getValue().replace("{", "").replace("}", ""));
        return out;
    }

    synchronized void clear() {
        exact.clear();
        prefixes.clear();
        patterns.clear();
        save();
    }
}
