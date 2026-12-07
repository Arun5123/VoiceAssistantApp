package com.example.voiceassistant.features.honesty;

/** The data sources the assistant reads, one adapter each (no fallback chains). Names are what is spoken. */
public final class Sources {
    private Sources() {}

    public static final String YAHOO = "Yahoo Finance";
    public static final String NSE = "NSE";
    public static final String BSE = "BSE";
    public static final String METEO = "Open-Meteo";
    public static final String ERAPI = "open.er-api";
    public static final String NEWS = "Google News";
    public static final String WIKI = "Wikipedia";
    public static final String GROWW = "Groww";

    public static final String[] ALL = {YAHOO, NSE, BSE, METEO, ERAPI, NEWS, WIKI};

    /** The source a URL belongs to (so one place decides, and tests can check it). */
    public static String of(String url) {
        if (url == null) return "other";
        String u = url.toLowerCase(java.util.Locale.ROOT);
        if (u.contains("finance.yahoo.com")) return YAHOO;
        if (u.contains("nseindia")) return NSE;
        if (u.contains("bseindia")) return BSE;
        if (u.contains("open-meteo.com")) return METEO;
        if (u.contains("er-api.com")) return ERAPI;
        if (u.contains("news.google.com")) return NEWS;
        if (u.contains("groww.in")) return GROWW;
        if (u.contains("wikipedia.org") || u.contains("wikidata.org")) return WIKI;
        int at = u.indexOf("://");
        String rest = at < 0 ? u : u.substring(at + 3);
        int end = rest.indexOf('/');
        return end < 0 ? rest : rest.substring(0, end);
    }
}
