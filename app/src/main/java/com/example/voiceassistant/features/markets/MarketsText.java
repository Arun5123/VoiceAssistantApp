package com.example.voiceassistant.features.markets;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.trader.NseCalendar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What Jarvis says about breakouts, currencies, gold and silver. Pure Java. Every answer says it is information only; India and
 * Dubai gold and silver say they are estimates. No placeholders: every sentence is finished text.
 */
public final class MarketsText {
    private MarketsText() {}

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH);
    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    public static String notAdvice(boolean ta) {
        return ta ? "இது தகவலுக்காக மட்டுமே, வர்த்தக ஆலோசனை அல்ல." : "This is for information only, not trading advice.";
    }

    public static String offline(boolean ta) {
        return ta ? "சந்தை தகவலை இப்போது பெற முடியவில்லை. இணைய இணைப்பைச் சரிபார்த்து மீண்டும் கேளுங்கள்."
                : "I couldn't reach the market data just now. Check your internet connection and ask me again.";
    }

    public static String estimateNote(boolean ta) {
        return ta ? "இவை சர்வதேச விலையிலிருந்து கணக்கிடப்பட்ட தோராய மதிப்பு; உள்ளூர் வரி, கூடுதல் கட்டணம் இல்லாதது. நகைக்கடை விலை வேறுபடும்."
                : "These are estimates worked out from the international price, without local taxes, duty or dealer premium. A jeweller's rate will differ.";
    }

    /** "6:35 pm" in India time. */
    public static String clock(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), NseCalendar.IST).format(TIME).toLowerCase(Locale.ENGLISH);
    }

    private static String dayName(LocalDate d, boolean ta) {
        return ta ? DAYS_TA[d.getDayOfWeek().getValue() - 1] : d.format(DAY);
    }

    /** A name fit to be spoken: "Apple Inc." becomes "Apple". */
    public static String spoken(String name, String ticker) {
        if (name == null || name.isEmpty()) return ticker;
        String s = name.replaceAll("(?i)[,.]?\\s+(?:incorporated|inc|corporation|corp|company|co|plc|holdings|limited|ltd)\\.?$", "").trim();
        s = Stock.spokenName(s);
        return s.isEmpty() ? ticker : s;
    }

    private static String sig(Breakout b, boolean ta) {
        List<String> parts = new ArrayList<>();
        if (b.has(Breakout.RANGE)) {
            String vol = Double.isNaN(b.volumeRatio) ? "" : InvestText.price(Math.round(b.volumeRatio * 10) / 10.0);
            parts.add(ta ? "20 நாள் உச்சத்தைத் தாண்டி, வழக்கத்தைவிட " + vol + " மடங்கு வர்த்தகம்"
                    : "above its 20-day high on " + vol + " times the usual volume");
        }
        if (b.has(Breakout.HIGH52)) parts.add(ta ? "புதிய 52 வார உச்சம்" : "a new 52-week high");
        if (b.has(Breakout.GAP)) {
            parts.add(ta ? InvestText.pct(b.gapPct, true) + " கேப்-அப், தக்கவைத்துள்ளது" : "gapped up " + InvestText.pct(b.gapPct, false) + " and holding");
        }
        return String.join(ta ? "; " : "; ", parts);
    }

    private static String one(Breakout b, boolean ta) {
        String name = spoken(b.name, b.ticker());
        String move = Double.isNaN(b.dayPct) ? "" : ta ? ", " + InvestText.pct(b.dayPct, true) + (b.dayPct >= 0 ? " உயர்வு" : " சரிவு")
                : ", " + (b.dayPct >= 0 ? "up " : "down ") + InvestText.pct(b.dayPct, false);
        return name + move + ": " + sig(b, ta);
    }

    public static String marketName(String market, boolean ta) {
        return "US".equals(market) ? (ta ? "அமெரிக்க" : "US") : (ta ? "இந்திய" : "Indian");
    }

    /** The breakouts of one market, strongest first, at most {@code speak} of them spoken. */
    public static String breakouts(String market, MarketsSnapshot s, int speak, long nowMs, boolean ta) {
        boolean us = "US".equals(market);
        List<Breakout> list = s.breakouts(market);
        long asOf = us ? s.usAsOf : s.indiaAsOf;
        boolean stale = us ? s.usStale : s.indiaStale;
        String kind = us ? s.usScanKind : s.indiaScanKind, day = us ? s.usScanDay : s.indiaScanDay;
        if (asOf <= 0) return null;
        String when = scanWhen(kind, day, asOf, ta);
        String head = ta ? marketName(market, true) + " சந்தை " + when + ": " : marketName(market, false) + " market " + when + ": ";
        if (list.isEmpty()) {
            return head + (ta ? "புதிய பிரேக்அவுட் எதுவும் இல்லை. " : "no stocks broke out. ") + staleNote(stale, asOf, ta) + notAdvice(ta);
        }
        int n = Math.min(speak, list.size());
        StringBuilder sb = new StringBuilder(head);
        sb.append(ta ? list.size() + " பங்குகள் பிரேக்அவுட் ஆகியுள்ளன. " : list.size() + (list.size() == 1 ? " stock broke out. " : " stocks broke out. "));
        for (int i = 0; i < n; i++) sb.append(i + 1).append(". ").append(one(list.get(i), ta)).append(". ");
        if (list.size() > n) sb.append(ta ? "மேலும் " + (list.size() - n) + " உள்ளன. " : (list.size() - n) + " more on the list. ");
        sb.append(staleNote(stale, asOf, ta)).append(notAdvice(ta));
        return sb.toString().trim();
    }

    private static String scanWhen(String kind, String day, long asOf, boolean ta) {
        LocalDate d = null;
        try {
            if (day != null && !day.isEmpty()) d = LocalDate.parse(day);
        } catch (RuntimeException ignored) {
            // no day name then
        }
        boolean close = "close".equals(kind);
        if (d == null) return ta ? clock(asOf) + " நிலவரப்படி" : "as of " + clock(asOf);
        return close ? (ta ? dayName(d, true) + " முடிவின்படி" : "at " + dayName(d, false) + "'s close")
                : (ta ? dayName(d, true) + " " + clock(asOf) + " நிலவரப்படி" : "so far on " + dayName(d, false) + ", as of " + clock(asOf));
    }

    private static String staleNote(boolean stale, long asOf, boolean ta) {
        return stale ? (ta ? "இது பழைய தகவல்; புதுப்பிக்க முடியவில்லை. " : "This is older data; I couldn't refresh it. ") : "";
    }

    // ------------------------------------------------------------------ currencies

    private static String ccy(String code, boolean ta) {
        switch (code) {
            case "USD": return ta ? "டாலர்" : "dollar";
            case "EUR": return ta ? "யூரோ" : "euro";
            case "GBP": return ta ? "பவுண்ட்" : "pound";
            case "AED": return ta ? "திர்ஹாம்" : "dirham";
            case "SGD": return ta ? "சிங்கப்பூர் டாலர்" : "Singapore dollar";
            case "JPY": return ta ? "யென்" : "yen";
            default: return code;
        }
    }

    /** "Rupee weakened 0.3 percent against the dollar"; "" when yesterday is unknown. */
    public static String rupeeMove(FxRate r, boolean ta) {
        double p = r.changePct();
        String d = FxMath.direction(p);
        String c = ccy(r.code, ta);
        switch (d) {
            case "weaker":
                return ta ? "ரூபாய் " + c + " எதிராக " + InvestText.pct(p, true) + " பலவீனமடைந்தது" : "the rupee weakened " + InvestText.pct(p, false) + " against the " + c;
            case "stronger":
                return ta ? "ரூபாய் " + c + " எதிராக " + InvestText.pct(p, true) + " வலுவடைந்தது" : "the rupee strengthened " + InvestText.pct(p, false) + " against the " + c;
            case "flat":
                return ta ? "ரூபாய் " + c + " எதிராக கிட்டத்தட்ட மாற்றம் இல்லை" : "the rupee is little changed against the " + c;
            default:
                return "";
        }
    }

    private static String rateWords(FxRate r, boolean ta) {
        double shown = FxMath.shown(r);
        String unit = "JPY".equals(r.code) ? (ta ? "100 யென்" : "100 yen") : (ta ? "ஒரு " + ccy(r.code, true) : "one " + ccy(r.code, false));
        return unit + (ta ? " " : " is ") + InvestText.rupees(shown, ta);
    }

    private static String sentenceCase(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The currency update: the dollar in detail, then the others in a line each. */
    public static String currencies(MarketsSnapshot s, boolean ta) {
        FxRate usd = s.dollar();
        if (s.fx.isEmpty() || s.fxAsOf <= 0) return null;
        StringBuilder sb = new StringBuilder();
        if (usd != null) {
            String move = rupeeMove(usd, ta);
            if (!move.isEmpty()) sb.append(sentenceCase(move)).append(". ");
            sb.append(sentenceCase(rateWords(usd, ta))).append(". ");
        }
        List<String> others = new ArrayList<>();
        for (FxRate r : s.fx) {
            if (r.code.equals("USD") || r.index()) continue;
            double p = r.changePct();
            String arrow = Double.isNaN(p) || Math.abs(p) < FxMath.FLAT_PCT ? "" : p > 0 ? (ta ? " (உயர்வு)" : " (up)") : (ta ? " (சரிவு)" : " (down)");
            others.add(rateWords(r, ta) + arrow);
        }
        if (!others.isEmpty()) sb.append(ta ? "மற்றவை: " : "Others: ").append(String.join("; ", others)).append(". ");
        FxRate dx = s.fxOf("DXY");
        if (dx != null) {
            double p = dx.changePct();
            String mv = Double.isNaN(p) || Math.abs(p) < FxMath.FLAT_PCT ? (ta ? "மாற்றம் இல்லை" : "flat") : (p > 0 ? (ta ? "உயர்வு " : "up ") : (ta ? "சரிவு " : "down ")) + InvestText.pct(p, ta);
            sb.append(ta ? "டாலர் குறியீடு " : "The dollar index is ").append(InvestText.price(dx.rate)).append(", ").append(mv).append(". ");
        }
        sb.append(ta ? clock(s.fxAsOf) + " நிலவரப்படி. " : "As of " + clock(s.fxAsOf) + ". ").append(staleNote(s.fxStale, s.fxAsOf, ta));
        return sb.toString().trim();
    }

    /** The rupee against one currency; null when that rate is not known. */
    public static String currency(MarketsSnapshot s, String code, boolean ta) {
        FxRate r = s.fxOf(code);
        if (r == null) return null;
        String move = rupeeMove(r, ta);
        return ((move.isEmpty() ? "" : sentenceCase(move) + ". ") + sentenceCase(rateWords(r, ta)) + ". "
                + (ta ? clock(s.fxAsOf) + " நிலவரப்படி. " : "As of " + clock(s.fxAsOf) + ". ") + staleNote(s.fxStale, s.fxAsOf, ta)).trim();
    }

    // ------------------------------------------------------------------ gold and silver

    private static String regionName(String region, boolean ta) {
        switch (region) {
            case "INDIA": return ta ? "இந்தியாவில்" : "in India";
            case "DUBAI": return ta ? "துபாயில்" : "in Dubai";
            default: return ta ? "அமெரிக்காவில் (சர்வதேச)" : "in the US (international)";
        }
    }

    private static String metalName(String metal, boolean ta) {
        return "GOLD".equals(metal) ? (ta ? "தங்கம்" : "gold") : (ta ? "வெள்ளி" : "silver");
    }

    private static String change(MetalRow m, boolean ta) {
        double p = m.changePct();
        if (Double.isNaN(p)) return "";
        if (Math.abs(p) < 0.05) return ta ? ", நேற்றைவிட மாற்றம் இல்லை" : ", unchanged since yesterday";
        return ta ? ", நேற்றைவிட " + InvestText.pct(p, true) + (p > 0 ? " உயர்வு" : " சரிவு")
                : ", " + (p > 0 ? "up " : "down ") + InvestText.pct(p, false) + " since yesterday";
    }

    private static double round(double v, double step) {
        return Math.round(v / step) * step;
    }

    private static String amount(MetalRow m, double v, boolean ta) {
        switch (m.unit) {
            case "USD per ounce": return InvestText.price(v) + (ta ? " டாலர் ஒரு அவுன்ஸ்" : " dollars an ounce");
            case "INR per 10 g": return InvestText.rupees(round(v, 10), ta) + (ta ? " 10 கிராமுக்கு" : " for 10 grams");
            case "INR per kg": return InvestText.rupees(round(v, 100), ta) + (ta ? " ஒரு கிலோ" : " a kilo");
            default: return InvestText.price(Math.round(v * 10) / 10.0) + (ta ? " திர்ஹாம் ஒரு கிராம்" : " dirhams a gram");
        }
    }

    /** One line: "Gold in Dubai: 24 carat about X, 22 carat about Y, up 0.4 percent since yesterday". */
    public static String metalLine(MetalRow m, boolean ta) {
        boolean est = m.estimated;
        String about = est ? (ta ? "சுமார் " : "about ") : "";
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(regionName(m.region, true)).append(' ').append(metalName(m.metal, true)).append(": ");
            if (!Double.isNaN(m.price22)) sb.append("24 கேரட் ").append(about).append(amount(m, m.price24, true)).append(", 22 கேரட் ").append(about).append(amount(m, m.price22, true));
            else sb.append(about).append(amount(m, m.price24, true));
        } else {
            sb.append(sentenceCase(metalName(m.metal, false))).append(' ').append(regionName(m.region, false)).append(": ");
            if (!Double.isNaN(m.price22)) sb.append("24 carat ").append(about).append(amount(m, m.price24, false)).append(", 22 carat ").append(about).append(amount(m, m.price22, false));
            else sb.append(about).append(amount(m, m.price24, false));
        }
        return sb.append(change(m, ta)).toString();
    }

    /** Gold and/or silver for a region ({@code region} null = all three); null when nothing is known. */
    public static String metals(MarketsSnapshot s, String metal, String region, boolean ta) {
        List<String> lines = new ArrayList<>();
        boolean estimated = false;
        String[] metalsToSay = metal == null ? new String[]{"GOLD", "SILVER"} : new String[]{metal};
        String[] regions = region == null ? new String[]{"INDIA", "DUBAI", "USA"} : new String[]{region};
        for (String mt : metalsToSay) {
            for (String rg : regions) {
                MetalRow row = s.metal(mt, rg);
                if (row == null) continue;
                lines.add(metalLine(row, ta));
                estimated |= row.estimated;
            }
        }
        if (lines.isEmpty() || s.metalsAsOf <= 0) return null;
        StringBuilder sb = new StringBuilder(String.join(". ", lines)).append(". ");
        sb.append(ta ? clock(s.metalsAsOf) + " நிலவரப்படி. " : "As of " + clock(s.metalsAsOf) + ". ");
        if (estimated) sb.append(estimateNote(ta)).append(' ');
        sb.append(staleNote(s.metalsStale, s.metalsAsOf, ta));
        return sb.toString().trim();
    }

    /** One short spoken line for the evening brief or a widget: gold 24 carat India, the dollar, breakouts count. */
    public static String brief(MarketsSnapshot s, boolean ta) {
        List<String> parts = new ArrayList<>();
        MetalRow g = s.metal("GOLD", "INDIA");
        if (g != null) parts.add(ta ? "தங்கம் 24 கேரட் சுமார் " + InvestText.rupees(round(g.price24, 10), true) + " (10 கிராம், தோராயம்)"
                : "gold 24 carat about " + InvestText.rupees(round(g.price24, 10), false) + " for 10 grams (estimate)");
        FxRate usd = s.dollar();
        if (usd != null) parts.add(ta ? "ஒரு டாலர் " + InvestText.rupees(usd.rate, true) : "one dollar " + InvestText.rupees(usd.rate, false));
        if (s.indiaAsOf > 0) parts.add(ta ? "இந்தியாவில் " + s.breakoutsIndia.size() + " பிரேக்அவுட்" : s.breakoutsIndia.size() + " breakouts in India");
        if (s.usAsOf > 0) parts.add(ta ? "அமெரிக்காவில் " + s.breakoutsUs.size() + " பிரேக்அவுட்" : s.breakoutsUs.size() + " in the US");
        return String.join("; ", parts);
    }
}
