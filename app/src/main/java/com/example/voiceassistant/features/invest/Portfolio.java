package com.example.voiceassistant.features.invest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The user's holdings and watchlist as plain lists, with the buy / sell arithmetic and the
 * profit-and-loss summary. Pure Java; {@link InvestStore} keeps the encoded text.
 */
public final class Portfolio {
    private Portfolio() {}

    public static final class Holding {
        public final Stock stock;
        public final double quantity;
        /** Average buying price per share. */
        public final double cost;

        public Holding(Stock stock, double quantity, double cost) {
            this.stock = stock;
            this.quantity = quantity;
            this.cost = cost;
        }
    }

    /** One holding at today's price. */
    public static final class Line {
        public final Holding holding;
        public final double price, value, gain, gainPct, dayChange;

        Line(Holding h, Quote q) {
            holding = h;
            price = q.price;
            value = h.quantity * q.price;
            gain = value - h.quantity * h.cost;
            gainPct = h.cost > 0 ? (q.price - h.cost) / h.cost * 100 : Double.NaN;
            dayChange = Double.isNaN(q.prevClose) ? 0 : h.quantity * (q.price - q.prevClose);
        }
    }

    public static final class Summary {
        public final List<Line> lines = new ArrayList<>();
        /** Holdings no price could be fetched for. */
        public final List<Holding> unpriced = new ArrayList<>();
        public double value, invested, gain, dayChange;
        public Line best, worst;

        public double gainPct() {
            return invested > 0 ? gain / invested * 100 : Double.NaN;
        }
    }

    // ------------------------------------------------------------------ buying and selling

    /** The holdings after buying {@code quantity} at {@code price}: the cost becomes the weighted average. */
    public static List<Holding> buy(List<Holding> holdings, Stock stock, double quantity, double price) {
        List<Holding> out = new ArrayList<>();
        boolean found = false;
        for (Holding h : holdings) {
            if (h.stock.equals(stock)) {
                double q = h.quantity + quantity;
                out.add(new Holding(h.stock, q, (h.quantity * h.cost + quantity * price) / q));
                found = true;
            } else {
                out.add(h);
            }
        }
        if (!found) out.add(new Holding(stock, quantity, price));
        return out;
    }

    /** The holdings after selling up to {@code quantity} (the average cost of the rest is unchanged). */
    public static List<Holding> sell(List<Holding> holdings, Stock stock, double quantity) {
        List<Holding> out = new ArrayList<>();
        for (Holding h : holdings) {
            if (!h.stock.equals(stock)) {
                out.add(h);
            } else if (h.quantity - quantity > 1e-9) {
                out.add(new Holding(h.stock, h.quantity - quantity, h.cost));
            }
        }
        return out;
    }

    public static Holding find(List<Holding> holdings, Stock stock) {
        for (Holding h : holdings) if (h.stock.equals(stock)) return h;
        return null;
    }

    // ------------------------------------------------------------------ summary

    public static Summary summarize(List<Holding> holdings, Map<String, Quote> quotes) {
        Summary s = new Summary();
        for (Holding h : holdings) {
            Quote q = quotes.get(h.stock.symbol);
            if (q == null) {
                s.unpriced.add(h);
                continue;
            }
            Line l = new Line(h, q);
            s.lines.add(l);
            s.value += l.value;
            s.invested += h.quantity * h.cost;
            s.dayChange += l.dayChange;
            if (!Double.isNaN(l.gainPct)) {
                if (s.best == null || l.gainPct > s.best.gainPct) s.best = l;
                if (s.worst == null || l.gainPct < s.worst.gainPct) s.worst = l;
            }
        }
        s.gain = s.value - s.invested;
        return s;
    }

    // ------------------------------------------------------------------ stored text

    /** One holding per line: symbol, name, quantity, cost, separated by tabs. */
    public static String encode(List<Holding> holdings) {
        StringBuilder sb = new StringBuilder();
        for (Holding h : holdings) {
            sb.append(h.stock.symbol).append('\t').append(clean(h.stock.name)).append('\t')
                    .append(String.format(Locale.ROOT, "%.4f", h.quantity)).append('\t')
                    .append(String.format(Locale.ROOT, "%.4f", h.cost)).append('\n');
        }
        return sb.toString();
    }

    public static List<Holding> decode(String text) {
        List<Holding> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t");
            if (p.length < 4 || p[0].isEmpty()) continue;
            try {
                double q = Double.parseDouble(p[2]);
                if (q > 0) out.add(new Holding(new Stock(p[0], p[1]), q, Double.parseDouble(p[3])));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    /** The watchlist: symbol and name per line. */
    public static String encodeStocks(List<Stock> stocks) {
        StringBuilder sb = new StringBuilder();
        for (Stock s : stocks) sb.append(s.symbol).append('\t').append(clean(s.name)).append('\n');
        return sb.toString();
    }

    public static List<Stock> decodeStocks(String text) {
        List<Stock> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t");
            if (p.length >= 1 && !p[0].trim().isEmpty()) out.add(new Stock(p[0], p.length > 1 ? p[1] : ""));
        }
        return out;
    }

    private static String clean(String name) {
        return name.replace('\t', ' ').replace('\n', ' ');
    }
}
