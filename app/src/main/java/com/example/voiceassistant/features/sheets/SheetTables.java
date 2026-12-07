package com.example.voiceassistant.features.sheets;

import com.example.voiceassistant.features.money.Rupees;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The on-screen tables of SheetsActivity: money for a period and app usage for a period. Pure Java. */
public final class SheetTables {
    private SheetTables() {}

    static final int MAX_ROWS = 400;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_Y = DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH);

    static String rupees(double v) {
        return "₹" + Rupees.format(v);
    }

    /** Date, What, Category, Income, Spend; newest first; totals row. */
    public static SheetTable money(List<MoneyRows.Tx> all, SheetPeriod period, long now, ZoneId zone) {
        long[] r = period.range(now, zone);
        List<MoneyRows.Tx> rows = MoneyRows.within(all, r[0], r[1]);
        SheetTable t = new SheetTable();
        t.headers = new String[]{"Date", "What", "Category", "Income", "Spend"};
        t.right = new boolean[]{false, false, false, true, true};
        if (rows.isEmpty()) {
            t.empty = "No money entries for " + period.spoken() + " yet.";
            return t;
        }
        MoneyRows.Totals tot = MoneyRows.totals(rows);
        boolean sameYear = period != SheetPeriod.ALL;
        List<MoneyRows.Tx> newestFirst = new ArrayList<>(rows);
        java.util.Collections.reverse(newestFirst);
        int shown = 0;
        for (MoneyRows.Tx x : newestFirst) {
            if (shown++ >= MAX_ROWS) break;
            LocalDate d = java.time.Instant.ofEpochMilli(x.at).atZone(zone).toLocalDate();
            String what = x.description + (x.counted ? "" : " *");
            t.rows.add(new String[]{d.format(sameYear ? DAY : DAY_Y), what, x.category,
                    x.income == null ? "" : rupees(x.income), x.spend == null ? "" : rupees(x.spend)});
        }
        t.totals = new String[]{"Total", tot.count + " entries", "", rupees(tot.income), rupees(tot.spend)};
        t.summary = "Income " + rupees(tot.income) + "  ·  Spend " + rupees(tot.spend) + "  ·  "
                + (tot.net() >= 0 ? "Left " : "Over by ") + rupees(Math.abs(tot.net()))
                + (rows.size() > MAX_ROWS ? "  (showing the latest " + MAX_ROWS + "; the Excel file has all)" : "")
                + (hasUncounted(rows) ? "  (* card bill payments are not counted)" : "");
        return t;
    }

    private static boolean hasUncounted(List<MoneyRows.Tx> rows) {
        for (MoneyRows.Tx x : rows) if (!x.counted) return true;
        return false;
    }

    static String hrs(long ms) {
        double h = UsageMath.hours(ms);
        if (h > 0 && h < 0.1) return Math.max(1, Math.round(h * 60)) + " min";
        return String.format(Locale.ENGLISH, "%.1f h", h);
    }

    /** Date, Hours, Most used; newest first; totals row. */
    public static SheetTable usage(UsageData data, SheetPeriod period, long now, ZoneId zone) {
        LocalDate[] d = period.days(now, zone);
        SheetTable t = new SheetTable();
        t.headers = new String[]{"Date", "Hours", "Most used"};
        t.right = new boolean[]{false, true, false};
        UsageMath.Rollup r = UsageMath.rollup(data.days, d[0], d[1]);
        if (r.days == 0) {
            t.empty = "No app usage recorded for " + period.spoken() + " yet.";
            return t;
        }
        List<LocalDate> list = new ArrayList<>();
        for (LocalDate day : data.days.keySet()) if (!day.isBefore(d[0]) && day.isBefore(d[1])) list.add(day);
        java.util.Collections.reverse(list);
        int shown = 0;
        for (LocalDate day : list) {
            if (shown++ >= MAX_ROWS) break;
            Map<String, Long> m = data.days.get(day);
            List<String> top = UsageMath.topApps(m, 1);
            String most = top.isEmpty() ? "" : data.label(top.get(0)) + " " + hrs(m.get(top.get(0)));
            t.rows.add(new String[]{day.format(period == SheetPeriod.ALL ? DAY_Y : DAY), hrs(UsageMath.total(m)), most});
        }
        double avg = UsageMath.hours(r.total) / r.days;
        t.totals = new String[]{"Total", hrs(r.total), String.format(Locale.ENGLISH, "%.1f h a day", avg)};
        StringBuilder sb = new StringBuilder("Top apps: ");
        List<String> apps = UsageMath.topApps(r.perApp, 3);
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(data.label(apps.get(i))).append(' ').append(hrs(r.perApp.get(apps.get(i))));
        }
        t.summary = sb.toString();
        return t;
    }
}
