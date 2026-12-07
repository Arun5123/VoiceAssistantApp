package com.example.voiceassistant.features.invest;

import java.util.Locale;

/** A listed share or an index: its Yahoo Finance symbol ("TCS.NS", "^NSEI") and how to say it. Pure Java. */
public final class Stock {
    public final String symbol;
    public final String name;

    public Stock(String symbol, String name) {
        this.symbol = symbol == null ? "" : symbol.trim().toUpperCase(Locale.ROOT);
        this.name = name == null || name.trim().isEmpty() ? base() : name.trim();
    }

    /** The exchange code without the suffix: "TCS.NS" -> "TCS". */
    public String base() {
        int dot = symbol.lastIndexOf('.');
        return dot > 0 ? symbol.substring(0, dot) : symbol;
    }

    public boolean isIndex() {
        return symbol.startsWith("^");
    }

    /** "Reliance Industries Limited" -> "reliance industries": for comparing company names. */
    public static String plainName(String name) {
        if (name == null) return "";
        String s = name.toLowerCase(Locale.ROOT).replace("&", " and ").replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\b(?:limited|ltd|the|company|co|corporation|corp)\\b", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    /** "RELIANCE INDUSTRIES LTD" -> "Reliance Industries" (a name fit to be spoken). */
    public static String spokenName(String official) {
        if (official == null) return "";
        String s = official.replaceAll("(?i)\\s+(?:limited|ltd\\.?)$", "").trim();
        if (!s.equals(s.toUpperCase(Locale.ROOT)) || s.length() <= 4) return s;
        StringBuilder sb = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.length() <= 3 && !w.matches("and|of|the") ? w.toUpperCase(Locale.ROOT)
                    : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Stock && ((Stock) o).symbol.equals(symbol);
    }

    @Override
    public int hashCode() {
        return symbol.hashCode();
    }

    @Override
    public String toString() {
        return symbol + " (" + name + ")";
    }
}
