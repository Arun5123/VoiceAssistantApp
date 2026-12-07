package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Markets outside the Indian share market: gold, silver, crude oil, the dollar, bitcoin and the US
 * indices, all from Yahoo Finance symbols (checked live on 13 November 2026). Pure Java: the caller
 * fetches the {@link Tick}s for {@link Asset#symbols} and this class words the answer.
 */
public final class Markets {
    private Markets() {}

    static final double GRAMS_PER_TROY_OUNCE = 31.1034768;

    public static final String GOLD = "GC=F", SILVER = "SI=F", WTI = "CL=F", BRENT = "BZ=F", USDINR = "INR=X",
            BTC_INR = "BTC-INR", BTC_USD = "BTC-USD", ETH_INR = "ETH-INR", SP500 = "^GSPC", DOW = "^DJI", NASDAQ = "^IXIC";

    public enum Asset {
        GOLD_METAL(GOLD, USDINR), SILVER_METAL(SILVER, USDINR), CRUDE(BRENT, WTI), DOLLAR(USDINR), BITCOIN(BTC_INR, BTC_USD),
        ETHEREUM(ETH_INR), US(SP500, DOW, NASDAQ), GLOBAL(SP500, DOW, NASDAQ, GOLD, BRENT, USDINR, BTC_INR);

        public final List<String> symbols;

        Asset(String... symbols) {
            this.symbols = Arrays.asList(symbols);
        }
    }

    private static String num(double v) {
        return InvestText.price(v);
    }

    /** ", up 1.2 percent" / ", flat"; "" without a previous close. */
    static String move(Tick t, boolean ta) {
        double p = t.dayPct();
        if (Double.isNaN(p)) return "";
        if (Math.abs(p) < 0.05) return ta ? ", மாற்றம் இல்லை" : ", flat";
        return ta ? ", " + InvestText.pct(p, true) + (p >= 0 ? " உயர்வு" : " சரிவு") : ", " + (p >= 0 ? "up " : "down ") + InvestText.pct(p, false);
    }

    /** Rounded to the nearest ten rupees: the conversion is only an estimate. */
    private static String roughRupees(double v, boolean ta) {
        return InvestText.rupees(Math.round(v / 10) * 10.0, ta);
    }

    /** The answer for one asset; null when its main price is missing (the caller then says "offline"). */
    public static String speak(Asset a, Map<String, Tick> ticks, long nowEpochSeconds, boolean ta) {
        Tick inr = ticks.get(USDINR);
        switch (a) {
            case GOLD_METAL: {
                Tick g = ticks.get(GOLD);
                if (g == null) return null;
                StringBuilder sb = new StringBuilder(ta ? "சர்வதேச சந்தையில் தங்கம் ஒரு அவுன்ஸ் " + num(g.price) + " டாலர்" + move(g, true) + ". "
                        : "Gold is at " + num(g.price) + " dollars an ounce on the international market" + move(g, false) + " on the day. ");
                if (inr != null) {
                    double tenGrams = g.price * inr.price / GRAMS_PER_TROY_OUNCE * 10;
                    sb.append(ta ? "டாலர் " + num(inr.price) + " ரூபாய் என்ற கணக்கில், 24 கேரட் 10 கிராம் சுமார் " + roughRupees(tenGrams, true)
                            + "; இது இறக்குமதி வரி, GST சேர்க்காத விலை. நகைக்கடை விலை இதைவிட அதிகம்."
                            : "At " + num(inr.price) + " rupees to the dollar that is about " + roughRupees(tenGrams, false)
                            + " for 10 grams of 24 carat, before import duty and GST. A jeweller's rate is higher.");
                }
                return sb.toString().trim();
            }
            case SILVER_METAL: {
                Tick s = ticks.get(SILVER);
                if (s == null) return null;
                StringBuilder sb = new StringBuilder(ta ? "சர்வதேச சந்தையில் வெள்ளி ஒரு அவுன்ஸ் " + num(s.price) + " டாலர்" + move(s, true) + ". "
                        : "Silver is at " + num(s.price) + " dollars an ounce on the international market" + move(s, false) + " on the day. ");
                if (inr != null) {
                    double kilo = s.price * inr.price / GRAMS_PER_TROY_OUNCE * 1000;
                    sb.append(ta ? "அதாவது ஒரு கிலோ சுமார் " + roughRupees(kilo, true) + "; இறக்குமதி வரி, GST சேர்க்காத விலை."
                            : "That is about " + roughRupees(kilo, false) + " a kilo, before import duty and GST.");
                }
                return sb.toString().trim();
            }
            case CRUDE: {
                Tick b = ticks.get(BRENT), w = ticks.get(WTI);
                if (b == null && w == null) return null;
                List<String> parts = new ArrayList<>();
                if (b != null) parts.add(ta ? "பிரென்ட் கச்சா எண்ணெய் ஒரு பீப்பாய் " + num(b.price) + " டாலர்" + move(b, true)
                        : "Brent crude is at " + num(b.price) + " dollars a barrel" + move(b, false));
                if (w != null) parts.add(ta ? "அமெரிக்க WTI " + num(w.price) + " டாலர்" + move(w, true)
                        : (b == null ? "US crude, WTI, is at " : "US crude, WTI, at ") + num(w.price) + " dollars" + move(w, false));
                return String.join("; ", parts) + ".";
            }
            case DOLLAR: {
                if (inr == null) return null;
                double p = inr.dayPct();
                String rupee = Double.isNaN(p) || Math.abs(p) < 0.05 ? ""
                        : ta ? (p > 0 ? " ரூபாய் சற்று பலவீனமடைந்துள்ளது." : " ரூபாய் சற்று வலுவடைந்துள்ளது.")
                        : p > 0 ? " The rupee is weaker by " + InvestText.pct(p, false) + " on the day." : " The rupee is stronger by " + InvestText.pct(p, false) + " on the day.";
                return (ta ? "ஒரு அமெரிக்க டாலர் " + InvestText.rupees(inr.price, true) + "." : "One US dollar is " + InvestText.rupees(inr.price, false) + ".") + rupee;
            }
            case BITCOIN:
            case ETHEREUM: {
                Tick c = ticks.get(a == Asset.BITCOIN ? BTC_INR : ETH_INR);
                if (c == null) return null;
                Tick usd = a == Asset.BITCOIN ? ticks.get(BTC_USD) : null;
                String name = a == Asset.BITCOIN ? (ta ? "பிட்காயின்" : "Bitcoin") : (ta ? "எத்தீரியம்" : "Ethereum");
                String dollars = usd == null ? "" : ta ? ", சுமார் " + num(usd.price) + " டாலர்" : ", about " + num(usd.price) + " dollars";
                return ta ? name + " இப்போது " + InvestText.rupees(c.price, true) + dollars + move(c, true) + "."
                        : name + " is at " + InvestText.rupees(c.price, false) + dollars + move(c, false) + " since yesterday's close.";
            }
            case US: {
                List<String> parts = usParts(ticks, ta);
                if (parts.isEmpty()) return null;
                Tick first = ticks.get(SP500) != null ? ticks.get(SP500) : ticks.get(DOW) != null ? ticks.get(DOW) : ticks.get(NASDAQ);
                boolean live = first.fresh(nowEpochSeconds, 30 * 60);
                return (ta ? (live ? "அமெரிக்க சந்தை இப்போது: " : "அமெரிக்க சந்தை கடைசி முடிவில்: ") : live ? "US markets right now: " : "US markets at the last close: ")
                        + String.join("; ", parts) + ".";
            }
            default: {
                List<String> parts = usParts(ticks, ta);
                Tick g = ticks.get(GOLD), b = ticks.get(BRENT), c = ticks.get(BTC_INR);
                if (g != null) parts.add(ta ? "தங்கம் அவுன்ஸ் " + num(g.price) + " டாலர்" + move(g, true) : "gold " + num(g.price) + " dollars an ounce" + move(g, false));
                if (b != null) parts.add(ta ? "பிரென்ட் கச்சா எண்ணெய் " + num(b.price) + " டாலர்" + move(b, true) : "Brent crude " + num(b.price) + " dollars" + move(b, false));
                if (inr != null) parts.add(ta ? "டாலர் " + InvestText.rupees(inr.price, true) + move(inr, true) : "the dollar " + InvestText.rupees(inr.price, false) + move(inr, false));
                if (c != null) parts.add(ta ? "பிட்காயின் " + InvestText.rupees(c.price, true) + move(c, true) : "Bitcoin " + InvestText.rupees(c.price, false) + move(c, false));
                if (parts.isEmpty()) return null;
                return (ta ? "உலக சந்தைகள்: " : "Around the world: ") + String.join("; ", parts) + ".";
            }
        }
    }

    private static List<String> usParts(Map<String, Tick> ticks, boolean ta) {
        List<String> parts = new ArrayList<>();
        String[][] idx = {{SP500, "S&P 500", "the S&P 500"}, {DOW, "டவ் ஜோன்ஸ்", "the Dow"}, {NASDAQ, "நாஸ்டாக்", "the Nasdaq"}};
        for (String[] x : idx) {
            Tick t = ticks.get(x[0]);
            if (t != null) parts.add((ta ? x[1] : x[2]) + " " + num(t.price) + move(t, ta));
        }
        return parts;
    }
}
