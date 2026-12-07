package com.example.voiceassistant.features.screen;

import com.example.voiceassistant.answers.SentenceRanker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Turning screen text into something to read aloud, and a short extractive summary. */
final class ScreenText {
    private ScreenText() {}

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(("a an the is are was were be been of in on at to for "
            + "from by with and or but it its this that these those as than then also into he she they we you i my your his her "
            + "their our not no so if do does did can could will would should has have had about more most such which who what").split(" ")));

    /** Screen labels joined into sentences: "Home", "Share" and other short buttons are left out. */
    static String join(List<String> texts) {
        StringBuilder sb = new StringBuilder();
        for (String t : texts) {
            String s = t.trim();
            if (s.split("\\s+").length < 3 && !s.matches(".*[.!?]$")) continue; // buttons, tabs, icons
            if (sb.length() > 0) sb.append(sb.charAt(sb.length() - 1) == '.' ? " " : ". ");
            sb.append(s);
        }
        return sb.toString();
    }

    /** Where to stop a spoken part: at a sentence end near {@code max} characters. */
    static int cut(String text, int start, int max) {
        int end = Math.min(text.length(), start + max);
        if (end == text.length()) return end;
        int dot = Math.max(text.lastIndexOf(". ", end), text.lastIndexOf("? ", end));
        return dot > start + max / 2 ? dot + 1 : end;
    }

    /** The {@code n} sentences that carry the page's most frequent words, in their original order. */
    static String summary(String text, int n) {
        List<String> sentences = SentenceRanker.sentences(text);
        if (sentences.size() <= n) return String.join(" ", sentences);
        Map<String, Integer> freq = new HashMap<>();
        for (String s : sentences) for (String w : words(s)) freq.merge(w, 1, Integer::sum);
        double[] score = new double[sentences.size()];
        for (int i = 0; i < sentences.size(); i++) {
            List<String> ws = words(sentences.get(i));
            for (String w : ws) score[i] += freq.get(w);
            score[i] = ws.isEmpty() ? 0 : score[i] / Math.sqrt(ws.size()) * (i == 0 ? 1.2 : 1.0); // the opening usually matters
        }
        Integer[] order = new Integer[sentences.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Double.compare(score[b], score[a]));
        boolean[] keep = new boolean[sentences.size()];
        for (int i = 0; i < n; i++) keep[order[i]] = true;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sentences.size(); i++) if (keep[i]) sb.append(sb.length() > 0 ? " " : "").append(sentences.get(i));
        return sb.toString();
    }

    private static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (w.length() > 2 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }
}
