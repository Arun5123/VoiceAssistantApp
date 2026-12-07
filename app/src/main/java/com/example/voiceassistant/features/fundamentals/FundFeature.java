package com.example.voiceassistant.features.fundamentals;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Stock fundamentals by voice, facts only (never a buy or sell call; the once-a-day "information, not advice" line
 * comes from the invest feature's store):
 * <ul>
 *   <li>"analyse TCS", "fundamentals of Infosys", "tell me everything about ITC": a spoken summary of P/E against the sector,
 *       profit trend, debt, holders and price context; the longer text goes to a notification.</li>
 *   <li>"PE of Infosys", "is TCS expensive", "profit of Reliance last quarter", "is Tata Power's debt high", "promoter holding in
 *       Adani Ports", "did FIIs buy or sell HDFC Bank", "is any promoter share pledged in X", "market cap of ITC", "EPS of TCS",
 *       "book value of ITC", "ROE of Infosys".</li>
 *   <li>"compare TCS and Infosys"; "analyse my portfolio", "which of my stocks is most expensive".</li>
 * </ul>
 * Sources (keyless): Yahoo Finance fundamentals timeseries and search, NSE shareholding, shareholding XBRL, pledge and index P/E.
 */
public class FundFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    private static final int NOTIFY_ID = 0xF0D1;
    /** Most stocks looked at in "analyse my portfolio" (one request after another, so it stays polite and short). */
    static final int PORTFOLIO_MAX = 12;
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Override
    public String id() {
        return "fundamentals";
    }

    @Override
    public boolean matches(String command) {
        return FundIntent.parse(command) != null;
    }

    /** Before the trader and share features and the web answers; every phrase is anchored on a fundamentals word or a known company. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    private interface Work {
        String run();
    }

    private static void async(Conversation c, String progress, Work work) {
        boolean ta = c.tamil();
        c.progress(progress, null);
        MarketData.WORK.execute(() -> {
            String text;
            try {
                text = work.run();
            } catch (RuntimeException e) {
                text = FundText.offline(ta);
            }
            String reply = text;
            MAIN.post(() -> c.reply(com.example.voiceassistant.utils.ReplyPost.tag(com.example.voiceassistant.utils.ReplyPost.Area.STOCKS, reply))); // decision 22: stock analysis budget
        });
    }

    private static String note(Context ctx, String text, boolean ta) {
        return InvestStore.disclaimerDue(ctx) ? text + " " + InvestText.disclaimer(ta) : text;
    }

    private static int needFor(FundIntent i) {
        switch (i.type) {
            case ANALYSE:
            case COMPARE:
                return FundData.ALL;
            case PE:
            case EXPENSIVE:
            case DEBT:
                return FundData.SERIES | FundData.SECTOR;
            case PROFIT:
            case MCAP:
                return FundData.SERIES;
            case METRIC:
                return i.word.equals("pb") ? FundData.SERIES | FundData.SECTOR : FundData.SERIES;
            case HOLDER:
                return i.word.equals("promoter") ? FundData.HOLDERS : FundData.HOLDERS | FundData.XBRL;
            case PLEDGE:
                return FundData.HOLDERS | FundData.PLEDGE;
            default:
                return FundData.SERIES;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        FundIntent i = FundIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        String progress = i.type == FundIntent.Type.ANALYSE || i.type == FundIntent.Type.COMPARE || i.type == FundIntent.Type.PORTFOLIO
                ? c.t("எண்களைச் சேகரிக்கிறேன், சில வினாடிகள் ஆகும்...", "Pulling the numbers together, this takes a few seconds...")
                : c.t("பார்க்கிறேன்...", "Checking...");
        async(c, progress, () -> {
            LocalDate today = LocalDate.now(IST);
            switch (i.type) {
                case PORTFOLIO:
                    return portfolio(ctx, i, ta);
                case COMPARE:
                    return compare(ctx, i, today, ta);
                default:
                    return single(ctx, i, today, ta);
            }
        });
    }

    // ------------------------------------------------------------------ one company

    /** The stock for a spoken name, or a ready spoken reply in {@code error[0]}. */
    private static Stock stock(Context ctx, String name, boolean ta, String[] error) {
        MarketData.Lookup l = MarketData.resolve(ctx, FundIntent.resolvable(name));
        if (l.stock == null) {
            error[0] = l.offline ? FundText.offline(ta) : InvestText.unknown(name, ta);
            return null;
        }
        if (l.stock.isIndex()) {
            error[0] = ta ? "நான் நிறுவனங்களை ஆய்வு செய்வேன், குறியீடுகளை அல்ல." : "I analyse companies, not indices.";
            return null;
        }
        return l.stock;
    }

    private static String single(Context ctx, FundIntent i, LocalDate today, boolean ta) {
        String[] error = new String[1];
        Stock s = stock(ctx, i.name, ta, error);
        if (s == null) return error[0];
        Fund f = FundData.fetch(s, needFor(i));
        if (f.unreachable) return FundText.offline(ta);
        String name = s.name;
        if (!f.hasAnything()) return FundText.noData(name, ta);
        com.example.voiceassistant.features.cards.StockCards.show(ctx, s, ta); // detail pop-up (cards)
        Quote q = i.type == FundIntent.Type.ANALYSE || i.type == FundIntent.Type.EXPENSIVE
                || i.type == FundIntent.Type.METRIC ? MarketData.quote(s.symbol) : null;
        String text;
        switch (i.type) {
            case ANALYSE: {
                String say = FundText.summary(f, name, q, today, ta);
                String detail = FundText.detail(f, name, q, today, ta);
                Jarvis.notify(ctx, NOTIFY_ID, ta ? "Jarvis: " + name + " அடிப்படைகள்" : "Jarvis: " + name + " fundamentals", detail);
                String miss = FundText.missing(f, ta);
                text = say + (miss == null ? "" : " " + miss) + " " + FundText.notifyHint(ta);
                break;
            }
            case PE:
                text = FundText.pe(f, name, ta);
                break;
            case EXPENSIVE:
                text = FundText.expensive(f, name, q, today, ta);
                break;
            case PROFIT:
                text = FundText.profit(f, name, today, ta, true);
                break;
            case DEBT:
                text = FundText.debt(f, name, ta, true);
                break;
            case HOLDER:
                text = FundText.holder(f, name, i.word, ta);
                break;
            case PLEDGE:
                text = FundText.pledge(f, name, ta);
                break;
            case MCAP:
                text = FundText.marketCap(f, name, ta);
                break;
            default:
                text = FundText.metric(f, name, i.word, q, today, ta);
                break;
        }
        return note(ctx, text, ta);
    }

    // ------------------------------------------------------------------ two companies

    private static String compare(Context ctx, FundIntent i, LocalDate today, boolean ta) {
        String[] error = new String[1];
        Stock a = stock(ctx, i.name, ta, error);
        if (a == null) return error[0];
        Stock b = stock(ctx, i.other, ta, error);
        if (b == null) return error[0];
        if (a.equals(b)) return ta ? "இரண்டும் ஒரே நிறுவனம்." : "Those are the same company.";
        Fund fa = FundData.fetch(a, FundData.ALL);
        if (fa.unreachable) return FundText.offline(ta);
        Fund fb = FundData.fetch(b, FundData.ALL);
        if (fb.unreachable) return FundText.offline(ta);
        if (!fa.hasAnything()) return FundText.noData(a.name, ta);
        if (!fb.hasAnything()) return FundText.noData(b.name, ta);
        String say = FundText.compare(fa, a.name, fb, b.name, ta);
        Jarvis.notify(ctx, NOTIFY_ID, ta ? "Jarvis: ஒப்பீடு" : "Jarvis: " + a.name + " vs " + b.name,
                say + "\n\n" + FundText.detail(fa, a.name, null, today, ta) + "\n\n" + FundText.detail(fb, b.name, null, today, ta));
        return note(ctx, say + " " + FundText.notifyHint(ta), ta);
    }

    // ------------------------------------------------------------------ my stocks

    private static String portfolio(Context ctx, FundIntent i, boolean ta) {
        List<Stock> mine = new ArrayList<>();
        for (Stock s : InvestStore.followed(ctx)) if (!s.isIndex() && s.symbol.endsWith(".NS")) mine.add(s);
        if (mine.isEmpty()) return FundText.emptyList(ta);
        boolean capped = mine.size() > PORTFOLIO_MAX;
        if (capped) mine = mine.subList(0, PORTFOLIO_MAX);
        List<FundText.Row> rows = new ArrayList<>();
        int failed = 0, inARow = 0;
        for (Stock s : mine) {
            if (inARow >= 2) {
                failed++;
                continue;
            }
            Fund f = FundData.fetch(s, FundData.SERIES);
            if (f.unreachable || !f.hasAnything()) {
                failed++;
                inARow = f.unreachable ? inARow + 1 : 0;
                continue;
            }
            inARow = 0;
            rows.add(new FundText.Row(s.name, f));
        }
        if (rows.isEmpty()) return failed > 0 && inARow >= 2 ? FundText.offline(ta) : FundText.noData(ta ? "உங்கள் பங்குகள்" : "your stocks", ta);
        String[] t = FundText.portfolio(rows, failed, i.word.equals("analyse"), ta);
        String say = t[0];
        if (capped) say += " " + (ta ? "முதல் " + PORTFOLIO_MAX + " பங்குகளை மட்டும் பார்த்தேன்." : "I looked at the first " + PORTFOLIO_MAX + " only.");
        Jarvis.notify(ctx, NOTIFY_ID, ta ? "Jarvis: உங்கள் பங்குகள்" : "Jarvis: your stocks by P/E", t[1]);
        return note(ctx, say + " " + FundText.notifyHint(ta), ta);
    }
}
