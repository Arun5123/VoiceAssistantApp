package com.example.voiceassistant.features.ledger;

import com.example.voiceassistant.features.money.Entry;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Shared duplicate-transaction and own-account-transfer matcher used across the money readers
 * ({@link LedgerBook}, expense spending, subscription scanning, and spreadsheets). Pure Java.
 */
public final class SameTxn {
    private SameTxn() {}

    /** Two alerts for the same payment from a bank and a UPI app (or preliminary + full SMS) within 15 minutes collapse into one. */
    public static final long WINDOW_MS = 15 * 60_000L;
    /** Two opposite-side alerts of an own-account bank transfer (debit on A, credit on B) within 4 hours pair up as a transfer. */
    public static final long TRANSFER_WINDOW_MS = 4 * 3_600_000L;
    private static final long MANUAL_LINK_MS = 86_400_000L;

    private static final Pattern SELF_WORDS = Pattern.compile(
            "(?i)\\b(?:self|own account|own a/?c|my account|my a/?c|savings account)\\b");
    private static final Pattern CASH_WORD = Pattern.compile("(?i)\\bcash\\b");

    /** True when two parsed ledger messages describe the same real-world transaction. */
    public static boolean sameTransaction(Parsed a, Parsed b) {
        if (a == null || b == null || !a.isMoney() || !b.isMoney() || a.dir != b.dir) return false;
        return sameAlert(a.sender, a.account, a.amount, a.unknownAmount, a.party, a.refHash, a.at,
                b.sender, b.account, b.amount, b.unknownAmount, b.party, b.refHash, b.at);
    }

    /**
     * Same-direction duplicate test across alerts from the same or different senders. Keeps distinct payments with distinct
     * references (e.g. two ATM withdrawals 1 minute apart or two SIP debits), while collapsing cross-channel alerts (bank + UPI app)
     * and one preliminary + one ref-bearing alert from the same bank within {@link #WINDOW_MS}.
     */
    public static boolean sameAlert(String senderA, Account acctA, double amtA, boolean unkA, String partyA, String refA, long atA,
                                    String senderB, Account acctB, double amtB, boolean unkB, String partyB, String refB, long atB) {
        if (unkA != unkB || Math.abs(amtA - amtB) > 0.005) return false;
        String rA = refA == null ? "" : refA;
        String rB = refB == null ? "" : refB;
        if (!rA.isEmpty() && !rB.isEmpty()) return rA.equals(rB);
        if (Math.abs(atA - atB) > WINDOW_MS) return false;
        String sA = Banks.header(senderA);
        if (sA.isEmpty() && senderA != null) sA = senderA;
        String sB = Banks.header(senderB);
        if (sB.isEmpty() && senderB != null) sB = senderB;
        // Same bank sender with both missing references -> keep both (e.g. two ref-less coffees 2 min apart).
        // Same sender where only one alert carries a ref (preliminary SMS + confirmation SMS) may merge if compatible.
        if (!sA.isEmpty() && sA.equals(sB) && rA.isEmpty() && rB.isEmpty()) return false;
        return LedgerBook.accountsCompatible(acctA, acctB) && LedgerBook.partiesCompatible(partyA, partyB);
    }

    /** True when {@code party} names one of the owner's own banks (not a card bill word) or "self"/"own account". */
    public static boolean isOwnBankParty(String party, Collection<Account> ownAccounts) {
        return isOwnBankParty(party, ownAccounts, null);
    }

    /** Overload that also checks the owner's name(s) if provided (for self-transfers to one's own VPA / name). */
    public static boolean isOwnBankParty(String party, Collection<Account> ownAccounts, Collection<String> ownerNames) {
        if (party == null) return false;
        String clean = party.trim();
        if (clean.isEmpty()) return false;
        if (SELF_WORDS.matcher(clean).find()) return true;
        if (ownerNames != null) {
            String low = clean.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
            for (String n : ownerNames) {
                if (n == null) continue;
                String nl = n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
                if (nl.length() >= 3 && (low.equals(nl) || low.contains(nl))) return true;
            }
        }
        String bank = Banks.fromWords(clean);
        if (bank.isEmpty() || ownAccounts == null) return false;
        String low = clean.toLowerCase(Locale.ROOT);
        if (low.contains("credit card") || low.contains("card") || low.contains("loan") || low.contains("emi")) return false;
        for (Account a : ownAccounts) {
            if (a != null && a.type == Account.Type.BANK && a.bank.equalsIgnoreCase(bank)) return true;
        }
        return false;
    }

    /** True when {@code debit} and {@code credit} are the two legs of one move between the owner's own accounts. */
    public static boolean isMatchedTransferPair(Parsed debit, Parsed credit) {
        if (debit == null || credit == null || !debit.isMoney() || !credit.isMoney()) return false;
        if (!debit.isDebit() || !credit.isCredit()) return false;
        if (debit.sub == Parsed.Sub.ATM || debit.sub == Parsed.Sub.FEE
                || credit.sub == Parsed.Sub.REFUND || credit.sub == Parsed.Sub.SALARY || credit.sub == Parsed.Sub.INTEREST) {
            return false;
        }
        if (debit.account == null || credit.account == null || !debit.account.holdsMoney() || !credit.account.holdsMoney()) return false;
        if (debit.account.equals(credit.account)) return false;
        if (debit.unknownAmount || credit.unknownAmount || Math.abs(debit.amount - credit.amount) > 1.0) return false;
        long dt = Math.abs(debit.at - credit.at);
        if (dt > TRANSFER_WINDOW_MS) return false;
        if (!debit.refHash.isEmpty() && !credit.refHash.isEmpty()) {
            if (debit.refHash.equals(credit.refHash)) return true;
            // Same-bank vs cross-bank sometimes use different ref formats within minutes when party names the other bank.
            return dt <= WINDOW_MS && (namesBank(debit.party, credit.account.bank) || namesBank(credit.party, debit.account.bank));
        }
        return dt <= WINDOW_MS;
    }

    private static boolean namesBank(String party, String bank) {
        if (party == null || party.isEmpty() || bank == null || bank.isEmpty()) return false;
        return Banks.fromWords(party).equalsIgnoreCase(bank);
    }

    /**
     * Every parsed transaction in {@code entries} that is an own-account move (card bill payments, matched debit-credit
     * transfers between two accounts the user holds, or debits directly to one of the owner's own banks / self).
     */
    public static Set<Parsed> ownTransfers(List<Parsed> entries) {
        return ownTransfers(entries, null);
    }

    /** Overload accepting optional owner names (from settings / profile) so UPI self-transfers to one's own name count as transfers. */
    public static Set<Parsed> ownTransfers(List<Parsed> entries, Collection<String> ownerNames) {
        Set<Parsed> transfers = Collections.newSetFromMap(new IdentityHashMap<>());
        if (entries == null || entries.isEmpty()) return transfers;
        Set<Account> ownAccounts = new HashSet<>();
        for (Parsed p : entries) {
            if (p != null && p.account != null && p.account.type == Account.Type.BANK) ownAccounts.add(p.account);
        }
        for (Parsed p : entries) {
            if (p == null || !p.isMoney()) continue;
            if (p.sub == Parsed.Sub.CARD_PAYMENT) {
                transfers.add(p);
                continue;
            }
            if (p.sub == Parsed.Sub.FEE || p.sub == Parsed.Sub.ATM || p.sub == Parsed.Sub.SALARY
                    || p.sub == Parsed.Sub.REFUND || p.sub == Parsed.Sub.INTEREST) {
                continue;
            }
            if (p.isDebit() && isOwnBankParty(p.party, ownAccounts, ownerNames)) {
                transfers.add(p);
            }
        }
        // Pair opposite legs (debit on A, credit on B) with same ref or within 15 min.
        for (Parsed d : entries) {
            if (d == null || !d.isMoney() || !d.isDebit()) continue;
            for (Parsed c : entries) {
                if (c == null || c == d || !c.isMoney() || !c.isCredit() || transfers.contains(c)) continue;
                if (isMatchedTransferPair(d, c)) {
                    transfers.add(d);
                    transfers.add(c);
                    break;
                }
            }
        }
        return transfers;
    }

    /** True when a voice-entered tracker entry matches an SMS debit on the same day (same amount, not explicitly cash). */
    public static boolean isDuplicateVoiceEntry(Entry e, String resolvedCat, double smsAmount, String smsMerchant, String smsCat, long smsAt) {
        if (e == null || e.income) return false;
        String note = e.note == null ? "" : e.note.trim();
        if (note.endsWith("(from SMS)")) return true;
        if (CASH_WORD.matcher(note).find()) return false;
        if (Math.abs(e.amount - smsAmount) > 1.0 || Math.abs(e.at - smsAt) > MANUAL_LINK_MS) return false;
        if (resolvedCat != null && smsCat != null && !resolvedCat.isEmpty() && !smsCat.isEmpty()
                && !resolvedCat.equals("other") && !smsCat.equals("other")
                && resolvedCat.equalsIgnoreCase(smsCat)) {
            return true;
        }
        String nLow = note.toLowerCase(Locale.ROOT);
        String mLow = smsMerchant == null ? "" : smsMerchant.toLowerCase(Locale.ROOT);
        return !nLow.isEmpty() && !mLow.isEmpty() && (mLow.contains(nLow) || nLow.contains(mLow));
    }
}
