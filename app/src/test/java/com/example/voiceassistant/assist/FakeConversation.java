package com.example.voiceassistant.assist;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A scripted user for conversation tests: records everything Jarvis says and hands the next
 * "user" line to whatever question is pending, like SpeechProcessor does.
 */
public final class FakeConversation implements Conversation {
    private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure",
            "confirm", "go ahead", "do it", "ஆம்", "ஆமா", "சரி", "aama", "sari", "seri", "anuppu");
    private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "stop",
            "வேண்டாம்", "இல்லை");

    public final List<String> said = new ArrayList<>();
    private final Context context;
    private Reply pending;
    private String original;

    public FakeConversation(Context context) {
        this.context = context;
    }

    /**
     * The user says {@code text}; false when no question was waiting or the flow passed it on. Like SpeechProcessor (batch 12), the
     * words are handed over inside ConversationState's delivery bracket as a LIVE utterance, so a yes to a confirm claim permits
     * its one send. No routing gate here (that is the router's; see ConversationRig for it).
     */
    public boolean user(String text) {
        original = text;
        Reply p = pending;
        pending = null;
        if (p == null) return false;
        com.example.voiceassistant.utils.ConversationState state = com.example.voiceassistant.utils.ConversationState.get();
        return state.deliver(state.claimFor(p), text, () -> p.handle(text));
    }

    public String last() {
        return said.isEmpty() ? "" : said.get(said.size() - 1);
    }

    public boolean waiting() {
        return pending != null;
    }

    @Override public Context context() { return context; }
    @Override public boolean tamil() { return false; }
    @Override public String t(String tamil, String english) { return english; }
    // voice V8: tagged replies (ReplyPost.tag, decision 22) are recorded as plain words
    @Override public void reply(String text) { said.add(com.example.voiceassistant.utils.ReplyPost.untag(text)); }

    @Override
    public void say(String text, boolean keepConversation, Runnable after) {
        said.add(com.example.voiceassistant.utils.ReplyPost.untag(text));
        if (after != null) after.run();
    }

    @Override
    public void progress(String text, Runnable afterSpoken) {
        said.add(com.example.voiceassistant.utils.ReplyPost.untag(text));
        if (afterSpoken != null) afterSpoken.run();
    }

    @Override
    public void ask(String question, Reply handler) {
        said.add(com.example.voiceassistant.utils.ReplyPost.untag(question));
        pending = handler;
        com.example.voiceassistant.utils.ConversationState.get().open(handler, question);
    }

    @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
    @Override public String original() { return original; }
    @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
    @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
}
