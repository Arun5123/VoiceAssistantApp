package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Coin, dice, random numbers, picking between choices and rock-paper-scissors. Pure Java. */
public final class Chance {
    private Chance() {}

    public static final int ROCK = 0, PAPER = 1, SCISSORS = 2;

    public static boolean coinIsHeads(Random r) {
        return r.nextBoolean();
    }

    /** {@code count} rolls of a {@code sides}-sided die. */
    public static int[] dice(int count, int sides, Random r) {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = 1 + r.nextInt(sides);
        return out;
    }

    /** Uniform in [lo, hi], either order. */
    public static long between(long lo, long hi, Random r) {
        if (lo > hi) { long t = lo; lo = hi; hi = t; }
        long span = hi - lo + 1;
        if (span <= 0) return lo;
        return lo + (long) Math.floor(r.nextDouble() * span);
    }

    /** Index of the computer's move. */
    public static int move(Random r) {
        return r.nextInt(3);
    }

    /** 1 = user wins, 0 = draw, -1 = Jarvis wins. */
    public static int judge(int user, int jarvis) {
        if (user == jarvis) return 0;
        return (user - jarvis + 3) % 3 == 1 ? 1 : -1;
    }

    /** "rock" (or "stone"), "paper", "scissors" in the reply; -1 when none or several. */
    public static int parseMove(String text) {
        if (text == null) return -1;
        String s = " " + text.toLowerCase() + " ";
        List<Integer> found = new ArrayList<>();
        if (s.matches(".*\\b(rock|stone|rocks|kal|கல்)\\b.*") || s.contains("கல்")) found.add(ROCK);
        if (s.matches(".*\\b(paper|papers|kagitham|காகிதம்)\\b.*") || s.contains("காகித")) found.add(PAPER);
        if (s.matches(".*\\b(scissors|scissor|sizzors|kathari|kathirikol)\\b.*") || s.contains("கத்தரி")) found.add(SCISSORS);
        return found.size() == 1 ? found.get(0) : -1;
    }

    public static String moveName(int move, boolean tamil) {
        if (tamil) return new String[]{"கல்", "காகிதம்", "கத்தரிக்கோல்"}[move];
        return new String[]{"rock", "paper", "scissors"}[move];
    }
}
