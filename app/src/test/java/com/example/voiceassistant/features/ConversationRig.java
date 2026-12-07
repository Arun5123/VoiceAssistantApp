package com.example.voiceassistant.features;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Batch 12: a scripted user routed like SpeechProcessor.route's first step: the ConversationState gate, then the claim's handler
 * inside the delivery bracket (with a chosen {@link ConversationState.Source}). What the gate releases goes to the feature registry.
 */
public final class ConversationRig implements Conversation {
    private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "go ahead", "do it",
            "send it", "call him", "ஆம்", "ஆமா", "சரி", "aama", "sari");
    private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "வேண்டாம்", "இல்லை", "venam", "illa");

    public final List<String> said = new ArrayList<>();
    public final List<String> routed = new ArrayList<>();
    private final Context context;
    private Reply pending;
    private String original = "";
    public final ConversationState state = ConversationState.get();

    public ConversationRig(Context context) {
        this.context = context;
    }

    /** "owner" (the claim took it), "passed" (the handler gave it back), "released:GATE", "none" (nothing was open). */
    public String user(String text) {
        return user(text, ConversationState.Source.LIVE);
    }

    public String user(String text, ConversationState.Source source) {
        original = text;
        String w = text.toLowerCase(java.util.Locale.ROOT).replaceAll("[.!?]+$", "").trim();
        if (pending == null) return route(w, "none");
        ConversationState.Claim claim = state.claimFor(pending);
        if (claim != null && !claim.legacy) {
            ConversationState.Gate g = state.decide(w, text, x -> FeatureRegistry.matchesAny(x));
            if (g != ConversationState.Gate.OWNER) {
                pending = null;
                if (g == ConversationState.Gate.STOP) {
                    ConversationState.Line line = state.stopLine(claim);
                    said.add(line != null ? line.english : "(goodbye)");
                    return "released:" + g;
                }
                return route(w, "released:" + g);
            }
        }
        Reply p = pending;
        pending = null;
        boolean[] took = {false};
        state.withSource(source, () -> took[0] = state.deliver(state.claimFor(p), w, () -> p.handle(w)));
        return took[0] ? "owner" : route(w, "passed");
    }

    private String route(String w, String outcome) {
        routed.add(w);
        return outcome;
    }

    public boolean waiting() { return pending != null; }

    public String last() { return said.isEmpty() ? "" : said.get(said.size() - 1); }

    @Override public Context context() { return context; }
    @Override public boolean tamil() { return false; }
    @Override public String t(String tamil, String english) { return english; }
    @Override public void reply(String text) { said.add(text); }
    @Override public void say(String text, boolean keep, Runnable after) { said.add(text); if (after != null) after.run(); }
    @Override public void progress(String text, Runnable after) { said.add(text); if (after != null) after.run(); }

    @Override
    public void ask(String question, Reply handler) {
        said.add(question);
        pending = handler;
        state.open(handler, question);
    }

    @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
    @Override public String original() { return original; }
    @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
    @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
}
