package com.example.voiceassistant.features.markets;

/** Rupees for one unit of a foreign currency, with yesterday's value when known. {@code code} "DXY" is the US dollar index (no rupees). */
public final class FxRate {
    public final String code;
    public final double rate, prev;
    /** "Yahoo Finance" or "open.er-api". */
    public final String source;

    public FxRate(String code, double rate, double prev, String source) {
        this.code = code;
        this.rate = rate;
        this.prev = prev;
        this.source = source;
    }

    public boolean index() {
        return "DXY".equals(code);
    }

    /** Change since yesterday in percent of the rate; NaN when yesterday is unknown. Positive: the unit costs more rupees (the rupee is weaker). */
    public double changePct() {
        return FxMath.changePct(rate, prev);
    }

    String encode() {
        return code + "\t" + rate + "\t" + prev + "\t" + source;
    }

    static FxRate decode(String line) {
        try {
            String[] p = line.split("\t", -1);
            if (p.length < 4) return null;
            return new FxRate(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), p[3]);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
