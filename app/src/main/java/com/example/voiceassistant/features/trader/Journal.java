package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The trade journal: entries with stop loss and target, exits, win rate, average win and loss, the
 * mistake tags that cost the most, and a weekly review. Pure Java; {@link TraderStore} keeps the
 * encoded text. Profit and loss is before charges and taxes.
 */
public final class Journal {
    private Journal() {}

    public static final String NO_STOP = "no stop loss";
    public static final String PAST_STOP = "held past the stop";

    public static final class Trade {
        public final long id;
        public final Stock stock;
        /** True for a buy first (long); false for a short sale. */
        public final boolean isLong;
        public final double quantity, entry;
        /** NaN when not set. */
        public final double stop, target;
        public final LocalDate opened;
        /** NaN / null while the trade is open. */
        public final double exit;
        public final LocalDate closed;
        public final List<String> tags;

        public Trade(long id, Stock stock, boolean isLong, double quantity, double entry, double stop, double target, LocalDate opened,
                     double exit, LocalDate closed, List<String> tags) {
            this.id = id;
            this.stock = stock;
            this.isLong = isLong;
            this.quantity = quantity;
            this.entry = entry;
            this.stop = stop;
            this.target = target;
            this.opened = opened;
            this.exit = exit;
            this.closed = closed;
            this.tags = tags == null ? new ArrayList<>() : tags;
        }

        public boolean open() {
            return closed == null;
        }

        /** Rupees made (negative: lost) once closed. */
        public double pnl() {
            return (isLong ? exit - entry : entry - exit) * quantity;
        }

        public double pnlAt(double price) {
            return (isLong ? price - entry : entry - price) * quantity;
        }

        /** The rupees at risk between entry and stop; NaN without a stop. */
        public double risk() {
            return Double.isNaN(stop) ? Double.NaN : Math.abs(entry - stop) * quantity;
        }

        /** Profit as a multiple of the planned risk ("2R"); NaN without a stop. */
        public double r() {
            double risk = risk();
            return Double.isNaN(risk) || risk <= 0 ? Double.NaN : pnl() / risk;
        }

        /** Planned reward for each rupee risked; NaN unless both stop and target are set. */
        public double plannedRatio() {
            if (Double.isNaN(stop) || Double.isNaN(target) || entry == stop) return Double.NaN;
            return Math.abs(target - entry) / Math.abs(entry - stop);
        }

        Trade with(double exit, LocalDate closed, List<String> tags) {
            return new Trade(id, stock, isLong, quantity, entry, stop, target, opened, exit, closed, tags);
        }
    }

    // ------------------------------------------------------------------ changes

    /** A new open trade; a trade without a stop gets the "no stop loss" tag. */
    public static Trade open(long id, Stock stock, boolean isLong, double quantity, double entry, double stop, double target, LocalDate day) {
        List<String> tags = new ArrayList<>();
        if (Double.isNaN(stop)) tags.add(NO_STOP);
        return new Trade(id, stock, isLong, quantity, entry, stop, target, day, Double.NaN, null, tags);
    }

    /** The trade closed at {@code price}; a loss beyond the stop is tagged. */
    public static Trade close(Trade t, double price, LocalDate day) {
        List<String> tags = new ArrayList<>(t.tags);
        boolean past = !Double.isNaN(t.stop) && (t.isLong ? price < t.stop * 0.998 : price > t.stop * 1.002);
        if (past && !tags.contains(PAST_STOP)) tags.add(PAST_STOP);
        return t.with(price, day, tags);
    }

    public static Trade tag(Trade t, String tag) {
        List<String> tags = new ArrayList<>(t.tags);
        if (!tags.contains(tag)) tags.add(tag);
        return t.with(t.exit, t.closed, tags);
    }

    public static List<Trade> replace(List<Trade> trades, Trade changed) {
        List<Trade> out = new ArrayList<>();
        for (Trade t : trades) out.add(t.id == changed.id ? changed : t);
        return out;
    }

    /** The newest open trade in the share; null when there is none. */
    public static Trade openIn(List<Trade> trades, Stock stock) {
        Trade found = null;
        for (Trade t : trades) if (t.open() && t.stock.equals(stock)) found = t;
        return found;
    }

    /** The newest trade in the share, open ones first; with a null stock, the newest trade of all. */
    public static Trade latest(List<Trade> trades, Stock stock) {
        Trade open = stock == null ? null : openIn(trades, stock);
        if (open != null) return open;
        Trade found = null;
        for (Trade t : trades) if (stock == null || t.stock.equals(stock)) found = t;
        return found;
    }

    public static List<Trade> open(List<Trade> trades) {
        List<Trade> out = new ArrayList<>();
        for (Trade t : trades) if (t.open()) out.add(t);
        return out;
    }

    /** Trades closed from {@code from} to {@code to}; null bounds are open-ended. */
    public static List<Trade> closed(List<Trade> trades, LocalDate from, LocalDate to) {
        List<Trade> out = new ArrayList<>();
        for (Trade t : trades) {
            if (t.open()) continue;
            if (from != null && t.closed.isBefore(from)) continue;
            if (to != null && t.closed.isAfter(to)) continue;
            out.add(t);
        }
        return out;
    }

    /** The ways people say a mistake, each mapped to one tag. */
    private static final String[][] TAGS = {
            {NO_STOP, "no stop ?loss|without (?:a )?stop ?loss|no sl|no stop"},
            {"FOMO", "fomo|fear of missing out|chased(?: it| the price)?|chasing"},
            {"revenge trade", "revenge(?: trade| trading)?"},
            {"overtrading", "over ?trading|over ?traded|too many trades"},
            {"early exit", "early exit|exited (?:too )?early|sold (?:too )?early|booked (?:too )?early"},
            {"late exit", "late exit|exited (?:too )?late|held too long|sold (?:too )?late"},
            {"moved the stop", "moved (?:the |my )?stop(?: ?loss)?|shifted (?:the |my )?stop(?: ?loss)?"},
            {"position too big", "(?:position )?too big|over ?sized|oversize|too much quantity|too large"},
            {"no plan", "no plan|unplanned|impulse|impulsive"},
            {"against the trend", "against (?:the )?trend|counter ?trend"},
            {"traded on a tip", "(?:traded on )?(?:a )?tip|tips|someone's tip|telegram tip|whatsapp tip"},
            {"averaged down", "averag(?:ed|ing) down|averaging|averaged"},
            {PAST_STOP, "held past (?:the |my )?stop|ignored (?:the |my )?stop(?: ?loss)?|didn't (?:follow|respect|honou?r) (?:the |my )?stop(?: ?loss)?"},
    };

    /** The tag the words mean: a known mistake, else the words themselves (up to four); "" for nothing usable. */
    public static String tagFor(String spoken) {
        String s = spoken == null ? "" : spoken.toLowerCase(Locale.ROOT).replaceAll("^(?:a |an |the |my )", "").replaceAll("\\s+", " ").trim();
        for (String[] row : TAGS) if (s.matches(row[1])) return row[0];
        return s.isEmpty() || s.split(" ").length > 4 ? "" : s;
    }

    // ------------------------------------------------------------------ numbers

    public static final class Stats {
        public int closed, wins, losses, flat;
        public double net, grossWin, grossLoss;
        public Trade best, worst;
        /** Sum and count of R multiples, for trades that had a stop. */
        public double rSum;
        public int rCount;

        public double winRate() {
            return closed == 0 ? Double.NaN : wins * 100.0 / closed;
        }

        public double avgWin() {
            return wins == 0 ? Double.NaN : grossWin / wins;
        }

        public double avgLoss() {
            return losses == 0 ? Double.NaN : grossLoss / losses;
        }

        /** Rupees per closed trade on average. */
        public double expectancy() {
            return closed == 0 ? Double.NaN : net / closed;
        }

        public double avgR() {
            return rCount == 0 ? Double.NaN : rSum / rCount;
        }
    }

    public static Stats stats(List<Trade> closedTrades) {
        Stats s = new Stats();
        for (Trade t : closedTrades) {
            if (t.open()) continue;
            double p = t.pnl();
            s.closed++;
            s.net += p;
            if (p > 0.005) {
                s.wins++;
                s.grossWin += p;
            } else if (p < -0.005) {
                s.losses++;
                s.grossLoss += -p;
            } else {
                s.flat++;
            }
            if (s.best == null || p > s.best.pnl()) s.best = t;
            if (s.worst == null || p < s.worst.pnl()) s.worst = t;
            if (!Double.isNaN(t.r())) {
                s.rSum += t.r();
                s.rCount++;
            }
        }
        return s;
    }

    /** One mistake tag across closed trades. */
    public static final class TagCost {
        public final String tag;
        public int trades, losers;
        public double net;

        TagCost(String tag) {
            this.tag = tag;
        }
    }

    /** Tags by what they cost: the most money lost first, then the most often. */
    public static List<TagCost> mistakes(List<Trade> closedTrades) {
        Map<String, TagCost> by = new LinkedHashMap<>();
        for (Trade t : closedTrades) {
            if (t.open()) continue;
            for (String tag : t.tags) {
                TagCost c = by.computeIfAbsent(tag, TagCost::new);
                c.trades++;
                c.net += t.pnl();
                if (t.pnl() < 0) c.losers++;
            }
        }
        List<TagCost> out = new ArrayList<>(by.values());
        out.sort((a, b) -> a.net != b.net ? Double.compare(a.net, b.net) : Integer.compare(b.trades, a.trades));
        return out;
    }

    // ------------------------------------------------------------------ words

    private static String rs(double v, boolean ta) {
        return Rupees.speak(Math.round(Math.abs(v)), ta);
    }

    private static String gainLoss(double pnl, boolean ta) {
        return ta ? (pnl >= 0 ? "லாபம் " : "நஷ்டம் ") + rs(pnl, true) : (pnl >= 0 ? "a profit of " : "a loss of ") + rs(pnl, false);
    }

    private static String ratio(double r) {
        return String.format(Locale.ROOT, r == Math.rint(r) ? "%.0f" : "%.1f", r);
    }

    /** After "log trade: bought 50 Tata Power at 410, stop loss 400, target 430". */
    public static String logged(Trade t, boolean ta) {
        StringBuilder sb = new StringBuilder();
        String qty = InvestText.quantity(t.quantity);
        if (ta) {
            sb.append("பதிவு செய்தேன்: ").append(qty).append(" ").append(t.stock.name).append(t.isLong ? " வாங்கியது, " : " ஷார்ட், ")
                    .append(InvestText.rupees(t.entry, true)).append(" விலையில். ");
        } else {
            sb.append("Logged: ").append(t.isLong ? "bought " : "sold short ").append(qty).append(" ").append(t.stock.name).append(" at ")
                    .append(InvestText.rupees(t.entry, false)).append(". ");
        }
        if (!Double.isNaN(t.stop)) {
            sb.append(ta ? "ஸ்டாப் லாஸ் " + InvestText.price(t.stop) + ", அதாவது ரிஸ்க் " + rs(t.risk(), true) + ". "
                    : "Stop loss " + InvestText.price(t.stop) + ", so " + rs(t.risk(), false) + " at risk. ");
        }
        if (!Double.isNaN(t.target)) {
            sb.append(ta ? "டார்கெட் " + InvestText.price(t.target) + ". " : "Target " + InvestText.price(t.target)
                    + ", which would make " + rs(Math.abs(t.target - t.entry) * t.quantity, false) + ". ");
        }
        if (!Double.isNaN(t.plannedRatio())) {
            sb.append(ta ? "ரிஸ்க்-ரிவார்டு 1 க்கு " + ratio(t.plannedRatio()) + "." : "That's a risk-reward of 1 to " + ratio(t.plannedRatio()) + ".");
        }
        if (Double.isNaN(t.stop)) {
            sb.append(ta ? "ஸ்டாப் லாஸ் சொல்லவில்லை; 'ஸ்டாப் லாஸ் இல்லை' என்று குறித்து வைத்துள்ளேன்."
                    : "You didn't give a stop loss, so I've tagged it \"no stop loss\".");
        }
        return sb.toString().trim();
    }

    /** After "exited Tata Power at 425". */
    public static String exited(Trade t, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(t.stock.name).append(" வர்த்தகம் ").append(InvestText.rupees(t.exit, true)).append(" இல் முடிந்தது: ").append(gainLoss(t.pnl(), true)).append(". ");
        } else {
            sb.append("Closed ").append(t.stock.name).append(" at ").append(InvestText.rupees(t.exit, false)).append(": ").append(gainLoss(t.pnl(), false))
                    .append(" on ").append(InvestText.quantity(t.quantity)).append(" shares");
            sb.append(Double.isNaN(t.r()) ? ". " : ", " + ratio(Math.abs(t.r())) + " times what you risked. ");
        }
        if (t.tags.contains(PAST_STOP)) {
            sb.append(ta ? "ஸ்டாப் லாஸ் " + InvestText.price(t.stop) + " ஐத் தாண்டி வைத்திருந்தீர்கள்; அதைக் குறித்துள்ளேன்."
                    : "That was beyond your stop of " + InvestText.price(t.stop) + ", so I've tagged it \"held past the stop\".");
        }
        return sb.toString().trim();
    }

    /** "What trades are open?" {@code ticks} may lack a price. */
    public static String openTrades(List<Trade> open, Map<String, Tick> ticks, LocalDate today, boolean ta) {
        if (open.isEmpty()) {
            return ta ? "திறந்த வர்த்தகம் எதுவும் இல்லை." : "You have no open trades in the journal.";
        }
        List<String> parts = new ArrayList<>();
        double total = 0;
        boolean priced = false;
        for (Trade t : open) {
            if (parts.size() >= 6) break;
            Tick k = ticks.get(t.stock.symbol);
            StringBuilder p = new StringBuilder();
            p.append(InvestText.quantity(t.quantity)).append(" ").append(t.stock.name).append(t.isLong ? "" : (ta ? " ஷார்ட்" : " short"))
                    .append(ta ? ", நுழைவு " : " from ").append(InvestText.price(t.entry));
            if (k != null) {
                double pnl = t.pnlAt(k.price);
                total += pnl;
                priced = true;
                p.append(ta ? ", இப்போது " + InvestText.price(k.price) + ", " + gainLoss(pnl, true) : ", now " + InvestText.price(k.price) + ", " + gainLoss(pnl, false));
            }
            p.append(Double.isNaN(t.stop) ? (ta ? ", ஸ்டாப் இல்லை" : ", no stop") : (ta ? ", ஸ்டாப் " : ", stop ") + InvestText.price(t.stop));
            parts.add(p.toString());
        }
        String head = ta ? open.size() + " திறந்த வர்த்தகங்கள்: " : open.size() == 1 ? "One open trade: " : open.size() + " open trades: ";
        String sum = priced && open.size() > 1 ? (ta ? " மொத்தம் " + gainLoss(total, true) + "." : " Together that's " + gainLoss(total, false) + ".") : "";
        return head + String.join("; ", parts) + "." + sum;
    }

    /** "My win rate" / "trading stats". */
    public static String statsText(Stats s, int openCount, boolean ta) {
        if (s.closed == 0) {
            return ta ? "முடிந்த வர்த்தகம் இன்னும் இல்லை" + (openCount > 0 ? "; " + openCount + " திறந்த நிலையில் உள்ளன." : ". 'வர்த்தகம் பதிவு: 50 டாடா பவர் 410 க்கு வாங்கினேன்' என்று சொல்லுங்கள்.")
                    : "There are no closed trades in the journal yet" + (openCount > 0 ? "; " + openCount + (openCount == 1 ? " is" : " are") + " still open."
                    : ". Start with: log trade, bought 50 Tata Power at 410, stop loss 400, target 430.");
        }
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(s.closed).append(" முடிந்த வர்த்தகங்களில் ").append(s.wins).append(" வெற்றி: வெற்றி விகிதம் ").append(InvestText.pct(s.winRate(), true)).append(". ");
            if (s.wins > 0) sb.append("சராசரி லாபம் ").append(rs(s.avgWin(), true)).append(". ");
            if (s.losses > 0) sb.append("சராசரி நஷ்டம் ").append(rs(s.avgLoss(), true)).append(". ");
            sb.append("மொத்தம் ").append(gainLoss(s.net, true)).append(", கட்டணங்களுக்கு முன்.");
            return sb.toString();
        }
        sb.append("Over ").append(s.closed).append(s.closed == 1 ? " closed trade" : " closed trades").append(" you won ").append(s.wins)
                .append(" and lost ").append(s.losses).append(": a win rate of ").append(InvestText.pct(s.winRate(), false)).append(". ");
        if (s.wins > 0) sb.append("Your average win is ").append(rs(s.avgWin(), false)).append(". ");
        if (s.losses > 0) sb.append("Your average loss is ").append(rs(s.avgLoss(), false)).append(". ");
        if (s.wins > 0 && s.losses > 0) {
            sb.append("So a win pays ").append(ratio(s.avgWin() / s.avgLoss())).append(" times what a loss costs. ");
        }
        sb.append("In all, ").append(gainLoss(s.net, false)).append(" before charges, or ").append(rs(s.expectancy(), false))
                .append(s.expectancy() >= 0 ? " made" : " lost").append(" per trade. ");
        if (s.rCount > 0) {
            sb.append("On the ").append(s.rCount).append(" with a stop loss, you averaged ").append(s.avgR() < 0 ? "minus " : "").append(ratio(Math.abs(s.avgR())))
                    .append(" times your risk. ");
        }
        if (openCount > 0) sb.append(openCount).append(openCount == 1 ? " trade is" : " trades are").append(" still open.");
        return sb.toString().trim();
    }

    /** "My biggest trading mistake." */
    public static String mistakesText(List<TagCost> costs, int closedCount, boolean ta) {
        if (closedCount == 0) return ta ? "முடிந்த வர்த்தகம் இன்னும் இல்லை, அதனால் தவறுகளைச் சொல்ல முடியாது." : "There are no closed trades yet, so there's nothing to learn from so far.";
        TagCost worst = null;
        for (TagCost c : costs) {
            if (c.net < 0) {
                worst = c;
                break;
            }
        }
        if (worst == null) {
            return costs.isEmpty() ? (ta ? "உங்கள் " + closedCount + " முடிந்த வர்த்தகங்களில் தவறு குறிப்பு எதுவும் இல்லை. 'டாடா பவர் வர்த்தகத்தை FOMO என்று குறி' என்று சொல்லலாம்."
                    : "None of your " + closedCount + " closed trades carries a mistake tag. You can add one, for example: tag the Tata Power trade as FOMO.")
                    : (ta ? "தவறு என்று குறித்த வர்த்தகங்கள் எதுவும் நஷ்டத்தில் முடியவில்லை." : "None of the trades you tagged ended in a net loss.");
        }
        StringBuilder sb = new StringBuilder(ta ? "அதிகம் பணம் இழக்க வைத்த தவறு '" + worst.tag + "': " + worst.trades + " வர்த்தகங்கள், மொத்த நஷ்டம் " + rs(worst.net, true) + ". "
                : "The mistake that cost you most is \"" + worst.tag + "\": " + worst.trades + (worst.trades == 1 ? " trade" : " trades") + ", " + worst.losers
                + (worst.losers == 1 ? " loser" : " losers") + ", a net loss of " + rs(worst.net, false) + ". ");
        List<String> rest = new ArrayList<>();
        for (TagCost c : costs) {
            if (c != worst && rest.size() < 2) rest.add("\"" + c.tag + "\" (" + c.trades + (ta ? ", " : c.trades == 1 ? " trade, " : " trades, ") + gainLoss(c.net, ta) + ")");
        }
        if (!rest.isEmpty()) sb.append(ta ? "அடுத்து: " : "After that: ").append(InvestText.join(rest, ta)).append(".");
        return sb.toString().trim();
    }

    /** "Weekly trade review": the last seven days up to {@code today}. */
    public static String review(List<Trade> all, LocalDate today, int days, boolean ta) {
        LocalDate from = today.minusDays(days - 1);
        List<Trade> closed = closed(all, from, today);
        List<Trade> open = open(all);
        int openedNow = 0;
        for (Trade t : all) if (!t.opened.isBefore(from) && !t.opened.isAfter(today)) openedNow++;
        String span = days <= 7 ? (ta ? "கடந்த 7 நாட்களில்" : "In the past 7 days") : (ta ? "கடந்த " + days + " நாட்களில்" : "In the past " + days + " days");
        if (closed.isEmpty() && openedNow == 0) {
            return ta ? span + " வர்த்தகம் எதுவும் பதிவாகவில்லை." + (open.isEmpty() ? "" : " " + open.size() + " பழைய வர்த்தகங்கள் இன்னும் திறந்துள்ளன.")
                    : span + " you logged no trades." + (open.isEmpty() ? "" : " " + open.size() + (open.size() == 1 ? " older trade is" : " older trades are") + " still open.");
        }
        Stats s = stats(closed);
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(span).append(" ").append(openedNow).append(" வர்த்தகங்கள் தொடங்கினீர்கள், ").append(s.closed).append(" முடித்தீர்கள். ");
            if (s.closed > 0) {
                sb.append(s.wins).append(" வெற்றி, ").append(s.losses).append(" தோல்வி; மொத்தம் ").append(gainLoss(s.net, true)).append(". ");
                sb.append("சிறந்தது ").append(s.best.stock.name).append(", ").append(gainLoss(s.best.pnl(), true)).append(". ");
                if (s.worst != s.best) sb.append("மோசமானது ").append(s.worst.stock.name).append(", ").append(gainLoss(s.worst.pnl(), true)).append(". ");
            }
        } else {
            sb.append(span).append(" you opened ").append(openedNow).append(openedNow == 1 ? " trade" : " trades").append(" and closed ").append(s.closed).append(". ");
            if (s.closed > 0) {
                sb.append(s.wins).append(s.wins == 1 ? " win" : " wins").append(" and ").append(s.losses).append(s.losses == 1 ? " loss" : " losses")
                        .append(", ").append(gainLoss(s.net, false)).append(" in all, before charges. ");
                sb.append("Best: ").append(s.best.stock.name).append(", ").append(gainLoss(s.best.pnl(), false)).append(". ");
                if (s.worst != s.best) sb.append("Worst: ").append(s.worst.stock.name).append(", ").append(gainLoss(s.worst.pnl(), false)).append(". ");
                if (s.wins > 0 && s.losses > 0) {
                    sb.append("Average win ").append(rs(s.avgWin(), false)).append(" against an average loss of ").append(rs(s.avgLoss(), false)).append(". ");
                }
            }
        }
        List<TagCost> costs = mistakes(closed);
        if (!costs.isEmpty()) {
            List<String> tags = new ArrayList<>();
            for (TagCost c : costs) if (tags.size() < 3) tags.add("\"" + c.tag + "\" " + (ta ? c.trades + " முறை" : c.trades == 1 ? "once" : c.trades + " times"));
            sb.append(ta ? "குறித்த தவறுகள்: " : "Tagged: ").append(InvestText.join(tags, ta)).append(". ");
        }
        int noStop = 0;
        for (Trade t : open) if (Double.isNaN(t.stop)) noStop++;
        if (!open.isEmpty()) {
            sb.append(ta ? open.size() + " வர்த்தகங்கள் திறந்துள்ளன" + (noStop > 0 ? ", அவற்றில் " + noStop + " ஸ்டாப் லாஸ் இல்லாமல்." : ".")
                    : open.size() + (open.size() == 1 ? " trade is" : " trades are") + " open" + (noStop > 0 ? ", " + noStop + " of them without a stop loss." : "."));
        }
        return sb.toString().trim();
    }

    /** "Tata Power, bought 12 November at 410" for confirmations. */
    public static String describe(Trade t, LocalDate today, boolean ta) {
        return ta ? InvestText.quantity(t.quantity) + " " + t.stock.name + ", " + Dates.day(t.opened, today, true) + " அன்று " + InvestText.price(t.entry) + " இல்"
                : InvestText.quantity(t.quantity) + " " + t.stock.name + (t.isLong ? " bought " : " shorted ") + Dates.when(t.opened, today, false) + " at " + InvestText.price(t.entry);
    }

    // ------------------------------------------------------------------ stored text

    private static String n(double v) {
        return Double.isNaN(v) ? "" : String.format(Locale.ROOT, "%.4f", v);
    }

    private static double d(String s) {
        return s.isEmpty() ? Double.NaN : Double.parseDouble(s);
    }

    /** One trade per line, tab-separated: id, symbol, name, L/S, quantity, entry, stop, target, opened, exit, closed, tags (| between). */
    public static String encode(List<Trade> trades) {
        StringBuilder sb = new StringBuilder();
        for (Trade t : trades) {
            sb.append(t.id).append('\t').append(t.stock.symbol).append('\t').append(t.stock.name.replace('\t', ' ').replace('\n', ' ')).append('\t')
                    .append(t.isLong ? "L" : "S").append('\t').append(n(t.quantity)).append('\t').append(n(t.entry)).append('\t').append(n(t.stop)).append('\t')
                    .append(n(t.target)).append('\t').append(t.opened).append('\t').append(n(t.exit)).append('\t').append(t.closed == null ? "" : t.closed.toString())
                    .append('\t').append(String.join("|", t.tags).replace('\t', ' ').replace('\n', ' ')).append('\n');
        }
        return sb.toString();
    }

    public static List<Trade> decode(String text) {
        List<Trade> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 12 || p[1].isEmpty()) continue;
            try {
                List<String> tags = new ArrayList<>();
                for (String tag : p[11].split("\\|")) if (!tag.trim().isEmpty()) tags.add(tag.trim());
                out.add(new Trade(Long.parseLong(p[0]), new Stock(p[1], p[2]), !p[3].equals("S"), d(p[4]), d(p[5]), d(p[6]), d(p[7]), LocalDate.parse(p[8]),
                        d(p[9]), p[10].isEmpty() ? null : LocalDate.parse(p[10]), tags));
            } catch (RuntimeException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }
}
