package com.example.voiceassistant.features.invest;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A declared dividend with its ex-date, from the BSE corporate-actions list
 * ({@code [{"short_name":"ITC","Ex_date":"13 Nov 2026","Purpose":"Interim Dividend - Rs. - 2.0000","long_name":"ITC Ltd"}]}).
 * Pure Java.
 */
public final class DividendEvent {
    /** The exchange code ("ITC"), upper case. */
    public final String code;
    public final String company;
    public final LocalDate exDate;
    /** Rupees per share; 0 when the notice doesn't say. */
    public final double amount;
    /** "interim", "final", "special" or "". */
    public final String kind;

    public DividendEvent(String code, String company, LocalDate exDate, double amount, String kind) {
        this.code = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        this.company = company == null ? "" : company.trim();
        this.exDate = exDate;
        this.amount = amount;
        this.kind = kind == null ? "" : kind;
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final Pattern AMOUNT = Pattern.compile("(?i)rs\\.?\\s*-?\\s*([0-9]+(?:\\.[0-9]+)?)");

    /** The dividend rows of the list, soonest first; empty for an error page or anything else. */
    public static List<DividendEvent> parse(String json) {
        List<DividendEvent> out = new ArrayList<>();
        Object root = MiniJson.parse(json);
        if (!(root instanceof List)) return out;
        for (Object row : (List<?>) root) {
            String purpose = MiniJson.str(row, "Purpose");
            if (!purpose.toLowerCase(Locale.ROOT).contains("dividend")) continue;
            LocalDate ex;
            try {
                ex = LocalDate.parse(MiniJson.str(row, "Ex_date").trim().replaceAll("\\s+", " "), DAY);
            } catch (DateTimeParseException e) {
                continue;
            }
            Matcher m = AMOUNT.matcher(purpose);
            double amount = m.find() ? Double.parseDouble(m.group(1)) : 0;
            String p = purpose.toLowerCase(Locale.ROOT);
            String kind = p.contains("interim") ? "interim" : p.contains("final") ? "final" : p.contains("special") ? "special" : "";
            out.add(new DividendEvent(MiniJson.str(row, "short_name"), MiniJson.str(row, "long_name"), ex, amount, kind));
        }
        out.sort((a, b) -> a.exDate.compareTo(b.exDate));
        return out;
    }

    /** Whether this notice is about {@code stock}: same exchange code, or the same company name. */
    public boolean isFor(Stock stock) {
        if (stock == null || stock.isIndex()) return false;
        if (!code.isEmpty() && code.equals(stock.base())) return true;
        String a = Stock.plainName(company);
        String b = Stock.plainName(stock.name);
        return !a.isEmpty() && a.equals(b);
    }

    /** Stable id for "told the user already": "ITC|2026-11-13". */
    public String key() {
        return code + "|" + exDate;
    }

    /** The events for any of {@code stocks}, soonest first, on {@code from}..{@code to}. */
    public static List<DividendEvent> forStocks(List<DividendEvent> events, List<Stock> stocks, LocalDate from, LocalDate to) {
        List<DividendEvent> out = new ArrayList<>();
        for (DividendEvent e : events) {
            if (e.exDate.isBefore(from) || e.exDate.isAfter(to)) continue;
            for (Stock s : stocks) {
                if (e.isFor(s)) {
                    out.add(e);
                    break;
                }
            }
        }
        return out;
    }

    @Override
    public String toString() {
        return key() + " " + kind + " " + amount;
    }
}
