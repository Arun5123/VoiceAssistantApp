package com.example.voiceassistant.features.markets;

/**
 * COMEX gold in dollars and rupees, and the likely direction of Indian gold prices at the next shop opening. Pure Java.
 *
 * <p>Indian jewellers follow MCX, and MCX mostly follows COMEX gold futures (New York, almost 23 hours a day). So the overnight
 * COMEX move, combined with the rupee's move against the dollar, hints at where Indian prices open (about 9:30 to 10:30 AM):
 * <ul>
 *   <li>COMEX up and rupee weaker: stronger upward pressure.</li>
 *   <li>COMEX up and rupee stronger: the rise may be smaller.</li>
 *   <li>COMEX down and rupee stronger: stronger downward pressure.</li>
 *   <li>COMEX down and rupee weaker: the fall may be smaller.</li>
 * </ul>
 * The landed price adds India's import duty and GST to the converted COMEX price. It still leaves out the dealer premium, local
 * demand and making charges, so it is an estimate, not a shop rate. Information only, never advice.
 */
public final class GoldOutlook {
    /** India's import duty on gold: 5% basic customs duty + 1% AIDC, since the July 2024 budget. Update here if it changes. */
    public static final double IMPORT_DUTY = 0.06;
    /** GST on gold. */
    public static final double GST = 0.03;
    /** Moves smaller than this (percent) count as flat. */
    public static final double FLAT_PCT = 0.15;

    public enum Direction { STRONG_UP, UP, UP_SMALLER, SLIGHT_UP, FLAT, SLIGHT_DOWN, DOWN_SMALLER, DOWN, STRONG_DOWN, UNKNOWN }

    /** COMEX change in percent. NaN when unknown. */
    public final double comexUsdPerOz, comexPct;
    /** COMEX converted at the live rate: rupees for 10 g of 24 carat, and its change (COMEX move and rupee move together). */
    public final double comexInrPer10g, inrPct;
    /** Rupee move in percent (positive: the dollar costs more rupees, the rupee is weaker). */
    public final double usdInr, usdInrPct;
    /** {@link #comexInrPer10g} with import duty and GST, 24 and 22 carat. */
    public final double landed24, landed22;
    public final Direction direction;

    private GoldOutlook(double usd, double usdPrev, double inr, double inrPctMove) {
        comexUsdPerOz = usd;
        comexPct = FxMath.changePct(usd, usdPrev);
        usdInr = inr;
        usdInrPct = inrPctMove;
        comexInrPer10g = ok(inr) ? MetalMath.indiaGold10g(usd, inr) : Double.NaN;
        inrPct = combined(comexPct, usdInrPct);
        landed24 = landed(comexInrPer10g);
        landed22 = Double.isNaN(landed24) ? Double.NaN : MetalMath.carat22(landed24);
        direction = direction(comexPct, usdInrPct);
    }

    /**
     * {@code usdPerOz}: COMEX now; {@code usdPrevPerOz}: yesterday's settle (NaN when unknown); {@code inrPerUsd} and
     * {@code usdInrPct}: the rate and its change since yesterday (NaN when unknown). Null when the COMEX price is unknown.
     */
    public static GoldOutlook of(double usdPerOz, double usdPrevPerOz, double inrPerUsd, double usdInrPct) {
        if (!ok(usdPerOz)) return null;
        return new GoldOutlook(usdPerOz, usdPrevPerOz, inrPerUsd, usdInrPct);
    }

    /** Rupee price with import duty, then GST on the duty-paid value. */
    public static double landed(double inrPer10g) {
        if (!ok(inrPer10g)) return Double.NaN;
        return inrPer10g * (1 + IMPORT_DUTY) * (1 + GST);
    }

    /** The rupee price change from a COMEX change and a rupee change, both in percent. NaN if COMEX is unknown. */
    public static double combined(double comexPct, double usdInrPct) {
        if (Double.isNaN(comexPct)) return Double.NaN;
        double fx = Double.isNaN(usdInrPct) ? 0 : usdInrPct;
        return ((1 + comexPct / 100) * (1 + fx / 100) - 1) * 100;
    }

    /** The quick-reference reading of the COMEX move and the rupee move. */
    public static Direction direction(double comexPct, double usdInrPct) {
        if (Double.isNaN(comexPct)) return Direction.UNKNOWN;
        double fx = Double.isNaN(usdInrPct) ? 0 : usdInrPct;
        int c = Math.abs(comexPct) < FLAT_PCT ? 0 : comexPct > 0 ? 1 : -1;
        int r = Math.abs(fx) < FxMath.FLAT_PCT ? 0 : fx > 0 ? 1 : -1; // 1: rupee weaker
        if (c == 0) return r == 0 ? Direction.FLAT : r > 0 ? Direction.SLIGHT_UP : Direction.SLIGHT_DOWN;
        if (c > 0) return r > 0 ? Direction.STRONG_UP : r < 0 ? Direction.UP_SMALLER : Direction.UP;
        return r < 0 ? Direction.STRONG_DOWN : r > 0 ? Direction.DOWN_SMALLER : Direction.DOWN;
    }

    /** One short sentence for the screen or a spoken answer. */
    public static String says(Direction d, boolean ta) {
        switch (d) {
            case STRONG_UP:
                return ta ? "COMEX ஏற்றம், ரூபாய் பலவீனம்: அடுத்த காலை இந்திய தங்க விலை ஏற வலுவான அழுத்தம்."
                        : "COMEX up and the rupee weaker: strong upward pressure on Indian gold at the next opening.";
            case UP:
                return ta ? "COMEX ஏற்றம்: அடுத்த காலை இந்திய தங்க விலை ஏறலாம்."
                        : "COMEX up: Indian gold is likely to open higher.";
            case UP_SMALLER:
                return ta ? "COMEX ஏற்றம், ஆனால் ரூபாய் வலிமை: ஏற்றம் குறைவாக இருக்கலாம்."
                        : "COMEX up but the rupee stronger: the rise may be smaller.";
            case SLIGHT_UP:
                return ta ? "COMEX நிலையாக உள்ளது; ரூபாய் பலவீனத்தால் இந்திய தங்கம் சற்று ஏறலாம்."
                        : "COMEX is steady; the weaker rupee may lift Indian gold slightly.";
            case FLAT:
                return ta ? "COMEX, ரூபாய் இரண்டும் நிலையாக உள்ளன: பெரிய மாற்றம் எதிர்பார்க்கப்படவில்லை."
                        : "COMEX and the rupee are both steady: no big change expected.";
            case SLIGHT_DOWN:
                return ta ? "COMEX நிலையாக உள்ளது; ரூபாய் வலிமையால் இந்திய தங்கம் சற்று இறங்கலாம்."
                        : "COMEX is steady; the stronger rupee may ease Indian gold slightly.";
            case DOWN_SMALLER:
                return ta ? "COMEX இறக்கம், ஆனால் ரூபாய் பலவீனம்: இறக்கம் குறைவாக இருக்கலாம்."
                        : "COMEX down but the rupee weaker: the fall may be smaller.";
            case DOWN:
                return ta ? "COMEX இறக்கம்: அடுத்த காலை இந்திய தங்க விலை இறங்கலாம்."
                        : "COMEX down: Indian gold is likely to open lower.";
            case STRONG_DOWN:
                return ta ? "COMEX இறக்கம், ரூபாய் வலிமை: அடுத்த காலை இந்திய தங்க விலை இறங்க வலுவான அழுத்தம்."
                        : "COMEX down and the rupee stronger: strong downward pressure on Indian gold at the next opening.";
            default:
                return ta ? "நேற்றைய COMEX விலை தெரியாததால் திசை சொல்ல முடியவில்லை."
                        : "Yesterday's COMEX price is not known, so no direction yet.";
        }
    }

    private static boolean ok(double v) {
        return !Double.isNaN(v) && v > 0;
    }
}
