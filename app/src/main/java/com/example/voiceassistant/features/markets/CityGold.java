package com.example.voiceassistant.features.markets;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gold selling price in India: the jewellers' board rate for one city, read from Groww's public city page
 * (groww.in/gold-rates/gold-rate-today-in-&lt;city&gt;; allowed by its robots.txt, answers Jarvis's own User-Agent). It matches
 * goodreturns.in for Coimbatore (checked 3 December 2026). The rate includes import duty and the dealer premium, but not GST or
 * making charges. Pure Java: the parse is tested on a copy of the page's price cards.
 */
public final class CityGold {
    /** The owner's city (asked for on 2026-12-03). */
    public static final String DEFAULT_CITY = "Coimbatore";

    public final String city;
    /** Rupees for 10 grams. */
    public final double per10g24, per10g22;
    /** Change since yesterday in rupees for 10 grams (signed), NaN when the page shows none. */
    public final double change24, change22;
    /** Millis of the read. */
    public final long asOf;

    public CityGold(String city, double per10g24, double per10g22, double change24, double change22, long asOf) {
        this.city = city;
        this.per10g24 = per10g24;
        this.per10g22 = per10g22;
        this.change24 = change24;
        this.change22 = change22;
        this.asOf = asOf;
    }

    public static String url(String city) {
        return "https://groww.in/gold-rates/gold-rate-today-in-" + city.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    /** "24K Gold / 10gm 03 Dec '26 ₹1,26,700.00 -10.00 ( 0.01% )" after the tags are taken out. */
    private static final Pattern CARD = Pattern.compile(
            "(24|22)K Gold / 10gm [^₹]{0,30}₹ ?([0-9,]+(?:\\.[0-9]+)?) ?([+-]?[0-9,]+(?:\\.[0-9]+)?)?");

    /** The two price cards; null when the page has no such cards or the numbers look wrong. */
    public static CityGold parse(String html, String city, long asOf) {
        if (html == null || html.isEmpty()) return null;
        try {
            String text = html.replaceAll("<[^>]*>", " ").replace("&#x27;", "'").replace("&nbsp;", " ").replace(' ', ' ')
                    .replaceAll("\\s+", " ");
            Matcher m = CARD.matcher(text);
            double v24 = Double.NaN, v22 = Double.NaN, c24 = Double.NaN, c22 = Double.NaN;
            while (m.find()) {
                double v = num(m.group(2));
                double c = m.group(3) == null ? Double.NaN : num(m.group(3));
                if ("24".equals(m.group(1)) && Double.isNaN(v24)) {
                    v24 = v;
                    c24 = c;
                } else if ("22".equals(m.group(1)) && Double.isNaN(v22)) {
                    v22 = v;
                    c22 = c;
                }
            }
            // 24K above 22K (22K is 91.6 percent pure) and in a sane range for rupees per 10 grams.
            if (!(v24 > 10_000 && v24 < 1_000_000 && v22 > 0.85 * v24 && v22 < v24)) return null;
            if (!Double.isNaN(c24) && Math.abs(c24) > 0.15 * v24) c24 = Double.NaN;
            if (!Double.isNaN(c22) && Math.abs(c22) > 0.15 * v22) c22 = Double.NaN;
            return new CityGold(city, v24, v22, c24, c22, asOf);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }

    /** Change since yesterday in percent (24K); NaN when unknown. */
    public double changePct() {
        if (Double.isNaN(change24) || per10g24 - change24 <= 0) return Double.NaN;
        return change24 / (per10g24 - change24) * 100;
    }

    /** How far the shop rate sits above COMEX converted plus import duty (no GST: the shop rate excludes it), in percent. */
    public double premiumOver(double comexInrPer10g) {
        if (Double.isNaN(comexInrPer10g) || comexInrPer10g <= 0) return Double.NaN;
        double withDuty = comexInrPer10g * (1 + GoldOutlook.IMPORT_DUTY);
        return (per10g24 / withDuty - 1) * 100;
    }

    String encode() {
        return city + "\t" + per10g24 + "\t" + per10g22 + "\t" + change24 + "\t" + change22 + "\t" + asOf;
    }

    static CityGold decode(String line) {
        try {
            if (line == null || line.isEmpty()) return null;
            String[] p = line.split("\t", -1);
            if (p.length < 6) return null;
            return new CityGold(p[0], Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    Double.parseDouble(p[4]), Long.parseLong(p[5]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
