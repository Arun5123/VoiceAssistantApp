package com.example.voiceassistant.features.sheets;

import com.example.voiceassistant.features.expenses.SpendCategories;
import com.example.voiceassistant.features.ledger.Account;
import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.ledger.SameTxn;
import com.example.voiceassistant.features.money.Categories;
import com.example.voiceassistant.features.money.Entry;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The rows of the money sheet, made from what the app already knows: the ledger's classified SMS ({@link Parsed}, whose category
 * already comes from the expenses package) and the hand-entered {@link Entry} records. No SMS is parsed here. Pure Java.
 */
public final class MoneyRows {
    private MoneyRows() {}

    /** One line of the Transactions sheet. */
    public static final class Tx {
        public final long at;
        public final String account, description, category, source, note;
        /** Money in / money out (a refund on a card is a negative spend); null when the other column is the one used. */
        public final Double income, spend;
        /** Balance the bank stated after this message; NaN when none. */
        public final double balanceAfter;
        /** False for a card bill payment: the card's own spends are already counted, so paying it is not spending again. */
        public final boolean counted;

        public Tx(long at, String account, String description, String category, Double income, Double spend,
                  double balanceAfter, String source, String note, boolean counted) {
            this.at = at;
            this.account = account == null ? "" : account;
            this.description = description == null ? "" : description;
            this.category = category == null ? "" : category;
            this.income = income;
            this.spend = spend;
            this.balanceAfter = balanceAfter;
            this.source = source == null ? "" : source;
            this.note = note == null ? "" : note;
            this.counted = counted;
        }
    }

    public static final class Totals {
        public double income, spend;
        public int count;

        public double net() {
            return income - spend;
        }
    }

    static String cap(String s) {
        if (s == null || s.isEmpty()) return "Other";
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String subWords(Parsed.Sub s) {
        switch (s) {
            case UPI: return "UPI payment";
            case ATM: return "ATM withdrawal";
            case CARD_SPEND: return "Card spend";
            case REFUND: return "Refund";
            case EMI: return "EMI";
            case SALARY: return "Salary";
            case INTEREST: return "Interest";
            case TRANSFER: return "Transfer";
            case CARD_PAYMENT: return "Card bill payment";
            case DEPOSIT: return "Deposit";
            case FEE: return "Fee";
            case BILL_PAY: return "Bill payment";
            case WALLET: return "Wallet";
            default: return "";
        }
    }

    /** Rows from the ledger's money messages. {@code names} gives the owner's name for an account ("salary account") or "". */
    /** A bank/UPI debit message within this window of a card spend of the same amount is the same purchase told twice. */
    static final long SAME_PURCHASE_MS = 15 * 60 * 1000L;

    /** True for a card spend: the card's own message ("spent on your card") or any debit on a card account. */
    static boolean isCardSpend(Parsed p) {
        return p != null && !p.isCredit() && (p.sub == Parsed.Sub.CARD_SPEND || (p.account != null && !p.account.holdsMoney()))
                && p.sub != Parsed.Sub.CARD_PAYMENT;
    }

    /**
     * The debits to leave out because a card spend of the same amount came within {@link #SAME_PURCHASE_MS}: the card spend is the
     * record that counts, the bank/UPI payment message for the same purchase is a duplicate (owner's sheet, 2026-12-01).
     * Each card spend cancels at most one other message, so two real purchases of the same amount stay.
     */
    static java.util.Set<Parsed> duplicatesOfCardSpends(List<Parsed> money) {
        java.util.Set<Parsed> drop = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (money == null) return drop;
        for (Parsed card : money) {
            if (card == null || card.unknownAmount || !card.isMoney() || !isCardSpend(card)) continue;
            Parsed best = null;
            for (Parsed o : money) {
                if (o == null || o == card || drop.contains(o) || o.unknownAmount || !o.isMoney() || o.isCredit() || isCardSpend(o)) continue;
                if (o.sub == Parsed.Sub.CARD_PAYMENT) continue; // paying the card bill is its own (uncounted) row
                if (Math.abs(o.amount - card.amount) > 0.005 || Math.abs(o.at - card.at) > SAME_PURCHASE_MS) continue;
                if (best == null || Math.abs(o.at - card.at) < Math.abs(best.at - card.at)) best = o;
            }
            if (best != null) drop.add(best);
        }
        return drop;
    }

    public static List<Tx> fromLedger(List<Parsed> money, Function<Account, String> names) {
        List<Tx> out = new ArrayList<>();
        if (money == null) return out;
        java.util.Set<Parsed> duplicates = duplicatesOfCardSpends(money);
        java.util.Set<Parsed> transfers = SameTxn.ownTransfers(money);
        for (Parsed p : money) {
            if (p == null || !p.isMoney() || p.unknownAmount || duplicates.contains(p)) continue;
            boolean holds = p.account == null || p.account.holdsMoney();
            String acct = "Unknown account";
            if (p.account != null) {
                String name = names == null ? "" : names.apply(p.account);
                acct = name == null || name.isEmpty() ? p.account.label() : name + " (" + p.account.label() + ")";
            }
            String desc = !p.party.isEmpty() ? p.party : subWords(p.sub);
            if (desc.isEmpty()) desc = p.isCredit() ? "Credit" : "Debit";
            double bal = holds && p.hasBalance() ? p.balance : Double.NaN;
            if (p.sub == Parsed.Sub.CARD_PAYMENT) {
                String note = p.isCredit()
                        ? "Payment received on the card, not income"
                        : "Paid " + com.example.voiceassistant.features.money.Rupees.format(p.amount)
                                + " to a card; not counted, the card's spends are already in";
                out.add(new Tx(p.at, acct, desc, "Card bill payment", null, null, p.isCredit() ? Double.NaN : bal, "SMS", note, false));
                continue;
            }
            if (transfers.contains(p)) {
                out.add(new Tx(p.at, acct, desc, "Transfer", null, null, bal, "SMS",
                        "Transfer between your accounts; not counted in income or spending", false));
                continue;
            }
            if (p.isCredit()) {
                if (p.sub == Parsed.Sub.REFUND) {
                    String mCat = SpendCategories.ofMerchant(p.party);
                    String cat = mCat.isEmpty() ? "Refund" : cap(mCat);
                    out.add(new Tx(p.at, acct, desc, cat, null, -p.amount, bal, "SMS",
                            holds ? "Refund, takes spending down" : "Refund on a card, takes spending down", true));
                } else {
                    String cat = p.sub == Parsed.Sub.SALARY ? "Salary"
                            : p.sub == Parsed.Sub.INTEREST ? "Interest" : "Income";
                    out.add(new Tx(p.at, acct, desc, cat, p.amount, null, bal, "SMS", "", true));
                }
            } else {
                if (p.sub == Parsed.Sub.EMI && (p.emiPrincipal > 0 || p.emiInterest > 0)) {
                    if (p.emiPrincipal > 0) {
                        out.add(new Tx(p.at, acct, desc + " (principal)", "Loan principal", null, null, bal, "SMS",
                                "Loan principal repayment; not counted as spending", false));
                    }
                    if (p.emiInterest > 0) {
                        out.add(new Tx(p.at, acct, desc + " (interest)", "Interest", null, p.emiInterest, Double.NaN, "SMS",
                                "Loan interest", true));
                    }
                } else {
                    out.add(new Tx(p.at, acct, desc, cap(p.category), null, p.amount, bal, "SMS", "", true));
                }
            }
        }
        sort(out);
        return out;
    }

    /** Rows from the hand-entered expenses and income. */
    public static List<Tx> fromManual(List<Entry> entries) {
        List<Tx> out = new ArrayList<>();
        if (entries == null) return out;
        for (Entry e : entries) {
            if (e == null) continue;
            if (e.note != null && e.note.trim().endsWith("(from SMS)")) continue;
            String desc = e.note.isEmpty() ? cap(e.category) : e.note;
            if (Categories.TRANSFER.equalsIgnoreCase(e.category)) {
                out.add(new Tx(e.at, "Cash / manual", desc, "Transfer", null, null, Double.NaN, "Manual",
                        "Own-account transfer; not counted as spending", false));
            } else if (e.income) {
                out.add(new Tx(e.at, "Cash / manual", desc, "Income", e.amount, null, Double.NaN, "Manual", "", true));
            } else {
                out.add(new Tx(e.at, "Cash / manual", desc, cap(e.category), null, e.amount, Double.NaN, "Manual", "", true));
            }
        }
        sort(out);
        return out;
    }

    public static List<Tx> merge(List<Tx> a, List<Tx> b) {
        List<Tx> all = new ArrayList<>();
        if (a != null) all.addAll(a);
        if (b != null) all.addAll(b);
        sort(all);
        return all;
    }

    /** Oldest first, the order Excel wants. */
    static void sort(List<Tx> list) {
        list.sort(Comparator.comparingLong((Tx t) -> t.at));
    }

    /** The rows inside [from, to). */
    public static List<Tx> within(List<Tx> all, long from, long to) {
        List<Tx> out = new ArrayList<>();
        for (Tx t : all) if (t.at >= from && t.at < to) out.add(t);
        return out;
    }

    public static Totals totals(List<Tx> rows) {
        Totals t = new Totals();
        for (Tx x : rows) {
            if (!x.counted) continue;
            if (x.income != null) t.income += x.income;
            if (x.spend != null) t.spend += x.spend;
            t.count++;
        }
        return t;
    }

    /** One month of the Monthly sheet. */
    public static final class Month {
        public final YearMonth month;
        public double income, spend;

        Month(YearMonth m) {
            this.month = m;
        }

        public double net() {
            return income - spend;
        }
    }

    /** Income, spend, net per month, oldest first. */
    public static List<Month> monthly(List<Tx> rows, ZoneId zone) {
        TreeMap<YearMonth, Month> by = new TreeMap<>();
        for (Tx x : rows) {
            if (!x.counted) continue;
            YearMonth ym = YearMonth.from(java.time.Instant.ofEpochMilli(x.at).atZone(zone));
            Month m = by.computeIfAbsent(ym, Month::new);
            if (x.income != null) m.income += x.income;
            if (x.spend != null) m.spend += x.spend;
        }
        return new ArrayList<>(by.values());
    }

    /** Spend per category per month: category -> (month -> spend), categories biggest total first. */
    public static Map<String, Map<YearMonth, Double>> byCategory(List<Tx> rows, ZoneId zone) {
        Map<String, Map<YearMonth, Double>> raw = new LinkedHashMap<>();
        for (Tx x : rows) {
            if (!x.counted || x.spend == null) continue;
            YearMonth ym = YearMonth.from(java.time.Instant.ofEpochMilli(x.at).atZone(zone));
            raw.computeIfAbsent(x.category.isEmpty() ? "Other" : x.category, k -> new TreeMap<>()).merge(ym, x.spend, Double::sum);
        }
        List<Map.Entry<String, Map<YearMonth, Double>>> es = new ArrayList<>(raw.entrySet());
        es.sort((p, q) -> Double.compare(sum(q.getValue()), sum(p.getValue())));
        Map<String, Map<YearMonth, Double>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Map<YearMonth, Double>> e : es) out.put(e.getKey(), e.getValue());
        return out;
    }

    static double sum(Map<YearMonth, Double> m) {
        double s = 0;
        for (double v : m.values()) s += v;
        return s;
    }
}
