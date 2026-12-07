package com.example.voiceassistant.features.markets;

import java.util.ArrayList;
import java.util.List;

/**
 * Gold and silver for the three regions, derived from the international (COMEX futures, USD per troy ounce) price and the live
 * exchange rates. India and Dubai rows are ESTIMATES: no local duty, GST, making charge or dealer premium, and not a jeweller's rate.
 */
public final class MetalMath {
    private MetalMath() {}

    public static final double GRAMS_PER_OUNCE = 31.1034768;
    /** 22 carat is 91.6 percent pure (916 hallmark). */
    public static final double PURITY_22K = 0.916;
    /** The dirham is pegged to the dollar. */
    public static final double AED_PEG = 3.6725;

    /** Rupees for 10 grams of 24 carat gold, from dollars an ounce and rupees a dollar. */
    public static double indiaGold10g(double usdPerOunce, double inrPerUsd) {
        return usdPerOunce * inrPerUsd / GRAMS_PER_OUNCE * 10;
    }

    public static double indiaSilverKg(double usdPerOunce, double inrPerUsd) {
        return usdPerOunce * inrPerUsd / GRAMS_PER_OUNCE * 1000;
    }

    /** Dirhams for one gram of 24 carat gold (or of silver: the same conversion). */
    public static double dubaiGoldGram(double usdPerOunce, double aedPerUsd) {
        return usdPerOunce * aedPerUsd / GRAMS_PER_OUNCE;
    }

    public static double carat22(double price24) {
        return price24 * PURITY_22K;
    }

    /**
     * The rows (gold and silver, USA, India, Dubai) from the day's and yesterday's international prices ({@code prevGold}
     * and {@code prevSilver} are yesterday's close, NaN when unknown) and the exchange rates. A row whose inputs are missing is left out.
     * Yesterday's India/Dubai values use today's rate with yesterday's metal price, so the change shown is the metal's own move.
     */
    public static List<MetalRow> rows(double gold, double prevGold, double silver, double prevSilver, double inrPerUsd, double aedPerUsd) {
        List<MetalRow> out = new ArrayList<>();
        double aed = Double.isNaN(aedPerUsd) || aedPerUsd <= 0 ? AED_PEG : aedPerUsd;
        boolean fx = !Double.isNaN(inrPerUsd) && inrPerUsd > 0;
        if (!Double.isNaN(gold) && gold > 0) {
            out.add(new MetalRow("GOLD", "USA", "USD per ounce", gold, Double.NaN, prevGold, false));
            if (fx) {
                double v = indiaGold10g(gold, inrPerUsd);
                out.add(new MetalRow("GOLD", "INDIA", "INR per 10 g", v, carat22(v), ok(prevGold) ? indiaGold10g(prevGold, inrPerUsd) : Double.NaN, true));
            }
            double d = dubaiGoldGram(gold, aed);
            out.add(new MetalRow("GOLD", "DUBAI", "AED per g", d, carat22(d), ok(prevGold) ? dubaiGoldGram(prevGold, aed) : Double.NaN, true));
        }
        if (!Double.isNaN(silver) && silver > 0) {
            out.add(new MetalRow("SILVER", "USA", "USD per ounce", silver, Double.NaN, prevSilver, false));
            if (fx) {
                out.add(new MetalRow("SILVER", "INDIA", "INR per kg", indiaSilverKg(silver, inrPerUsd), Double.NaN,
                        ok(prevSilver) ? indiaSilverKg(prevSilver, inrPerUsd) : Double.NaN, true));
            }
            out.add(new MetalRow("SILVER", "DUBAI", "AED per g", dubaiGoldGram(silver, aed), Double.NaN,
                    ok(prevSilver) ? dubaiGoldGram(prevSilver, aed) : Double.NaN, true));
        }
        return out;
    }

    private static boolean ok(double v) {
        return !Double.isNaN(v) && v > 0;
    }
}
