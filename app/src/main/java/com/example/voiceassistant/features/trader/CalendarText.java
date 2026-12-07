package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What is said about NSE holidays, trading hours and expiry days. Pure Java. */
public final class CalendarText {
    private CalendarText() {}

    /** Which holidays were asked for. */
    public enum Span { NEXT, WEEK, MONTH, YEAR }

    private static String asOf(NseCalendar cal, int year, boolean ta) {
        String date = Dates.day(NseCalendar.AS_OF, NseCalendar.AS_OF.minusYears(1), ta);
        if (cal.official(year)) {
            return ta ? " இது NSE யின் அதிகாரப்பூர்வ பட்டியல்; " + date + " அன்று சரிபார்த்தது; திடீர் விடுமுறைகள் சேரலாம்."
                    : " That is NSE's official list, read on " + date + "; short-notice holidays can still be added.";
        }
        return ta ? " " + year + " க்கான NSE பட்டியல் " + date + " வரை வெளியாகவில்லை; ஆண்டுதோறும் மாறாத சில விடுமுறைகளை மட்டுமே சொல்கிறேன். NSE அறிவித்ததும் புதுப்பிப்பேன்."
                : " NSE had not published its " + year + " list as of " + date + ", so I only know the fixed-date ones; I'll update once NSE does.";
    }

    private static String entry(Map.Entry<LocalDate, String> e, LocalDate today, boolean ta) {
        return Dates.weekday(e.getKey(), ta) + " " + Dates.day(e.getKey(), today, ta) + ", " + e.getValue();
    }

    private static List<String> weekdayOnes(List<Map.Entry<LocalDate, String>> all, LocalDate today, boolean ta) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<LocalDate, String> e : all) if (!NseCalendar.weekend(e.getKey())) out.add(entry(e, today, ta));
        return out;
    }

    /** "NSE holidays", "next market holiday", "holidays this month". */
    public static String holidays(NseCalendar cal, LocalDate today, Span span, YearMonth month, boolean ta) {
        switch (span) {
            case NEXT: {
                Map.Entry<LocalDate, String> n = cal.nextHoliday(today);
                if (n == null) {
                    return ta ? "இனி வரும் சந்தை விடுமுறை எதுவும் என் பட்டியலில் இல்லை." + asOf(cal, today.getYear(), true)
                            : "I don't know of another market holiday ahead." + asOf(cal, today.getYear(), false);
                }
                String more = "";
                Map.Entry<LocalDate, String> after = cal.nextHoliday(n.getKey().plusDays(1));
                if (after != null) more = ta ? " அதற்கு அடுத்தது " + entry(after, today, true) + "." : " The one after is " + entry(after, today, false) + ".";
                return (ta ? "அடுத்த சந்தை விடுமுறை " + entry(n, today, true) + "." : "The next market holiday is " + entry(n, today, false) + ".")
                        + more + asOf(cal, n.getKey().getYear(), ta);
            }
            case WEEK: {
                LocalDate end = today.plusDays(7 - today.getDayOfWeek().getValue());
                List<String> l = weekdayOnes(cal.holidaysIn(today, end), today, ta);
                String head = l.isEmpty() ? (ta ? "இந்த வாரம் சந்தை விடுமுறை இல்லை." : "No market holiday this week.")
                        : ta ? "இந்த வாரம்: " + InvestText.join(l, true) + "." : "This week: " + InvestText.join(l, false) + ".";
                return head + asOf(cal, today.getYear(), ta);
            }
            case MONTH: {
                List<String> l = weekdayOnes(cal.holidaysIn(month.atDay(1), month.atEndOfMonth()), today, ta);
                String name = month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
                if (ta) name = Dates.day(month.atDay(1), month.atDay(1), true).replaceAll(" \\d+.*", "");
                String head;
                if (!cal.covers(month.getYear())) {
                    return ta ? name + " " + month.getYear() + " க்கான விடுமுறைப் பட்டியல் என்னிடம் இல்லை." + asOf(cal, month.getYear(), true)
                            : "I don't have a holiday list for " + name + " " + month.getYear() + "." + asOf(cal, month.getYear(), false);
                }
                head = l.isEmpty() ? (ta ? name + " மாதத்தில் வார நாட்களில் சந்தை விடுமுறை இல்லை." : "No weekday market holidays in " + name + ".")
                        : ta ? name + " மாத விடுமுறைகள்: " + InvestText.join(l, true) + "." : "Market holidays in " + name + ": " + InvestText.join(l, false) + ".";
                return head + asOf(cal, month.getYear(), ta);
            }
            default: {
                int y = month.getYear();
                if (!cal.covers(y)) {
                    return ta ? y + " க்கான விடுமுறைப் பட்டியல் என்னிடம் இல்லை." + asOf(cal, y, true) : "I don't have a holiday list for " + y + "." + asOf(cal, y, false);
                }
                List<String> l = new ArrayList<>();
                for (Map.Entry<LocalDate, String> e : cal.holidaysIn(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))) {
                    if (NseCalendar.weekend(e.getKey())) continue;
                    if (e.getKey().isBefore(today)) continue;
                    l.add(Dates.day(e.getKey(), today, ta).replaceAll(" \\d{4}$", "") + " " + e.getValue());
                }
                if (l.isEmpty()) return (ta ? y + " இல் இனி வார நாள் விடுமுறை இல்லை." : "No more weekday holidays in " + y + ".") + asOf(cal, y, ta);
                String shown = String.join("; ", l.size() > 12 ? l.subList(0, 12) : l);
                return (ta ? y + " இல் இனி வரும் சந்தை விடுமுறைகள் (" + l.size() + "): " : "Market holidays still ahead in " + y + " (" + l.size() + "): ")
                        + shown + (l.size() > 12 ? (ta ? "; மேலும் உள்ளன." : "; and more.") : ".") + asOf(cal, y, ta);
            }
        }
    }

    /** "Is the market open today / tomorrow / on Monday?" {@code now} is India time. */
    public static String isOpen(NseCalendar cal, LocalDateTime now, LocalDate day, boolean ta) {
        LocalDate today = now.toLocalDate();
        String when = Dates.when(day, today, ta);
        String hours = ta ? "9:15 முதல் 3:30 வரை" : "9:15 AM to 3:30 PM";
        if (!cal.covers(day.getYear()) && !NseCalendar.weekend(day)) {
            return ta ? Dates.day(day, today, true) + " க்கான விடுமுறைப் பட்டியல் என்னிடம் இல்லை; வார நாள் என்பதால் பொதுவாகத் திறந்திருக்கும்." + asOf(cal, day.getYear(), true)
                    : "I don't have the holiday list for " + day.getYear() + ", but it is a weekday, so normally yes." + asOf(cal, day.getYear(), false);
        }
        if (NseCalendar.weekend(day)) {
            LocalDate next = cal.tradingDayFrom(day);
            return ta ? when + " (" + Dates.weekday(day, true) + ") சந்தை மூடியிருக்கும்: வார இறுதி. அடுத்த வர்த்தக நாள் " + Dates.when(next, today, true) + "."
                    : "The market is closed " + when + ": it's a weekend. The next trading day is " + Dates.when(next, today, false) + ".";
        }
        String h = cal.holiday(day);
        if (h != null) {
            LocalDate next = cal.tradingDayFrom(day.plusDays(1));
            return ta ? when + " சந்தை விடுமுறை: " + h + ". அடுத்த வர்த்தக நாள் " + Dates.when(next, today, true) + "."
                    : "The market is closed " + when + " for " + h + ". The next trading day is " + Dates.when(next, today, false) + ".";
        }
        if (day.equals(today)) {
            if (cal.isOpen(now)) return ta ? "ஆம், சந்தை இப்போது திறந்துள்ளது; 3:30 மணிக்கு முடியும்." : "Yes, the market is open right now and closes at 3:30 PM.";
            if (now.toLocalTime().isBefore(NseCalendar.OPEN)) return ta ? "இன்று சந்தை திறக்கும்: காலை 9:15 க்கு." : "The market opens today at 9:15 AM.";
            return ta ? "இன்றைய வர்த்தகம் முடிந்துவிட்டது; சந்தை " + hours + " செயல்படும்." : "Today's session is over; the market trades " + hours + ".";
        }
        return ta ? when + " சந்தை திறந்திருக்கும்: " + hours + "." : "Yes, the market is open " + when + ", " + hours + ".";
    }

    // ------------------------------------------------------------------ expiry

    public enum Contract { NIFTY, BANK_NIFTY, SENSEX, STOCKS }

    private static String rule(boolean ta) {
        String date = Dates.day(NseCalendar.AS_OF, NseCalendar.AS_OF.minusYears(1), ta);
        return ta ? " இது செப்டம்பர் 2025 முதல் நடைமுறையில் உள்ள விதி (" + date + " நிலவரம்); பரிவர்த்தனை சுற்றறிக்கையில் மாறலாம், விடுமுறை வந்தால் முந்தைய வர்த்தக நாளுக்கு மாறும்."
                : " That's the schedule in force since September 2025 (as of " + date + "); exchanges can change it, and a holiday moves expiry to the trading day before.";
    }

    public static String expiry(NseCalendar cal, LocalDate today, Contract c, boolean ta) {
        switch (c) {
            case SENSEX: {
                LocalDate w = cal.weeklyExpiry(NseCalendar.Exchange.BSE, today), m = cal.nextMonthlyExpiry(NseCalendar.Exchange.BSE, today);
                return ta ? "சென்செக்ஸ் வாராந்திர எக்ஸ்பயரி " + Dates.when(w, today, true) + " (" + Dates.day(w, today, true) + "); மாதாந்திரம் " + Dates.day(m, today, true) + "." + rule(true)
                        : "The next Sensex weekly expiry is " + Dates.when(w, today, false) + ", " + Dates.day(w, today, false) + ", and the monthly one is on "
                        + Dates.day(m, today, false) + "." + rule(false);
            }
            case BANK_NIFTY:
            case STOCKS: {
                LocalDate m = cal.nextMonthlyExpiry(NseCalendar.Exchange.NSE, today);
                String what = c == Contract.BANK_NIFTY ? (ta ? "பேங்க் நிஃப்டி" : "Bank Nifty") : (ta ? "பங்கு F&O" : "Stock F&O");
                return ta ? what + " எக்ஸ்பயரி மாதத்தில் ஒரு முறை மட்டும்: அடுத்தது " + Dates.when(m, today, true) + " (" + Dates.day(m, today, true) + "). வாராந்திர எக்ஸ்பயரி இப்போது நிஃப்டிக்கு மட்டுமே." + rule(true)
                        : what + " expires monthly only, on the last Tuesday: the next one is " + Dates.when(m, today, false) + ", " + Dates.day(m, today, false)
                        + ". NSE's only weekly contract is the Nifty's." + rule(false);
            }
            default: {
                LocalDate w = cal.weeklyExpiry(NseCalendar.Exchange.NSE, today), m = cal.nextMonthlyExpiry(NseCalendar.Exchange.NSE, today);
                return ta ? "நிஃப்டி வாராந்திர எக்ஸ்பயரி " + Dates.when(w, today, true) + " (" + Dates.day(w, today, true) + "); மாதாந்திரம் " + Dates.day(m, today, true) + "." + rule(true)
                        : "The next Nifty weekly expiry is " + Dates.when(w, today, false) + ", " + Dates.day(w, today, false) + ", and the monthly one is on "
                        + Dates.day(m, today, false) + "." + rule(false);
            }
        }
    }

    /** "Is today expiry day?" */
    public static String expiryToday(NseCalendar cal, LocalDate today, boolean ta) {
        boolean nse = cal.isTradingDay(today) && cal.weeklyExpiry(NseCalendar.Exchange.NSE, today).equals(today);
        boolean bse = cal.isTradingDay(today) && cal.weeklyExpiry(BSE(), today).equals(today);
        boolean monthly = cal.isTradingDay(today) && cal.nextMonthlyExpiry(NseCalendar.Exchange.NSE, today).equals(today);
        if (!nse && !bse && !monthly) {
            LocalDate w = cal.weeklyExpiry(NseCalendar.Exchange.NSE, today);
            return ta ? "இன்று எக்ஸ்பயரி நாள் இல்லை. நிஃப்டி அடுத்த எக்ஸ்பயரி " + Dates.when(w, today, true) + "." + rule(true)
                    : "Today is not an expiry day. The next Nifty expiry is " + Dates.when(w, today, false) + "." + rule(false);
        }
        List<String> l = new ArrayList<>();
        if (nse) l.add(ta ? "நிஃப்டி வாராந்திரம்" : "Nifty weekly");
        if (monthly) l.add(ta ? "NSE மாதாந்திரம் (பேங்க் நிஃப்டி, பங்குகள்)" : "NSE monthly (Bank Nifty, stocks)");
        if (bse) l.add(ta ? "சென்செக்ஸ் வாராந்திரம்" : "Sensex weekly");
        return (ta ? "ஆம், இன்று எக்ஸ்பயரி: " + InvestText.join(l, true) + "." : "Yes, it's expiry day today: " + InvestText.join(l, false) + ".") + rule(ta);
    }

    private static NseCalendar.Exchange BSE() {
        return NseCalendar.Exchange.BSE;
    }
}
