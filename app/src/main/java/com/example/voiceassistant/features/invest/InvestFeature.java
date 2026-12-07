package com.example.voiceassistant.features.invest;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.schemes.Amounts;
import com.example.voiceassistant.features.schemes.SchemeRates;
import com.example.voiceassistant.features.schemes.SchemeText;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Shares, as information only. What the user can say:
 * <ul>
 *   <li>"How is Reliance doing", "TCS share price", "Nifty today", "how is the market"</li>
 *   <li>"Add Infosys to my watchlist", "remove ITC from my watchlist", "how is my watchlist"</li>
 *   <li>"I bought 10 TCS at 3500", "I sold 5 TCS at 3800", "how is my portfolio",
 *       "remove TCS from my portfolio"</li>
 *   <li>"Any dividends coming", "when is the ITC dividend", "dividend yield of Coal India"</li>
 *   <li>"Any investment ideas" (facts about the user's own shares and savings; "information, not
 *       advice" is said once a day)</li>
 *   <li>"Stop dividend alerts" / "turn on dividend alerts" ({@link DividendAlerts})</li>
 * </ul>
 * Jarvis never trades: "buy 10 TCS" gets an honest no, and nothing here opens a broker app.
 * Prices come from free public sources ({@link MarketData}) on a background thread.
 */
public class InvestFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "invest";
    }

    @Override
    public boolean matches(String command) {
        return InvestIntent.parse(command) != null;
    }

    /** Before lists ("add ... to my watchlist"), money ("I bought ...") and the web answers. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /** Runs {@code work} off the main thread and speaks what it returns; any failure becomes the offline line. */
    private interface Work {
        String run();
    }

    private static void async(Conversation c, String progress, Work work) {
        async(c, progress, work, true, false);
    }

    /**
     * {@code stamp}: the answer carries the age and source of the prices in it, and a delayed price in market hours is refused
     * (batch 12, decision 15); {@code soft}: only the stamp, never the refusal (an answer that is mainly something else).
     */
    private static void async(Conversation c, String progress, Work work, boolean stamp, boolean soft) {
        boolean ta = c.tamil();
        c.progress(progress, null);
        MarketData.WORK.execute(() -> {
            String text;
            com.example.voiceassistant.features.honesty.Served.begin();
            try {
                text = work.run();
            } catch (RuntimeException e) {
                text = InvestText.offline(ta);
            }
            text = !stamp ? endQuietly(text) : soft ? com.example.voiceassistant.features.honesty.Served.finishSoft(text, ta)
                    : com.example.voiceassistant.features.honesty.Served.finish(text, ta);
            String reply = text;
            MAIN.post(() -> c.reply(reply));
        });
    }

    private static String endQuietly(String text) {
        com.example.voiceassistant.features.honesty.Served.end();
        return text;
    }

    private static String checking(Conversation c) {
        return c.t("சந்தை நிலவரத்தைப் பார்க்கிறேன்...", "Checking the market...");
    }

    @Override
    public void handle(Conversation c, String command) {
        InvestIntent i = InvestIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        switch (i.type) {
            case TRADE:
                c.reply(InvestText.noTrading(ta));
                return;
            case ALERTS_ON:
            case ALERTS_OFF: {
                boolean on = i.type == InvestIntent.Type.ALERTS_ON;
                DividendAlerts.setOn(ctx, on);
                c.reply(on ? c.t("சரி, உங்கள் பங்குகளுக்கு டிவிடெண்ட் அறிவிப்பு வந்தால் சொல்கிறேன்.",
                        "Okay, I'll tell you when one of your stocks declares a dividend or is about to go ex-dividend.")
                        : c.t("சரி, டிவிடெண்ட் அறிவிப்புகளை நிறுத்திவிட்டேன்.", "Okay, no more dividend alerts."));
                return;
            }
            case QUOTE:
                async(c, checking(c), () -> quote(ctx, i.name, ta));
                return;
            case MARKET:
                async(c, checking(c), () -> {
                    List<Stock> indices = Arrays.asList(Symbols.NIFTY, Symbols.SENSEX, Symbols.BANK_NIFTY);
                    return InvestText.market(indices, MarketData.quotes(indices), LocalDate.now(), ta);
                });
                return;
            case WATCH_ADD:
                async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> watchAdd(ctx, i.name, ta), true, true);
                return;
            case WATCH_REMOVE:
                c.reply(watchRemove(ctx, i.name, ta));
                return;
            case WATCH_CLEAR:
                watchClear(c, ctx);
                return;
            case WATCH_SHOW:
                async(c, checking(c), () -> {
                    List<Stock> stocks = InvestStore.watchlist(ctx);
                    return InvestText.watchlist(stocks, stocks.isEmpty() ? new java.util.HashMap<>() : MarketData.quotes(stocks), ta);
                });
                return;
            case BUY:
                buy(c, ctx, i);
                return;
            case SELL:
                async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> sell(ctx, i, ta), true, true);
                return;
            case HOLD_REMOVE:
                c.reply(holdRemove(ctx, i.name, ta));
                return;
            case PORTFOLIO:
                async(c, checking(c), () -> {
                    List<Portfolio.Holding> holdings = InvestStore.holdings(ctx);
                    List<Stock> stocks = new ArrayList<>();
                    for (Portfolio.Holding h : holdings) stocks.add(h.stock);
                    Map<String, Quote> quotes = stocks.isEmpty() ? new java.util.HashMap<>() : MarketData.quotes(stocks);
                    return InvestText.portfolio(Portfolio.summarize(holdings, quotes), ta);
                });
                return;
            case DIVIDENDS:
                async(c, c.t("டிவிடெண்ட் பட்டியலைப் பார்க்கிறேன்...", "Checking the dividend calendar..."), () -> {
                    LocalDate today = LocalDate.now();
                    List<DividendEvent> all = MarketData.dividends(today);
                    if (all == null) return InvestText.offline(ta);
                    List<Stock> stocks = InvestStore.followed(ctx);
                    int days = Ideas.DIVIDEND_DAYS;
                    return InvestText.upcoming(DividendEvent.forStocks(all, stocks, today, today.plusDays(days)), stocks, all, today, days, ta);
                });
                return;
            case DIVIDEND_OF:
                async(c, c.t("டிவிடெண்ட் பட்டியலைப் பார்க்கிறேன்...", "Checking the dividend calendar..."), () -> dividendOf(ctx, i.name, ta));
                return;
            case YIELD:
                async(c, checking(c), () -> yieldOf(ctx, i.name, ta));
                return;
            case IDEAS:
                async(c, c.t("உங்கள் பங்குகளையும் வட்டி விகிதங்களையும் பார்க்கிறேன்...", "Looking at your stocks and the rates..."), () -> ideas(ctx, ta));
                return;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    // ------------------------------------------------------------------ answers (background thread)

    private static String notFound(MarketData.Lookup l, String name, boolean ta) {
        return l.offline ? InvestText.offline(ta) : InvestText.unknown(name, ta);
    }

    static String quote(Context ctx, String name, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, name);
        if (l.stock == null) return notFound(l, name, ta);
        Quote q = MarketData.quote(l.stock.symbol);
        if (q == null) return InvestText.offline(ta);
        com.example.voiceassistant.features.cards.StockCards.show(ctx, l.stock, ta); // detail pop-up (cards)
        return InvestText.quote(l.stock.name, q, LocalDate.now(), ta);
    }

    /** "infosys and tcs" -> both, unless the whole thing is one company ("mahindra and mahindra"). */
    static List<String> names(String said) {
        List<String> out = new ArrayList<>();
        if (Symbols.find(said) != null || !said.matches(".*(?: and |,).*")) {
            out.add(said);
            return out;
        }
        for (String part : said.split(" and |,")) if (!part.trim().isEmpty()) out.add(part.trim());
        return out;
    }

    static String watchAdd(Context ctx, String said, boolean ta) {
        List<Stock> list = InvestStore.watchlist(ctx);
        List<String> added = new ArrayList<>();
        List<String> already = new ArrayList<>();
        String problem = null;
        Stock last = null;
        for (String name : names(said)) {
            MarketData.Lookup l = MarketData.resolve(ctx, name);
            if (l.stock == null) {
                problem = notFound(l, name, ta);
                continue;
            }
            if (list.contains(l.stock)) {
                already.add(l.stock.name);
                continue;
            }
            list.add(l.stock);
            added.add(l.stock.name);
            last = l.stock;
        }
        if (!added.isEmpty()) InvestStore.setWatchlist(ctx, list);
        StringBuilder sb = new StringBuilder();
        if (!added.isEmpty()) {
            sb.append(ta ? InvestText.join(added, true) + " வாட்ச்லிஸ்டில் சேர்த்துவிட்டேன். " : "Added " + InvestText.join(added, false) + " to your watchlist. ");
            if (added.size() == 1) {
                Quote q = MarketData.quote(last.symbol);
                if (q != null) {
                    sb.append(ta ? "இப்போது " + (q.index ? InvestText.price(q.price) : InvestText.rupees(q.price, true)) + ". "
                            : "It's at " + (q.index ? InvestText.price(q.price) : InvestText.rupees(q.price, false)) + ". ");
                }
            }
        }
        if (!already.isEmpty()) {
            sb.append(ta ? InvestText.join(already, true) + " ஏற்கனவே வாட்ச்லிஸ்டில் உள்ளது. "
                    : InvestText.join(already, false) + (already.size() == 1 ? " is" : " are") + " already on your watchlist. ");
        }
        if (problem != null) sb.append(problem);
        return sb.toString().trim();
    }

    /** The share on a stored list that the words mean: by symbol table first, else by its name. */
    private static Stock among(List<Stock> stocks, String said) {
        Stock known = Symbols.find(said);
        if (known != null && stocks.contains(known)) return known;
        String key = Stock.plainName(said);
        if (key.isEmpty()) return null;
        for (Stock s : stocks) {
            String name = Stock.plainName(s.name);
            if (name.equals(key) || name.startsWith(key + " ") || s.base().equalsIgnoreCase(key.replace(" ", ""))) return s;
        }
        return null;
    }

    static String watchRemove(Context ctx, String said, boolean ta) {
        List<Stock> list = InvestStore.watchlist(ctx);
        Stock s = among(list, said);
        if (s == null) {
            return ta ? said + " உங்கள் வாட்ச்லிஸ்டில் இல்லை." : "I don't see " + said + " on your watchlist.";
        }
        list.remove(s);
        InvestStore.setWatchlist(ctx, list);
        return ta ? s.name + " ஐ வாட்ச்லிஸ்டில் இருந்து நீக்கிவிட்டேன்." : "Removed " + s.name + " from your watchlist.";
    }

    private static void watchClear(Conversation c, Context ctx) {
        int n = InvestStore.watchlist(ctx).size();
        if (n == 0) {
            c.reply(c.t("உங்கள் வாட்ச்லிஸ்ட் ஏற்கனவே காலியாக உள்ளது.", "Your watchlist is already empty."));
            return;
        }
        c.ask(c.t("வாட்ச்லிஸ்டில் உள்ள " + n + " பங்குகளையும் நீக்கட்டுமா?", "Remove all " + n + " from your watchlist?"), reply -> {
            if (c.isYes(reply)) {
                InvestStore.setWatchlist(ctx, new ArrayList<>());
                c.reply(c.t("சரி, வாட்ச்லிஸ்ட் காலி செய்துவிட்டேன்.", "Done, your watchlist is empty."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I've left it alone."));
                return true;
            }
            return false;
        });
    }

    private void buy(Conversation c, Context ctx, InvestIntent i) {
        boolean ta = c.tamil();
        if (i.quantity <= 0) {
            c.reply(c.t("எத்தனை பங்குகள் என்று சொல்லுங்கள்; உதாரணமாக 'நான் 10 டிசிஎஸ் 3500 க்கு வாங்கினேன்'.",
                    "Tell me how many, for example: I bought 10 TCS at 3500."));
            return;
        }
        if (!Double.isNaN(i.price) && i.price > 0) {
            async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> recordBuy(ctx, i.name, i.quantity, i.price, ta), true, true);
            return;
        }
        c.ask(c.t("ஒரு பங்கு என்ன விலைக்கு வாங்கினீர்கள்? இன்றைய விலை என்றால் 'இன்றைய விலை' என்று சொல்லுங்கள்.",
                "At what price per share? Or say \"today's price\"."), reply -> {
            String r = reply.toLowerCase(java.util.Locale.ROOT);
            double price = Amounts.rupees(r);
            if (price <= 0) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(r);
                if (m.find()) price = Double.parseDouble(m.group(1));
            }
            boolean market = r.matches(".*\\b(?:today'?s?|current|market|now|skip)\\b.*") || r.contains("இன்றைய");
            if (price <= 0 && !market) {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, பதிவு செய்யவில்லை.", "Okay, I haven't recorded it."));
                    return true;
                }
                return false;
            }
            double p = price;
            async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> recordBuy(ctx, i.name, i.quantity, p > 0 ? p : Double.NaN, ta), true, true);
            return true;
        });
    }

    /** {@code price} NaN: use today's price. */
    static String recordBuy(Context ctx, String name, double quantity, double price, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, name);
        if (l.stock == null) return notFound(l, name, ta);
        if (l.stock.isIndex()) {
            return ta ? l.stock.name + " ஒரு குறியீடு; அதை நேரடியாக வாங்க முடியாது." : l.stock.name + " is an index, not a share you can hold.";
        }
        double p = price;
        if (Double.isNaN(p)) {
            Quote q = MarketData.quote(l.stock.symbol);
            if (q == null) return InvestText.offline(ta);
            p = q.price;
        }
        List<Portfolio.Holding> after = Portfolio.buy(InvestStore.holdings(ctx), l.stock, quantity, p);
        InvestStore.setHoldings(ctx, after);
        Portfolio.Holding h = Portfolio.find(after, l.stock);
        String qty = InvestText.quantity(quantity);
        return ta ? "பதிவு செய்தேன்: " + qty + " " + l.stock.name + ", ஒன்று " + InvestText.rupees(p, true) + ". இப்போது உங்களிடம் " + InvestText.quantity(h.quantity)
                + " பங்குகள், சராசரி விலை " + InvestText.rupees(h.cost, true) + "."
                : "Noted: " + qty + " " + l.stock.name + " at " + InvestText.rupees(p, false) + " each, " + Rupees.speak(Math.round(quantity * p), false)
                + " in all. You now hold " + InvestText.quantity(h.quantity) + ", at an average cost of " + InvestText.rupees(h.cost, false) + ".";
    }

    static String sell(Context ctx, InvestIntent i, boolean ta) {
        List<Portfolio.Holding> holdings = InvestStore.holdings(ctx);
        List<Stock> held = new ArrayList<>();
        for (Portfolio.Holding h : holdings) held.add(h.stock);
        Stock s = among(held, i.name);
        if (s == null) {
            MarketData.Lookup l = MarketData.resolve(ctx, i.name);
            if (l.stock != null && held.contains(l.stock)) s = l.stock;
        }
        if (s == null) {
            return ta ? i.name + " உங்கள் பங்குப் பட்டியலில் இல்லை." : "I don't have " + i.name + " in your holdings, so there's nothing to take off.";
        }
        Portfolio.Holding h = Portfolio.find(holdings, s);
        double quantity = i.quantity <= 0 ? h.quantity : Math.min(i.quantity, h.quantity);
        List<Portfolio.Holding> after = Portfolio.sell(holdings, s, quantity);
        InvestStore.setHoldings(ctx, after);
        Portfolio.Holding left = Portfolio.find(after, s);
        StringBuilder sb = new StringBuilder();
        String qty = InvestText.quantity(quantity);
        sb.append(ta ? "பதிவு செய்தேன்: " + qty + " " + s.name + " விற்றீர்கள். " : "Noted: sold " + qty + " " + s.name
                + (Double.isNaN(i.price) ? "" : " at " + InvestText.rupees(i.price, false)) + ". ");
        if (!Double.isNaN(i.price) && i.price > 0) {
            double gain = (i.price - h.cost) * quantity;
            sb.append(ta ? (gain >= 0 ? "லாபம் " : "நஷ்டம் ") + Rupees.speak(Math.round(Math.abs(gain)), true) + ". "
                    : "That's a " + (gain >= 0 ? "gain" : "loss") + " of " + Rupees.speak(Math.round(Math.abs(gain)), false)
                    + " against your cost of " + InvestText.rupees(h.cost, false) + ". ");
        }
        sb.append(left == null ? (ta ? "இனி " + s.name + " பங்குகள் இல்லை." : "You have none left.")
                : ta ? "மீதம் " + InvestText.quantity(left.quantity) + " பங்குகள்." : "You have " + InvestText.quantity(left.quantity) + " left.");
        return sb.toString();
    }

    static String holdRemove(Context ctx, String said, boolean ta) {
        List<Portfolio.Holding> holdings = InvestStore.holdings(ctx);
        List<Stock> held = new ArrayList<>();
        for (Portfolio.Holding h : holdings) held.add(h.stock);
        Stock s = among(held, said);
        if (s == null) return ta ? said + " உங்கள் பங்குப் பட்டியலில் இல்லை." : "I don't have " + said + " in your holdings.";
        InvestStore.setHoldings(ctx, Portfolio.sell(holdings, s, Double.MAX_VALUE));
        return ta ? s.name + " ஐ உங்கள் பங்குப் பட்டியலில் இருந்து நீக்கிவிட்டேன்." : "Removed " + s.name + " from your holdings.";
    }

    static String dividendOf(Context ctx, String name, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, name);
        if (l.stock == null) return notFound(l, name, ta);
        LocalDate today = LocalDate.now();
        Quote q = MarketData.quote(l.stock.symbol);
        List<DividendEvent> all = MarketData.dividends(today);
        if (q == null && all == null) return InvestText.offline(ta);
        List<DividendEvent> coming = all == null ? new ArrayList<>()
                : DividendEvent.forStocks(all, java.util.Collections.singletonList(l.stock), today, today.plusDays(MarketData.DIVIDEND_DAYS));
        return InvestText.dividendOf(l.stock.name, q, coming, all != null, Portfolio.find(InvestStore.holdings(ctx), l.stock), today,
                MarketData.DIVIDEND_DAYS, ta);
    }

    static String yieldOf(Context ctx, String name, boolean ta) {
        LocalDate today = LocalDate.now();
        if (!name.isEmpty()) {
            MarketData.Lookup l = MarketData.resolve(ctx, name);
            if (l.stock == null) return notFound(l, name, ta);
            Quote q = MarketData.quote(l.stock.symbol);
            return q == null ? InvestText.offline(ta) : InvestText.yieldOf(l.stock.name, q, today, ta);
        }
        List<Stock> stocks = InvestStore.followed(ctx);
        if (stocks.isEmpty()) {
            return ta ? "எந்த நிறுவனம் என்று சொல்லுங்கள்; உதாரணமாக 'கோல் இந்தியா டிவிடெண்ட் ஈல்ட்'."
                    : "Tell me the company, for example: dividend yield of Coal India.";
        }
        Map<String, Quote> quotes = MarketData.quotes(stocks);
        if (quotes.isEmpty()) return InvestText.offline(ta);
        List<Stock> sorted = new ArrayList<>();
        for (Stock s : stocks) if (quotes.containsKey(s.symbol)) sorted.add(s);
        sorted.sort((a, b) -> Double.compare(quotes.get(b.symbol).yieldPct(today), quotes.get(a.symbol).yieldPct(today)));
        List<String> parts = new ArrayList<>();
        for (Stock s : sorted) {
            if (parts.size() >= InvestText.MAX_NAMED) break;
            parts.add(s.name + " " + InvestText.pct(quotes.get(s.symbol).yieldPct(today), ta));
        }
        return (ta ? "கடந்த 12 மாத டிவிடெண்ட் ஈல்ட்: " : "Dividend yields over the past 12 months, at today's prices: ") + InvestText.join(parts, ta) + ".";
    }

    static String ideas(Context ctx, boolean ta) {
        LocalDate today = LocalDate.now();
        List<Portfolio.Holding> holdings = InvestStore.holdings(ctx);
        List<Stock> followed = InvestStore.followed(ctx);
        Map<String, Quote> quotes = followed.isEmpty() ? new java.util.HashMap<>() : MarketData.quotes(followed);
        List<DividendEvent> events = followed.isEmpty() ? null : MarketData.dividends(today);
        double fd = SchemeRates.myFdRate(ctx);
        String scheme = SchemeText.beatsFd(SchemeRates.table(ctx), fd, today, ta);
        List<String> facts = Ideas.facts(followed, holdings, quotes, events, scheme, today, ta);
        String text = Ideas.speak(facts, !followed.isEmpty(), !Double.isNaN(fd), InvestStore.disclaimerDue(ctx), ta);
        if (!followed.isEmpty() && quotes.isEmpty()) text = InvestText.offline(ta) + " " + text;
        return text;
    }
}
