package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.invest.Symbols;
import com.example.voiceassistant.features.subscriptions.Dates;
import com.example.voiceassistant.utils.Conversation;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A trader's day, as information only (Jarvis never places an order and never opens a broker's order
 * screen). What the user can say:
 * <ul>
 *   <li>Price alerts: "tell me when Reliance crosses 3000", "alert me if TCS falls below 2400", "tell me when
 *       Infosys moves 3 percent", "what are my price alerts", "delete the Reliance alert"; checked in the background
 *       while the market is open ({@link TraderClock}).</li>
 *   <li>Notes: "give me a market open brief every morning", "turn on the market close brief", "stop the market brief".</li>
 *   <li>Movers: "top gainers and losers", "market breadth", "which sectors are strong", "how is the IT sector",
 *       "which of my stocks hit a 52 week high".</li>
 *   <li>Other markets: "international gold price", "crude oil price", "USD INR", "bitcoin price", "how is Wall Street".</li>
 *   <li>Journal: "log trade: bought 50 Tata Power at 410, stop loss 400, target 430", "exited Tata Power at 425",
 *       "my open trades", "my win rate", "my biggest trading mistakes", "weekly trade review".</li>
 *   <li>Calculators: position size, risk reward, brokerage and charges, SIP, lump sum, CAGR, EMI, FD or debt fund,
 *       tax on share gains (with the as-of date of the rules).</li>
 *   <li>Calendar and news: NSE holidays, "is the market open tomorrow", expiry days, results dates, news on a stock, open IPOs.</li>
 * </ul>
 */
public class TraderFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "trader";
    }

    @Override
    public boolean matches(String command) {
        return TraderIntent.parse(command) != null;
    }

    /** Right after the share features, before lists, money and the web answers. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    private interface Work {
        String run();
    }

    private static void async(Conversation c, String progress, Work work) {
        async(c, progress, work, true);
    }

    /**
     * {@code stamp}: the answer carries the age and source of the prices in it, and a delayed price in market hours is refused
     * (batch 12, decision 15). False for answers that only save something (a price alert, a journal entry).
     */
    private static void async(Conversation c, String progress, Work work, boolean stamp) {
        boolean ta = c.tamil();
        c.progress(progress, null);
        MarketData.WORK.execute(() -> {
            String text;
            com.example.voiceassistant.features.honesty.Served.begin();
            try {
                text = work.run();
            } catch (RuntimeException e) {
                text = TraderText.offline(ta);
            }
            if (stamp) {
                text = com.example.voiceassistant.features.honesty.Served.finish(text, ta);
            } else {
                com.example.voiceassistant.features.honesty.Served.end();
            }
            String reply = text;
            MAIN.post(() -> c.reply(reply));
        });
    }

    private static String checking(Conversation c) {
        return c.t("சந்தை நிலவரத்தைப் பார்க்கிறேன்...", "Checking the market...");
    }

    private static String notFound(MarketData.Lookup l, String name, boolean ta) {
        return l.offline ? TraderText.offline(ta) : InvestText.unknown(name, ta);
    }

    /** "Information, not advice", once a day across the share features. */
    private static String note(Context ctx, String text, boolean ta) {
        return InvestStore.disclaimerDue(ctx) ? text + " " + InvestText.disclaimer(ta) : text;
    }

    private static boolean positive(TraderIntent i, String... keys) {
        for (String k : keys) if (!i.has(k) || i.num(k) <= 0) return false;
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        TraderIntent i = TraderIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        LocalDate today = JarvisClock.today(NseCalendar.IST);
        switch (i.type) {
            // ---------------------------------------------------------------- alerts
            case ALERT_ADD:
                if (!positive(i, "level")) {
                    c.reply(c.t("எந்த விலை என்று சொல்லுங்கள்.", "Tell me which price."));
                    return;
                }
                async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> addAlert(ctx, i, ta), false);
                return;
            case ALERT_LIST:
                c.reply(PriceAlert.list(TraderStore.alerts(ctx), ta));
                return;
            case ALERT_REMOVE:
                c.reply(removeAlerts(ctx, i.name, ta));
                return;
            case ALERT_CLEAR:
                clearAlerts(c, ctx);
                return;

            // ---------------------------------------------------------------- notes
            case BRIEF_ON:
            case BRIEF_OFF: {
                boolean on = i.type == TraderIntent.Type.BRIEF_ON;
                boolean open = !i.word.equals("close"), close = !i.word.equals("open");
                TraderStore.setBriefs(ctx, open ? Boolean.valueOf(on) : null, close ? Boolean.valueOf(on) : null);
                TraderClock.schedule(ctx);
                c.reply(TraderText.briefsSet(open, close, on, ta));
                return;
            }
            case BRIEF_NOW:
                async(c, checking(c), () -> briefNow(ctx, i.word.equals("close"), ta));
                return;

            // ---------------------------------------------------------------- movers
            case MOVERS:
                async(c, checking(c), () -> movers(ctx, i.word, ta));
                return;
            case BREADTH:
                async(c, checking(c), () -> {
                    String t = Movers.breadth(orNull(TraderData.indices()), ta);
                    return t == null ? TraderText.offline(ta) : note(ctx, t, ta);
                });
                return;
            case SECTORS:
                async(c, checking(c), () -> {
                    String t = Movers.sectors(orNull(TraderData.indices()), ta);
                    return t == null ? TraderText.offline(ta) : note(ctx, t, ta);
                });
                return;
            case SECTOR:
                async(c, checking(c), () -> {
                    String t = Movers.sector(orNull(TraderData.indices()), Movers.sectorIndex(i.name), ta);
                    return t == null ? TraderText.offline(ta) : t;
                });
                return;
            case EXTREMES:
                async(c, checking(c), () -> {
                    List<Stock> mine = InvestStore.followed(ctx);
                    if (mine.isEmpty()) return Movers.extremes(mine, new java.util.HashMap<>(), i.word.equals("high"), ta);
                    List<String> symbols = new ArrayList<>();
                    for (Stock s : mine) symbols.add(s.symbol);
                    String t = Movers.extremes(mine, TraderData.ticks(symbols, false), i.word.equals("high"), ta);
                    return t == null ? TraderText.offline(ta) : note(ctx, t, ta);
                });
                return;

            // ---------------------------------------------------------------- other markets
            case OTHER_MARKET:
                async(c, checking(c), () -> {
                    Markets.Asset a = Markets.Asset.valueOf(i.word);
                    Map<String, Tick> ticks = TraderData.ticks(a.symbols, false);
                    String t = Markets.speak(a, ticks, JarvisClock.millis() / 1000, ta);
                    return t == null ? TraderText.offline(ta) : t;
                });
                return;

            // ---------------------------------------------------------------- journal
            case LOG_TRADE:
                if (i.name.isEmpty() || !positive(i, "qty", "entry")) {
                    c.reply(TraderText.usage(i.type, ta));
                    return;
                }
                async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> logTrade(ctx, i, today, ta), false);
                return;
            case EXIT_TRADE:
                async(c, c.t("பார்க்கிறேன்...", "One moment..."), () -> exitTrade(ctx, i, today, ta), false);
                return;
            case TRADES_OPEN:
                async(c, checking(c), () -> {
                    List<Journal.Trade> open = Journal.open(TraderStore.trades(ctx));
                    List<String> symbols = new ArrayList<>();
                    for (Journal.Trade t : open) symbols.add(t.stock.symbol);
                    return Journal.openTrades(open, symbols.isEmpty() ? new java.util.HashMap<>() : TraderData.ticks(symbols, false), today, ta);
                });
                return;
            case STATS: {
                List<Journal.Trade> all = TraderStore.trades(ctx);
                c.reply(all.isEmpty() ? TraderText.noTrades(ta) : Journal.statsText(Journal.stats(Journal.closed(all, null, null)), Journal.open(all).size(), ta));
                return;
            }
            case MISTAKES: {
                List<Journal.Trade> all = TraderStore.trades(ctx);
                List<Journal.Trade> closed = Journal.closed(all, null, null);
                c.reply(all.isEmpty() ? TraderText.noTrades(ta) : Journal.mistakesText(Journal.mistakes(closed), closed.size(), ta));
                return;
            }
            case REVIEW: {
                List<Journal.Trade> all = TraderStore.trades(ctx);
                c.reply(all.isEmpty() ? TraderText.noTrades(ta) : Journal.review(all, today, (int) i.num("days"), ta));
                return;
            }
            case TAG_TRADE:
                c.reply(tagTrade(ctx, i, ta));
                return;
            case DELETE_TRADE:
                deleteTrade(c, ctx, today);
                return;

            // ---------------------------------------------------------------- calculators
            case POSITION_SIZE:
                c.reply(positive(i, "capital", "risk", "entry", "stop") ? Calc.positionSizeText(i.num("capital"), i.num("risk"), i.num("entry"), i.num("stop"), ta)
                        : TraderText.usage(i.type, ta));
                return;
            case RISK_REWARD:
                c.reply(positive(i, "entry", "stop", "target") ? Calc.riskRewardText(i.num("entry"), i.num("stop"), i.num("target"), ta) : TraderText.usage(i.type, ta));
                return;
            case CHARGES: {
                if (!positive(i, "qty", "buy", "sell")) {
                    c.reply(TraderText.usage(i.type, ta));
                    return;
                }
                Calc.Brokerage b = i.has("flat") ? new Calc.Brokerage(i.num("flat"), Double.NaN) : i.has("pct") ? new Calc.Brokerage(Double.NaN, i.num("pct")) : Calc.Brokerage.TYPICAL;
                c.reply(Calc.chargesText(Calc.Segment.valueOf(i.word), i.num("qty"), i.num("buy"), i.num("sell"), b, ta));
                return;
            }
            case SIP:
                c.reply(positive(i, "amount", "rate", "years") ? Calc.sipText(i.num("amount"), i.num("rate"), i.num("years"), ta) : TraderText.usage(i.type, ta));
                return;
            case LUMP_SUM:
                c.reply(positive(i, "amount", "rate", "years") ? Calc.lumpSumText(i.num("amount"), i.num("rate"), i.num("years"), ta) : TraderText.usage(i.type, ta));
                return;
            case CAGR:
                c.reply(positive(i, "start", "end", "years") ? Calc.cagrText(i.num("start"), i.num("end"), i.num("years"), ta) : TraderText.usage(i.type, ta));
                return;
            case EMI:
                c.reply(positive(i, "amount", "rate", "years") ? Calc.emiText(i.num("amount"), i.num("rate"), i.num("years"), ta) : TraderText.usage(i.type, ta));
                return;
            case FD_VS_DEBT:
                fdVsDebt(c, i, ta);
                return;
            case TAX:
                tax(c, i, ta);
                return;

            // ---------------------------------------------------------------- calendar and news
            case HOLIDAYS:
                async(c, c.t("NSE நாட்காட்டியைப் பார்க்கிறேன்...", "Checking the NSE calendar..."), () -> {
                    NseCalendar cal = TraderData.refreshedCalendar(ctx);
                    return CalendarText.holidays(cal, today, CalendarText.Span.valueOf(i.word), YearMonth.of((int) i.num("year"), (int) i.num("month")), ta);
                });
                return;
            case MARKET_OPEN:
                async(c, c.t("NSE நாட்காட்டியைப் பார்க்கிறேன்...", "Checking the NSE calendar..."), () -> {
                    NseCalendar cal = TraderData.refreshedCalendar(ctx);
                    return CalendarText.isOpen(cal, JarvisClock.now(NseCalendar.IST), LocalDate.parse(i.word), ta);
                });
                return;
            case EXPIRY:
                c.reply(CalendarText.expiry(TraderData.calendar(ctx), today, CalendarText.Contract.valueOf(i.word), ta));
                return;
            case EXPIRY_TODAY:
                c.reply(CalendarText.expiryToday(TraderData.calendar(ctx), today, ta));
                return;
            case RESULTS_OF:
                async(c, c.t("NSE நிகழ்வுப் பட்டியலைப் பார்க்கிறேன்...", "Checking NSE's event calendar..."), () -> resultsOf(ctx, i.name, today, ta));
                return;
            case RESULTS_CALENDAR:
                async(c, c.t("NSE நிகழ்வுப் பட்டியலைப் பார்க்கிறேன்...", "Checking NSE's event calendar..."), () -> resultsCalendar(ctx, i, today, ta));
                return;
            case NEWS:
                async(c, c.t("செய்திகளைப் பார்க்கிறேன்...", "Checking the news..."), () -> news(ctx, i.name, ta));
                return;
            case IPO:
                async(c, checking(c), () -> {
                    List<Events.Ipo> open = TraderData.ipos();
                    return open == null ? TraderText.offline(ta) : Events.ipos(open, ta);
                });
                return;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    private static Map<String, Movers.Index> orNull(Map<String, Movers.Index> m) {
        return m == null ? new java.util.HashMap<>() : m;
    }

    // ------------------------------------------------------------------ price alerts (background thread)

    static String addAlert(Context ctx, TraderIntent i, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, i.name);
        if (l.stock == null) return notFound(l, i.name, ta);
        List<PriceAlert> all = TraderStore.alerts(ctx);
        if (all.size() >= PriceAlert.MAX) return TraderText.alertFull(ta);
        Map<String, Tick> ticks = TraderData.ticks(java.util.Collections.singletonList(l.stock.symbol), false);
        Tick now = ticks.get(l.stock.symbol);
        PriceAlert probe = new PriceAlert(0, l.stock, i.kind, i.num("level"), now == null ? Double.NaN : now.price);
        for (PriceAlert a : all) {
            if (a.stock.equals(probe.stock) && a.kind == probe.kind && Math.abs(a.level - probe.level) < 1e-9) return TraderText.alertDuplicate(a, ta);
        }
        if (now != null && (i.kind == PriceAlert.Kind.ABOVE || i.kind == PriceAlert.Kind.BELOW) && probe.fires(now)) return TraderText.alreadyThere(probe, now, ta);
        PriceAlert made = new PriceAlert(TraderStore.nextId(ctx), l.stock, i.kind, i.num("level"), now == null ? Double.NaN : now.price);
        all.add(made);
        TraderStore.setAlerts(ctx, all);
        TraderClock.schedule(ctx);
        return TraderText.alertSet(made, now, TraderData.calendar(ctx).isOpen(JarvisClock.now(NseCalendar.IST)), ta);
    }

    /** The share the words mean among the given ones: the symbol table first, else by name. */
    static Stock among(List<Stock> stocks, String said) {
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

    static String removeAlerts(Context ctx, String name, boolean ta) {
        List<PriceAlert> all = TraderStore.alerts(ctx);
        List<Stock> stocks = new ArrayList<>();
        for (PriceAlert a : all) if (!stocks.contains(a.stock)) stocks.add(a.stock);
        Stock s = among(stocks, name);
        if (s == null) return TraderText.alertsRemoved(new ArrayList<>(), ta);
        List<PriceAlert> gone = PriceAlert.forName(all, s);
        List<PriceAlert> left = new ArrayList<>(all);
        left.removeAll(gone);
        TraderStore.setAlerts(ctx, left);
        TraderClock.schedule(ctx);
        return TraderText.alertsRemoved(gone, ta);
    }

    private static void clearAlerts(Conversation c, Context ctx) {
        int n = TraderStore.alerts(ctx).size();
        if (n == 0) {
            c.reply(PriceAlert.list(new ArrayList<>(), c.tamil()));
            return;
        }
        c.ask(c.t(n + " விலை எச்சரிக்கைகளையும் நீக்கட்டுமா?", "Delete all " + n + " price alerts?"), reply -> {
            if (c.isYes(reply)) {
                TraderStore.setAlerts(ctx, new ArrayList<>());
                TraderClock.schedule(ctx);
                c.reply(c.t("சரி, எல்லா விலை எச்சரிக்கைகளையும் நீக்கிவிட்டேன்.", "Done, all price alerts are deleted."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I've left them alone."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ notes and movers

    static String briefNow(Context ctx, boolean closing, boolean ta) {
        NseCalendar cal = TraderData.calendar(ctx);
        LocalDateTime now = JarvisClock.now(NseCalendar.IST);
        List<Stock> followed = InvestStore.followed(ctx);
        Map<String, Tick> ticks = TraderData.ticks(Brief.symbols(followed), false);
        boolean open = cal.isOpen(now);
        String text = Brief.text(closing || !open, ticks, followed, InvestStore.holdings(ctx), ta);
        if (text == null) return TraderText.offline(ta);
        String closed = cal.isTradingDay(now.toLocalDate()) ? "" : ta ? "இன்று சந்தை விடுமுறை; இவை கடைசி வர்த்தக நாளின் விலைகள். " : "The market is closed today, so these are the last closing prices. ";
        return note(ctx, closed + text, ta);
    }

    static String movers(Context ctx, String which, boolean ta) {
        List<Stock> stocks = TraderData.nifty50(ctx);
        List<String> symbols = new ArrayList<>();
        for (Stock s : stocks) symbols.add(s.symbol);
        Map<String, Tick> ticks = TraderData.ticks(symbols, false);
        LocalDate today = JarvisClock.today(NseCalendar.IST);
        LocalDate latest = null;
        for (Tick t : ticks.values()) if (t.day() != null && (latest == null || t.day().isAfter(latest))) latest = t.day();
        String stale = latest != null && latest.isBefore(today) ? Dates.when(latest, today, ta) : null;
        String text = Movers.topMovers(stocks, ticks, !which.equals("losers"), !which.equals("gainers"), stale, ta);
        return text == null ? TraderText.offline(ta) : note(ctx, text, ta);
    }

    // ------------------------------------------------------------------ journal (background thread)

    static String logTrade(Context ctx, TraderIntent i, LocalDate today, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, i.name);
        if (l.stock == null) return notFound(l, i.name, ta);
        if (l.stock.isIndex()) return ta ? l.stock.name + " ஒரு குறியீடு; அதை நேரடியாக வர்த்தகம் செய்ய முடியாது." : l.stock.name + " is an index, not a share you can trade.";
        boolean isLong = !i.word.equals("short");
        double stop = i.has("stop") ? i.num("stop") : Double.NaN, target = i.has("target") ? i.num("target") : Double.NaN;
        Journal.Trade t = Journal.open(TraderStore.nextId(ctx), l.stock, isLong, i.num("qty"), i.num("entry"), stop, target, today);
        boolean wrongStop = !Double.isNaN(stop) && (isLong ? stop >= t.entry : stop <= t.entry);
        boolean wrongTarget = !Double.isNaN(target) && (isLong ? target <= t.entry : target >= t.entry);
        if (wrongStop || wrongTarget) return TraderText.tradeRejected(t, ta);
        List<Journal.Trade> all = TraderStore.trades(ctx);
        all.add(t);
        TraderStore.setTrades(ctx, all);
        return Journal.logged(t, ta);
    }

    static String exitTrade(Context ctx, TraderIntent i, LocalDate today, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, i.name);
        if (l.stock == null) return notFound(l, i.name, ta);
        List<Journal.Trade> all = TraderStore.trades(ctx);
        Journal.Trade open = Journal.openIn(all, l.stock);
        if (open == null) return TraderText.noOpenTrade(l.stock, ta);
        Journal.Trade closed = Journal.close(open, i.num("price"), today);
        TraderStore.setTrades(ctx, Journal.replace(all, closed));
        return Journal.exited(closed, ta);
    }

    static String tagTrade(Context ctx, TraderIntent i, boolean ta) {
        List<Journal.Trade> all = TraderStore.trades(ctx);
        Stock s = null;
        if (!i.name.isEmpty()) {
            List<Stock> stocks = new ArrayList<>();
            for (Journal.Trade t : all) if (!stocks.contains(t.stock)) stocks.add(t.stock);
            s = among(stocks, i.name);
        }
        Journal.Trade t = Journal.latest(all, s);
        if (t == null) return TraderText.noTrades(ta);
        TraderStore.setTrades(ctx, Journal.replace(all, Journal.tag(t, i.word)));
        return TraderText.tagged(t, i.word, ta);
    }

    private static void deleteTrade(Conversation c, Context ctx, LocalDate today) {
        List<Journal.Trade> all = TraderStore.trades(ctx);
        Journal.Trade last = Journal.latest(all, null);
        if (last == null) {
            c.reply(TraderText.noTrades(c.tamil()));
            return;
        }
        boolean ta = c.tamil();
        c.ask(c.t("கடைசி வர்த்தகத்தை நீக்கட்டுமா: " + Journal.describe(last, today, true) + "?", "Delete your last trade: " + Journal.describe(last, today, false) + "?"), reply -> {
            if (c.isYes(reply)) {
                List<Journal.Trade> left = new ArrayList<>(all);
                left.removeIf(t -> t.id == last.id);
                TraderStore.setTrades(ctx, left);
                c.reply(c.t("சரி, நீக்கிவிட்டேன்.", "Done, it's deleted."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I've left it."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ calculators with defaults or a question

    private static void fdVsDebt(Conversation c, TraderIntent i, boolean ta) {
        if (!positive(i, "amount")) {
            c.reply(TraderText.usage(i.type, ta));
            return;
        }
        boolean assumed = !(i.has("years") && i.has("fd") && i.has("fund") && i.has("slab"));
        double years = i.has("years") ? i.num("years") : 3, fd = i.has("fd") ? i.num("fd") : 7, fund = i.has("fund") ? i.num("fund") : 7.5,
                slab = i.has("slab") ? i.num("slab") : 30;
        c.reply(Calc.fdVsDebtText(i.num("amount"), years, fd, fund, slab, assumed, ta));
    }

    private static void tax(Conversation c, TraderIntent i, boolean ta) {
        if (!positive(i, "gain")) {
            c.reply(TraderText.usage(i.type, ta));
            return;
        }
        double gain = i.num("gain");
        if (i.word.equals("long") || i.word.equals("short")) {
            c.reply(Calc.gainsTaxText(gain, i.word.equals("long"), ta));
            return;
        }
        c.ask(c.t("அந்தப் பங்குகளை ஒரு ஆண்டுக்கு மேல் வைத்திருந்தீர்களா? ஆம் என்றால் நீண்டகாலம், இல்லை என்றால் குறுகியகாலம்.",
                "Did you hold them for more than a year? Yes for long term, no for short term."), reply -> {
            String r = reply.toLowerCase(java.util.Locale.ROOT);
            boolean longTerm = c.isYes(reply) || r.matches(".*\\b(?:long|more|over|above)\\b.*") || r.contains("நீண்ட");
            boolean shortTerm = c.isNo(reply) || r.matches(".*\\b(?:short|less|within|intraday)\\b.*") || r.contains("குறுகிய");
            if (!longTerm && !shortTerm) return false;
            c.reply(Calc.gainsTaxText(gain, longTerm && !shortTerm, ta));
            return true;
        });
    }

    // ------------------------------------------------------------------ calendar and news (background thread)

    static String resultsOf(Context ctx, String name, LocalDate today, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, name);
        if (l.stock == null) return notFound(l, name, ta);
        List<Events.Meeting> all = TraderData.meetingsOf(l.stock.base());
        if (all == null) return TraderText.offline(ta);
        com.example.voiceassistant.features.cards.StockCards.show(ctx, l.stock, ta); // detail pop-up (cards)
        return Events.resultsOf(l.stock.name, Events.nextResults(all, l.stock.base(), today), !all.isEmpty(), today, ta);
    }

    static String resultsCalendar(Context ctx, TraderIntent i, LocalDate today, boolean ta) {
        LocalDate from = today, to;
        switch (i.word) {
            case "tomorrow":
                from = today.plusDays(1);
                to = from;
                break;
            case "today":
                to = today;
                break;
            case "next week":
                from = today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY));
                to = from.plusDays(6);
                break;
            default:
                to = today.plusDays(7);
        }
        List<Events.Meeting> all = TraderData.meetingsBetween(from, to);
        if (all == null) return TraderText.offline(ta);
        return Events.resultsBetween(all, InvestStore.followed(ctx), from, to, today, ta);
    }

    static String news(Context ctx, String name, boolean ta) {
        MarketData.Lookup l = MarketData.resolve(ctx, name);
        if (l.stock == null) return notFound(l, name, ta);
        com.example.voiceassistant.features.cards.StockCards.show(ctx, l.stock, ta); // detail pop-up (cards)
        List<String> items = TraderData.news(l.stock.name);
        return items == null ? TraderText.offline(ta) : TraderText.headlines(l.stock.name, items, ta);
    }
}
