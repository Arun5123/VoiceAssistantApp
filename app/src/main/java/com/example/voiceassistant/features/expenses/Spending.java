package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.ledger.Account;
import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.ledger.SameTxn;
import com.example.voiceassistant.features.ledger.SmsClassifier;
import com.example.voiceassistant.features.money.Categories;
import com.example.voiceassistant.features.money.Entry;
import com.example.voiceassistant.features.sms.SmsInsights;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Totals of bank spending: per period, per category, the biggest payments. Refunds count as
 * negative spending. Pure Java.
 */
public final class Spending {
    private Spending() {}

    /** What a question narrows the spending to: a category ("food") or words of the payee ("swiggy"). */
    public static final class Filter {
        public final String category;
        public final String term;

        public Filter(String category, String term) {
            this.category = category;
            this.term = term == null || term.trim().isEmpty() ? null : term.trim().toLowerCase(Locale.ROOT);
        }

        public static final Filter NONE = new Filter(null, null);

        public boolean isNone() {
            return category == null && term == null;
        }

        boolean accepts(Txn t) {
            if (category != null && !category.equals(t.category)) return false;
            if (term == null) return true;
            String m = t.merchant.toLowerCase(Locale.ROOT);
            return !m.isEmpty() && (m.contains(term) || term.contains(m)
                    || Pattern.compile("\\b" + Pattern.quote(term) + "(s|es)?\\b").matcher(m).find());
        }
    }

    /** The answer to "how much did I spend": net total, refunds, count and the category split. */
    public static final class Summary {
        /** Debits minus refunds. */
        public final double total;
        public final double refunds;
        public final int payments;
        /** Net spending per category, biggest first; categories that come to 0 or less are left out. */
        public final Map<String, Double> byCategory;
        /** The biggest debits, biggest first. */
        public final List<Txn> biggest;

        Summary(double total, double refunds, int payments, Map<String, Double> byCategory, List<Txn> biggest) {
            this.total = total;
            this.refunds = refunds;
            this.payments = payments;
            this.byCategory = byCategory;
            this.biggest = biggest;
        }
    }

    /** Spending in the SMS (any order), each transaction once (deduped via SameTxn, own transfers excluded), newest first. */
    public static List<Txn> fromMessages(Collection<SmsInsights.Message> messages) {
        List<Parsed> keptParsed = new ArrayList<>();
        List<Txn> keptTxns = new ArrayList<>();
        List<String> seenIds = new ArrayList<>();
        List<Parsed> allClassified = new ArrayList<>();
        for (SmsInsights.Message m : messages) {
            if (m == null || m.body == null) continue;
            Parsed p = SmsClassifier.classify(m.sender, m.body, m.at);
            if (!p.id.isEmpty() && seenIds.contains(p.id)) continue;
            seenIds.add(p.id);
            allClassified.add(p);
            Txn t = BankSms.parse(m.sender, m.body, m.at);
            if (t == null) continue;
            if (t.kind == Txn.Kind.DEBIT && p.sub == Parsed.Sub.EMI && p.emiInterest > 0) {
                t = new Txn(Txn.Kind.DEBIT, p.emiInterest, t.merchant, t.category, t.bank, t.at);
            }
            Parsed.Dir dir = t.kind == Txn.Kind.REFUND ? Parsed.Dir.CREDIT : Parsed.Dir.DEBIT;
            boolean dup = false;
            for (int i = 0; i < keptTxns.size(); i++) {
                Parsed kp = keptParsed.get(i);
                Txn kt = keptTxns.get(i);
                Parsed.Dir kDir = kt.kind == Txn.Kind.REFUND ? Parsed.Dir.CREDIT : Parsed.Dir.DEBIT;
                if (dir == kDir && SameTxn.sameAlert(m.sender, p.account, t.amount, false, t.merchant, p.refHash, m.at,
                        kp.sender, kp.account, kt.amount, false, kt.merchant, kp.refHash, kt.at)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                keptParsed.add(p);
                keptTxns.add(t);
            }
        }
        Set<Parsed> transfers = SameTxn.ownTransfers(allClassified);
        List<Txn> out = new ArrayList<>();
        for (int i = 0; i < keptTxns.size(); i++) {
            if (!transfers.contains(keptParsed.get(i))) out.add(keptTxns.get(i));
        }
        out.sort(Comparator.comparingLong((Txn t) -> t.at).reversed());
        return out;
    }

    /**
     * Expenses the user told Jarvis themselves ("I spent 200 on tea"): cash spending the bank
     * never sees. Entries the SMS import already added (note ends "(from SMS)") are left out, as
     * the bank messages are read directly.
     */
    public static List<Txn> fromTracker(Collection<Entry> entries) {
        return fromTracker(entries, null);
    }

    /** Overload that also drops voice tracker entries matching a bank SMS of the same day & amount (unless marked "cash"). */
    public static List<Txn> fromTracker(Collection<Entry> entries, Collection<Txn> bankTxns) {
        List<Txn> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.income || e.note.endsWith("(from SMS)") || e.amount <= 0
                    || Categories.TRANSFER.equalsIgnoreCase(e.category)) continue;
            String cat = SpendCategories.ofMerchant(e.note);
            if (cat.isEmpty()) cat = e.category;
            if (bankTxns != null && matchesBank(e, cat, bankTxns)) continue;
            out.add(new Txn(Txn.Kind.DEBIT, e.amount, e.note, cat, "", e.at));
        }
        return out;
    }

    private static boolean matchesBank(Entry e, String resolvedCat, Collection<Txn> bankTxns) {
        for (Txn t : bankTxns) {
            if (t == null || t.kind != Txn.Kind.DEBIT) continue;
            if (SameTxn.isDuplicateVoiceEntry(e, resolvedCat, t.amount, t.merchant, t.category, t.at)) return true;
        }
        return false;
    }

    /** Payments made in [from, to). */
    public static List<Txn> between(List<Txn> txns, long from, long to) {
        List<Txn> out = new ArrayList<>();
        for (Txn t : txns) if (t.at >= from && t.at < to) out.add(t);
        return out;
    }

    public static Summary summarise(List<Txn> txns, long from, long to, Filter filter) {
        double total = 0, refunds = 0;
        int payments = 0;
        Map<String, Double> cats = new LinkedHashMap<>();
        List<Txn> debits = new ArrayList<>();
        for (Txn t : between(txns, from, to)) {
            if (!filter.accepts(t)) continue;
            total += t.signed();
            if (t.isDebit()) {
                payments++;
                debits.add(t);
            } else {
                refunds += t.amount;
            }
            cats.merge(t.category, t.signed(), Double::sum);
        }
        List<Map.Entry<String, Double>> sorted = new ArrayList<>(cats.entrySet());
        sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        Map<String, Double> byCategory = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : sorted) if (e.getValue() > 0.5) byCategory.put(e.getKey(), e.getValue());
        debits.sort((a, b) -> Double.compare(b.amount, a.amount));
        return new Summary(Math.max(0, total), refunds, payments, byCategory, debits.subList(0, Math.min(5, debits.size())));
    }

    /** The payee the user spent most with in the period ("Swiggy"), or "" when none stands out. */
    public static String topMerchant(List<Txn> txns, long from, long to) {
        Map<String, Double> sums = new LinkedHashMap<>();
        for (Txn t : between(txns, from, to)) {
            if (t.merchant.isEmpty() || t.category.equals(SpendCategories.CASH)) continue;
            sums.merge(t.merchant, t.signed(), Double::sum);
        }
        String best = "";
        double max = 0;
        for (Map.Entry<String, Double> e : sums.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }
}
