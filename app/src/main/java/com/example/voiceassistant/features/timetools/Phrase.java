package com.example.voiceassistant.features.timetools;

/** A reply in both languages; the feature picks one with Conversation.t(tamil, english). */
public final class Phrase {
    public final String tamil;
    public final String english;

    public Phrase(String tamil, String english) {
        this.tamil = tamil;
        this.english = english;
    }

    @Override
    public String toString() {
        return english;
    }
}
