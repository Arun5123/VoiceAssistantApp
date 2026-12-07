package com.example.voiceassistant.utils;

import android.content.Context;

/** What a multi-step voice flow (notifications, messaging, email, calendar) can do with the user. */
public interface Conversation {
    /** Waits for the user's next utterance. */
    interface Reply {
        /** Returns false when the utterance isn't an answer and should run as a new command. */
        boolean handle(String reply);
    }

    Context context();

    /** Whether the current reply should be in Tamil. */
    boolean tamil();

    String t(String tamil, String english);

    /** Speaks and keeps listening for a follow-up (adds "Anything else, sir?"). */
    void reply(String text);

    /** Speaks; keepConversation=false closes the conversation. {@code after} runs once speech ends. */
    void say(String text, boolean keepConversation, Runnable after);

    /**
     * Says what is happening ("Checking your inbox...") while work goes on in the background. The
     * microphone stays off until the next reply, so nothing is misheard meanwhile.
     * {@code afterSpoken} (may be null) runs once this has been said.
     */
    void progress(String text, Runnable afterSpoken);

    /** Speaks a question and routes the next utterance to {@code handler}. */
    void ask(String question, Reply handler);

    /**
     * Batch 12 (decision 5): the same, as a declared claim on the next utterance: who owns it, what kind of answer it expects,
     * when it expires. The router clears it for stop / cancel / the time / the date / who are you / another feature's command,
     * on lock, call and app switch. Use {@link ConversationState.Spec#confirm} before any outside effect (decision 6).
     */
    default void ask(String question, Reply handler, ConversationState.Spec claim) {
        ConversationState.get().prepare(claim);
        ask(question, handler);
    }

    /** Reports an app launch: success closes the conversation, failure apologises. */
    void launchAndEnd(boolean launched, String message);

    /** The user's last utterance as spoken, before it was translated to English. */
    String original();

    boolean isYes(String reply);

    boolean isNo(String reply);

    /** True while waiting for the user's answer to a pending question. */
    default boolean hasPendingQuestion() {
        return false;
    }
}
