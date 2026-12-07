package com.example.voiceassistant.features.invest;

import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The spoken share, watchlist, portfolio and dividend answers, in English or Tamil. Pure Java. */
public final class InvestText {
    private InvestText() {}

    /** At most this many shares are read out one by one. */
    static final int MAX_NAMED = 6;

    // ------------------------------------------------------------------ numbers

    /** "1,339" above a thousand, "283.70" below: how a price is said. */
    public static String price(double v) {
        return Rupees.format(Math.abs(v) >= 1000 ? Math.round(v) : Math.round(v * 100) / 100.0);
    }

    public static String rupees(double v, boolean ta) {
        return price(v) + (ta ? " ரூபாய்" : Math.abs(v) == 1 ? " rupee" : " rupees");
    }

    /** "0.9 percent", "11 percent" (never a sign: the words say up or down). */
    public static String pct(double p, boolean ta) {
        double a = Math.round(Math.abs(p) * 10) / 10.0;
        String n = a == Math.rint(a) ? Long.toString((long) a) : String.format(Locale.ROOT, "%.1f", a);
        return n + (ta ? " சதவீதம்" : " percent");
    }

    public static String quantity(double q) {
        return q == Math.rint(q) ? Long.toString((long) q) : String.format(Locale.ROOT, "%.2f", q);
    }

    private static String upDown(double change, boolean ta) {
        return change >= 0 ? (ta ? "உயர்வு" : "up") : (ta ? "சரிவு" : "down");
    }

    public static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }

    // ------------------------------------------------------------------ one share

    /** "How is Reliance doing?" */
    public static String quote(String name, Quote q, LocalDate today, boolean ta) {
        StringBuilder sb = new StringBuilder();
        boolean stale = q.day != null && q.day.isBefore(today);
        String at = q.index ? price(q.price) : rupees(q.price, ta);
        if (ta) {
            sb.append(name).append(stale ? " கடைசியாக " + Dates.day(q.day, today, true) + " அன்று " + at + " இல் முடிந்தது. " : " இப்போது " + at + ". ");
        } else {
            sb.append(name).append(stale ? " closed at " + at + " on " + Dates.weekday(q.day, false) + ", " + Dates.day(q.day, today, false) + ". "
                    : " is at " + at + ". ");
        }
        if (!Double.isNaN(q.prevClose)) {
            double ch = q.dayChange();
            String size = q.index ? price(Math.abs(ch)) + (ta ? " புள்ளிகள்" : " points") : rupees(Math.abs(ch), ta);
            if (Math.abs(q.dayPct()) < 0.05) {
                sb.append(ta ? "முந்தைய நாளை விட மாற்றம் இல்லை. " : stale ? "That was flat on the day. " : "That's flat on the day. ");
            } else if (ta) {
                sb.append(stale ? "அன்று " : "இன்று ").append(size).append(", ").append(pct(q.dayPct(), true)).append(" ").append(upDown(ch, true)).append(". ");
            } else {
                sb.append(stale ? "That was " : "That's ").append(upDown(ch, false)).append(" ").append(size).append(", ")
                        .append(pct(q.dayPct(), false)).append(stale ? " on the day. " : " today. ");
            }
        }
        List<String> trend = new ArrayList<>();
        if (!Double.isNaN(q.monthPct())) {
            trend.add(ta ? "ஒரு மாதத்தில் " + pct(q.monthPct(), true) + " " + upDown(q.monthPct(), true)
                    : upDown(q.monthPct(), false) + " " + pct(q.monthPct(), false) + " over the past month");
        }
        if (!Double.isNaN(q.yearPct())) {
            trend.add(ta ? "ஒரு வருடத்தில் " + pct(q.yearPct(), true) + " " + upDown(q.yearPct(), true)
                    : upDown(q.yearPct(), false) + " " + pct(q.yearPct(), false) + " over the past year");
        }
        if (!trend.isEmpty()) sb.append(ta ? join(trend, true) + ". " : "It's " + join(trend, false) + ". ");
        sb.append(rangeLine(q, ta));
        return sb.toString().trim();
    }

    /** The plain-language line about the 52-week range. */
    static String rangeLine(Quote q, boolean ta) {
        double pos = q.position();
        if (Double.isNaN(pos)) return "";
        String hi = price(q.high52), lo = price(q.low52);
        double belowHigh = (q.high52 - q.price) / q.high52 * 100;
        double aboveLow = (q.price - q.low52) / q.low52 * 100;
        if (pos >= 0.9) {
            return ta ? "இது 52 வார உச்சமான " + hi + " க்கு அருகில் உள்ளது; குறைந்தபட்சம் " + lo + "."
                    : "It's near its 52-week high of " + hi + "; the low was " + lo + ".";
        }
        if (pos <= 0.1) {
            return ta ? "இது 52 வார குறைந்தபட்சமான " + lo + " க்கு அருகில் உள்ளது; உச்சம் " + hi + "."
                    : "It's near its 52-week low of " + lo + "; the high was " + hi + ".";
        }
        return ta ? "52 வார வரம்பு " + lo + " முதல் " + hi + " வரை; இப்போது உச்சத்தை விட " + pct(belowHigh, true) + " கீழே, குறைந்தபட்சத்தை விட "
                + pct(aboveLow, true) + " மேலே."
                : "Its 52-week range is " + lo + " to " + hi + ": it's " + pct(belowHigh, false) + " below the high and "
                + pct(aboveLow, false) + " above the low.";
    }

    /** One short clause: "Infosys 1,520, up 0.8 percent". */
    static String brief(String name, Quote q, boolean ta) {
        String s = name + " " + price(q.price);
        if (Double.isNaN(q.dayPct())) return s;
        if (Math.abs(q.dayPct()) < 0.05) return s + (ta ? ", மாற்றம் இல்லை" : ", flat");
        return s + (ta ? ", " + pct(q.dayPct(), true) + " " + upDown(q.dayPct(), true) : ", " + upDown(q.dayPct(), false) + " " + pct(q.dayPct(), false));
    }

    /** "How is the market?": the indices in one breath. */
    public static String market(List<Stock> indices, Map<String, Quote> quotes, LocalDate today, boolean ta) {
        List<String> parts = new ArrayList<>();
        Quote first = null;
        for (Stock s : indices) {
            Quote q = quotes.get(s.symbol);
            if (q == null) continue;
            if (first == null) first = q;
            parts.add(brief(s.name, q, ta));
        }
        if (first == null) return offline(ta);
        boolean stale = first.day != null && first.day.isBefore(today);
        StringBuilder sb = new StringBuilder();
        if (ta) sb.append(stale ? "கடைசி வர்த்தக நாளில் (" + Dates.day(first.day, today, true) + "): " : "இன்று சந்தை: ");
        else sb.append(stale ? "At the last close, on " + Dates.weekday(first.day, false) + ": " : "Today: ");
        sb.append(join(parts, ta)).append(". ");
        Stock lead = indices.get(0);
        Quote q = quotes.get(lead.symbol);
        if (q != null && !Double.isNaN(q.monthPct())) {
            sb.append(ta ? lead.name + " ஒரு மாதத்தில் " + pct(q.monthPct(), true) + " " + upDown(q.monthPct(), true) + ". "
                    : lead.name + " is " + upDown(q.monthPct(), false) + " " + pct(q.monthPct(), false) + " over the past month. ");
            sb.append(rangeLine(q, ta));
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ watchlist and portfolio

    public static String watchlist(List<Stock> stocks, Map<String, Quote> quotes, boolean ta) {
        if (stocks.isEmpty()) {
            return ta ? "உங்கள் வாட்ச்லிஸ்ட் காலியாக உள்ளது. 'இன்ஃபோசிஸ் ஐ என் வாட்ச்லிஸ்டில் சேர்' என்று சொல்லுங்கள்."
                    : "Your watchlist is empty. Say something like: add Infosys to my watchlist.";
        }
        List<String> parts = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        Stock up = null, down = null;
        for (Stock s : stocks) {
            Quote q = quotes.get(s.symbol);
            if (q == null) {
                missing.add(s.name);
                continue;
            }
            if (parts.size() < MAX_NAMED) parts.add(brief(s.name, q, ta));
            if (!Double.isNaN(q.dayPct())) {
                if (up == null || q.dayPct() > quotes.get(up.symbol).dayPct()) up = s;
                if (down == null || q.dayPct() < quotes.get(down.symbol).dayPct()) down = s;
            }
        }
        if (parts.isEmpty()) return offline(ta);
        int priced = stocks.size() - missing.size();
        StringBuilder sb = new StringBuilder(ta ? "உங்கள் வாட்ச்லிஸ்ட்: " : "Your watchlist: ").append(join(parts, ta)).append(". ");
        if (priced > MAX_NAMED && up != null && down != null) {
            sb.append(ta ? "மொத்தம் " + priced + " பங்குகள்; அதிக உயர்வு " + brief(up.name, quotes.get(up.symbol), true) + "; அதிக சரிவு "
                    + brief(down.name, quotes.get(down.symbol), true) + ". "
                    : "That's the first " + MAX_NAMED + " of " + priced + ". The biggest riser is " + brief(up.name, quotes.get(up.symbol), false)
                    + "; the biggest faller is " + brief(down.name, quotes.get(down.symbol), false) + ". ");
        }
        if (!missing.isEmpty()) {
            sb.append(ta ? join(missing, true) + " விலை கிடைக்கவில்லை." : "I couldn't get a price for " + join(missing, false) + ".");
        }
        return sb.toString().trim();
    }

    public static String portfolio(Portfolio.Summary s, boolean ta) {
        if (s.lines.isEmpty() && s.unpriced.isEmpty()) {
            return ta ? "நீங்கள் இன்னும் எந்தப் பங்கையும் சொல்லவில்லை. 'நான் 10 டிசிஎஸ் 3500 க்கு வாங்கினேன்' என்று சொல்லுங்கள்."
                    : "I don't have any holdings yet. Tell me, for example: I bought 10 TCS at 3500.";
        }
        if (s.lines.isEmpty()) return offline(ta);
        StringBuilder sb = new StringBuilder();
        boolean gain = s.gain >= 0;
        if (ta) {
            sb.append("உங்கள் பங்குகளின் மதிப்பு ").append(Rupees.speak(Math.round(s.value), true)).append(". முதலீடு ")
                    .append(Rupees.speak(Math.round(s.invested), true)).append("; ").append(gain ? "லாபம் " : "நஷ்டம் ")
                    .append(Rupees.speak(Math.round(Math.abs(s.gain)), true)).append(", ").append(pct(s.gainPct(), true)).append(". ");
        } else {
            sb.append("Your portfolio is worth ").append(Rupees.speak(Math.round(s.value), false)).append(", ")
                    .append(gain ? "a gain of " : "a loss of ").append(Rupees.speak(Math.round(Math.abs(s.gain)), false)).append(", ")
                    .append(pct(s.gainPct(), false)).append(", on the ").append(Rupees.speak(Math.round(s.invested), false)).append(" you put in. ");
        }
        if (Math.abs(s.dayChange) >= 1) {
            sb.append(ta ? "இன்று " + Rupees.speak(Math.round(Math.abs(s.dayChange)), true) + " " + upDown(s.dayChange, true) + ". "
                    : "On the day it's " + upDown(s.dayChange, false) + " " + Rupees.speak(Math.round(Math.abs(s.dayChange)), false) + ". ");
        }
        if (s.lines.size() > 1 && s.best != null && s.worst != null && s.best != s.worst) {
            sb.append(ta ? "சிறந்தது " + s.best.holding.stock.name + ", " + pct(s.best.gainPct, true) + " " + upDown(s.best.gainPct, true)
                    + "; மோசமானது " + s.worst.holding.stock.name + ", " + pct(s.worst.gainPct, true) + " " + upDown(s.worst.gainPct, true) + ". "
                    : "Your best is " + s.best.holding.stock.name + ", " + upDown(s.best.gainPct, false) + " " + pct(s.best.gainPct, false)
                    + "; your worst is " + s.worst.holding.stock.name + ", " + upDown(s.worst.gainPct, false) + " " + pct(s.worst.gainPct, false) + ". ");
        } else if (s.lines.size() == 1) {
            Portfolio.Line l = s.lines.get(0);
            sb.append(ta ? "அது " + quantity(l.holding.quantity) + " " + l.holding.stock.name + " பங்குகள், இப்போது " + rupees(l.price, true) + ". "
                    : "That's " + quantity(l.holding.quantity) + " " + l.holding.stock.name + " at " + rupees(l.price, false) + ". ");
        }
        if (!s.unpriced.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Portfolio.Holding h : s.unpriced) names.add(h.stock.name);
            sb.append(ta ? join(names, true) + " விலை கிடைக்காததால் சேர்க்கவில்லை." : "Not counted, because I couldn't get a price: " + join(names, false) + ".");
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ dividends

    private static String kindWord(DividendEvent e, boolean ta) {
        if (ta) return e.kind.equals("interim") ? "இடைக்கால டிவிடெண்ட்" : e.kind.equals("final") ? "இறுதி டிவிடெண்ட்" : "டிவிடெண்ட்";
        return e.kind.isEmpty() ? "a dividend" : e.kind.equals("interim") ? "an interim dividend" : "a " + e.kind + " dividend";
    }

    /** "ITC: an interim dividend of 6.50 rupees a share, ex-date on Friday". */
    static String eventClause(String name, DividendEvent e, LocalDate today, boolean ta) {
        if (ta) {
            return name + ": " + kindWord(e, true) + (e.amount > 0 ? " ஒரு பங்குக்கு " + rupees(e.amount, true) : "") + ", எக்ஸ்-டேட் "
                    + Dates.when(e.exDate, today, true).replace(" அன்று", "");
        }
        return name + ": " + kindWord(e, false) + (e.amount > 0 ? " of " + rupees(e.amount, false) + " a share" : "") + ", ex-date "
                + Dates.when(e.exDate, today, false);
    }

    /** "When is the ITC dividend?" */
    public static String dividendOf(String name, Quote q, List<DividendEvent> coming, boolean calendarOk, Portfolio.Holding held,
                                    LocalDate today, int days, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (!coming.isEmpty()) {
            DividendEvent e = coming.get(0);
            if (ta) {
                sb.append(name).append(" ").append(kindWord(e, true)).append(e.amount > 0 ? " ஒரு பங்குக்கு " + rupees(e.amount, true) : "")
                        .append(" அறிவித்துள்ளது; எக்ஸ்-டிவிடெண்ட் தேதி ").append(Dates.day(e.exDate, today, true)).append(". ");
            } else {
                sb.append(name).append(" has declared ").append(kindWord(e, false)).append(e.amount > 0 ? " of " + rupees(e.amount, false) + " a share" : "")
                        .append("; it goes ex-dividend ").append(Dates.when(e.exDate, today, false))
                        .append(". You need to own the share before that day to get it. ");
            }
            if (held != null && e.amount > 0) {
                sb.append(ta ? "உங்கள் " + quantity(held.quantity) + " பங்குகளுக்கு சுமார் " + Rupees.speak(Math.round(held.quantity * e.amount), true) + " கிடைக்கும். "
                        : "On your " + quantity(held.quantity) + " shares that's about " + Rupees.speak(Math.round(held.quantity * e.amount), false) + ". ");
            }
        } else if (calendarOk) {
            sb.append(ta ? "அடுத்த " + days + " நாட்களில் " + name + " க்கு எக்ஸ்-டிவிடெண்ட் தேதி எதுவும் பங்குச்சந்தை பட்டியலில் இல்லை. "
                    : "There's no " + name + " ex-dividend date on the exchange calendar for the next " + days + " days. ");
        } else {
            sb.append(ta ? "பங்குச்சந்தையின் டிவிடெண்ட் பட்டியலை இப்போது பெற முடியவில்லை. " : "I couldn't get the exchange's dividend calendar just now. ");
        }
        if (q != null) {
            Quote.Dividend last = q.lastDividend();
            if (last != null) {
                sb.append(ta ? "கடைசி டிவிடெண்ட் ஒரு பங்குக்கு " + rupees(last.amount, true) + ", " + Dates.day(last.exDate, today, true) + " அன்று. "
                        : "Its last one was " + rupees(last.amount, false) + " a share, ex-date " + Dates.day(last.exDate, today, false) + ". ");
            }
            if (coming.isEmpty()) sb.append(yieldLine(q, today, ta));
        }
        return sb.toString().trim();
    }

    private static String yieldLine(Quote q, LocalDate today, boolean ta) {
        double paid = q.trailingDividend(today);
        if (paid <= 0) return "";
        return ta ? "கடந்த 12 மாதங்களில் ஒரு பங்குக்கு " + rupees(paid, true) + "; இன்றைய விலையில் சுமார் " + pct(q.yieldPct(today), true) + " ஈல்ட்."
                : "Over the past 12 months it paid " + rupees(paid, false) + " a share, a yield of about " + pct(q.yieldPct(today), false)
                + " at today's price.";
    }

    /** "Dividend yield of Coal India". */
    public static String yieldOf(String name, Quote q, LocalDate today, boolean ta) {
        double paid = q.trailingDividend(today);
        if (paid <= 0) {
            return ta ? "கடந்த 12 மாதங்களில் " + name + " டிவிடெண்ட் கொடுத்ததாகப் பதிவு இல்லை."
                    : "I don't see any dividend from " + name + " in the past 12 months, so its trailing yield is zero.";
        }
        return ta ? name + " கடந்த 12 மாதங்களில் ஒரு பங்குக்கு " + rupees(paid, true) + " டிவிடெண்ட் கொடுத்தது. இன்றைய விலை " + rupees(q.price, true)
                + "; டிவிடெண்ட் ஈல்ட் சுமார் " + pct(q.yieldPct(today), true) + "."
                : name + " paid " + rupees(paid, false) + " a share in dividends over the past 12 months. At today's price of "
                + rupees(q.price, false) + ", that's a dividend yield of about " + pct(q.yieldPct(today), false) + ".";
    }

    /** "Any dividends coming?" {@code mine}: events for the user's shares; {@code all}: the whole market's. */
    public static String upcoming(List<DividendEvent> mine, List<Stock> stocks, List<DividendEvent> all, LocalDate today, int days, boolean ta) {
        StringBuilder sb = new StringBuilder();
        if (!mine.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (DividendEvent e : mine) {
                if (parts.size() < MAX_NAMED) parts.add(eventClause(nameFor(e, stocks), e, today, ta));
            }
            sb.append(ta ? "உங்கள் பங்குகளில் வரவிருக்கும் டிவிடெண்ட்கள்: " : mine.size() == 1 ? "One of your stocks has a dividend coming. "
                    : "Dividends coming for your stocks. ").append(String.join("; ", parts)).append(". ");
            sb.append(ta ? "எக்ஸ்-டேட்டுக்கு முன் பங்கு உங்களிடம் இருக்க வேண்டும்." : "You need to hold the share before the ex-date to get it.");
            return sb.toString();
        }
        List<DividendEvent> week = new ArrayList<>();
        for (DividendEvent e : all) if (!e.exDate.isBefore(today) && !e.exDate.isAfter(today.plusDays(7))) week.add(e);
        if (!stocks.isEmpty()) {
            sb.append(ta ? "உங்கள் வாட்ச்லிஸ்ட் மற்றும் பங்குகளில் அடுத்த " + days + " நாட்களில் டிவிடெண்ட் எக்ஸ்-டேட் எதுவும் இல்லை. "
                    : "None of your watchlist or holding stocks has an ex-dividend date in the next " + days + " days. ");
        }
        if (week.isEmpty()) {
            if (stocks.isEmpty()) sb.append(ta ? "அடுத்த 7 நாட்களில் எந்த நிறுவனத்துக்கும் எக்ஸ்-டிவிடெண்ட் தேதி இல்லை." : "No company goes ex-dividend in the next 7 days.");
            return sb.toString().trim();
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < week.size() && i < 4; i++) {
            DividendEvent e = week.get(i);
            parts.add(eventClause(Stock.spokenName(e.company), e, today, ta));
        }
        sb.append(ta ? "சந்தையில் அடுத்த 7 நாட்களில் " + week.size() + " நிறுவனங்கள் எக்ஸ்-டிவிடெண்ட் ஆகின்றன; உதாரணமாக " + String.join("; ", parts) + ". "
                : "Across the market, " + week.size() + (week.size() == 1 ? " company goes" : " companies go") + " ex-dividend in the next 7 days, for example "
                + String.join("; ", parts) + ". ");
        if (stocks.isEmpty()) {
            sb.append(ta ? "உங்கள் பங்குகளை வாட்ச்லிஸ்டில் சேர்த்தால் அவற்றின் டிவிடெண்ட்களை நானே சொல்வேன்."
                    : "Add your stocks to the watchlist and I'll tell you about theirs.");
        }
        return sb.toString().trim();
    }

    /** The user's own name for the company of an event ("ITC"), else the exchange's. */
    static String nameFor(DividendEvent e, List<Stock> stocks) {
        for (Stock s : stocks) if (e.isFor(s)) return s.name;
        return Stock.spokenName(e.company);
    }

    // ------------------------------------------------------------------ shared lines

    public static String offline(boolean ta) {
        return ta ? "சந்தை தகவலை இப்போது பெற முடியவில்லை. இணைய இணைப்பைச் சரிபார்த்து மீண்டும் கேளுங்கள்."
                : "I couldn't reach the market data just now. Check your internet connection and ask me again.";
    }

    public static String unknown(String name, boolean ta) {
        return ta ? "'" + name + "' என்ற பெயரில் பங்கு எதுவும் கிடைக்கவில்லை. நிறுவனத்தின் முழுப் பெயரைச் சொல்லிப் பாருங்கள்."
                : "I couldn't find a listed share called " + name + ". Try the company's full name.";
    }

    public static String disclaimer(boolean ta) {
        return ta ? "இது தகவல் மட்டுமே, முதலீட்டு ஆலோசனை அல்ல." : "This is information, not investment advice.";
    }

    public static String noTrading(boolean ta) {
        return ta ? "நான் பங்குகளை வாங்கவோ விற்கவோ மாட்டேன்; அதை உங்கள் புரோக்கர் ஆப்பில் நீங்களே செய்ய வேண்டும். வாங்கிய பிறகு "
                + "'நான் 10 டிசிஎஸ் 3500 க்கு வாங்கினேன்' என்று சொன்னால் கணக்கில் வைத்துக்கொள்கிறேன்."
                : "I don't place trades; that's for you to do in your broker's app. Once you have, tell me, for example, "
                + "\"I bought 10 TCS at 3500\", and I'll track it.";
    }
}
