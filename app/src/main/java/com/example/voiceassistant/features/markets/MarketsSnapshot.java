package com.example.voiceassistant.features.markets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Everything the markets feature knows, as one immutable value: the contract the "Know your world" screen, widget and the
 * evening brief read through {@code MarketsStore.latest(ctx)}. Reading it never touches the network.
 * <ul>
 *   <li>{@code breakoutsIndia}, {@code breakoutsUs}: strongest first, at most 10 each; empty when none (or never scanned: check the AsOf).</li>
 *   <li>{@code fx}: rupees per unit of USD, EUR, GBP, AED, SGD, JPY (per 1 unit; JPY is per yen) plus a "DXY" dollar-index row.</li>
 *   <li>{@code metals}: gold and silver rows for USA, INDIA, DUBAI (India and Dubai rows have {@code estimated} true).</li>
 *   <li>{@code *AsOf}: epoch millis of the last good refresh, 0 = never. {@code *Stale}: older than it should be for the time of week.</li>
 *   <li>{@code indiaScanKind}/{@code usScanKind}: "close" (after the market closed), "intraday" or "" (never); {@code *ScanDay}: ISO date scanned.</li>
 * </ul>
 */
public final class MarketsSnapshot {
    public final List<Breakout> breakoutsIndia, breakoutsUs;
    public final List<FxRate> fx;
    public final List<MetalRow> metals;
    public final long indiaAsOf, usAsOf, fxAsOf, metalsAsOf;
    public final boolean indiaStale, usStale, fxStale, metalsStale;
    public final String indiaScanKind, usScanKind, indiaScanDay, usScanDay;

    public MarketsSnapshot(List<Breakout> breakoutsIndia, List<Breakout> breakoutsUs, List<FxRate> fx, List<MetalRow> metals,
                           long indiaAsOf, long usAsOf, long fxAsOf, long metalsAsOf,
                           boolean indiaStale, boolean usStale, boolean fxStale, boolean metalsStale,
                           String indiaScanKind, String usScanKind, String indiaScanDay, String usScanDay) {
        this.breakoutsIndia = Collections.unmodifiableList(new ArrayList<>(breakoutsIndia));
        this.breakoutsUs = Collections.unmodifiableList(new ArrayList<>(breakoutsUs));
        this.fx = Collections.unmodifiableList(new ArrayList<>(fx));
        this.metals = Collections.unmodifiableList(new ArrayList<>(metals));
        this.indiaAsOf = indiaAsOf;
        this.usAsOf = usAsOf;
        this.fxAsOf = fxAsOf;
        this.metalsAsOf = metalsAsOf;
        this.indiaStale = indiaStale;
        this.usStale = usStale;
        this.fxStale = fxStale;
        this.metalsStale = metalsStale;
        this.indiaScanKind = indiaScanKind;
        this.usScanKind = usScanKind;
        this.indiaScanDay = indiaScanDay;
        this.usScanDay = usScanDay;
    }

    public static MarketsSnapshot empty() {
        List<Breakout> b = new ArrayList<>();
        return new MarketsSnapshot(b, b, new ArrayList<>(), new ArrayList<>(), 0, 0, 0, 0, true, true, true, true, "", "", "", "");
    }

    public boolean isEmpty() {
        return breakoutsIndia.isEmpty() && breakoutsUs.isEmpty() && fx.isEmpty() && metals.isEmpty() && indiaAsOf == 0 && usAsOf == 0;
    }

    /** The USD/INR row, or null. */
    public FxRate dollar() {
        return fxOf("USD");
    }

    public FxRate fxOf(String code) {
        for (FxRate r : fx) if (r.code.equals(code)) return r;
        return null;
    }

    /** The row for a metal ("GOLD"/"SILVER") in a region ("USA"/"INDIA"/"DUBAI"), or null. */
    public MetalRow metal(String metal, String region) {
        for (MetalRow m : metals) if (m.metal.equals(metal) && m.region.equals(region)) return m;
        return null;
    }

    public List<Breakout> breakouts(String market) {
        return "US".equals(market) ? breakoutsUs : breakoutsIndia;
    }

    // ------------------------------------------------------------------ copies

    public MarketsSnapshot withBreakouts(String market, List<Breakout> list, long asOf, String kind, String day) {
        boolean in = !"US".equals(market);
        return new MarketsSnapshot(in ? list : breakoutsIndia, in ? breakoutsUs : list, fx, metals,
                in ? asOf : indiaAsOf, in ? usAsOf : asOf, fxAsOf, metalsAsOf, indiaStale, usStale, fxStale, metalsStale,
                in ? kind : indiaScanKind, in ? usScanKind : kind, in ? day : indiaScanDay, in ? usScanDay : day);
    }

    public MarketsSnapshot withFx(List<FxRate> rates, long asOf) {
        return new MarketsSnapshot(breakoutsIndia, breakoutsUs, rates, metals, indiaAsOf, usAsOf, asOf, metalsAsOf,
                indiaStale, usStale, fxStale, metalsStale, indiaScanKind, usScanKind, indiaScanDay, usScanDay);
    }

    public MarketsSnapshot withMetals(List<MetalRow> rows, long asOf) {
        return new MarketsSnapshot(breakoutsIndia, breakoutsUs, fx, rows, indiaAsOf, usAsOf, fxAsOf, asOf,
                indiaStale, usStale, fxStale, metalsStale, indiaScanKind, usScanKind, indiaScanDay, usScanDay);
    }

    /** The same data with the stale flags worked out for {@code nowMs}. */
    public MarketsSnapshot staleAt(long nowMs) {
        return new MarketsSnapshot(breakoutsIndia, breakoutsUs, fx, metals, indiaAsOf, usAsOf, fxAsOf, metalsAsOf,
                Staleness.breakouts(indiaAsOf, nowMs), Staleness.breakouts(usAsOf, nowMs),
                Staleness.rates(fxAsOf, nowMs), Staleness.rates(metalsAsOf, nowMs),
                indiaScanKind, usScanKind, indiaScanDay, usScanDay);
    }

    // ------------------------------------------------------------------ text form kept in the store

    public String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append("T\tindiaAsOf\t").append(indiaAsOf).append('\n');
        sb.append("T\tusAsOf\t").append(usAsOf).append('\n');
        sb.append("T\tfxAsOf\t").append(fxAsOf).append('\n');
        sb.append("T\tmetalsAsOf\t").append(metalsAsOf).append('\n');
        sb.append("T\tindiaKind\t").append(indiaScanKind).append('\n');
        sb.append("T\tusKind\t").append(usScanKind).append('\n');
        sb.append("T\tindiaDay\t").append(indiaScanDay).append('\n');
        sb.append("T\tusDay\t").append(usScanDay).append('\n');
        for (Breakout b : breakoutsIndia) sb.append("BI\t").append(b.encode()).append('\n');
        for (Breakout b : breakoutsUs) sb.append("BU\t").append(b.encode()).append('\n');
        for (FxRate r : fx) sb.append("F\t").append(r.encode()).append('\n');
        for (MetalRow m : metals) sb.append("M\t").append(m.encode()).append('\n');
        return sb.toString();
    }

    public static MarketsSnapshot decode(String text) {
        if (text == null || text.isEmpty()) return empty();
        List<Breakout> in = new ArrayList<>(), us = new ArrayList<>();
        List<FxRate> fx = new ArrayList<>();
        List<MetalRow> metals = new ArrayList<>();
        long[] at = new long[4];
        String[] s = {"", "", "", ""};
        for (String line : text.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String tag = line.substring(0, tab), rest = line.substring(tab + 1);
            if (tag.equals("T")) {
                int t2 = rest.indexOf('\t');
                if (t2 < 0) continue;
                String key = rest.substring(0, t2), val = rest.substring(t2 + 1);
                switch (key) {
                    case "indiaAsOf": at[0] = num(val); break;
                    case "usAsOf": at[1] = num(val); break;
                    case "fxAsOf": at[2] = num(val); break;
                    case "metalsAsOf": at[3] = num(val); break;
                    case "indiaKind": s[0] = val; break;
                    case "usKind": s[1] = val; break;
                    case "indiaDay": s[2] = val; break;
                    case "usDay": s[3] = val; break;
                    default: break;
                }
            } else if (tag.equals("BI")) {
                Breakout b = Breakout.decode(rest);
                if (b != null) in.add(b);
            } else if (tag.equals("BU")) {
                Breakout b = Breakout.decode(rest);
                if (b != null) us.add(b);
            } else if (tag.equals("F")) {
                FxRate r = FxRate.decode(rest);
                if (r != null) fx.add(r);
            } else if (tag.equals("M")) {
                MetalRow m = MetalRow.decode(rest);
                if (m != null) metals.add(m);
            }
        }
        return new MarketsSnapshot(in, us, fx, metals, at[0], at[1], at[2], at[3], true, true, true, true, s[0], s[1], s[2], s[3]);
    }

    private static long num(String v) {
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
