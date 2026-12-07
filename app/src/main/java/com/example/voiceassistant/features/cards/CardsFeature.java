package com.example.voiceassistant.features.cards;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Voice control of the detail pop-up: "close it", "show that again", "show me the details", "stop showing pop-ups",
 * "show pop-ups again", and the portfolio / watchlist in detail ("show my portfolio in detail"). The cards themselves
 * come from the features (stock insight) and from the generic reply rule ({@link ReplyCards}).
 */
public class CardsFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();

    /** Tests set this to pretend a pop-up is (or is not) on screen; null = ask the window. */
    private static volatile Boolean showingForTest;

    public static void setShowingForTest(Boolean showing) {
        showingForTest = showing;
    }

    @Override
    public String id() {
        return "cards";
    }

    private static boolean showing() {
        Boolean t = showingForTest;
        return t != null ? t : CardWindow.isShowing();
    }

    @Override
    public boolean matches(String command) {
        CardsIntent i = CardsIntent.parse(command);
        if (i == null) return false;
        // "close it" / "dismiss that" only mean the pop-up while one is open; otherwise they stay with other features.
        return i.type != CardsIntent.Type.CLOSE || showing();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        CardsIntent i = CardsIntent.parse(command);
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (i.type) {
            case CLOSE:
                DetailCard.close(ctx);
                c.say(c.t("மூடிவிட்டேன்.", "Closed."), false, null);
                return;
            case AGAIN:
                if (ReplyCards.cardIsLatest() && DetailCard.showLast(ctx)) {
                    c.say(c.t("இதோ.", "Here it is."), false, null);
                    return;
                }
                Card text = ReplyCards.last(ta);
                if (text != null) {
                    DetailCard.show(ctx, text);
                    c.say(c.t("இதோ.", "Here it is."), false, null);
                } else if (DetailCard.showLast(ctx)) {
                    c.say(c.t("இதோ.", "Here it is."), false, null);
                } else {
                    c.reply(c.t("காட்டுவதற்கு இன்னும் எதுவும் இல்லை.", "I have nothing to show yet."));
                }
                return;
            case POPUPS_OFF:
                CardPrefs.setEnabled(ctx, false);
                DetailCard.close(ctx);
                c.reply(c.t("சரி, இனி விவரங்களை திரையில் காட்ட மாட்டேன். மீண்டும் வேண்டுமென்றால் 'பாப்-அப் மீண்டும் காட்டு' என்று சொல்லுங்கள்.",
                        "Okay, no more pop-ups. Say show pop-ups again when you want them back."));
                return;
            case POPUPS_ON:
                CardPrefs.setEnabled(ctx, true);
                c.reply(c.t("சரி, விவரங்களை மீண்டும் திரையில் காட்டுவேன்.", "Okay, I'll show details on screen again."));
                return;
            case PORTFOLIO:
                c.progress(c.t("பார்க்கிறேன்...", "Checking..."), null);
                MarketData.WORK.execute(() -> portfolio(c, ctx, ta));
                return;
            default:
                c.progress(c.t("பார்க்கிறேன்...", "Checking..."), null);
                MarketData.WORK.execute(() -> watchlist(c, ctx, ta));
        }
    }

    private static void portfolio(Conversation c, Context ctx, boolean ta) {
        String say;
        com.example.voiceassistant.features.honesty.Served.begin();
        try {
            List<Portfolio.Holding> holdings = InvestStore.holdings(ctx);
            List<Stock> stocks = new ArrayList<>();
            for (Portfolio.Holding h : holdings) stocks.add(h.stock);
            Map<String, Quote> quotes = stocks.isEmpty() ? new HashMap<>() : MarketData.quotes(stocks);
            Portfolio.Summary s = Portfolio.summarize(holdings, quotes);
            say = InvestText.portfolio(s, ta);
            if (!s.lines.isEmpty()) DetailCard.show(ctx, ListCards.portfolio(s, ta));
        } catch (RuntimeException e) {
            say = InvestText.offline(ta);
        }
        String reply = com.example.voiceassistant.features.honesty.Served.finish(say, ta);
        MAIN.post(() -> c.reply(reply));
    }

    private static void watchlist(Conversation c, Context ctx, boolean ta) {
        String say;
        com.example.voiceassistant.features.honesty.Served.begin();
        try {
            List<Stock> stocks = InvestStore.watchlist(ctx);
            Map<String, Quote> quotes = stocks.isEmpty() ? new HashMap<>() : MarketData.quotes(stocks);
            say = InvestText.watchlist(stocks, quotes, ta);
            if (!stocks.isEmpty() && !quotes.isEmpty()) DetailCard.show(ctx, ListCards.watchlist(stocks, quotes, ta));
        } catch (RuntimeException e) {
            say = InvestText.offline(ta);
        }
        String reply = com.example.voiceassistant.features.honesty.Served.finish(say, ta);
        MAIN.post(() -> c.reply(reply));
    }
}
