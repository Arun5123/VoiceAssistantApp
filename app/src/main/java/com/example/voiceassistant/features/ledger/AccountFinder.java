package com.example.voiceassistant.features.ledger;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the account, card or wallet a message is about. Only the last 4 digits are ever kept (some banks print 3).
 * Pure Java.
 */
final class AccountFinder {
    private AccountFinder() {}

    private static final int F = Pattern.CASE_INSENSITIVE;
    static final String MASK = " ACCTMASK ";

    /** "A/c XX1234", "A/C *1234", "Acct XX123", "a/c ending 1234", "account no. 123456789012", "AC X1234". */
    private static final Pattern ACCT = Pattern.compile("\\b(?:a/?c|acct?|account)\\b\\.?(?:\\s*(?:no|number|num)\\b\\.?)?"
            + "\\s*(ending(?:\\s+(?:with|in))?|ends\\s+with)?\\s*[:#\\-]?\\s*([x*\\u2022.#\\-]*)\\s?(\\d{3,})\\b", F);
    /** "Card x4321", "Card XX1234", "Card ending 4321", "Credit Card no. XX1234" (a mask, "ending" or "no" is needed). */
    private static final Pattern CARD = Pattern.compile("\\b(?:card|cc)\\b\\.?(?:\\s*(?:no|number|num)\\b\\.?)?"
            + "\\s*(?:(ending(?:\\s+(?:with|in))?|ends\\s+with)\\s*)?[:#\\-]?\\s*([x*\\u2022.#\\-]*)\\s?(\\d{3,})\\b", F);
    /** A masked number standing alone: "XXXXXX1234", "**1234". */
    private static final Pattern MASKED = Pattern.compile("(?<![A-Za-z0-9])(?:[xX*\\u2022]{2,}|[xX])\\s?(\\d{3,4})\\b");
    private static final Pattern WALLET = Pattern.compile("\\b(paytm|phonepe|amazon pay|mobikwik|freecharge|airtel money|jio money|ola money|"
            + "google pay)\\s+(?:wallet|balance)\\b|\\b(?:your|from|in|to)\\s+(paytm|phonepe|mobikwik|freecharge)\\s+wallet\\b|\\bwallet\\b", F);
    private static final Pattern CREDITCARD = Pattern.compile("\\bcredit\\s*card\\b|\\bcc\\b|\\bavl\\.?\\s*(?:lmt|limit)\\b|\\bavailable\\s+(?:credit\\s+)?limit\\b"
            + "|\\bcredit\\s+limit\\b|\\bavail\\.?\\s*(?:lmt|limit)\\b", F);
    private static final Pattern DEBITCARD = Pattern.compile("\\bdebit\\s*card\\b|\\batm\\s*card\\b", F);

    /** Result: the account (never null) and the text with the account number removed. */
    static final class Found {
        final Account account;
        final boolean hasDigits;
        final String masked;

        Found(Account a, boolean digits, String masked) {
            this.account = a;
            this.hasDigits = digits;
            this.masked = masked;
        }
    }

    static Found find(String sender, String body) {
        String b = body == null ? "" : body;
        String headerBank = Banks.fromHeader(sender);
        String near = Banks.nearAccount(b);
        String bank = !headerBank.isEmpty() && !Banks.isPaymentApp(headerBank)
                ? headerBank
                : (near.isEmpty() ? Banks.bank(sender, b) : near);
        String acctDigits = null, cardDigits = null, masked = b;
        Matcher m = ACCT.matcher(b);
        int bestAcctScore = Integer.MIN_VALUE;
        String bestAcctMatch = null;
        while (m.find()) {
            String d = m.group(3);
            if (!usable(m.group(1) != null, m.group(2), d)) continue;
            int score = accountMatchScore(b, m.start(), bank);
            if (acctDigits == null || score > bestAcctScore) {
                bestAcctScore = score;
                acctDigits = d;
                bestAcctMatch = m.group();
            }
        }
        if (bestAcctMatch != null) masked = masked.replace(bestAcctMatch, tail(bestAcctMatch));
        m = CARD.matcher(b);
        while (m.find()) {
            boolean marked = m.group(1) != null || !m.group(2).isEmpty() || m.group().toLowerCase(Locale.ROOT).matches(".*\\b(?:no|number|num)\\b.*");
            if (!marked || !usable(m.group(1) != null, m.group(2), m.group(3))) continue;
            cardDigits = m.group(3);
            masked = masked.replace(m.group(), tail(m.group()));
            break;
        }
        if (acctDigits == null && cardDigits == null) {
            m = MASKED.matcher(b);
            if (m.find()) {
                acctDigits = m.group(1);
                masked = masked.replace(m.group(), MASK);
            }
        }
        boolean credit = CREDITCARD.matcher(b).find() || sender != null && Banks.header(sender).matches(".*(?:CRD|CARD|AMEX).*");
        boolean debit = DEBITCARD.matcher(b).find();
        boolean hasCardWord = Pattern.compile("\\bcard\\b", F).matcher(b).find();
        Account a;
        if (cardDigits != null && acctDigits == null) {
            a = new Account(credit ? Account.Type.CREDIT_CARD : debit ? Account.Type.DEBIT_CARD : Account.Type.CARD, bank, cardDigits);
        } else if (acctDigits != null) {
            a = new Account(Account.Type.BANK, bank, acctDigits);
        } else {
            Matcher w = WALLET.matcher(b);
            if (Pattern.compile("\\bupi lite\\b", F).matcher(b).find()) {
                a = new Account(Account.Type.WALLET, "UPI Lite", "");
            } else if (w.find()) {
                String brand = w.group(1) != null ? w.group(1) : w.group(2);
                a = new Account(Account.Type.WALLET, brand == null ? bank : Banks.fromWords(brand), "");
            } else if (hasCardWord && (credit || debit)) {
                a = new Account(credit ? Account.Type.CREDIT_CARD : Account.Type.DEBIT_CARD, bank, "");
            } else if (credit && !bank.isEmpty() && Pattern.compile("\\b(?:spent|used|purchase)", F).matcher(b).find()) {
                a = new Account(Account.Type.CREDIT_CARD, bank, "");
            } else {
                a = new Account(Account.Type.BANK, bank, "");
            }
        }
        return new Found(a, !a.last4.isEmpty(), masked);
    }

    /** The matched text with only its trailing mask and digits replaced: "A/c no. XX1234" becomes "A/c no. ACCTMASK". */
    private static String tail(String match) {
        return match.replaceAll("(?i)[x*\\u2022.#\\-]*\\s?\\d{3,}$", MASK.trim());
    }

    /** Prefers the SMS sender's own or "your" account when an inter-bank message mentions a counterparty account too. */
    private static int accountMatchScore(String body, int start, String ownerBank) {
        String before = body.substring(Math.max(0, start - 36), start).toLowerCase(Locale.ROOT);
        int s = 0;
        if (!ownerBank.isEmpty() && before.contains(ownerBank.toLowerCase(Locale.ROOT))) s += 4;
        if (before.contains("your ")) s += 3;
        if (before.matches(".*\\b(?:to|credited to|transferred to)\\s*$")) s -= 3;
        String mentionedBank = Banks.fromWords(before);
        if (!ownerBank.isEmpty() && !mentionedBank.isEmpty() && !mentionedBank.equalsIgnoreCase(ownerBank)) s -= 4;
        return s;
    }

    /** A mask, the word "ending" or a long number makes the digits an account number; a bare 5 to 8 digits next to "a/c" is not. */
    private static boolean usable(boolean ending, String maskPart, String digits) {
        if (digits == null) return false;
        if (digits.length() >= 9) return true;
        if (ending || maskPart != null && !maskPart.isEmpty()) return digits.length() >= 3;
        return digits.length() == 4;
    }
}
