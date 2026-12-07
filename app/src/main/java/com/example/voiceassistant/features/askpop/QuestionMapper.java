package com.example.voiceassistant.features.askpop;

import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Turns an unanswered claim (kind + question text) into the options a pop-up shows. Pure. */
public final class QuestionMapper {
    private QuestionMapper() {}

    static final int MAX_OPTIONS = 6;

    /**
     * The pop-up for a claim, or null when the claim expects no answer. Yes/no and offers get Yes and No; a choice gets the options
     * named in the question ("Which one, Ravi Kumar or Ravi Singh?") or a text box when none can be found; free text gets a text box.
     *
     * @param readBack what will happen on a yes (the full read-back); used only for an outside-effect confirm, default the question
     */
    public static AskPop.Question forClaim(String id, String owner, ConversationState.Kind kind, boolean outsideEffect, String question,
            String readBack, long now) {
        if (kind == null || kind == ConversationState.Kind.NONE || question == null || question.trim().isEmpty()) return null;
        String q = question.trim();
        List<String> options = new ArrayList<>();
        boolean free = false;
        switch (kind) {
            case YES_NO:
                options.addAll(Arrays.asList("Yes", "No"));
                break;
            case CHOICE:
                options.addAll(choices(q));
                if (options.isEmpty()) free = true;
                break;
            default:
                free = true;
        }
        String back = outsideEffect ? (readBack == null || readBack.trim().isEmpty() ? q : readBack.trim()) : "";
        long exp = AskRules.clampExpiry(outsideEffect, 0, now);
        return new AskPop.Question(id, owner, q, options, free, outsideEffect, back, exp);
    }

    /** "Which one, Ravi Kumar or Ravi Singh?" gives [Ravi Kumar, Ravi Singh]; nothing when no list is in the question. */
    public static List<String> choices(String question) {
        List<String> out = new ArrayList<>();
        if (question == null) return out;
        String q = question.trim();
        int end = q.lastIndexOf('?');
        if (end < 0) return out;
        String upto = q.substring(0, end);
        // the last sentence only
        int dot = Math.max(upto.lastIndexOf(". "), upto.lastIndexOf("! "));
        String sentence = dot >= 0 ? upto.substring(dot + 2) : upto;
        String lower = sentence.toLowerCase(Locale.ROOT);
        if (!lower.contains(" or ")) return out;
        // drop a lead-in: "Which one, A or B" / "Which one: A or B"
        int orAt = lower.indexOf(" or ");
        int lead = sentence.lastIndexOf(':');
        int comma = sentence.indexOf(',');
        if (lead < 0 && comma > 0 && sentence.substring(0, comma).toLowerCase(Locale.ROOT).matches("(?:which|what|so|well|please|tell me)\\b.*")) lead = comma;
        String list = lead >= 0 && lead < orAt ? sentence.substring(lead + 1) : sentence;
        String[] parts = list.split("(?i)\\s*,\\s*(?:or\\s+)?|\\s+or\\s+");
        for (String p : parts) {
            String s = p.trim().replaceAll("^(?i)(?:the|a|an)\\s+", "");
            if (s.isEmpty() || s.split("\\s+").length > 4) continue;
            String cap = Character.toUpperCase(s.charAt(0)) + s.substring(1);
            if (!out.contains(cap)) out.add(cap);
        }
        if (out.size() < 2 || out.size() > MAX_OPTIONS) out.clear();
        return out;
    }
}
