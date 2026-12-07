package com.example.voiceassistant.features.cards;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.fundamentals.Fund;
import com.example.voiceassistant.features.fundamentals.FundData;
import com.example.voiceassistant.features.invest.DividendEvent;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.trader.Events;
import com.example.voiceassistant.features.trader.PriceAlert;
import com.example.voiceassistant.features.trader.TraderData;
import com.example.voiceassistant.features.trader.TraderStore;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The stock insight pop-up. {@link #show} returns at once; the work is queued on invest's single worker thread,
 * behind the feature's own spoken-answer work, so requests go out one at a time and reuse the caches that work
 * just filled. The card opens with the price and fills section by section ("Loading..." until each arrives).
 * Safe to call from any feature at any time: never throws.
 */
public final class StockCards {
    private static final String TAG = "StockCards";
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    /** The same share asked twice within this time is not rebuilt (the invest and fundamentals hooks can both fire). */
    private static final long SAME_MS = 20_000L;

    private static volatile String lastSymbol = "";
    private static volatile long lastAt;

    private StockCards() {}

    /** True when a stock card was started within the last {@code ms} milliseconds. */
    public static boolean shownWithin(long ms) {
        return System.currentTimeMillis() - lastAt < ms;
    }

    public static void show(Context context, Stock stock, boolean tamil) {
        try {
            if (context == null || stock == null || stock.isIndex()) return;
            Context app = context.getApplicationContext();
            if (!CardPrefs.enabled(app)) return;
            long now = System.currentTimeMillis();
            if (stock.symbol.equals(lastSymbol) && now - lastAt < SAME_MS) return;
            lastSymbol = stock.symbol;
            lastAt = now;
            MarketData.WORK.execute(() -> load(app, stock, tamil));
        } catch (RuntimeException e) {
            Log.w(TAG, "card not shown: " + e);
        }
    }

    private static void load(Context app, Stock stock, boolean ta) {
        LocalDate today = LocalDate.now(IST);
        StockCardModel m = new StockCardModel(stock.name, stock.symbol, ta);
        // 1. price (reuses the quote the spoken answer just cached)
        com.example.voiceassistant.features.honesty.Served.begin();
        Quote q = guard(() -> MarketData.quote(stock.symbol));
        // Batch 12 (decision 15): the card says how old the price is and where it is from; a delayed price in market hours is not shown.
        String priceStamp = com.example.voiceassistant.features.honesty.Served.peek(ta);
        boolean delayedPrice = q == null && com.example.voiceassistant.features.honesty.Served.finish("", ta).length() > 0;
        if (delayedPrice) {
            m.message(StockCardModel.Section.PRICE, com.example.voiceassistant.features.honesty.Freshness.delayed(ta));
        } else {
            List<String[]> priceRows = new ArrayList<>(StockRows.price(q, today, ta));
            if (q != null && !priceStamp.isEmpty()) priceRows.add(new String[] {StockRows.t(ta, "Data", "தகவல்"), priceStamp});
            m.rows(StockCardModel.Section.PRICE, priceRows);
        }
        com.example.voiceassistant.features.honesty.Served.end();
        // 2. your position: local data only, instant
        try {
            Portfolio.Holding held = Portfolio.find(InvestStore.holdings(app), stock);
            List<PriceAlert> alerts = PriceAlert.forName(TraderStore.alerts(app), stock);
            boolean watching = false;
            for (Stock w : InvestStore.watchlist(app)) if (w.equals(stock)) watching = true;
            List<String[]> pos = StockRows.position(held, q, alerts, watching, ta);
            if (pos.isEmpty()) m.message(StockCardModel.Section.POSITION, StockRows.t(ta, "Not in your portfolio, alerts or watchlist.", "உங்கள் போர்ட்ஃபோலியோ, அலர்ட், பட்டியலில் இல்லை."));
            else m.rows(StockCardModel.Section.POSITION, pos);
        } catch (RuntimeException e) {
            m.rows(StockCardModel.Section.POSITION, null);
        }
        DetailCard.show(app, m.toCard());
        // 3. ratios, results, debt (Yahoo series + sector index), one fetch call
        Fund f = guard(() -> FundData.fetch(stock, FundData.SERIES | FundData.SECTOR));
        LocalDate next = guard(() -> nextResults(stock, today));
        boolean ok = f != null && !f.unreachable;
        m.rows(StockCardModel.Section.VALUATION, ok ? StockRows.valuation(f, ta) : null);
        m.rows(StockCardModel.Section.RESULTS, StockRows.results(ok ? f : null, next, ta));
        m.rows(StockCardModel.Section.DEBT, ok ? StockRows.debt(f, ta) : null);
        DetailCard.update(app, m.toCard());
        // 4. holders and pledge (NSE)
        Fund h = guard(() -> FundData.fetch(stock, FundData.HOLDERS | FundData.XBRL | FundData.PLEDGE));
        m.rows(StockCardModel.Section.HOLDERS, h != null && !h.unreachable ? StockRows.holders(h, ta) : null);
        DetailCard.update(app, m.toCard());
        // 5. dividends (BSE calendar for the next ex-date)
        DividendEvent nextDiv = guard(() -> {
            List<DividendEvent> all = MarketData.dividends(today);
            if (all == null) return null;
            List<Stock> one = new ArrayList<>();
            one.add(stock);
            List<DividendEvent> mine = DividendEvent.forStocks(all, one, today, today.plusDays(MarketData.DIVIDEND_DAYS));
            return mine.isEmpty() ? null : mine.get(0);
        });
        m.rows(StockCardModel.Section.DIVIDENDS, StockRows.dividends(q, nextDiv, today, ta));
        DetailCard.update(app, m.toCard());
        // 6. news
        List<String> news = guard(() -> TraderData.news(stock.name));
        m.rows(StockCardModel.Section.NEWS, StockRows.news(news));
        DetailCard.update(app, m.toCard());
    }

    private static LocalDate nextResults(Stock stock, LocalDate today) {
        List<Events.Meeting> all = TraderData.meetingsOf(stock.base());
        if (all == null) return null;
        Events.Meeting n = Events.nextResults(all, stock.base(), today);
        return n == null ? null : n.day;
    }

    private interface Work<T> {
        T run();
    }

    private static <T> T guard(Work<T> w) {
        try {
            return w.run();
        } catch (RuntimeException e) {
            Log.w(TAG, "section failed: " + e);
            return null;
        }
    }
}
