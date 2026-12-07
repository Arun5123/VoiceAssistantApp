package com.example.voiceassistant.features.markets;

/**
 * One gold or silver price line. {@code metal} "GOLD" or "SILVER"; {@code region} "USA", "INDIA" or "DUBAI".
 * {@code unit}: "USD per ounce", "INR per 10 g", "INR per kg", "AED per g". {@code price24} is the 24 carat price (the only
 * one for silver); {@code price22} is 22 carat (NaN for silver). {@code prev24} is yesterday's 24 carat, NaN when unknown.
 * {@code estimated}: derived from the international price and the live exchange rate, excluding local duty, taxes and premium.
 */
public final class MetalRow {
    public final String metal, region, unit;
    public final double price24, price22, prev24;
    public final boolean estimated;

    public MetalRow(String metal, String region, String unit, double price24, double price22, double prev24, boolean estimated) {
        this.metal = metal;
        this.region = region;
        this.unit = unit;
        this.price24 = price24;
        this.price22 = price22;
        this.prev24 = prev24;
        this.estimated = estimated;
    }

    /** Change since yesterday in percent; NaN when unknown. */
    public double changePct() {
        return FxMath.changePct(price24, prev24);
    }

    String encode() {
        return metal + "\t" + region + "\t" + unit + "\t" + price24 + "\t" + price22 + "\t" + prev24 + "\t" + estimated;
    }

    static MetalRow decode(String line) {
        try {
            String[] p = line.split("\t", -1);
            if (p.length < 7) return null;
            return new MetalRow(p[0], p[1], p[2], Double.parseDouble(p[3]), Double.parseDouble(p[4]), Double.parseDouble(p[5]), Boolean.parseBoolean(p[6]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
