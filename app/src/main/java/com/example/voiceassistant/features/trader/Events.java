package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MiniJson;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Results dates (NSE's event calendar, {@code nseindia.com/api/event-calendar}) and open IPOs
 * (NSE's {@code api/ipo-current-issue}). Pure Java. The IPO reply was an empty list on the day it was
 * checked (13 November 2026), so {@link #parseIpos} reads the likely field names and is untested on real rows.
 */
public final class Events {
    private Events() {}

    private static final DateTimeFormatter NSE_DAY = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);

    /** One board meeting. */
    public static final class Meeting {
        public final String code, company, purpose;
        public final LocalDate day;

        Meeting(String code, String company, String purpose, LocalDate day) {
            this.code = code;
            this.company = company;
            this.purpose = purpose;
            this.day = day;
        }

        public boolean results() {
            String p = purpose.toLowerCase(Locale.ROOT);
            return p.contains("result");
        }
    }

    /** All the meetings of an event-calendar reply, in the order given; empty when it isn't that reply. */
    public static List<Meeting> parseMeetings(String json) {
        List<Meeting> out = new ArrayList<>();
        Object root = MiniJson.parse(json);
        if (!(root instanceof List)) return out;
        for (Object o : (List<?>) root) {
            try {
                LocalDate d = LocalDate.parse(MiniJson.str(o, "date").trim(), NSE_DAY);
                String code = MiniJson.str(o, "symbol");
                if (code.isEmpty()) continue;
                out.add(new Meeting(code, MiniJson.str(o, "company"), MiniJson.str(o, "purpose"), d));
            } catch (RuntimeException ignored) {
                // a row without a readable date
            }
        }
        return out;
    }

    /** The company's next results meeting on or after {@code today}; null when none is listed. */
    public static Meeting nextResults(List<Meeting> all, String nseCode, LocalDate today) {
        Meeting best = null;
        for (Meeting m : all) {
            if (!m.code.equalsIgnoreCase(nseCode) || !m.results() || m.day.isBefore(today)) continue;
            if (best == null || m.day.isBefore(best.day)) best = m;
        }
        return best;
    }

    /** "When are TCS results?" {@code listed}: the calendar was reached and had rows for the company at all. */
    public static String resultsOf(String name, Meeting next, boolean listed, LocalDate today, boolean ta) {
        if (next != null) {
            return ta ? name + " காலாண்டு முடிவுகளுக்கான இயக்குநர் கூட்டம் " + Dates.when(next.day, today, true) + " (" + Dates.day(next.day, today, true)
                    + "). இது NSE யின் நிகழ்வுப் பட்டியலில் உள்ளது; தேதி மாறக்கூடும்."
                    : name + " has a board meeting for its results " + Dates.when(next.day, today, false) + ", " + Dates.day(next.day, today, false)
                    + ", according to NSE's event calendar. Companies can reschedule.";
        }
        return ta ? name + " க்கு அடுத்த முடிவு தேதி NSE பட்டியலில் இன்னும் இல்லை. நிறுவனம் அறிவித்தவுடன் அங்கே வரும்."
                : "NSE's calendar doesn't list the next results date for " + name + " yet; it shows up once the company informs the exchange.";
    }

    /** Companies reporting between two days, the user's own first. */
    public static String resultsBetween(List<Meeting> all, List<Stock> mine, LocalDate from, LocalDate to, LocalDate today, boolean ta) {
        List<String> own = new ArrayList<>(), others = new ArrayList<>();
        int total = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Meeting m : all) {
            if (!m.results() || m.day.isBefore(from) || m.day.isAfter(to) || !seen.add(m.code)) continue;
            total++;
            Stock s = null;
            for (Stock x : mine) if (x.base().equalsIgnoreCase(m.code)) s = x;
            String when = Dates.when(m.day, today, ta);
            if (s != null) own.add(s.name + " " + when);
            else if (others.size() < 5) others.add(Stock.spokenName(m.company.isEmpty() ? m.code : m.company) + " " + when);
        }
        String span = from.equals(to) ? (from.equals(today) ? (ta ? "இன்று" : "today") : Dates.when(from, today, ta)) : (ta ? "இந்த வாரம்" : "this week");
        if (total == 0) {
            return ta ? span + " முடிவு அறிவிக்கும் நிறுவனங்கள் NSE பட்டியலில் இல்லை." : "NSE's calendar lists no results meetings " + span + ".";
        }
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append(span).append(" NSE பட்டியலில் ").append(total).append(" நிறுவனங்கள் முடிவுகளை அறிவிக்கின்றன. ");
            if (!own.isEmpty()) sb.append("உங்கள் பங்குகளில்: ").append(InvestText.join(own, true)).append(". ");
            else sb.append("உங்கள் பங்குகளில் எதுவும் இல்லை. ");
            if (!others.isEmpty()) sb.append("மற்றவை: ").append(InvestText.join(others, true)).append(".");
        } else {
            sb.append(total).append(total == 1 ? " company reports" : " companies report").append(" results ").append(span).append(", per NSE's calendar. ");
            if (!own.isEmpty()) sb.append("From your stocks: ").append(InvestText.join(own, false)).append(". ");
            else sb.append("None of your stocks is among them. ");
            if (!others.isEmpty()) sb.append("Others include ").append(InvestText.join(others, false)).append(".");
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ IPOs

    public static final class Ipo {
        public final String name, band, opens, closes;

        Ipo(String name, String band, String opens, String closes) {
            this.name = name;
            this.band = band;
            this.opens = opens;
            this.closes = closes;
        }
    }

    private static String first(Object o, String... keys) {
        for (String k : keys) {
            String v = MiniJson.str(o, k);
            if (!v.isEmpty() && !v.equals("-")) return v.trim();
        }
        return "";
    }

    public static List<Ipo> parseIpos(String json) {
        List<Ipo> out = new ArrayList<>();
        Object root = MiniJson.parse(json);
        if (!(root instanceof List)) return out;
        for (Object o : (List<?>) root) {
            String name = first(o, "companyName", "company", "name", "symbol");
            if (name.isEmpty()) continue;
            out.add(new Ipo(name, first(o, "issuePrice", "priceBand", "price"), first(o, "issueStartDate", "openDate", "startDate"),
                    first(o, "issueEndDate", "closeDate", "endDate")));
        }
        return out;
    }

    public static String ipos(List<Ipo> open, boolean ta) {
        if (open.isEmpty()) {
            return ta ? "NSE யின் பட்டியலில் இப்போது திறந்திருக்கும் IPO எதுவும் இல்லை." : "NSE's list shows no IPO open for bidding right now.";
        }
        List<String> parts = new ArrayList<>();
        for (Ipo i : open) {
            if (parts.size() >= 4) break;
            String band = i.band.isEmpty() ? "" : ta ? ", விலை " + i.band : ", price " + i.band;
            String close = i.closes.isEmpty() ? "" : ta ? ", " + i.closes + " வரை" : ", open until " + i.closes;
            parts.add(Stock.spokenName(i.name) + band + close);
        }
        return ta ? "இப்போது திறந்திருக்கும் IPO: " + InvestText.join(parts, true) + ". இது தகவல் மட்டுமே; விண்ணப்பிக்க உங்கள் ப்ரோக்கர் அல்லது UPI ஆப்பைப் பயன்படுத்துங்கள்."
                : "IPOs open now: " + InvestText.join(parts, false) + ". I only give the information; applying is for you to do in your broker or UPI app.";
    }
}
