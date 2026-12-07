package com.example.voiceassistant.features.ledger;

/** Digits spaced for the voice: "1234" is read "1 2 3 4", not "one thousand two hundred thirty-four". */
final class LedgerTextDigits {
    private LedgerTextDigits() {}

    static String spaced(String digits) {
        StringBuilder sb = new StringBuilder();
        for (char ch : digits.toCharArray()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(ch);
        }
        return sb.toString();
    }
}
