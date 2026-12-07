package com.example.voiceassistant.features.readaloud;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A short extractive summary of a long message or email, on the phone and without a model: the
 * sentences that carry the asks ("can you send…", "please…"), numbers and amounts, dates and times,
 * and the words the text keeps coming back to, kept in their original order. Greetings and
 * sign-offs are left out. Pure.
 */
final class Summariser {
    private Summariser() {}

    static final int SENTENCES = 3;

    private static final Pattern ASK = Pattern.compile("(?i)\\?|\\b(?:please|pls|plz|kindly|can you|could you|would you|will you|"
            + "let me know|need(?:s|ed)? (?:you|to)|must|have to|has to|make sure|don't forget|do not forget|remember to|"
            + "request|confirm|reply|call me|asap|urgent|important|deadline|due|by (?:today|tonight|tomorrow|monday|tuesday|"
            + "wednesday|thursday|friday|saturday|sunday|eod|end of))\\b");
    private static final Pattern NUMBER = Pattern.compile("(?i)(?:₹|rs\\.?|inr|\\$)\\s?\\d|\\d[\\d,]*(?:\\.\\d+)?\\s?(?:rupees|lakh|lakhs|crore|k|%|percent)\\b|\\b\\d{2,}\\b");
    private static final Pattern DATE = Pattern.compile("(?i)\\b(?:today|tonight|tomorrow|yesterday|monday|tuesday|wednesday|thursday|friday|"
            + "saturday|sunday|next week|this week|weekend|morning|evening|afternoon|noon|midnight|"
            + "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|"
            + "nov(?:ember)?|dec(?:ember)?|\\d{1,2}(?::\\d{2})?\\s?(?:am|pm)|\\d{1,2}[/-]\\d{1,2}(?:[/-]\\d{2,4})?|\\d{1,2}(?:st|nd|rd|th))\\b");
    private static final Pattern FILLER = Pattern.compile("(?i)^(?:hi|hello|hey|dear|good (?:morning|afternoon|evening)|hope (?:you|this|all)|"
            + "how are you|thanks|thank you|regards|best|warm regards|kind regards|cheers|sincerely|yours|ok|okay|"
            + "sent from|i hope)\\b[^.?!]{0,40}[.!?]?$");
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(("a an the is are was were be been of in on at to for from by "
            + "with and or but it its this that these those as than then also into he she they we you i my your his her their our not "
            + "no so if do does did can could will would should has have had about more most such which who what just very really "
            + "me him them us am there here").split(" ")));

    /** Up to {@code n} key sentences in their original order; the whole text when it is already short. */
    static String summarise(String text, int n) {
        List<String> sentences = TextChunker.sentences(text);
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < sentences.size(); i++) {
            if (!FILLER.matcher(sentences.get(i)).matches()) candidates.add(i);
        }
        if (candidates.isEmpty()) return String.join(" ", sentences);
        if (candidates.size() <= n) return join(sentences, candidates);

        Map<String, Integer> freq = new HashMap<>();
        for (int i : candidates) for (String w : words(sentences.get(i))) freq.merge(w, 1, Integer::sum);
        double[] score = new double[sentences.size()];
        for (int k = 0; k < candidates.size(); k++) {
            int i = candidates.get(k);
            String s = sentences.get(i);
            List<String> ws = words(s);
            double topical = 0;
            for (String w : ws) topical += freq.get(w) - 1;
            score[i] = ws.isEmpty() ? 0 : topical / Math.sqrt(ws.size());
            if (ASK.matcher(s).find()) score[i] += 3;
            if (NUMBER.matcher(s).find()) score[i] += 2;
            if (DATE.matcher(s).find()) score[i] += 2;
            if (k == 0) score[i] += 1.5; // the opening usually says what it's about
            if (TextChunker.wordCount(s) < 4) score[i] -= 2;
        }
        List<Integer> order = new ArrayList<>(candidates);
        order.sort((a, b) -> score[b] != score[a] ? Double.compare(score[b], score[a]) : Integer.compare(a, b));
        List<Integer> keep = new ArrayList<>(order.subList(0, n));
        keep.sort(Integer::compare);
        return join(sentences, keep);
    }

    static String summarise(String text) {
        return summarise(text, SENTENCES);
    }

    private static String join(List<String> sentences, List<Integer> idx) {
        StringBuilder sb = new StringBuilder();
        for (int i : idx) sb.append(sb.length() > 0 ? " " : "").append(sentences.get(i));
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
