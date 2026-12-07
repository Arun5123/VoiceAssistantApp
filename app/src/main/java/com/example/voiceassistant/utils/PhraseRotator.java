package com.example.voiceassistant.utils;

import java.util.Random;

/**
 * Picks one of several phrasings ("Anything else, sir?", "What else can I do for you, sir?")
 * so the assistant doesn't sound like a recording. Never repeats the previous pick.
 */
public final class PhraseRotator {
    private final String[] english;
    private final String[] tamil;
    private final Random random;
    private int lastEnglish = -1;
    private int lastTamil = -1;

    public PhraseRotator(String[] english, String[] tamil) {
        this(english, tamil, new Random());
    }

    PhraseRotator(String[] english, String[] tamil, Random random) {
        this.english = english;
        this.tamil = tamil;
        this.random = random;
    }

    public String next(boolean inTamil) {
        String[] options = inTamil ? tamil : english;
        int last = inTamil ? lastTamil : lastEnglish;
        int pick = options.length == 1 ? 0 : random.nextInt(options.length - 1);
        if (options.length > 1 && pick >= last && last >= 0) pick++;
        if (inTamil) lastTamil = pick;
        else lastEnglish = pick;
        return options[pick];
    }
}
