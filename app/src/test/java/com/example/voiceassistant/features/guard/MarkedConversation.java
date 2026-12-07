package com.example.voiceassistant.features.guard;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A scripted user like FakeConversation that also records, for each line, whether it was said as a safety reply
 * ({@link SafetyMark#active()}), which is what SpeechProcessor.speak uses to skip "speak simply" trimming; and exposes the
 * open question so the tests can hand it to {@link SafetyRouter#answerFirst} as SpeechProcessor does.
 */
public final class MarkedConversation implements Conversation {
    private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "ஆம்", "சரி");
    private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "stop", "வேண்டாம்", "இல்லை");

    public final List<String> said = new ArrayList<>();
    public final List<Boolean> marked = new ArrayList<>();
    public Reply pending;
    /** Whether the open question was asked by a safety flow (SpeechProcessor.askFor keeps the same). */
    public boolean pendingIsSafety;
    private final Context context;
    private String original;

    public MarkedConversation(Context context) {
        this.context = context;
    }

    /** The answer goes to the open question the plain way (an ordinary pending dispatch, no mark). */
    public boolean user(String text) {
        original = text;
        Reply p = pending;
        pending = null;
        return p != null && p.handle(text);
    }

    /** The answer goes through the safety band first, as SpeechProcessor.safetyFirst does it. */
    public boolean userThroughSafety(String text) {
        original = text;
        Reply p = pending;
        boolean safety = pendingIsSafety;
        pending = null;
        return SafetyRouter.answerFirst(this, text, text, safety ? p : null, text);
    }

    public String last() {
        return said.isEmpty() ? "" : said.get(said.size() - 1);
    }

    public boolean lastMarked() {
        return !marked.isEmpty() && marked.get(marked.size() - 1);
    }

    private void add(String text) {
        said.add(text);
        marked.add(SafetyMark.active());
    }

    @Override public Context context() { return context; }
    /** Replies in Tamil when set. */
    public boolean tamil;

    @Override public boolean tamil() { return tamil; }
    @Override public String t(String ta, String english) { return tamil ? ta : english; }
    @Override public void reply(String text) { add(text); }

    @Override
    public void say(String text, boolean keepConversation, Runnable after) {
        add(text);
        if (after != null) after.run();
    }

    @Override
    public void progress(String text, Runnable afterSpoken) {
        add(text);
        if (afterSpoken != null) afterSpoken.run();
    }

    @Override
    public void ask(String question, Reply handler) {
        add(question);
        pending = handler;
        pendingIsSafety = SafetyMark.active();
    }

    @Override public void launchAndEnd(boolean launched, String message) { add(message); }
    @Override public String original() { return original; }
    @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
    @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
}
