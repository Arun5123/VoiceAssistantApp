package com.example.voiceassistant.answers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure parsing for the web-backed answer types (weather, news, currency) and their responses. */
public final class QueryParsers {
    private QueryParsers() {}

    // ------------------------------------------------------------------ weather

    private static final Pattern WEATHER = Pattern.compile(
            "\\b(weather|temperature|forecast|rain|raining|humid|humidity|sunny|hot outside|cold outside|umbrella)\\b"
                    + "|வானிலை|மழை|வெப்பநிலை|வெயில்|டெம்பரேச்சர்|குடை",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern WEATHER_FILLER = Pattern.compile(
            "\\b(what|what's|whats|is|the|weather|temperature|forecast|like|today|tomorrow|now|will|it|rain|raining|be|"
                    + "going|to|in|at|for|of|how|hot|cold|outside|humid|humidity|sunny|do|i|need|an|umbrella|current|currently|"
                    + "there|here|please|tell|me|right|on|day|days|after|next|this|coming|week|weekend|"
                    + "monday|tuesday|wednesday|thursday|friday|saturday|sunday|january|february|march|april|may|june|july|"
                    + "august|september|october|november|december|morning|afternoon|evening|night|tonight|later|soon|"
                    + "should|carry|take|bring|a|any|chance|expected|we|my|get|going|gonna|look|looks|will|there)\\b"
                    + "|வானிலை|மழை|வெப்பநிலை|வெயில்|டெம்பரேச்சர்|குடை|இன்று|இன்னைக்கு|நாளை|நாளைக்கு|எப்படி|என்ன|இருக்கு|இருக்கும்|"
                    + "பெய்யுமா|வருமா|உள்ளது|சொல்லு|தேவையா|\\?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** "what's" -> "what", "today's" -> "today", so filler words match. */
    private static String stripContractions(String q) {
        return q.toLowerCase(Locale.ROOT).replaceAll("['’]s\\b", "");
    }

    public static boolean isWeatherQuestion(String q) {
        return WEATHER.matcher(q).find();
    }

    public static boolean wantsTomorrow(String q) {
        return q.toLowerCase(Locale.ROOT).contains("tomorrow") || q.contains("நாளை");
    }

    /**
     * Which forecast day a weather question means, 0 (today) to 6: "tomorrow", "day after tomorrow",
     * "in 3 days", "on friday", "on 6 november". Days outside the week ahead count as today.
     */
    public static int dayOffset(String q, java.time.LocalDate today) {
        int n = rawDayOffset(q, today);
        return n >= 0 && n <= 6 ? n : 0;
    }

    /** A day was named that the 7-day forecast doesn't reach ("weather on 20 november", "next friday"). */
    public static boolean beyondForecast(String q, java.time.LocalDate today) {
        return rawDayOffset(q, today) > 6;
    }

    /** Days from today to the day named in the question; -1 when none (or a past date). */
    private static int rawDayOffset(String q, java.time.LocalDate today) {
        String t = q.toLowerCase(Locale.ROOT);
        int n = -1;
        if (t.contains("day after tomorrow") || t.contains("நாளை மறுநாள்")) n = 2;
        else if (t.contains("tomorrow") || t.contains("நாளை")) n = 1;
        java.util.regex.Matcher in = java.util.regex.Pattern.compile("\\bin (\\d{1,2}) days?\\b").matcher(t);
        if (n < 0 && in.find()) n = Integer.parseInt(in.group(1));
        if (n < 0) {
            for (java.time.DayOfWeek d : java.time.DayOfWeek.values()) {
                if (t.matches(".*\\b" + d.name().toLowerCase(Locale.ROOT) + "\\b.*")) {
                    n = (d.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
                    // "next friday" said on a Friday is a week away.
                    if (n == 0 && t.matches(".*\\bnext\\b.*")) n = 7;
                    break;
                }
            }
        }
        java.util.regex.Matcher dm = java.util.regex.Pattern.compile(
                "\\b(\\d{1,2}) (january|february|march|april|may|june|july|august|september|october|november|december)\\b").matcher(t);
        if (n < 0 && dm.find()) {
            try {
                java.time.LocalDate d = java.time.LocalDate.of(today.getYear(),
                        java.time.Month.valueOf(dm.group(2).toUpperCase(Locale.ROOT)), Integer.parseInt(dm.group(1)));
                n = (int) java.time.temporal.ChronoUnit.DAYS.between(today, d);
            } catch (java.time.DateTimeException ignored) {
                // not a real date
            }
        }
        return n;
    }

    /** City named in a weather question, or null for "here". */
    public static String weatherCity(String q) {
        String rest = WEATHER_FILLER.matcher(stripContractions(q)).replaceAll(" ")
                .replaceAll("[^\\p{L}\\p{M} ]", " ").replaceAll("\\s+", " ").trim();
        if (rest.isEmpty()) return null;
        // Tamil locative: "சென்னையில்" -> "சென்னை", "மதுரைல" -> "மதுரை"
        rest = rest.replaceAll("(யில்|இல்|ல்|ல)$", "");
        return rest.split(" ").length <= 3 ? rest : null;
    }

    /** WMO weather interpretation codes used by Open-Meteo. */
    public static String weatherDescription(int code, boolean tamil) {
        if (code == 0) return tamil ? "தெளிவான வானம்" : "clear skies";
        if (code <= 2) return tamil ? "ஓரளவு மேகமூட்டம்" : "partly cloudy";
        if (code == 3) return tamil ? "மேகமூட்டம்" : "overcast";
        if (code == 45 || code == 48) return tamil ? "பனிமூட்டம்" : "foggy";
        if (code >= 51 && code <= 57) return tamil ? "தூறல்" : "light drizzle";
        if (code >= 61 && code <= 67) return tamil ? "மழை" : "rain";
        if (code >= 71 && code <= 77) return tamil ? "பனிப்பொழிவு" : "snow";
        if (code >= 80 && code <= 82) return tamil ? "மழைச் சாரல்" : "rain showers";
        if (code >= 95) return tamil ? "இடியுடன் கூடிய மழை" : "thunderstorms";
        return tamil ? "மாறுபட்ட வானிலை" : "mixed weather";
    }

    // ------------------------------------------------------------------ news

    private static final Pattern NEWS = Pattern.compile(
            "\\b(news|headlines|headline)\\b|செய்திகள்|தலைப்புச் செய்தி|நியூஸ்|செய்தி என்ன",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NEWS_FILLER = Pattern.compile(
            "\\b(what|what's|whats|is|are|the|news|headlines|headline|latest|today|todays|today's|top|tell|me|read|any|"
                    + "about|on|in|of|for|give|please|current|breaking|some|i|i'd|id|want|wanna|would|like|to|hear|listen|know|can|could|you|let|let's|lets|us|catch|up|with|get|check|show|play|sir|jarvis)\\b|செய்திகள்|செய்தி|நியூஸ்|இன்றைய|இன்று|சமீபத்திய|"
                    + "முக்கிய|தலைப்புச்|சொல்லு|சொல்லுங்க|படி|என்ன|\\?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static boolean isNewsRequest(String q) {
        return NEWS.matcher(q).find();
    }

    /** "cricket news" -> "cricket"; "news" -> null (top stories). */
    public static String newsTopic(String q) {
        String rest = NEWS_FILLER.matcher(stripContractions(q)).replaceAll(" ").replaceAll("\\s+", " ").trim();
        return rest.isEmpty() ? null : rest;
    }

    private static final Pattern RSS_ITEM_TITLE = Pattern.compile("<item>\\s*<title>(.*?)</title>", Pattern.DOTALL);

    /** Headlines from a Google News RSS feed, with the " - Publisher" suffix removed. */
    public static List<String> rssHeadlines(String rss, int max) {
        List<String> out = new ArrayList<>();
        if (rss == null) return out;
        Matcher m = RSS_ITEM_TITLE.matcher(rss);
        while (m.find() && out.size() < max) {
            String title = unescape(m.group(1).replace("<![CDATA[", "").replace("]]>", ""));
            title = title.replaceAll("\\s+[-–|]\\s+[^-–|]{2,60}$", "").trim();
            if (!title.isEmpty()) out.add(title);
        }
        return out;
    }

    static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
    }

    /** Questions about things that change; answered from recent news when no fact lookup fits. */
    private static final Pattern RECENT = Pattern.compile(
            "\\b(last|latest|recent|recently|today|yesterday|tonight|this week|this year|won|win|winner|score|result|"
                    + "match|election|price|launched|released|announced|20[2-9][0-9])\\b|இன்று|நேற்று|சமீபத்திய|வென்றது|வெற்றி|ஸ்கோர்|முடிவு|விலை",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static boolean isTimeSensitive(String q) {
        return RECENT.matcher(q).find();
    }

    // ------------------------------------------------------------------ currency

    public static final class CurrencyQuery {
        public final double amount;
        public final String from;
        public final String to;

        CurrencyQuery(double amount, String from, String to) {
            this.amount = amount;
            this.from = from;
            this.to = to;
        }
    }

    private static final Map<String, String> CURRENCIES = new HashMap<>();

    private static void currency(String code, String... names) {
        for (String n : names) CURRENCIES.put(n, code);
    }

    static {
        currency("INR", "rupee", "rupees", "inr", "rs", "₹", "ரூபாய்", "ரூபாயில்");
        currency("USD", "dollar", "dollars", "usd", "us dollar", "us dollars", "$", "டாலர்", "டாலரின்");
        currency("EUR", "euro", "euros", "eur", "யூரோ");
        currency("GBP", "pound sterling", "british pound", "british pounds", "gbp", "pounds sterling", "பவுண்ட்");
        currency("AED", "dirham", "dirhams", "aed", "திர்ஹாம்");
        currency("SAR", "riyal", "riyals", "saudi riyal", "sar", "ரியால்");
        currency("SGD", "singapore dollar", "singapore dollars", "sgd");
        currency("MYR", "ringgit", "myr");
        currency("JPY", "yen", "jpy");
        currency("CNY", "yuan", "cny");
        currency("KWD", "kuwaiti dinar", "dinar", "kwd");
        currency("CAD", "canadian dollar", "canadian dollars", "cad");
        currency("AUD", "australian dollar", "australian dollars", "aud");
        currency("LKR", "sri lankan rupee", "sri lankan rupees", "lkr");
    }

    private static final String CURRENCY_NAMES;

    static {
        List<String> names = new ArrayList<>(CURRENCIES.keySet());
        names.sort((a, b) -> b.length() - a.length()); // longest first: "singapore dollar" before "dollar"
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            if (sb.length() > 0) sb.append('|');
            sb.append(Pattern.quote(n));
        }
        // Whole names only, so "hours" doesn't contain the rupee abbreviation "rs".
        CURRENCY_NAMES = "(?<![\\p{L}])(?:" + sb + ")(?![\\p{L}\\p{M}])";
    }

    private static final Pattern CONVERSION = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)?\\s*(" + CURRENCY_NAMES + ")\\s+(?:to|in|into|equals|=)\\s+(" + CURRENCY_NAMES + ")",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern RATE = Pattern.compile(
            "(" + CURRENCY_NAMES + ")\\s*(?:rate|price|value|exchange rate|மதிப்பு|ரேட்|விலை)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** "50 euros in rupees", "dollar rate", "டாலர் மதிப்பு" -> amount/from/to; null otherwise. */
    public static CurrencyQuery parseCurrency(String question) {
        String q = question.toLowerCase(Locale.ROOT).replace(",", "");
        Matcher m = CONVERSION.matcher(q);
        if (m.find()) {
            String from = CURRENCIES.get(m.group(2));
            String to = CURRENCIES.get(m.group(3));
            if (from != null && to != null && !from.equals(to)) {
                double amount = m.group(1) != null ? Double.parseDouble(m.group(1)) : 1;
                return new CurrencyQuery(amount, from, to);
            }
        }
        m = RATE.matcher(q);
        if (m.find()) {
            String from = CURRENCIES.get(m.group(1));
            if (from != null && !from.equals("INR")) return new CurrencyQuery(1, from, "INR");
        }
        return null;
    }
}
