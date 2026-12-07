package com.example.voiceassistant.features.markets;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a markets sentence asks (pure Java; null when it isn't ours). Anchored on market words (breakout, gold, silver, rupee,
 * currency) plus a question or rate word, so shopping, loans, alerts and plain money talk stay with their own features. Phrases
 * about international spot prices, USD/INR and trader alerts are left to the trader feature.
 */
public final class MarketsIntent {
    public enum Type { BREAKOUTS, METALS, FX_ALL, FX_ONE, AUTO_ON, AUTO_OFF, REFRESH }

    public final Type type;
    /** BREAKOUTS: "IN", "US" or "BOTH". METALS: "GOLD", "SILVER" or "" for both. FX_ONE: the currency code. */
    public final String word;
    /** METALS: "INDIA", "DUBAI", "USA" or "" for all three. */
    public final String region;

    private MarketsIntent(Type type, String word, String region) {
        this.type = type;
        this.word = word;
        this.region = region;
    }

    static String normalise(String command) {
        if (command == null) return "";
        String c = command.toLowerCase(Locale.ROOT).replace("’", "'");
        c = c.replaceAll("[^a-z0-9' ]", " ").replaceAll("\\bto day\\b", "today").replaceAll("\\s+", " ").trim();
        c = c.replaceAll("^(?:hey |ok |okay )?jarvis,? ?", "").replaceAll("^(?:please |can you |could you |will you )", "");
        c = c.replaceAll("\\btodays\\b", "today's").replaceAll("\\bwhat's\\b", "what is");
        return c;
    }

    private static boolean has(String c, String regex) {
        return Pattern.compile(regex).matcher(c).find();
    }

    private static final String QUESTION = "\\b(?:rate|rates|price|prices|cost|worth|value|how much|how is|how are|how's|what is|what are|show|tell me|today|today's|now|current|latest|update|check)\\b";
    private static final String NOT_OURS = "\\b(?:loan|loans|bond|bonds|etf|fund|funds|scheme|schemes|jewel\\w*|chennai|coimbatore|madurai|tamil nadu|kerala|mumbai|delhi|pawn|mortgage|"
            + "sovereign|pavan|sovereign|buy|bought|sell|sold|save|saving|savings|invest\\w*|alert|alerts|remind|reminder|when|crosses|falls|above|below|"
            + "international|spot|comex|ounce|oz|futures|dollar|dollars|usd|crude|bitcoin|convert|calculator|emi|wedding|marriage|gift|price of my|my)\\b";

    public static MarketsIntent parse(String command) {
        String c = normalise(command);
        if (c.isEmpty() || c.split(" ").length > 16) return null;

        // ------------------------------------------------------------ switches
        if (c.matches("^(?:turn|switch|set) (?:on|off) (?:the )?(?:market|breakout|breakouts|rates?|gold) (?:scans?|scanning|updates?|refresh|checks?)(?: updates?)?$")
                || c.matches("^(?:stop|start|enable|disable|pause|resume) (?:the )?(?:market|breakout|breakouts) (?:scans?|scanning|updates?|refresh|checks?)(?: updates?)?$")) {
            boolean off = has(c, "\\b(?:off|stop|disable|pause)\\b");
            return new MarketsIntent(off ? Type.AUTO_OFF : Type.AUTO_ON, "", "");
        }
        if (c.matches("^(?:refresh|update|redo|rerun|run) (?:the )?(?:market data|market scan|markets|breakout scan|breakouts|rates)(?: now| again)?$")
                || c.matches("^scan (?:the )?(?:market|markets|breakouts|stocks)(?: again| now)+$") || c.matches("^scan for breakouts(?: now| again)?$")) {
            return new MarketsIntent(Type.REFRESH, "", "");
        }

        // ------------------------------------------------------------ breakouts
        if (has(c, "\\bbreak ?outs?\\b|\\bbreaking out\\b|\\bbroke out\\b") && !has(c, "\\b(?:alert|remind|when|my )\\b|\\bwhy\\b|\\bmeaning\\b|\\bwhat is a\\b|\\bexplain\\b")) {
            boolean us = has(c, "\\b(?:us|usa|u s|america|american|wall street|nasdaq|s and p|s p|dow|new york|united states)\\b");
            boolean in = has(c, "\\b(?:india|indian|nifty|nse|sensex|bse)\\b");
            return new MarketsIntent(Type.BREAKOUTS, us && !in ? "US" : in && !us ? "IN" : "BOTH", "");
        }

        // ------------------------------------------------------------ gold and silver
        boolean gold = has(c, "\\bgold\\b"), silver = has(c, "\\bsilver\\b");
        if ((gold || silver) && has(c, QUESTION) && !has(c, NOT_OURS) && !has(c, "\\b\\d+\\b(?<!22)(?<!24)(?<!18)(?! ?k)(?! ?carat)")) {
            boolean dubai = has(c, "\\b(?:dubai|uae|abu dhabi|sharjah|emirates)\\b");
            boolean india = has(c, "\\b(?:india|indian|rupees|inr)\\b");
            boolean usa = has(c, "\\b(?:us|usa|u s|america|american|united states|new york)\\b");
            int regions = (dubai ? 1 : 0) + (india ? 1 : 0) + (usa ? 1 : 0);
            // A bare "gold rate today" or "gold price" is a question about local shop rates (the web answer) or the trader's
            // international price: only a place, both metals, or a carat takes it here.
            if (regions == 0 && !(gold && silver) && !has(c, "\\b(?:22|24|18) ?(?:k|kt|carat|karat)\\b")) return null;
            String region = regions == 1 ? (dubai ? "DUBAI" : india ? "INDIA" : "USA") : "";
            return new MarketsIntent(Type.METALS, gold && !silver ? "GOLD" : silver && !gold ? "SILVER" : "", region);
        }

        // ------------------------------------------------------------ currencies
        if (has(c, "\\b(?:usd ?inr|dollar to rupee|dollar rupee|convert|conversion|exchange rate calculator)\\b") || has(c, "\\d")) return null;
        if (has(c, "\\b(?:currency|currencies|forex)\\b") && has(c, "\\b(?:update|rates?|today|now|movement|movements|summary|news|status|check|how|latest|report)\\b")
                && !has(c, "\\b(?:bitcoin|crypto|card|travel|loan|send|transfer)\\b")) {
            return new MarketsIntent(Type.FX_ALL, "", "");
        }
        if (has(c, "\\brupee\\b|\\brupees\\b|\\binr\\b") && has(c, "\\b(?:how is|how's|how are|update|doing|weak|weaker|weakened|strong|stronger|strengthened|against|versus|vs|movement|value|rate|fall|fell|falling|rise|rising|today)\\b")
                && !has(c, "\\b(?:spent|pay|paid|send|bought|salary|balance|per month|cost|costs|price of|loan|emi|lakh|crore|thousand|hundred|my)\\b")) {
            // The plain "how is the rupee (doing/today)" and "rupee rate" questions are the trader feature's (USD/INR with the day's move).
            if (c.matches("^(?:how is|how are) (?:the )?(?:indian )?rupee(?: doing| today| trading| moving| now)*$")
                    || c.matches("^(?:what is )?(?:the )?(?:indian )?rupee (?:rate|value|price|level)(?: today| now| against the dollar| vs dollar)*$")) return null;
            String code = codeIn(c);
            return code.isEmpty() ? new MarketsIntent(Type.FX_ALL, "", "") : new MarketsIntent(Type.FX_ONE, code, "");
        }
        if (has(c, "\\b(?:dollar|euro|pound|dirham|yen|singapore dollar|sterling)\\b") && has(c, "\\b(?:rate|rates|price|value)\\b")
                && has(c, "\\b(?:today|now|current|latest|update)\\b") && !has(c, "\\b(?:bitcoin|crypto|gold|silver|oil|crude|my|buy|sell)\\b")) {
            String code = codeIn(c);
            // "dollar rate today" stays with the trader feature (USD/INR)
            if (!code.isEmpty() && !code.equals("USD")) return new MarketsIntent(Type.FX_ONE, code, "");
        }
        return null;
    }

    private static String codeIn(String c) {
        if (has(c, "\\b(?:euro|euros|eur)\\b")) return "EUR";
        if (has(c, "\\b(?:pound|pounds|sterling|gbp)\\b")) return "GBP";
        if (has(c, "\\b(?:dirham|dirhams|aed)\\b")) return "AED";
        if (has(c, "\\b(?:singapore|sgd)\\b")) return "SGD";
        if (has(c, "\\b(?:yen|jpy)\\b")) return "JPY";
        if (has(c, "\\b(?:dollar|dollars|usd)\\b")) return "USD";
        return "";
    }
}
