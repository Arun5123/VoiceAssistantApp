package com.example.voiceassistant.features.ledger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The money book: every classified message, without duplicates, and what it adds up to per account.
 *
 * <p>Rules that keep the figures honest:
 * <ul>
 *   <li>The same SMS twice, or the same payment reported by two messages (same bank reference, or the same
 *       amount from two senders within minutes), is counted once.</li>
 *   <li>A STATED balance is only what a message said, with its date. The ESTIMATE is the stated balance plus the
 *       credits minus the debits that arrived after it, and is always called an estimate.</li>
 *   <li>An account whose messages never stated a balance has NO balance: only its movement is reported.</li>
 *   <li>Credit cards have no balance: a card's spends are not debits from a bank account, a card limit is not money.</li>
 * </ul>
 * Pure Java.
 */
public final class LedgerBook {
    public static final long DUP_WINDOW_MS = SameTxn.WINDOW_MS;
    public static final long SAME_SMS_WINDOW_MS = 10 * 60_000L;

    private final List<Parsed> entries = new ArrayList<>();
    private final Map<String, String> names;
    /** Messages this says "yes" to are kept in the book but never counted: unverified senders (batch 12, decision 15). */
    private java.util.function.Predicate<Parsed> excluded = p -> false;

    public LedgerBook() {
        this(new ArrayList<>(), new HashMap<>());
    }

    public LedgerBook(Collection<Parsed> existing, Map<String, String> names) {
        this.names = names == null ? new HashMap<>() : names;
        for (Parsed p : existing) entries.add(p);
        entries.sort(Comparator.comparingLong((Parsed p) -> p.at));
    }

    public List<Parsed> all() {
        return entries;
    }

    /** Which messages never count towards balances and totals (an unverified sender); the default counts everything. */
    public void setExcluded(java.util.function.Predicate<Parsed> excluded) {
        this.excluded = excluded == null ? p -> false : excluded;
    }

    /** True when the message counts towards balances and totals. */
    public boolean counted(Parsed p) {
        return !excluded.test(p);
    }

    public Map<String, String> names() {
        return names;
    }

    // ------------------------------------------------------------------ intake and duplicates

    /** True when the exact same SMS (same sender and text, within a few minutes) is already in the book. */
    public boolean hasMessage(Parsed p) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Parsed e = entries.get(i);
            if (p.at - e.at > SAME_SMS_WINDOW_MS) break;
            if (e.id.equals(p.id) && Math.abs(e.at - p.at) <= SAME_SMS_WINDOW_MS) return true;
        }
        return false;
    }

    /** Result of {@link #add}. */
    public enum Added { NEW, DUPLICATE_MESSAGE, SAME_TRANSACTION }

    /** Adds one classified message unless it is a duplicate; a second report of one payment only fills in what the first lacked. */
    public Added add(Parsed p) {
        if (hasMessage(p)) return Added.DUPLICATE_MESSAGE;
        if (p.isMoney()) {
            long span = 3 * 24 * 3600_000L;
            for (int i = entries.size() - 1; i >= 0; i--) {
                Parsed e = entries.get(i);
                long d = p.at - e.at;
                if (d > span) break;
                if (d < -span) continue;
                if (e.isMoney() && sameTransaction(e, p)) {
                    merge(e, p);
                    return Added.SAME_TRANSACTION;
                }
            }
        }
        entries.add(p);
        // keep the list sorted by time (messages can arrive out of order)
        for (int i = entries.size() - 1; i > 0 && entries.get(i - 1).at > entries.get(i).at; i--) {
            Parsed t = entries.get(i);
            entries.set(i, entries.get(i - 1));
            entries.set(i - 1, t);
        }
        return Added.NEW;
    }

    /** Two money messages about one payment. */
    public static boolean sameTransaction(Parsed a, Parsed b) {
        return SameTxn.sameTransaction(a, b);
    }

    static boolean accountsCompatible(Account x, Account y) {
        if (x == null || y == null) return true;
        boolean sameKind = x.type == y.type || x.type == Account.Type.CARD && y.isCard() || y.type == Account.Type.CARD && x.isCard();
        if (!sameKind) return false;
        if (!x.bank.isEmpty() && !y.bank.isEmpty() && !x.bank.equals(y.bank)) return false;
        return x.last4.isEmpty() || y.last4.isEmpty() || x.last4.equals(y.last4);
    }

    static boolean partiesCompatible(String x, String y) {
        if (x == null || x.isEmpty() || y == null || y.isEmpty()) return true;
        String a = x.toLowerCase(Locale.ROOT), b = y.toLowerCase(Locale.ROOT);
        if (a.contains(b) || b.contains(a)) return true;
        String fa = a.split(" ")[0], fb = b.split(" ")[0];
        return fa.length() >= 3 && fa.equals(fb);
    }

    private static void merge(Parsed keep, Parsed other) {
        if (keep.account == null || keep.account.last4.isEmpty() && other.account != null && !other.account.last4.isEmpty()) {
            if (other.account != null) keep.account = other.account;
        } else if (keep.account.bank.isEmpty() && other.account != null && !other.account.bank.isEmpty()
                && (other.account.last4.isEmpty() || other.account.last4.equals(keep.account.last4))) {
            keep.account = new Account(keep.account.type, other.account.bank, keep.account.last4);
        }
        if (keep.party.isEmpty()) keep.party = other.party;
        if (keep.category.isEmpty()) keep.category = other.category;
        if (keep.refHash.isEmpty()) keep.refHash = other.refHash;
        if (!keep.hasBalance() && other.hasBalance() && other.account != null && keep.account != null && other.account.type == keep.account.type
                && keep.account.holdsMoney()) {
            keep.balance = other.balance;
        }
        if (keep.sub == Parsed.Sub.NONE) keep.sub = other.sub;
    }

    /** Drops entries the screen no longer needs: old OTPs, spam and promotions after {@code keepOtherDays} days; money after {@code keepMoneyDays}. */
    public int prune(long now, int keepMoneyDays, int keepOtherDays, int maxEntries) {
        long money = now - keepMoneyDays * 86_400_000L, other = now - keepOtherDays * 86_400_000L;
        int before = entries.size();
        entries.removeIf(p -> {
            boolean keepsMoney = p.kind == Parsed.Kind.TRANSACTION || p.kind == Parsed.Kind.BALANCE || p.kind == Parsed.Kind.BILL;
            return p.at < (keepsMoney ? money : other);
        });
        while (entries.size() > maxEntries) {
            // drop the oldest message that is not money
            int drop = -1;
            for (int i = 0; i < entries.size(); i++) {
                Parsed p = entries.get(i);
                if (p.kind != Parsed.Kind.TRANSACTION && p.kind != Parsed.Kind.BALANCE) {
                    drop = i;
                    break;
                }
            }
            entries.remove(drop >= 0 ? drop : 0);
        }
        return before - entries.size();
    }

    // ------------------------------------------------------------------ accounts

    /** What is known about one account. */
    public static final class AccountView {
        public final Account account;
        public String name = "";
        public boolean hasStatedBalance;
        public double statedBalance;
        public long statedAt;
        /** Credits and debits that arrived after the stated balance. */
        public double creditsSince, debitsSince;
        public int movesSince;
        /** The estimate is shown only when it can be worked out: false when a later message had no rupee amount. */
        public boolean estimateReliable = true;
        public double estimatedBalance = Double.NaN;
        /** Card spends of this bank, not linked to any account, after the stated balance (not in the estimate). */
        public int unlinkedCardSpends;
        public double unlinkedCardTotal;
        public double monthCredits, monthDebits;
        public int monthMoves;
        public double availableLimit = Double.NaN;
        public long limitAt;
        public long lastMessageAt;
        /** The sender header of the message the stated balance came from ("HDFCBK"), "" when unknown. */
        public String statedSender = "";
        /** The stated balance is below zero (unusual for a savings account: ask the user to check). */
        public boolean negative;
        /** The stated balance is far from what the earlier balance plus the messages in between explain (a missing or wrong message). */
        public boolean implausibleJump;
        public double jumpFrom = Double.NaN;

        AccountView(Account a) {
            this.account = a;
        }

        public boolean hasEstimate() {
            return hasStatedBalance && estimateReliable && movesSince > 0;
        }

        /** The best single figure: the estimate (equal to the stated balance when nothing moved since). NaN when there is none. */
        public double best() {
            return hasStatedBalance && estimateReliable ? estimatedBalance : Double.NaN;
        }

        public String displayName() {
            return name.isEmpty() ? account.label() : name + " (" + account.label() + ")";
        }
    }

    /** All accounts that have a message, most recent first. {@code now} sets "this month". */
    public List<AccountView> accounts(long now, TimeZone tz) {
        long monthStart = com.example.voiceassistant.features.money.Period.of(com.example.voiceassistant.features.money.Period.Kind.THIS_MONTH).range(now, tz)[0];
        Map<String, AccountView> views = new LinkedHashMap<>();
        Map<String, List<Integer>> idx = new LinkedHashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            Parsed p = entries.get(i);
            if (p.account == null || !(p.isMoney() || p.kind == Parsed.Kind.BALANCE) || !counted(p)) continue;
            String k = p.account.key();
            if (!views.containsKey(k)) {
                views.put(k, new AccountView(p.account));
                idx.put(k, new ArrayList<>());
            }
            idx.get(k).add(i);
        }
        for (Map.Entry<String, AccountView> e : views.entrySet()) {
            AccountView v = e.getValue();
            v.name = nameOf(v.account);
            List<Integer> list = idx.get(e.getKey());
            int anchor = -1, prevAnchor = -1;
            for (int i : list) {
                Parsed p = entries.get(i);
                v.lastMessageAt = Math.max(v.lastMessageAt, p.at);
                if (p.isMoney() && p.at >= monthStart && !p.unknownAmount) {
                    if (p.dir == Parsed.Dir.CREDIT) v.monthCredits += p.amount;
                    else v.monthDebits += p.amount;
                    v.monthMoves++;
                }
                if (v.account.holdsMoney() && p.hasBalance()) {
                    prevAnchor = anchor;
                    anchor = i;
                }
                if (!Double.isNaN(p.limit) && v.account.isCard() && p.at >= v.limitAt) {
                    v.availableLimit = p.limit;
                    v.limitAt = p.at;
                }
            }
            if (anchor >= 0) {
                Parsed a = entries.get(anchor);
                v.hasStatedBalance = true;
                v.statedBalance = a.balance;
                v.statedAt = a.at;
                v.statedSender = a.sender == null ? "" : a.sender;
                v.negative = a.balance < 0;
                if (prevAnchor >= 0) {
                    double unexplained = unexplained(list, prevAnchor, anchor);
                    Parsed before = entries.get(prevAnchor);
                    if (!Double.isNaN(unexplained) && a.at - before.at <= JUMP_WINDOW_MS && implausible(before.balance, a.balance, unexplained)) {
                        v.implausibleJump = true;
                        v.jumpFrom = before.balance;
                    }
                }
                double bal = a.balance;
                for (int i : list) {
                    if (i <= anchor) continue;
                    Parsed p = entries.get(i);
                    if (!p.isMoney()) continue;
                    if (p.unknownAmount) {
                        v.estimateReliable = false;
                        continue;
                    }
                    v.movesSince++;
                    if (p.dir == Parsed.Dir.CREDIT) {
                        v.creditsSince += p.amount;
                        bal += p.amount;
                    } else {
                        v.debitsSince += p.amount;
                        bal -= p.amount;
                    }
                }
                v.estimatedBalance = bal;
                if (v.account.type == Account.Type.BANK && !v.account.bank.isEmpty()) {
                    for (int i = anchor + 1; i < entries.size(); i++) {
                        Parsed p = entries.get(i);
                        if (counted(p) && p.isDebit() && !p.unknownAmount && p.account != null && p.account.isCard() && p.account.type != Account.Type.CREDIT_CARD
                                && p.account.type != Account.Type.DEBIT_CARD && p.account.bank.equals(v.account.bank) && p.at > v.statedAt) {
                            v.unlinkedCardSpends++;
                            v.unlinkedCardTotal += p.amount;
                        }
                    }
                }
            }
        }
        List<AccountView> out = new ArrayList<>(views.values());
        out.sort((x, y) -> Long.compare(y.lastMessageAt, x.lastMessageAt));
        return out;
    }

    /** A balance message this far from the one before it, with nothing in the book to explain it, is queried. */
    static final long JUMP_WINDOW_MS = 60L * 86_400_000L;
    /** Rupees a balance may differ from "earlier balance plus the messages in between" before it counts as a jump... */
    static final double JUMP_MIN = 50_000;

    /** ...and the share of the larger balance that difference must also reach. */
    static final double JUMP_SHARE = 0.5;

    /**
     * Stated balance after message {@code to} minus what the balance of message {@code from} plus every counted money message after
     * it up to and including {@code to} comes to; NaN when one of those messages has no rupee amount (nothing can be said).
     * {@code list} holds the entry indexes of one account, oldest first.
     */
    double unexplained(List<Integer> list, int from, int to) {
        double expected = entries.get(from).balance;
        for (int i : list) {
            if (i <= from || i > to) continue;
            Parsed p = entries.get(i);
            if (!p.isMoney()) continue;
            if (p.unknownAmount) return Double.NaN;
            expected += p.dir == Parsed.Dir.CREDIT ? p.amount : -p.amount;
        }
        return entries.get(to).balance - expected;
    }

    static boolean implausible(double before, double after, double unexplained) {
        double abs = Math.abs(unexplained);
        return abs >= JUMP_MIN && abs >= JUMP_SHARE * Math.max(Math.abs(before), Math.abs(after));
    }

    /** What the user called the account ("salary account"), or "". A name set for the last digits applies to every bank. */
    public String nameOf(Account a) {
        String n = names.get(a.key());
        if (n != null) return n;
        if (!a.last4.isEmpty()) {
            n = names.get("*|" + a.last4);
            if (n != null) return n;
        }
        return "";
    }

    /** Picks accounts by bank, last digits, name or type. All fields optional; none given means every account. */
    public static final class Selector {
        public String bank = "";
        public String last4 = "";
        public String name = "";
        public boolean cardsOnly, accountsOnly;

        public boolean isAny() {
            return bank.isEmpty() && last4.isEmpty() && name.isEmpty() && !cardsOnly && !accountsOnly;
        }
    }

    public List<AccountView> select(List<AccountView> views, Selector s) {
        List<AccountView> out = new ArrayList<>();
        for (AccountView v : views) {
            if (accepts(v.account, v.name, s)) out.add(v);
        }
        return out;
    }

    public boolean accepts(Account a, String name, Selector s) {
        if (s == null || s.isAny()) return true;
        if (!s.bank.isEmpty() && !a.bank.equalsIgnoreCase(s.bank)) return false;
        if (!s.last4.isEmpty() && !a.last4.equals(s.last4)) return false;
        if (!s.name.isEmpty() && !(name != null && name.toLowerCase(Locale.ROOT).contains(s.name.toLowerCase(Locale.ROOT)))) return false;
        if (s.cardsOnly && !a.isCard()) return false;
        if (s.accountsOnly && a.isCard()) return false;
        return true;
    }

    // ------------------------------------------------------------------ queries

    /** Money messages in [from, to) for the accounts picked, newest first. */
    public List<Parsed> money(long from, long to, Parsed.Dir dir, Selector s) {
        List<Parsed> out = new ArrayList<>();
        for (Parsed p : entries) {
            if (!p.isMoney() || p.at < from || p.at >= to || !counted(p)) continue;
            if (dir != Parsed.Dir.NONE && p.dir != dir) continue;
            if (p.account != null && !accepts(p.account, nameOf(p.account), s)) continue;
            if (p.account == null && s != null && !s.isAny()) continue;
            out.add(p);
        }
        out.sort((x, y) -> Long.compare(y.at, x.at));
        return out;
    }

    /** Credits and debits of the money you hold (bank accounts, debit cards, wallets), plus what the credit cards spent. */
    public static final class Totals {
        public double credited, debited;
        public int credits, debits;
        public int refundCount;
        public double refundTotal;
        public double cardSpent;
        public int cardSpends;
        public double cardPaid;
        public int unknownAmounts;
    }

    public Totals totals(long from, long to, Selector s) {
        Totals t = new Totals();
        for (Parsed p : money(from, to, Parsed.Dir.NONE, s)) {
            if (p.unknownAmount) {
                t.unknownAmounts++;
                continue;
            }
            boolean holds = p.account == null || p.account.holdsMoney();
            if (!holds) {
                if (p.dir == Parsed.Dir.DEBIT) {
                    t.cardSpent += p.amount;
                    t.cardSpends++;
                } else if (p.sub == Parsed.Sub.CARD_PAYMENT) {
                    t.cardPaid += p.amount;
                } else if (p.sub == Parsed.Sub.REFUND) {
                    t.cardSpent -= p.amount;
                }
                continue;
            }
            if (p.dir == Parsed.Dir.CREDIT) {
                t.credited += p.amount;
                t.credits++;
                if (p.sub == Parsed.Sub.REFUND) {
                    t.refundCount++;
                    t.refundTotal += p.amount;
                }
            } else {
                t.debited += p.amount;
                t.debits++;
            }
        }
        return t;
    }

    /** Who paid the user in the period: credits that are people or firms (not refunds, interest or card payments), biggest first. */
    public Map<String, Double> payers(long from, long to, Selector s) {
        Map<String, Double> sum = new LinkedHashMap<>();
        for (Parsed p : money(from, to, Parsed.Dir.CREDIT, s)) {
            if (p.unknownAmount || p.sub == Parsed.Sub.REFUND || p.sub == Parsed.Sub.INTEREST || p.sub == Parsed.Sub.CARD_PAYMENT
                    || p.account != null && !p.account.holdsMoney()) continue;
            String who = p.party.isEmpty() ? "" : p.party;
            sum.merge(who, p.amount, Double::sum);
        }
        List<Map.Entry<String, Double>> es = new ArrayList<>(sum.entrySet());
        es.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
        Map<String, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : es) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Counts of every kind in [from, to). Failed and reversed notices are counted under OTHER. */
    public Map<Parsed.Kind, Integer> counts(long from, long to) {
        Map<Parsed.Kind, Integer> m = new LinkedHashMap<>();
        for (Parsed.Kind k : Parsed.Kind.values()) m.put(k, 0);
        for (Parsed p : entries) {
            if (p.at < from || p.at >= to) continue;
            m.merge(p.kind, 1, Integer::sum);
        }
        return m;
    }

    public List<Parsed> ofKind(Parsed.Kind kind, long from, long to) {
        List<Parsed> out = new ArrayList<>();
        for (Parsed p : entries) if (p.kind == kind && p.at >= from && p.at < to) out.add(p);
        out.sort((x, y) -> Long.compare(y.at, x.at));
        return out;
    }

    /** A salary credit in the period, or null. */
    public Parsed salary(long from, long to) {
        for (Parsed p : money(from, to, Parsed.Dir.CREDIT, null)) {
            if (p.sub == Parsed.Sub.SALARY && !p.unknownAmount) return p;
        }
        return null;
    }

    /** The biggest ordinary credit in the period that is not called salary (for "no message says salary, but..."). */
    public Parsed biggestCredit(long from, long to) {
        Parsed best = null;
        for (Parsed p : money(from, to, Parsed.Dir.CREDIT, null)) {
            if (p.unknownAmount || p.sub == Parsed.Sub.REFUND || p.sub == Parsed.Sub.INTEREST || p.sub == Parsed.Sub.CARD_PAYMENT
                    || p.account != null && !p.account.holdsMoney()) continue;
            if (best == null || p.amount > best.amount) best = p;
        }
        return best;
    }

    /** The account view for a message's own account right now (for "balance now about..." after a message). */
    public AccountView viewOf(Account a, long now, TimeZone tz) {
        for (AccountView v : accounts(now, tz)) if (v.account.equals(a)) return v;
        return null;
    }

    /** Sets or clears a name for one account (key) or for every account ending in some digits ("*|1234"). */
    public void setName(String key, String name) {
        if (name == null || name.trim().isEmpty()) names.remove(key);
        else names.put(key, name.trim());
    }
}
