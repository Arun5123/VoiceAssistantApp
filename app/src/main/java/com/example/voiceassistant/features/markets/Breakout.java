package com.example.voiceassistant.features.markets;

import java.util.ArrayList;
import java.util.List;

/** One share that tripped a breakout signal. Information only. */
public final class Breakout {
    public static final String RANGE = "RANGE20", HIGH52 = "HIGH52", GAP = "GAP";

    public final String market; // "IN" or "US"
    public final String symbol; // Yahoo symbol, e.g. TCS.NS or AAPL
    public final String name;
    public final List<String> signals;
    public final double score, price, dayPct, volumeRatio, gapPct;

    public Breakout(String market, String symbol, String name, List<String> signals, double score, double price, double dayPct,
                    double volumeRatio, double gapPct) {
        this.market = market;
        this.symbol = symbol;
        this.name = name;
        this.signals = signals;
        this.score = score;
        this.price = price;
        this.dayPct = dayPct;
        this.volumeRatio = volumeRatio;
        this.gapPct = gapPct;
    }

    public boolean has(String signal) {
        return signals.contains(signal);
    }

    /** Short ticker without the exchange suffix: "TCS". */
    public String ticker() {
        return symbol.endsWith(".NS") ? symbol.substring(0, symbol.length() - 3) : symbol;
    }

    // ------------------------------------------------------------------ one line of text, tab separated

    String encode() {
        return market + "\t" + symbol + "\t" + name.replace('\t', ' ') + "\t" + String.join("|", signals) + "\t" + score + "\t" + price
                + "\t" + dayPct + "\t" + volumeRatio + "\t" + gapPct;
    }

    static Breakout decode(String line) {
        try {
            String[] p = line.split("\t", -1);
            if (p.length < 9) return null;
            List<String> sig = new ArrayList<>();
            for (String s : p[3].split("\\|")) if (!s.isEmpty()) sig.add(s);
            return new Breakout(p[0], p[1], p[2], sig, Double.parseDouble(p[4]), Double.parseDouble(p[5]), Double.parseDouble(p[6]),
                    Double.parseDouble(p[7]), Double.parseDouble(p[8]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
