package com.example.voiceassistant.features.invest;

import java.util.List;
import java.util.Locale;

/**
 * Picks the Indian listing from a Yahoo Finance search reply
 * ({@code {"quotes":[{"symbol":"INFY.NS","quoteType":"EQUITY","longname":"Infosys Limited"}]}}): the NSE
 * share first, the BSE one otherwise. Pure Java.
 */
public final class SymbolSearch {
    private SymbolSearch() {}

    /** Null when the reply lists no Indian share or fund. */
    public static Stock pick(String json) {
        List<Object> quotes = MiniJson.arr(MiniJson.parse(json), "quotes");
        for (String suffix : new String[] {".NS", ".BO"}) {
            for (Object q : quotes) {
                String symbol = MiniJson.str(q, "symbol").toUpperCase(Locale.ROOT);
                String type = MiniJson.str(q, "quoteType");
                if (!symbol.endsWith(suffix) || !(type.equals("EQUITY") || type.equals("ETF") || type.equals("MUTUALFUND"))) continue;
                Stock bundled = Symbols.bySymbol(symbol);
                if (bundled != null) return bundled;
                String name = MiniJson.str(q, "longname");
                if (name.isEmpty()) name = MiniJson.str(q, "shortname");
                return new Stock(symbol, Stock.spokenName(name));
            }
        }
        return null;
    }
}
