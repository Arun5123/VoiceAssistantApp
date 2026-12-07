package com.example.voiceassistant.features.ledger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * The weekly "money book may be missing SMS" check (batch 12, decision 15). Two balance messages of one account that are close in time
 * must agree: the first balance plus the credits and minus the debits the book holds in between is the second balance. When they
 * differ by more than a rupee, some message never reached the book (or an amount was misread), so figures built on it are unsafe.
 * Pairs with a payment that has no rupee amount in between are skipped (nothing can be said). Pure Java.
 */
public final class LedgerGap {
    private LedgerGap() {}

    /** Look back this far, one week of messages plus the one before it. */
    public static final long LOOKBACK_MS = 14L * 86_400_000L;
    public static final long WEEK_MS = 7L * 86_400_000L;
    static final double TOLERANCE = 1.0;

    /** One account that does not add up between two balance messages. */
    public static final class Gap {
        public final Account account;
        public final long from, to;
        /** Stated balance minus what the book explains: positive means money came that the book never saw. */
        public final double missing;

        Gap(Account account, long from, long to, double missing) {
            this.account = account;
            this.from = from;
            this.to = to;
            this.missing = missing;
        }
    }

    public static List<Gap> find(LedgerBook book, long now) {
        return find(book, now, LOOKBACK_MS);
    }

    /** Full reconciliation across all stated balances in the book (used by "check my money book"). */
    public static List<Gap> findAll(LedgerBook book) {
        return find(book, Long.MAX_VALUE, Long.MAX_VALUE);
    }

    private static List<Gap> find(LedgerBook book, long now, long lookbackMs) {
        List<Parsed> all = book.all();
        Map<String, List<Integer>> byAccount = new LinkedHashMap<>();
        for (int i = 0; i < all.size(); i++) {
            Parsed p = all.get(i);
            if (p.account == null || !p.account.holdsMoney() || !(p.isMoney() || p.kind == Parsed.Kind.BALANCE) || !book.counted(p)) continue;
            byAccount.computeIfAbsent(p.account.key(), k -> new ArrayList<>()).add(i);
        }
        List<Gap> out = new ArrayList<>();
        long cutoff = lookbackMs == Long.MAX_VALUE ? Long.MIN_VALUE : now - lookbackMs;
        for (List<Integer> list : byAccount.values()) {
            int prev = -1;
            for (int i : list) {
                Parsed p = all.get(i);
                if (!p.hasBalance()) continue;
                if (prev >= 0 && p.at >= cutoff) {
                    double unexplained = book.unexplained(list, prev, i);
                    if (!Double.isNaN(unexplained) && Math.abs(unexplained) > TOLERANCE) {
                        out.add(new Gap(p.account, all.get(prev).at, p.at, unexplained));
                    }
                }
                prev = i;
            }
        }
        return out;
    }

    /** Unmerged same-direction pairs of the same amount within 30 minutes that do NOT carry two distinct non-empty refs. */
    public static List<Parsed[]> doubleEntries(LedgerBook book) {
        List<Parsed[]> out = new ArrayList<>();
        if (book == null) return out;
        List<Parsed> all = book.all();
        long window = 30 * 60_000L;
        for (int i = 0; i < all.size(); i++) {
            Parsed a = all.get(i);
            if (a == null || !a.isMoney() || a.unknownAmount || !book.counted(a)) continue;
            for (int j = i + 1; j < all.size(); j++) {
                Parsed b = all.get(j);
                if (b == null || !b.isMoney() || b.unknownAmount || !book.counted(b) || a.dir != b.dir) continue;
                if (Math.abs(a.at - b.at) > window) continue;
                if (Math.abs(a.amount - b.amount) > 0.005) continue;
                if (!a.refHash.isEmpty() && !b.refHash.isEmpty() && !a.refHash.equals(b.refHash)) continue;
                out.add(new Parsed[]{a, b});
            }
        }
        return out;
    }

    /** "check my money book": reconciles all stated balances + checks for any double entries. */
    public static String audit(LedgerBook book, long now, TimeZone tz, boolean ta) {
        List<Gap> gaps = findAll(book);
        List<Parsed[]> dups = doubleEntries(book);
        if (gaps.isEmpty() && dups.isEmpty()) {
            return ta ? "உங்கள் பணப் புத்தகம் சரியாகப் பொருந்துகிறது; இருப்பு வித்தியாசமோ இரட்டைப் பதிவோ எதுவும் இல்லை."
                    : "Your money book checks out: stated balances reconcile with the transactions, and no double entries were found.";
        }
        StringBuilder sb = new StringBuilder();
        if (!gaps.isEmpty()) sb.append(text(gaps, now, tz, ta, true));
        if (!dups.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(doubleEntriesText(book, dups, now, tz, ta));
        }
        return sb.toString().trim();
    }

    /** "any double entries": checks for suspected duplicate entries in the ledger. */
    public static String doubleEntriesText(LedgerBook book, long now, TimeZone tz, boolean ta) {
        return doubleEntriesText(book, doubleEntries(book), now, tz, ta);
    }

    private static String doubleEntriesText(LedgerBook book, List<Parsed[]> dups, long now, TimeZone tz, boolean ta) {
        if (dups.isEmpty()) {
            return ta ? "உங்கள் பணப் புத்தகத்தில் இரட்டைப் பதிவு எதுவும் தெரியவில்லை."
                    : "I didn't find any double entries in your money book.";
        }
        List<String> parts = new ArrayList<>();
        for (Parsed[] pair : dups) {
            if (parts.size() >= 3) break;
            Parsed a = pair[0];
            String how = LedgerText.rs(a.amount, ta);
            String when = LedgerText.dateWord(a.at, now, tz, ta);
            String who = a.party.isEmpty() ? "" : (ta ? " (" + a.party + ")" : " (" + a.party + ")");
            parts.add(how + who + (ta ? " - " : " on ") + when);
        }
        String list = String.join("; ", parts);
        return ta ? dups.size() + " சாத்தியமான இரட்டைப் பதிவுகள் உள்ளன: " + list + ". 'பணப் புத்தகத்தைப் புதுப்பி' என்று சொல்லிச் சரிபார்க்கலாம்."
                : "Found " + dups.size() + (dups.size() == 1 ? " possible double entry: " : " possible double entries: ")
                        + list + ". Say update my money book to rescan.";
    }

    /** True when a weekly check is due ({@code lastCheck} 0 = never). */
    public static boolean due(long lastCheck, long now) {
        return lastCheck <= 0 || now - lastCheck >= WEEK_MS;
    }

    /** The sentence for the user; "" when nothing is missing and {@code always} is false. */
    public static String text(List<Gap> gaps, long now, TimeZone tz, boolean ta, boolean always) {
        if (gaps.isEmpty()) {
            if (!always) return "";
            return ta ? "கடந்த இரண்டு வாரங்களில் இருப்பு மெசேஜ்கள் பரிவர்த்தனைகளுடன் பொருந்துகின்றன; காணாமல் போன மெசேஜ் எதுவும் தெரியவில்லை."
                    : "In the last two weeks your balance messages agree with the payments in the book; I can't see a missing message.";
        }
        List<String> parts = new ArrayList<>();
        for (Gap g : gaps) {
            if (parts.size() >= 3) break;
            String who = LedgerText.say(g.account, "", ta);
            String how = LedgerText.rs(Math.abs(g.missing), ta);
            parts.add(ta ? who + ": " + how + " வித்தியாசம் (" + LedgerText.dateWord(g.from, now, tz, true) + " முதல்)"
                    : who + ": about " + how + (g.missing > 0 ? " more came in" : " more went out") + " than the book shows, since " + LedgerText.dateWord(g.from, now, tz, false));
        }
        String list = String.join("; ", parts);
        return ta ? "பணப் புத்தகத்தில் சில SMS விடுபட்டிருக்கலாம். " + list + ". 'பணப் புத்தகத்தைப் புதுப்பி' என்று சொல்லுங்கள்; அதுவரை இந்த எண்களை நம்ப வேண்டாம்."
                : "Your money book may be missing some SMS. " + list + ". Say update my money book to scan again, and until then don't rely on these figures.";
    }
}
