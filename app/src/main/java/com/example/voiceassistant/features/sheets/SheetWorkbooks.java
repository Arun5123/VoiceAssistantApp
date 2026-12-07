package com.example.voiceassistant.features.sheets;

import com.example.voiceassistant.features.companion.dues.DuesReport;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Builds the two workbooks: Money (Transactions, Monthly, Dues) and App usage (Per day, Per app, Weekly). Pure Java. */
public final class SheetWorkbooks {
    private SheetWorkbooks() {}

    public static final String MONEY_FILE = "Jarvis-Money.xlsx";
    public static final String USAGE_FILE = "Jarvis-App-Usage.xlsx";
    private static final int USAGE_COLUMNS = 12;

    public static Xlsx.Workbook money(List<MoneyRows.Tx> rows, List<DuesReport.Line> dues, ZoneId zone) {
        Xlsx.Workbook wb = new Xlsx.Workbook();
        wb.add(transactions(rows, zone));
        wb.add(monthly(rows, zone));
        wb.add(dues(dues, zone));
        return wb;
    }

    static Xlsx.Sheet transactions(List<MoneyRows.Tx> rows, ZoneId zone) {
        Xlsx.Sheet s = new Xlsx.Sheet("Transactions").widths(17, 24, 30, 18, 13, 13, 15, 9, 44);
        s.headerRow("Date", "Account", "Description", "Category", "Income", "Spend", "Balance after", "Source", "Note");
        MoneyRows.Totals tot = MoneyRows.totals(rows);
        for (MoneyRows.Tx x : rows) {
            s.row(Xlsx.Cell.dateTime(x.at, zone), Xlsx.Cell.text(x.account), Xlsx.Cell.text(x.description), Xlsx.Cell.text(x.category),
                    x.income == null ? Xlsx.Cell.blank() : Xlsx.Cell.money(x.income),
                    x.spend == null ? Xlsx.Cell.blank() : Xlsx.Cell.money(x.spend),
                    Double.isNaN(x.balanceAfter) ? Xlsx.Cell.blank() : Xlsx.Cell.money(x.balanceAfter),
                    Xlsx.Cell.text(x.source), Xlsx.Cell.text(x.note));
        }
        s.row(Xlsx.Cell.bold("Total"), Xlsx.Cell.blank(), Xlsx.Cell.blank(), Xlsx.Cell.blank(),
                Xlsx.Cell.num(tot.income, Xlsx.S_BOLD_MONEY), Xlsx.Cell.num(tot.spend, Xlsx.S_BOLD_MONEY));
        return s;
    }

    static Xlsx.Sheet monthly(List<MoneyRows.Tx> rows, ZoneId zone) {
        Xlsx.Sheet s = new Xlsx.Sheet("Monthly").widths(22, 14, 14, 14, 14, 14, 14, 14, 14, 14, 14, 14, 14, 14).noFreeze();
        s.headerRow("Month", "Income", "Spend", "Net");
        List<MoneyRows.Month> months = MoneyRows.monthly(rows, zone);
        MoneyRows.Totals tot = MoneyRows.totals(rows);
        for (MoneyRows.Month m : months) {
            s.row(Xlsx.Cell.text(m.month.toString()), Xlsx.Cell.money(m.income), Xlsx.Cell.money(m.spend), Xlsx.Cell.money(m.net()));
        }
        s.row(Xlsx.Cell.bold("Total"), Xlsx.Cell.num(tot.income, Xlsx.S_BOLD_MONEY), Xlsx.Cell.num(tot.spend, Xlsx.S_BOLD_MONEY),
                Xlsx.Cell.num(tot.net(), Xlsx.S_BOLD_MONEY));
        s.row();
        List<Xlsx.Cell> head = new ArrayList<>();
        head.add(Xlsx.Cell.header("Spend by category"));
        for (MoneyRows.Month m : months) head.add(Xlsx.Cell.header(m.month.toString()));
        head.add(Xlsx.Cell.header("Total"));
        s.row(head);
        for (Map.Entry<String, Map<YearMonth, Double>> c : MoneyRows.byCategory(rows, zone).entrySet()) {
            List<Xlsx.Cell> r = new ArrayList<>();
            r.add(Xlsx.Cell.text(c.getKey()));
            for (MoneyRows.Month m : months) {
                Double v = c.getValue().get(m.month);
                r.add(v == null ? Xlsx.Cell.blank() : Xlsx.Cell.money(v));
            }
            r.add(Xlsx.Cell.num(MoneyRows.sum(c.getValue()), Xlsx.S_BOLD_MONEY));
            s.row(r);
        }
        return s;
    }

    static Xlsx.Sheet dues(List<DuesReport.Line> lines, ZoneId zone) {
        Xlsx.Sheet s = new Xlsx.Sheet("Dues").widths(34, 14, 13, 12, 22);
        s.headerRow("What", "Amount", "Due date", "When", "Source");
        double total = 0;
        if (lines != null) {
            for (DuesReport.Line l : lines) {
                double amt = l.amountPaise / 100.0;
                total += amt;
                LocalDate d = l.dueMillis > 0 ? java.time.Instant.ofEpochMilli(l.dueMillis).atZone(zone).toLocalDate() : null;
                s.row(Xlsx.Cell.text(l.what), l.amountPaise > 0 ? Xlsx.Cell.money(amt) : Xlsx.Cell.blank(), Xlsx.Cell.date(d),
                        Xlsx.Cell.text(l.bucket), Xlsx.Cell.text(l.source));
            }
        }
        s.row(Xlsx.Cell.bold("Total"), Xlsx.Cell.num(total, Xlsx.S_BOLD_MONEY));
        return s;
    }

    public static Xlsx.Workbook usage(UsageData data) {
        Xlsx.Workbook wb = new Xlsx.Workbook();
        wb.add(perDay(data));
        wb.add(perApp(data));
        wb.add(weekly(data));
        return wb;
    }

    static Xlsx.Sheet perDay(UsageData data) {
        UsageMath.Rollup all = UsageMath.rollup(data.days, LocalDate.of(2000, 1, 1), LocalDate.of(3000, 1, 1));
        List<String> top = UsageMath.topApps(all.perApp, USAGE_COLUMNS);
        Xlsx.Sheet s = new Xlsx.Sheet("Per day");
        List<Xlsx.Cell> head = new ArrayList<>();
        head.add(Xlsx.Cell.header("Date"));
        head.add(Xlsx.Cell.header("Total hours"));
        for (String p : top) head.add(Xlsx.Cell.header(data.label(p)));
        head.add(Xlsx.Cell.header("Other apps"));
        s.row(head);
        double[] w = new double[head.size()];
        java.util.Arrays.fill(w, 14);
        w[0] = 12;
        s.widths(w);
        for (Map.Entry<LocalDate, Map<String, Long>> d : data.days.entrySet()) {
            List<Xlsx.Cell> r = new ArrayList<>();
            r.add(Xlsx.Cell.date(d.getKey()));
            long total = UsageMath.total(d.getValue()), shown = 0;
            r.add(Xlsx.Cell.hours(UsageMath.hours(total)));
            for (String p : top) {
                Long v = d.getValue().get(p);
                if (v == null) {
                    r.add(Xlsx.Cell.blank());
                } else {
                    shown += v;
                    r.add(Xlsx.Cell.hours(UsageMath.hours(v)));
                }
            }
            r.add(total - shown > 0 ? Xlsx.Cell.hours(UsageMath.hours(total - shown)) : Xlsx.Cell.blank());
            s.row(r);
        }
        List<Xlsx.Cell> tot = new ArrayList<>();
        tot.add(Xlsx.Cell.bold("Total"));
        tot.add(Xlsx.Cell.num(UsageMath.hours(all.total), Xlsx.S_BOLD_HOURS));
        long shown = 0;
        for (String p : top) {
            long v = all.perApp.get(p);
            shown += v;
            tot.add(Xlsx.Cell.num(UsageMath.hours(v), Xlsx.S_BOLD_HOURS));
        }
        tot.add(Xlsx.Cell.num(UsageMath.hours(all.total - shown), Xlsx.S_BOLD_HOURS));
        s.row(tot);
        return s;
    }

    static Xlsx.Sheet perApp(UsageData data) {
        UsageMath.Rollup all = UsageMath.rollup(data.days, LocalDate.of(2000, 1, 1), LocalDate.of(3000, 1, 1));
        Xlsx.Sheet s = new Xlsx.Sheet("Per app").widths(28, 38, 13, 15, 11);
        s.headerRow("App", "Package", "Total hours", "Hours per day", "Days used");
        for (String p : UsageMath.topApps(all.perApp, Integer.MAX_VALUE)) {
            int used = 0;
            for (Map<String, Long> d : data.days.values()) if (d.containsKey(p)) used++;
            double h = UsageMath.hours(all.perApp.get(p));
            s.row(Xlsx.Cell.text(data.label(p)), Xlsx.Cell.text(p), Xlsx.Cell.hours(h),
                    Xlsx.Cell.hours(all.days == 0 ? 0 : h / all.days), Xlsx.Cell.integer(used));
        }
        s.row(Xlsx.Cell.bold("Total"), Xlsx.Cell.blank(), Xlsx.Cell.num(UsageMath.hours(all.total), Xlsx.S_BOLD_HOURS));
        return s;
    }

    static Xlsx.Sheet weekly(UsageData data) {
        Xlsx.Sheet s = new Xlsx.Sheet("Weekly").widths(16, 14, 13, 17, 26, 14);
        s.headerRow("Week starting", "Days with data", "Total hours", "Hours per day", "Most used app", "Its hours");
        for (UsageMath.Week w : UsageMath.weekly(data.days)) {
            List<String> top = UsageMath.topApps(w.perApp, 1);
            String p = top.isEmpty() ? "" : top.get(0);
            s.row(Xlsx.Cell.date(w.monday), Xlsx.Cell.integer(w.days), Xlsx.Cell.hours(UsageMath.hours(w.total)),
                    Xlsx.Cell.hours(w.perDay()), Xlsx.Cell.text(p.isEmpty() ? "" : data.label(p)),
                    p.isEmpty() ? Xlsx.Cell.blank() : Xlsx.Cell.hours(UsageMath.hours(w.perApp.get(p))));
        }
        return s;
    }
}
