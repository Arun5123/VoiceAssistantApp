package com.example.voiceassistant.features.ledger;

import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.money.Period;
import com.example.voiceassistant.features.money.Rupees;

import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The detail pop-ups of the money book (balances, totals, lists): pure builders over the cards API. */
public final class LedgerCards {
    private LedgerCards() {}

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    static String rs(double v) {
        return "₹" + Rupees.format(v);
    }

    /** One row per account: the stated balance with its date, the estimate marked as an estimate, or "no balance message yet". */
    public static Card balances(LedgerBook book, List<LedgerBook.AccountView> views, long now, TimeZone tz, boolean ta) {
        Card.Builder b = Card.builder(t(ta, "கணக்கு இருப்புகள்", "Balances")).sensitive(true).tamil(ta)
                .subtitle(t(ta, "உங்கள் வங்கி மெசேஜ்களிலிருந்து. மதிப்பீடுகள் குறிக்கப்பட்டுள்ளன.", "From your bank messages. Estimates are marked."));
        double total = 0;
        int counted = 0;
        boolean estimate = false;
        b.section(t(ta, "வங்கி கணக்குகள் மற்றும் வாலட்", "Bank accounts and wallets"));
        int n = 0;
        for (LedgerBook.AccountView v : views) {
            if (!v.account.holdsMoney()) continue;
            n++;
            String label = v.displayName();
            boolean flagged = v.hasStatedBalance && (v.negative || v.implausibleJump);
            if (!v.hasStatedBalance) {
                b.row(label, t(ta, "இருப்பு மெசேஜ் இல்லை", "no balance message yet")
                        + (v.monthMoves > 0 ? t(ta, " · இந்த மாதம் +", " · this month +") + rs(v.monthCredits) + " / -" + rs(v.monthDebits) : ""));
            } else if (!v.estimateReliable) {
                b.row(label, t(ta, "மதிப்பிட முடியவில்லை · கடைசியாகச் சொன்னது ", "can't estimate · last stated ") + rs(v.statedBalance) + " " + LedgerText.asOfSms(v, now, tz, ta));
            } else if (v.hasEstimate()) {
                b.row(label, t(ta, "சுமார் ", "about ") + rs(v.estimatedBalance) + t(ta, " (மதிப்பீடு)", " (estimate)"));
                b.note(t(ta, "வங்கி சொன்னது ", "Bank said ") + rs(v.statedBalance) + " " + LedgerText.asOfSms(v, now, tz, ta)
                        + t(ta, "; பிறகு +", "; since then +") + rs(v.creditsSince) + " / -" + rs(v.debitsSince));
                if (!flagged) {
                    total += v.estimatedBalance;
                    counted++;
                }
                estimate = true;
            } else {
                b.row(label, rs(v.statedBalance) + " (" + LedgerText.asOfSms(v, now, tz, ta) + ")");
                if (!flagged) {
                    total += v.statedBalance;
                    counted++;
                }
            }
            // Batch 12: a negative balance or an unexplained jump is shown with a check note and is not added to the total.
            if (flagged) b.note(label + ": " + t(ta, "இந்த இருப்பை வங்கி ஆப்பில் சரிபார்க்கவும்; மொத்தத்தில் சேர்க்கவில்லை.", "please check this balance in your bank's app; it is not in the total."));
        }
        if (n == 0) b.note(t(ta, "இன்னும் வங்கி கணக்கு மெசேஜ் இல்லை.", "No bank account messages yet."));
        if (counted >= 2) b.row(t(ta, "மொத்தம்", "Together"), (estimate ? t(ta, "சுமார் ", "about ") : "") + rs(total));
        boolean cards = false;
        for (LedgerBook.AccountView v : views) {
            if (v.account.holdsMoney()) continue;
            if (!cards) {
                b.section(t(ta, "கிரெடிட் / கார்டுகள் (இருப்பு இல்லை)", "Cards (no balance, separate from your accounts)"));
                cards = true;
            }
            b.row(v.displayName(), t(ta, "இந்த மாதம் செலவு ", "spent this month ") + rs(v.monthDebits)
                    + (Double.isNaN(v.availableLimit) ? "" : t(ta, " · மீதி லிமிட் ", " · limit left ") + rs(v.availableLimit)));
        }
        b.note(t(ta, "இது உங்கள் போனில் உள்ள மெசேஜ்களிலிருந்து மட்டும். மதிப்பீடு = வங்கி சொன்ன இருப்பு ± அதற்குப் பிறகு வந்த மெசேஜ்கள்.",
                "From messages on this phone only. Estimate = the stated balance +/- messages that arrived after it."));
        return b.build();
    }

    public static Card transactions(LedgerBook book, List<Parsed> txns, String title, long now, TimeZone tz, boolean ta, int max) {
        Card.Builder b = Card.builder(title).sensitive(true).tamil(ta);
        int n = 0;
        for (Parsed p : txns) {
            if (n++ == max) break;
            String acct = p.account == null ? "" : LedgerText.label(p.account, ta, false);
            String name = p.account == null ? "" : book.nameOf(p.account);
            String who = (name.isEmpty() ? acct : name + " (" + acct + ")");
            String amount = p.unknownAmount ? t(ta, "அயல்நாட்டுப் பணம்", "foreign currency") : (p.dir == Parsed.Dir.CREDIT ? "+" : "-") + rs(p.amount);
            String party = p.party.isEmpty() ? "" : (p.dir == Parsed.Dir.CREDIT ? t(ta, " ← ", " from ") : t(ta, " → ", " to ")) + p.party;
            b.row(LedgerText.dateWord(p.at, now, tz, ta) + " · " + who, amount + party
                    + (p.sub == Parsed.Sub.NONE || p.sub == Parsed.Sub.UPI ? "" : " (" + p.sub.name().toLowerCase(Locale.ROOT).replace('_', ' ') + ")")
                    + (p.hasBalance() ? t(ta, " · இருப்பு ", " · balance ") + rs(p.balance) : ""));
        }
        if (txns.isEmpty()) b.note(t(ta, "பரிவர்த்தனை எதுவும் இல்லை.", "No transactions."));
        return b.build();
    }

    public static Card totals(LedgerBook.Totals all, List<String> perAccount, Period period, boolean ta) {
        Card.Builder b = Card.builder(t(ta, "வரவு மற்றும் செலவு", "Money in and out")).subtitle(period.label(ta)).sensitive(true).tamil(ta);
        b.section(t(ta, "மொத்தம்", "Overall"));
        b.row(t(ta, "வரவு", "Credited"), rs(all.credited) + " (" + all.credits + ")");
        if (all.refundCount > 0) b.row(t(ta, "இதில் திரும்பப் பெற்றது", "of which refunds"), rs(all.refundTotal) + " (" + all.refundCount + ")");
        b.row(t(ta, "செலவு", "Debited"), rs(all.debited) + " (" + all.debits + ")");
        b.row(t(ta, "நிகர", "Net"), (all.credited - all.debited >= 0 ? "+" : "-") + rs(Math.abs(all.credited - all.debited)));
        if (all.cardSpends > 0) b.row(t(ta, "கார்டு செலவு (தனி)", "Card spends (separate)"), rs(Math.max(0, all.cardSpent)) + " (" + all.cardSpends + ")");
        if (!perAccount.isEmpty()) {
            b.section(t(ta, "கணக்கு வாரியாக", "By account"));
            for (String s : perAccount) b.note(s);
        }
        return b.build();
    }
}
