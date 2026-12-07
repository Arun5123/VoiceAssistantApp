package com.example.voiceassistant.features.fundamentals;

import com.example.voiceassistant.features.invest.MiniJson;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsers for the keyless sources (all checked live on 2026-11-14, samples under app/src/test/resources/fundamentals):
 * <ul>
 *   <li>Yahoo {@code ws/fundamentals-timeseries} (no crumb): ratios and the results series.</li>
 *   <li>Yahoo search: sector and industry.</li>
 *   <li>NSE {@code corporate-share-holdings-master}: promoter and public holding per quarter, and the XBRL link of each.</li>
 *   <li>NSE shareholding XBRL (first part of the file): foreign and domestic institutions, mutual funds.</li>
 *   <li>NSE {@code corporate-pledgedata}: share of the promoters' holding that is pledged.</li>
 *   <li>NSE {@code allIndices}: P/E and P/B of every index, for the sector comparison.</li>
 * </ul>
 * Pure Java; every parser returns an empty or NaN result for anything that is not the expected reply.
 */
public final class FundParsers {
    private FundParsers() {}

    private static final DateTimeFormatter NSE_DAY = new DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("dd-MMM-yyyy").toFormatter(Locale.ENGLISH);

    /** "30-SEP-2026" -> date, or null. */
    public static LocalDate nseDate(String s) {
        try {
            return s == null ? null : LocalDate.parse(s.trim(), NSE_DAY);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static double num(String s) {
        if (s == null) return Double.NaN;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    // ------------------------------------------------------------------ Yahoo fundamentals-timeseries

    /** The type names to ask Yahoo for. */
    public static final String SERIES_TYPES = "annualTotalRevenue,annualNetIncome,annualBasicEPS,annualTotalDebt,annualStockholdersEquity,"
            + "annualInterestExpense,annualOperatingIncome,quarterlyTotalRevenue,quarterlyNetIncome,quarterlyBasicEPS,quarterlyTotalDebt,"
            + "quarterlyStockholdersEquity,quarterlyInterestExpense,quarterlyOperatingIncome,trailingPeRatio,trailingMarketCap,"
            + "trailingPbRatio,trailingForwardPeRatio";

    /** Fills ratios and series of {@code f}; false when the reply isn't a timeseries reply or holds nothing. */
    public static boolean parseSeries(String json, Fund f) {
        Object root = MiniJson.parse(json);
        Map<String, Object> ts = MiniJson.obj(root, "timeseries");
        if (ts == null) return false;
        boolean any = false;
        for (Object r : MiniJson.arr(ts, "result")) {
            Map<String, Object> meta = MiniJson.obj(r, "meta");
            List<Object> types = MiniJson.arr(meta, "type");
            if (types.isEmpty() || !(types.get(0) instanceof String)) continue;
            String type = (String) types.get(0);
            List<Object> raw = MiniJson.arr(r, type);
            if (raw.isEmpty()) continue;
            Fund.Series s = new Fund.Series();
            LocalDate lastDate = null;
            for (Object o : raw) {
                if (!(o instanceof Map)) continue;
                LocalDate d;
                try {
                    d = LocalDate.parse(MiniJson.str(o, "asOfDate"));
                } catch (RuntimeException e) {
                    continue;
                }
                double v = MiniJson.num(MiniJson.obj(o, "reportedValue"), "raw");
                if (Double.isNaN(v)) continue;
                s.points.add(new Fund.Point(d, v, MiniJson.str(o, "currencyCode")));
                lastDate = d;
            }
            if (s.isEmpty()) continue;
            Collections.sort(s.points, (a, b) -> a.date.compareTo(b.date));
            Fund.Point last = s.last();
            switch (type) {
                case "trailingPeRatio": f.pe = last.value > 0 ? last.value : Double.NaN; f.ratioDate = lastDate; break;
                case "trailingPbRatio": f.pb = last.value > 0 ? last.value : Double.NaN; break;
                case "trailingMarketCap": f.marketCap = last.value > 0 ? last.value : Double.NaN; break;
                case "trailingForwardPeRatio": f.forwardPe = last.value > 0 ? last.value : Double.NaN; break;
                case "annualTotalRevenue": f.aRevenue.points.addAll(s.points); break;
                case "annualNetIncome": f.aProfit.points.addAll(s.points); break;
                case "annualBasicEPS": f.aEps.points.addAll(s.points); break;
                case "annualTotalDebt": f.aDebt.points.addAll(s.points); break;
                case "annualStockholdersEquity": f.aEquity.points.addAll(s.points); break;
                case "annualInterestExpense": f.aInterest.points.addAll(s.points); break;
                case "annualOperatingIncome": f.aOperating.points.addAll(s.points); break;
                case "quarterlyTotalRevenue": f.qRevenue.points.addAll(s.points); break;
                case "quarterlyNetIncome": f.qProfit.points.addAll(s.points); break;
                case "quarterlyBasicEPS": f.qEps.points.addAll(s.points); break;
                case "quarterlyTotalDebt": f.qDebt.points.addAll(s.points); break;
                case "quarterlyStockholdersEquity": f.qEquity.points.addAll(s.points); break;
                case "quarterlyInterestExpense": f.qInterest.points.addAll(s.points); break;
                case "quarterlyOperatingIncome": f.qOperating.points.addAll(s.points); break;
                default: continue;
            }
            any = true;
        }
        return any;
    }

    // ------------------------------------------------------------------ Yahoo search

    /** Sector, industry and long name of the first NSE/BSE hit into {@code f}; false when none. */
    public static boolean parseSearch(String json, Fund f) {
        for (Object q : MiniJson.arr(MiniJson.parse(json), "quotes")) {
            String sym = MiniJson.str(q, "symbol");
            if (!sym.endsWith(".NS") && !sym.endsWith(".BO")) continue;
            f.sector = MiniJson.str(q, "sector");
            f.industry = MiniJson.str(q, "industry");
            String longName = MiniJson.str(q, "longname");
            if (!longName.isEmpty()) f.name = longName;
            return !f.industry.isEmpty() || !f.sector.isEmpty();
        }
        return false;
    }

    // ------------------------------------------------------------------ NSE shareholding

    /** One quarter of NSE's shareholding table. */
    public static final class Quarter {
        public final LocalDate date;
        public final double promoter, publicHolding;
        public final String xbrl;

        Quarter(LocalDate date, double promoter, double publicHolding, String xbrl) {
            this.date = date;
            this.promoter = promoter;
            this.publicHolding = publicHolding;
            this.xbrl = xbrl;
        }
    }

    /** Quarters, newest first, one per period end. */
    public static List<Quarter> parseQuarters(String json) {
        List<Quarter> out = new ArrayList<>();
        Object root = MiniJson.parse(json);
        if (!(root instanceof List)) return out;
        java.util.Set<LocalDate> seen = new java.util.HashSet<>();
        for (Object o : (List<?>) root) {
            LocalDate d = nseDate(MiniJson.str(o, "date"));
            double p = MiniJson.num(o, "pr_and_prgrp"), pub = MiniJson.num(o, "public_val");
            if (d == null || Double.isNaN(p) || !seen.add(d)) continue;
            String x = MiniJson.str(o, "xbrl");
            out.add(new Quarter(d, p, pub, x.startsWith("https://nsearchives.nseindia.com/") ? x : ""));
        }
        Collections.sort(out, (a, b) -> b.date.compareTo(a.date));
        return out;
    }

    private static final Pattern PCT_FACT = Pattern.compile(
            "<in-bse-shp:ShareholdingAsAPercentageOfTotalNumberOfShares contextRef=\"([A-Za-z]+)_ContextI\"[^>]*>([-0-9.eE]+)<");

    /**
     * Foreign and domestic institutions and mutual funds from a shareholding XBRL file (only its first part is needed).
     * Percentages of all shares. Null when none of the institution facts is present.
     */
    public static Fund.Holders parseXbrl(String xml, LocalDate date, double promoter, double publicHolding) {
        if (xml == null) return null;
        Map<String, Double> v = new HashMap<>();
        Matcher m = PCT_FACT.matcher(xml);
        while (m.find()) v.put(m.group(1), num(m.group(2)) * 100);
        if (!v.containsKey("InstitutionsForeign") && !v.containsKey("InstitutionsDomestic")) return null;
        double fii = v.getOrDefault("InstitutionsForeign", Double.NaN);
        double dii = v.getOrDefault("InstitutionsDomestic", Double.NaN);
        double mf = v.getOrDefault("MutualFundsOrUTI", Double.NaN);
        double prom = !Double.isNaN(promoter) ? promoter : v.getOrDefault("ShareholdingOfPromoterAndPromoterGroup", Double.NaN);
        return new Fund.Holders(date, prom, fii, dii, mf, publicHolding);
    }

    /** True once the text read so far holds all three institution facts (foreign, domestic, mutual funds): the download can stop. */
    public static boolean hasInstitutionFacts(String xml) {
        Fund.Holders h = parseXbrl(xml, null, Double.NaN, Double.NaN);
        return h != null && !Double.isNaN(h.fii) && !Double.isNaN(h.dii) && !Double.isNaN(h.mutualFunds);
    }

    // ------------------------------------------------------------------ NSE pledge

    /** Percentage of promoter shares pledged and the quarter, as {pct, epochDay}; null when not given. */
    public static double[] parsePledge(String json) {
        for (Object o : MiniJson.arr(MiniJson.parse(json), "data")) {
            double pct = num(MiniJson.str(o, "percPromoterShares"));
            LocalDate d = nseDate(MiniJson.str(o, "shp"));
            if (Double.isNaN(pct) || d == null) continue;
            return new double[] {pct, d.toEpochDay()};
        }
        return null;
    }

    // ------------------------------------------------------------------ NSE indices (P/E per index)

    /** Index name (upper case, as NSE writes it) to {pe, pb}; entries with P/E zero (no P/E published) are left out. */
    public static Map<String, double[]> parseIndexPe(String json) {
        Map<String, double[]> out = new HashMap<>();
        for (Object o : MiniJson.arr(MiniJson.parse(json), "data")) {
            String name = MiniJson.str(o, "index").trim().toUpperCase(Locale.ROOT);
            double pe = MiniJson.num(o, "pe"), pb = MiniJson.num(o, "pb");
            if (name.isEmpty() || Double.isNaN(pe) || pe <= 0) continue;
            out.put(name, new double[] {pe, Double.isNaN(pb) ? Double.NaN : pb});
        }
        return out;
    }

    // ------------------------------------------------------------------ which index to compare with

    /** NSE index, spoken English, spoken Tamil. */
    public static final String[][] SECTOR_NAMES = {
            {"NIFTY IT", "Nifty IT", "நிஃப்டி ஐடி"},
            {"NIFTY BANK", "Nifty Bank", "நிஃப்டி வங்கி"},
            {"NIFTY PRIVATE BANK", "Nifty Private Bank", "நிஃப்டி தனியார் வங்கி"},
            {"NIFTY PSU BANK", "Nifty PSU Bank", "நிஃப்டி அரசு வங்கி"},
            {"NIFTY FINANCIAL SERVICES", "Nifty Financial Services", "நிஃப்டி நிதிச் சேவை"},
            {"NIFTY AUTO", "Nifty Auto", "நிஃப்டி ஆட்டோ"},
            {"NIFTY PHARMA", "Nifty Pharma", "நிஃப்டி மருந்து"},
            {"NIFTY HEALTHCARE INDEX", "Nifty Healthcare", "நிஃப்டி ஹெல்த்கேர்"},
            {"NIFTY FMCG", "Nifty FMCG", "நிஃப்டி FMCG"},
            {"NIFTY METAL", "Nifty Metal", "நிஃப்டி உலோகம்"},
            {"NIFTY REALTY", "Nifty Realty", "நிஃப்டி ரியல் எஸ்டேட்"},
            {"NIFTY OIL & GAS", "Nifty Oil and Gas", "நிஃப்டி எண்ணெய் எரிவாயு"},
            {"NIFTY ENERGY", "Nifty Energy", "நிஃப்டி எனர்ஜி"},
            {"NIFTY CEMENT", "Nifty Cement", "நிஃப்டி சிமெண்ட்"},
            {"NIFTY CHEMICALS", "Nifty Chemicals", "நிஃப்டி கெமிக்கல்"},
            {"NIFTY MEDIA", "Nifty Media", "நிஃப்டி மீடியா"},
            {"NIFTY CONSUMER DURABLES", "Nifty Consumer Durables", "நிஃப்டி நுகர்வோர் பொருட்கள்"},
            {"NIFTY INFRASTRUCTURE", "Nifty Infrastructure", "நிஃப்டி கட்டமைப்பு"},
            {"NIFTY INDIA DEFENCE", "Nifty India Defence", "நிஃப்டி பாதுகாப்பு"},
            {"NIFTY 500", "Nifty 500", "நிஃப்டி 500"},
    };

    private static final java.util.Set<String> PSU_BANKS = new java.util.HashSet<>(java.util.Arrays.asList(
            "SBIN", "BANKBARODA", "PNB", "CANBK", "UNIONBANK", "INDIANB", "BANKINDIA", "IOB", "UCOBANK", "CENTRALBK", "MAHABANK", "PSB"));

    /** The NSE index whose P/E a company is compared with, from Yahoo's industry (Nifty 500 when nothing fits). */
    public static String benchmarkFor(String nseCode, String industry, String sector) {
        String i = industry == null ? "" : industry.toLowerCase(Locale.ROOT);
        String s = sector == null ? "" : sector.toLowerCase(Locale.ROOT);
        if (i.contains("bank")) return PSU_BANKS.contains(nseCode) ? "NIFTY PSU BANK" : "NIFTY PRIVATE BANK";
        if (i.contains("information technology") || i.contains("software") || i.startsWith("it services")) return "NIFTY IT";
        if (i.contains("auto")) return "NIFTY AUTO";
        if (i.contains("drug") || i.contains("biotech")) return "NIFTY PHARMA";
        if (i.contains("medical") || i.contains("diagnostic") || i.contains("healthcare")) return "NIFTY HEALTHCARE INDEX";
        if (i.contains("household") || i.contains("packaged foods") || i.contains("beverages") || i.contains("tobacco") || i.contains("confection")
                || i.contains("farm products") || i.contains("food distribution")) return "NIFTY FMCG";
        if (i.contains("steel") || i.contains("aluminum") || i.contains("copper") || i.contains("industrial metals") || i.contains("gold")
                || i.contains("coking coal")) return "NIFTY METAL";
        if (i.contains("real estate")) return "NIFTY REALTY";
        if (i.contains("oil & gas") || i.contains("regulated gas") || i.contains("thermal coal")) return "NIFTY OIL & GAS";
        if (i.contains("utilities") || i.contains("independent power") || i.contains("renewable")) return "NIFTY ENERGY";
        if (i.contains("credit services") || i.contains("insurance") || i.contains("capital markets") || i.contains("mortgage")
                || i.contains("asset management") || s.contains("financial")) return "NIFTY FINANCIAL SERVICES";
        if (i.contains("building materials")) return "NIFTY CEMENT";
        if (i.contains("chemicals") || i.contains("agricultural inputs")) return "NIFTY CHEMICALS";
        if (i.contains("broadcasting") || i.contains("entertainment") || i.contains("advertising") || i.contains("publishing")) return "NIFTY MEDIA";
        if (i.contains("consumer electronics") || i.contains("furnishings") || i.contains("appliances")) return "NIFTY CONSUMER DURABLES";
        if (i.contains("aerospace") || i.contains("defense")) return "NIFTY INDIA DEFENCE";
        if (i.contains("engineering & construction") || i.contains("infrastructure")) return "NIFTY INFRASTRUCTURE";
        return "NIFTY 500";
    }

    /** Spoken name of an NSE index from {@link #SECTOR_NAMES}. */
    public static String indexName(String index, boolean tamil) {
        for (String[] r : SECTOR_NAMES) if (r[0].equals(index)) return tamil ? r[2] : r[1];
        return index;
    }

    // ------------------------------------------------------------------ putting the replies together

    /**
     * Builds the company from whatever the sources returned (null for a source that failed). Nothing here
     * touches the network; {@link FundData} fetches and calls this.
     */
    public static Fund build(String nseCode, String seriesJson, String searchJson, String holdingsJson, String xbrlNow, String xbrlBefore,
                             String pledgeJson, String indicesJson) {
        Fund f = new Fund(nseCode);
        if (seriesJson == null || !parseSeries(seriesJson, f)) f.missing.add("ratios");
        if (searchJson != null) parseSearch(searchJson, f);
        List<Quarter> quarters = holdingsJson == null ? new ArrayList<>() : parseQuarters(holdingsJson);
        if (quarters.isEmpty()) {
            f.missing.add("holdings");
        } else {
            for (int i = 0; i < Math.min(quarters.size(), 4); i++) {
                f.promoterHistory.add(new double[] {quarters.get(i).promoter, quarters.get(i).publicHolding});
                f.promoterDates.add(quarters.get(i).date);
            }
            Quarter q0 = quarters.get(0);
            f.holders = parseXbrl(xbrlNow, q0.date, q0.promoter, q0.publicHolding);
            if (quarters.size() > 1) {
                Quarter q1 = quarters.get(1);
                f.holdersBefore = parseXbrl(xbrlBefore, q1.date, q1.promoter, q1.publicHolding);
            }
            if (f.holders == null) f.holdersBefore = null;
        }
        if (pledgeJson != null) {
            double[] p = parsePledge(pledgeJson);
            if (p != null) {
                f.pledgedPct = p[0];
                f.pledgeDate = LocalDate.ofEpochDay((long) p[1]);
            }
        }
        if (pledgeJson == null || Double.isNaN(f.pledgedPct)) f.missing.add("pledge");
        f.benchmarkIndex = benchmarkFor(nseCode, f.industry, f.sector);
        Map<String, double[]> idx = indicesJson == null ? new HashMap<>() : parseIndexPe(indicesJson);
        double[] b = idx.get(f.benchmarkIndex);
        if (b == null && !f.benchmarkIndex.equals("NIFTY 500")) {
            f.benchmarkIndex = "NIFTY 500";
            b = idx.get("NIFTY 500");
        }
        if (b != null) {
            f.benchmarkPe = b[0];
            f.benchmarkPb = b[1];
        } else {
            f.missing.add("sector");
        }
        return f;
    }
}
