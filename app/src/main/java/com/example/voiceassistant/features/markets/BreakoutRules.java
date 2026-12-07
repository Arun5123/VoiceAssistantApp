package com.example.voiceassistant.features.markets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The breakout rules on daily candles (information only). The last candle is "today" (during the session it is the
 * day so far, so the volume test is scaled by how much of the session has gone). Pure Java.
 * <ul>
 *   <li>RANGE20: close above the highest high of the 20 days before, on volume of at least 1.5 times their average.</li>
 *   <li>HIGH52: today's high is above every high of the 250 days before (needs 200 days of history) and it closed near it.</li>
 *   <li>GAP: opened more than 2 percent above the previous close and is holding (close at or above the open and above the gap level).</li>
 * </ul>
 */
public final class BreakoutRules {
    private BreakoutRules() {}

    public static final int WINDOW = 20, YEAR = 250, MIN_YEAR_DAYS = 200;
    public static final double VOLUME_MULTIPLE = 1.5, GAP_PCT = 2.0;
    public static final int TOP = 10;

    /** The signals of the last candle; null when it tripped none or there is too little history. */
    public static Breakout evaluate(String market, String symbol, String fallbackName, Candles c, double sessionFraction) {
        int n = c.size();
        if (n < WINDOW + 2) return null;
        int last = n - 1;
        double close = c.close[last], prevClose = c.close[last - 1];
        List<String> signals = new ArrayList<>();
        double score = 0, volRatio = Double.NaN, gapPct = Double.NaN;

        double maxHigh20 = 0, volSum = 0;
        for (int i = last - WINDOW; i < last; i++) {
            maxHigh20 = Math.max(maxHigh20, c.high[i]);
            volSum += c.volume[i];
        }
        double avgVol = volSum / WINDOW;
        double fraction = Math.max(0.25, Math.min(1.0, sessionFraction));
        if (avgVol > 0) volRatio = c.volume[last] / fraction / avgVol;

        if (close > maxHigh20 && !Double.isNaN(volRatio) && volRatio >= VOLUME_MULTIPLE) {
            double above = (close - maxHigh20) / maxHigh20 * 100;
            signals.add(Breakout.RANGE);
            score += 30 + Math.min(volRatio, 5) * 8 + Math.min(above, 5) * 4;
        }

        if (n - 1 >= MIN_YEAR_DAYS) {
            double maxHigh = 0;
            for (int i = Math.max(0, last - YEAR); i < last; i++) maxHigh = Math.max(maxHigh, c.high[i]);
            if (c.high[last] > maxHigh && close >= c.high[last] * 0.99) {
                signals.add(Breakout.HIGH52);
                score += 25 + Math.min((close - maxHigh) / maxHigh * 100, 5) * 3;
            }
        }

        if (prevClose > 0) {
            gapPct = (c.open[last] - prevClose) / prevClose * 100;
            if (gapPct > GAP_PCT && close >= c.open[last] && close >= prevClose * (1 + GAP_PCT / 100)) {
                signals.add(Breakout.GAP);
                score += 15 + Math.min(gapPct, 8) * 3;
            }
        }
        if (signals.isEmpty()) return null;
        String name = fallbackName.equals(symbol) && !c.name.isEmpty() ? c.name : fallbackName;
        double dayPct = prevClose > 0 ? (close - prevClose) / prevClose * 100 : Double.NaN;
        return new Breakout(market, symbol, name, signals, score, close, dayPct, volRatio, gapPct);
    }

    /** Strongest first, at most {@code top}. */
    public static List<Breakout> rank(List<Breakout> all, int top) {
        List<Breakout> sorted = new ArrayList<>(all);
        Collections.sort(sorted, new Comparator<Breakout>() {
            @Override
            public int compare(Breakout a, Breakout b) {
                int byScore = Double.compare(b.score, a.score);
                return byScore != 0 ? byScore : a.symbol.compareTo(b.symbol);
            }
        });
        return sorted.size() > top ? new ArrayList<>(sorted.subList(0, top)) : sorted;
    }
}
