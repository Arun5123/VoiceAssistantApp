package com.example.voiceassistant.features.cards;

import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.invest.Stock;

import java.util.List;
import java.util.Map;

/** Cards for the portfolio, the watchlist and the market (indices). Pure. */
public final class ListCards {
    private ListCards() {}

    private static String signed(double v) {
        return (v > 0 ? "+" : v < 0 ? "-" : "") + StockRows.rupees(Math.abs(v));
    }

    public static Card portfolio(Portfolio.Summary s, boolean ta) {
        Card.Builder b = Card.builder(StockRows.t(ta, "Your portfolio", "உங்கள் போர்ட்ஃபோலியோ")).tamil(ta).sensitive(true);
        b.section(StockRows.t(ta, "Total", "மொத்தம்"));
        b.row(StockRows.t(ta, "Value now", "இப்போதைய மதிப்பு"), StockRows.rupees(s.value));
        b.row(StockRows.t(ta, "Invested", "முதலீடு"), StockRows.rupees(s.invested));
        b.row(StockRows.t(ta, "Profit / loss", "லாபம் / நஷ்டம்"), signed(s.gain) + (Double.isNaN(s.gainPct()) ? "" : " (" + StockRows.pct(s.gainPct()) + ")"));
        b.row(StockRows.t(ta, "Today", "இன்று"), Math.abs(s.dayChange) < 1 ? null : signed(s.dayChange));
        b.section(StockRows.t(ta, "Holdings", "பங்குகள்"));
        for (Portfolio.Line l : s.lines) {
            String qty = l.holding.quantity == Math.rint(l.holding.quantity) ? Long.toString((long) l.holding.quantity) : StockRows.two(l.holding.quantity);
            b.row(l.holding.stock.name, qty + " x " + StockRows.rupees(l.price) + " = " + StockRows.rupees(l.value)
                    + "\n" + signed(l.gain) + (Double.isNaN(l.gainPct) ? "" : " (" + StockRows.pct(l.gainPct) + ")"));
        }
        for (Portfolio.Holding h : s.unpriced) b.row(h.stock.name, StockRows.t(ta, "price not available", "விலை கிடைக்கவில்லை"));
        if (s.best != null && s.worst != null && s.best != s.worst) {
            b.section(StockRows.t(ta, "Best and worst", "சிறந்தது மற்றும் மோசமானது"));
            b.row(StockRows.t(ta, "Best", "சிறந்தது"), s.best.holding.stock.name + " " + StockRows.pct(s.best.gainPct));
            b.row(StockRows.t(ta, "Worst", "மோசமானது"), s.worst.holding.stock.name + " " + StockRows.pct(s.worst.gainPct));
        }
        b.note(com.example.voiceassistant.features.honesty.Served.peek(ta));
        b.note(StockRows.footer(ta));
        return b.build();
    }

    public static Card watchlist(List<Stock> stocks, Map<String, Quote> quotes, boolean ta) {
        Card.Builder b = Card.builder(StockRows.t(ta, "Your watchlist", "உங்கள் கண்காணிப்புப் பட்டியல்")).tamil(ta);
        for (Stock s : stocks) {
            Quote q = quotes.get(s.symbol);
            b.row(s.name, q == null ? StockRows.t(ta, "price not available", "விலை கிடைக்கவில்லை")
                    : StockRows.rupees(q.price) + (Double.isNaN(q.dayPct()) ? "" : "  " + StockRows.pct(q.dayPct())));
        }
        if (stocks.isEmpty()) b.note(StockRows.t(ta, "Your watchlist is empty.", "உங்கள் பட்டியல் காலியாக உள்ளது."));
        b.note(com.example.voiceassistant.features.honesty.Served.peek(ta)); // age and source of the prices (batch 12)
        return b.build();
    }

    public static Card market(List<Stock> indices, Map<String, Quote> quotes, boolean ta) {
        Card.Builder b = Card.builder(StockRows.t(ta, "Market", "சந்தை")).tamil(ta);
        for (Stock s : indices) {
            Quote q = quotes.get(s.symbol);
            if (q == null) continue;
            b.row(s.name, StockRows.rupees(q.price).replace("₹", "") + (Double.isNaN(q.dayPct()) ? "" : "  " + StockRows.pct(q.dayPct())));
        }
        b.note(com.example.voiceassistant.features.honesty.Served.peek(ta));
        return b.build();
    }
}
