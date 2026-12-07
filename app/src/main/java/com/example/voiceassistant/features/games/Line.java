package com.example.voiceassistant.features.games;

/** A sentence in both languages; the feature picks one with Conversation.t(tamil, english). */
public final class Line {
    public final String tamil;
    public final String english;

    public Line(String tamil, String english) {
        this.tamil = tamil;
        this.english = english;
    }

    public String in(boolean tamilReply) {
        return tamilReply ? tamil : english;
    }

    @Override
    public String toString() {
        return english;
    }
}
