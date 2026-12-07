package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Stock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Tell me when Reliance crosses 3000 / falls below 2800 / moves 3 percent." Each alert speaks once
 * and is then gone. Pure Java: {@link #check} decides from a set of {@link Tick}s; {@link TraderClock}
 * supplies them during market hours.
 */
public final class PriceAlert {
    public enum Kind {
        /** At or above the level. */
        ABOVE,
        /** At or below the level. */
        BELOW,
        /** Reaches the level from whichever side the price was on when the alert was set. */
        CROSS,
        /** Today's change, up or down, reaches the level in percent. */
        MOVE
    }

    /** At most this many alerts are kept: one price request covers them all. */
    public static final int MAX = 20;

    public final long id;
    public final Stock stock;
    public final Kind kind;
    public final double level;
    /** CROSS: the price when the alert was set (NaN until a price has been seen). */
    public final double ref;

    public PriceAlert(long id, Stock stock, Kind kind, double level, double ref) {
        this.id = id;
        this.stock = stock;
        this.kind = kind;
        this.level = level;
        this.ref = ref;
    }

    /** Whether this price sets the alert off. */
    public boolean fires(Tick t) {
        if (t == null || Double.isNaN(t.price)) return false;
        switch (kind) {
            case ABOVE:
                return t.price >= level;
            case BELOW:
                return t.price <= level;
            case CROSS:
                if (Double.isNaN(ref)) return t.price == level;
                return ref < level ? t.price >= level : t.price <= level;
            default:
                return !Double.isNaN(t.dayPct()) && Math.abs(t.dayPct()) >= level;
        }
    }

    /** What {@link #check} found. */
    public static final class Result {
        public final List<PriceAlert> fired = new ArrayList<>();
        /** The alerts still waiting (a CROSS alert may now know its side). */
        public final List<PriceAlert> waiting = new ArrayList<>();
        /** True when {@link #waiting} differs from what was passed in and must be saved. */
        public boolean changed;
    }

    public static Result check(List<PriceAlert> alerts, Map<String, Tick> ticks) {
        Result r = new Result();
        for (PriceAlert a : alerts) {
            Tick t = ticks.get(a.stock.symbol);
            if (a.fires(t)) {
                r.fired.add(a);
                r.changed = true;
            } else if (a.kind == Kind.CROSS && Double.isNaN(a.ref) && t != null) {
                r.waiting.add(new PriceAlert(a.id, a.stock, a.kind, a.level, t.price));
                r.changed = true;
            } else {
                r.waiting.add(a);
            }
        }
        return r;
    }

    /** The symbols to fetch, each once. */
    public static List<String> symbols(List<PriceAlert> alerts) {
        List<String> out = new ArrayList<>();
        for (PriceAlert a : alerts) if (!out.contains(a.stock.symbol)) out.add(a.stock.symbol);
        return out;
    }

    /** The alerts the words mean ("reliance", "tcs"); all of them for "". */
    public static List<PriceAlert> forName(List<PriceAlert> alerts, Stock stock) {
        List<PriceAlert> out = new ArrayList<>();
        for (PriceAlert a : alerts) if (stock == null || a.stock.equals(stock)) out.add(a);
        return out;
    }

    // ------------------------------------------------------------------ words

    private String amount(double v, boolean ta) {
        return stock.isIndex() ? InvestText.price(v) : InvestText.rupees(v, ta);
    }

    /** "Reliance Industries above 3,000 rupees". */
    public String describe(boolean ta) {
        switch (kind) {
            case ABOVE:
                return ta ? stock.name + " " + amount(level, true) + " க்கு மேல்" : stock.name + " above " + amount(level, false);
            case BELOW:
                return ta ? stock.name + " " + amount(level, true) + " க்குக் கீழ்" : stock.name + " below " + amount(level, false);
            case CROSS:
                return ta ? stock.name + " " + amount(level, true) + " ஐத் தொடும்போது" : stock.name + " crossing " + amount(level, false);
            default:
                return ta ? stock.name + " ஒரே நாளில் " + InvestText.pct(level, true) + " நகரும்போது"
                        : stock.name + " moving " + InvestText.pct(level, false) + " in a day";
        }
    }

    /** What is said when it goes off. */
    public String fired(Tick t, boolean ta) {
        String now = amount(t.price, ta);
        boolean up = t.dayChange() >= 0;
        String day = Double.isNaN(t.dayPct()) || Math.abs(t.dayPct()) < 0.05 ? ""
                : ta ? ", இன்று " + InvestText.pct(t.dayPct(), true) + (up ? " உயர்வு" : " சரிவு")
                : ", " + (up ? "up " : "down ") + InvestText.pct(t.dayPct(), false) + " today";
        if (kind == Kind.MOVE) {
            return ta ? stock.name + " இன்று " + InvestText.pct(t.dayPct(), true) + (up ? " உயர்ந்துள்ளது" : " சரிந்துள்ளது") + "; இப்போது " + now + "."
                    : stock.name + " has moved " + InvestText.pct(t.dayPct(), false) + " today: it's " + (up ? "up" : "down") + ", at " + now + ".";
        }
        boolean rose = kind == Kind.ABOVE || (kind == Kind.CROSS && (Double.isNaN(ref) || ref < level));
        String verb = kind == Kind.CROSS ? (ta ? " ஐத் தொட்டுவிட்டது" : " has crossed ")
                : rose ? (ta ? " க்கு மேல் சென்றுவிட்டது" : " has gone above ") : (ta ? " க்குக் கீழ் இறங்கிவிட்டது" : " has fallen below ");
        return ta ? stock.name + " " + amount(level, true) + verb + ". இப்போது " + now + day + "."
                : stock.name + verb + amount(level, false) + ". It's at " + now + day + ".";
    }

    /** The spoken line and notification text for everything that fired in one check. */
    public static String firedText(List<PriceAlert> fired, Map<String, Tick> ticks, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (PriceAlert a : fired) parts.add(a.fired(ticks.get(a.stock.symbol), ta));
        return (ta ? "விலை எச்சரிக்கை: " : "Price alert: ") + String.join(" ", parts);
    }

    /** "What are my price alerts?" */
    public static String list(List<PriceAlert> alerts, boolean ta) {
        if (alerts.isEmpty()) {
            return ta ? "விலை எச்சரிக்கை எதுவும் இல்லை. 'ரிலையன்ஸ் 3000 ஐத் தாண்டினால் சொல்' என்று சொல்லுங்கள்."
                    : "You have no price alerts. Say something like: tell me when Reliance crosses 3000.";
        }
        List<String> parts = new ArrayList<>();
        for (PriceAlert a : alerts) parts.add(a.describe(ta));
        return ta ? "உங்களிடம் " + alerts.size() + " விலை எச்சரிக்கைகள் உள்ளன: " + InvestText.join(parts, true) + ". சந்தை நேரத்தில் மட்டும் பார்க்கிறேன்."
                : "You have " + alerts.size() + (alerts.size() == 1 ? " price alert: " : " price alerts: ") + InvestText.join(parts, false)
                + ". I check them every ten minutes while the market is open.";
    }

    // ------------------------------------------------------------------ stored text

    /** One alert per line: id, symbol, name, kind, level, ref. */
    public static String encode(List<PriceAlert> alerts) {
        StringBuilder sb = new StringBuilder();
        for (PriceAlert a : alerts) {
            sb.append(a.id).append('\t').append(a.stock.symbol).append('\t').append(a.stock.name.replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(a.kind.name()).append('\t').append(String.format(Locale.ROOT, "%.4f", a.level)).append('\t')
                    .append(Double.isNaN(a.ref) ? "" : String.format(Locale.ROOT, "%.4f", a.ref)).append('\n');
        }
        return sb.toString();
    }

    public static List<PriceAlert> decode(String text) {
        List<PriceAlert> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 6 || p[1].isEmpty()) continue;
            try {
                out.add(new PriceAlert(Long.parseLong(p[0]), new Stock(p[1], p[2]), Kind.valueOf(p[3]), Double.parseDouble(p[4]),
                        p[5].isEmpty() ? Double.NaN : Double.parseDouble(p[5])));
            } catch (RuntimeException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }
}
