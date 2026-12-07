package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.answers.SentenceRanker;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The sanity gate in front of an encyclopedia answer (batch 12, decision 16 part 4): a disambiguation page ("Enough may refer
 * to:") or an article that shares next to no words with the question is not read out; the assistant says it is not sure
 * and offers a Google search instead. Pure Java.
 */
public final class WikiGate {
    private WikiGate() {}

    private static final Pattern DISAMBIGUATION = Pattern.compile(
            "(?i)\\b(?:may|can|might|could)\\s+(?:also\\s+)?refer\\s+to\\b|\\bmost\\s+commonly\\s+refers?\\s+to\\b|\\bis\\s+a\\s+disambiguation\\s+page\\b"
                    + "|பின்வருவனவற்றைக்\\s+குறிக்கலாம்|பின்வருவனவற்றைக்\\s+குறிக்கும்|பல\\s+பொருள்|தெளிவுப்படுத்தல்");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");

    /** True for the lead of a disambiguation page. */
    public static boolean isDisambiguation(String title, String lead) {
        if (lead == null) return false;
        String head = lead.length() > 400 ? lead.substring(0, 400) : lead;
        if (DISAMBIGUATION.matcher(head).find()) return true;
        return title != null && title.toLowerCase(Locale.ROOT).contains("(disambiguation)");
    }

    /** True when next to none of the question's keywords appear in the article's title or lead. */
    public static boolean noOverlap(List<String> keywords, String title, String lead) {
        if (keywords == null || keywords.isEmpty()) return false;
        Set<String> words = new HashSet<>();
        String head = lead == null ? "" : lead.length() > 500 ? lead.substring(0, 500) : lead;
        String all = ((title == null ? "" : title) + " " + head).toLowerCase(Locale.ROOT);
        Matcher m = WORD.matcher(all);
        while (m.find()) words.add(SentenceRanker.stem(m.group()));
        // "wifi" against "Wi-Fi": the same letters with the punctuation taken out count as a match
        String squeezed = all.replaceAll("[^\\p{L}\\p{N}]", "");
        int hits = 0;
        for (String k : keywords) if (words.contains(SentenceRanker.stem(k)) || k.length() >= 4 && squeezed.contains(k)) hits++;
        return hits == 0 || (keywords.size() >= 5 && hits * 5 < keywords.size());
    }

    /** The article must not be read out. */
    public static boolean unsure(List<String> keywords, String title, String lead) {
        return isDisambiguation(title, lead) || noOverlap(keywords, title, lead);
    }

    /** What is asked instead. */
    public static String ask(boolean tamil) {
        return tamil ? "எனக்குத் தெரியவில்லை, கூகிளில் தேடட்டுமா?" : "I'm not sure, shall I search Google?";
    }
}
