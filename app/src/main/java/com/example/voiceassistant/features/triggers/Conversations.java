package com.example.voiceassistant.features.triggers;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.util.function.Predicate;

/** Small {@link Conversation} adapters so existing features can be reused from here. */
final class Conversations {
    private Conversations() {}

    /**
     * Runs a feature with nobody listening, as when the car connects: its question is answered "yes"
     * (the user already agreed when setting up car mode) and its last words are kept instead of spoken.
     * Nothing it says is spoken and nothing it would open is opened.
     */
    static final class Headless implements Conversation {
        private final Context context;
        private final boolean tamil;
        String last = "";
        boolean answeredYes;

        Headless(Context context) {
            this.context = context.getApplicationContext();
            this.tamil = Jarvis.tamil(this.context);
        }

        @Override public Context context() { return context; }
        @Override public boolean tamil() { return tamil; }
        @Override public String t(String ta, String en) { return tamil ? ta : en; }
        @Override public void reply(String text) { last = text; }
        @Override public void say(String text, boolean keep, Runnable after) { last = text; } // never runs "after" (it opens settings)
        @Override public void progress(String text, Runnable afterSpoken) { if (afterSpoken != null) afterSpoken.run(); }
        @Override public void ask(String question, Reply handler) {
            answeredYes = true;
            handler.handle("yes");
        }
        @Override public void launchAndEnd(boolean launched, String message) { last = message; }
        @Override public String original() { return ""; }
        @Override public boolean isYes(String reply) { return "yes".equals(reply); }
        @Override public boolean isNo(String reply) { return false; }
    }

    /**
     * Passes everything through to the real conversation, except that a final {@code reply} first goes
     * to {@code onReply}; when that returns true it has taken over (and must reply itself).
     */
    static final class Chain implements Conversation {
        private final Conversation base;
        private final Predicate<String> onReply;

        Chain(Conversation base, Predicate<String> onReply) {
            this.base = base;
            this.onReply = onReply;
        }

        @Override public Context context() { return base.context(); }
        @Override public boolean tamil() { return base.tamil(); }
        @Override public String t(String ta, String en) { return base.t(ta, en); }
        @Override public void reply(String text) {
            if (!onReply.test(text)) base.reply(text);
        }
        @Override public void say(String text, boolean keep, Runnable after) { base.say(text, keep, after); }
        @Override public void progress(String text, Runnable afterSpoken) { base.progress(text, afterSpoken); }
        @Override public void ask(String question, Reply handler) { base.ask(question, handler); }
        @Override public void launchAndEnd(boolean launched, String message) { base.launchAndEnd(launched, message); }
        @Override public String original() { return base.original(); }
        @Override public boolean isYes(String reply) { return base.isYes(reply); }
        @Override public boolean isNo(String reply) { return base.isNo(reply); }
    }
}
