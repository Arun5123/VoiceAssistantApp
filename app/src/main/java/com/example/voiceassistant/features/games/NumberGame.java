package com.example.voiceassistant.features.games;

import java.util.Random;

/** "Guess the number": Jarvis thinks of a number and says higher or lower. Pure Java. */
public final class NumberGame {
    public enum Result { HIGHER, LOWER, CORRECT, OUT_OF_RANGE }

    public final int lo, hi, target;
    private int tries;

    public NumberGame(int lo, int hi, Random r) {
        this(lo, hi, lo + r.nextInt(hi - lo + 1));
    }

    NumberGame(int lo, int hi, int target) {
        this.lo = lo;
        this.hi = hi;
        this.target = target;
    }

    public Result guess(int n) {
        if (n < lo || n > hi) return Result.OUT_OF_RANGE;
        tries++;
        if (n == target) return Result.CORRECT;
        return n < target ? Result.HIGHER : Result.LOWER;
    }

    public int tries() {
        return tries;
    }

    public String start(boolean tamil) {
        return tamil ? "சரி! நான் " + lo + " முதல் " + hi + " வரை ஒரு எண்ணை நினைத்திருக்கிறேன். ஊகியுங்கள்!"
                : "Okay! I'm thinking of a number between " + lo + " and " + hi + ". What's your guess?";
    }

    /** The spoken reply to a guess; for CORRECT it closes the game. */
    public String say(Result r, int n, boolean tamil) {
        switch (r) {
            case HIGHER:
                return tamil ? n + "-ஐ விடப் பெரியது. இன்னொரு முறை?" : "Higher than " + n + ". Try again?";
            case LOWER:
                return tamil ? n + "-ஐ விடச் சிறியது. இன்னொரு முறை?" : "Lower than " + n + ". Try again?";
            case OUT_OF_RANGE:
                return tamil ? lo + " முதல் " + hi + " வரையிலான எண்ணைச் சொல்லுங்கள்."
                        : "Please pick a number between " + lo + " and " + hi + ".";
            default:
                String praise = tries <= 5 ? (tamil ? " பிரமாதம்!" : " Brilliant!") : (tamil ? " நல்ல முயற்சி!" : " Well played!");
                return tamil ? "சரி! அது " + target + " தான். " + tries + " முயற்சிகளில் கண்டுபிடித்துவிட்டீர்கள்." + praise
                        : "Yes! It's " + target + ". You got it in " + tries + (tries == 1 ? " try." : " tries.") + praise;
        }
    }

    public String reveal(boolean tamil) {
        return tamil ? "பரவாயில்லை, நான் நினைத்த எண் " + target + "." : "No problem. The number was " + target + ".";
    }
}
