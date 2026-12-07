package com.example.voiceassistant.features;

import com.example.voiceassistant.utils.Conversation;

/**
 * A pluggable voice skill. Features live in their own package under {@code features/} and are listed
 * in {@link FeatureRegistry}; the command router asks each one whether it handles an utterance.
 */
public interface Feature {
    /** Short stable id, e.g. "lists". */
    String id();

    /**
     * Whether this utterance belongs to this feature. {@code command} is English (Tamil speech is
     * translated first), lower-case, with punctuation stripped. Match specific phrases only: a
     * loose match steals commands from other features and from web questions.
     */
    boolean matches(String command);

    /**
     * Handles the command. Must end in exactly one spoken reply through the conversation
     * ({@code reply}, {@code say}, {@code ask} or {@code launchAndEnd}), possibly after async work.
     */
    void handle(Conversation c, String command);

    /**
     * True to be consulted before the built-in commands. Only for phrases a built-in command would
     * otherwise mishandle (e.g. "what time is it in London" vs the local time).
     */
    default boolean overridesBuiltIns() {
        return false;
    }
}
