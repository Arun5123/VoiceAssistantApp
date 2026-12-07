package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.invest.Symbols;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The market-open and market-close notes: the three indices, the user's own movers and what the
 * portfolio did on the day. Pure Java; the caller fetches the {@link Tick}s of {@link #symbols}.
 */
public final class Brief {
    private Brief() {}

    /** Prices needed: the indices, then the user's shares (at most 17 of them, so one request of 20 covers all). */
    public static List<String> symbols(List<Stock> followed) {
        Set<String> out = new LinkedHashSet<>();
        out.add(Symbols.NIFTY.symbol);
        out.add(Symbols.SENSEX.symbol);
        out.add(Symbols.BANK_NIFTY.symbol);
        for (Stock s : followed) {
            if (out.size() >= 20) break;
            out.add(s.symbol);
        }
        return new ArrayList<>(out);
    }

    private static String move(Tick t, boolean ta) {
        double p = t.dayPct();
        if (Double.isNaN(p)) return "";
        if (Math.abs(p) < 0.05) return ta ? ", மாற்றம் இல்லை" : ", flat";
        return ta ? ", " + InvestText.pct(p, true) + (p >= 0 ? " உயர்வு" : " சரிவு") : ", " + (p >= 0 ? "up " : "down ") + InvestText.pct(p, false);
    }

    /** What the spoken note and the notification say; null when no index price is known (the caller then says "offline"). */
    public static String text(boolean closing, Map<String, Tick> ticks, List<Stock> followed, List<Portfolio.Holding> holdings, boolean ta) {
        List<String> idx = new ArrayList<>();
        for (Stock s : new Stock[] {Symbols.NIFTY, Symbols.SENSEX, Symbols.BANK_NIFTY}) {
            Tick t = ticks.get(s.symbol);
            if (t != null) idx.add(s.name + " " + InvestText.price(t.price) + move(t, ta));
        }
        if (idx.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        if (ta) sb.append(closing ? "சந்தை முடிந்தது. " : "சந்தை திறந்துவிட்டது. ").append(InvestText.join(idx, true)).append(". ");
        else sb.append(closing ? "The market has closed. " : "The market is open. ").append(InvestText.join(idx, false)).append(". ");

        // The user's own shares: the strongest riser and faller.
        Stock up = null, down = null;
        for (Stock s : followed) {
            Tick t = ticks.get(s.symbol);
            if (t == null || s.isIndex() || Double.isNaN(t.dayPct())) continue;
            if (t.dayPct() >= 0.5 && (up == null || t.dayPct() > ticks.get(up.symbol).dayPct())) up = s;
            if (t.dayPct() <= -0.5 && (down == null || t.dayPct() < ticks.get(down.symbol).dayPct())) down = s;
        }
        List<String> mine = new ArrayList<>();
        if (up != null) mine.add(ta ? up.name + " " + InvestText.pct(ticks.get(up.symbol).dayPct(), true) + " உயர்வு" : up.name + " up " + InvestText.pct(ticks.get(up.symbol).dayPct(), false));
        if (down != null) mine.add(ta ? down.name + " " + InvestText.pct(ticks.get(down.symbol).dayPct(), true) + " சரிவு" : down.name + " down " + InvestText.pct(ticks.get(down.symbol).dayPct(), false));
        if (!mine.isEmpty()) sb.append(ta ? "உங்கள் பங்குகளில்: " : "From your stocks: ").append(InvestText.join(mine, ta)).append(". ");

        // The portfolio's day.
        double change = 0, before = 0;
        int priced = 0;
        for (Portfolio.Holding h : holdings) {
            Tick t = ticks.get(h.stock.symbol);
            if (t == null || Double.isNaN(t.prevClose) || t.prevClose <= 0) continue;
            priced++;
            change += h.quantity * (t.price - t.prevClose);
            before += h.quantity * t.prevClose;
        }
        if (priced > 0) {
            double pct = before > 0 ? change / before * 100 : 0;
            String amount = InvestText.rupees(Math.abs(Math.round(change)), ta);
            if (Math.abs(change) < 1) sb.append(ta ? "உங்கள் பங்குப் பட்டியலில் இன்று பெரிய மாற்றம் இல்லை. " : "Your portfolio is flat on the day. ");
            else sb.append(ta ? "உங்கள் பங்குப் பட்டியல் " + (closing ? "இன்று " : "இதுவரை ") + amount + " (" + InvestText.pct(pct, true) + ") " + (change >= 0 ? "உயர்வு" : "சரிவு") + ". "
                    : "Your portfolio is " + (change >= 0 ? "up " : "down ") + amount + ", " + InvestText.pct(pct, false) + (closing ? " on the day. " : " so far today. "));
        } else if (followed.isEmpty()) {
            sb.append(ta ? "உங்கள் பங்குகளையும் சேர்த்தால் அவற்றின் நிலவரமும் சொல்வேன். " : "Add stocks to your watchlist and I'll include them. ");
        }
        return sb.toString().trim();
    }
}
