package com.example.voiceassistant.features.comms;

/** Phone-number helpers: comparing numbers across formats and reading them out in digit groups. */
final class PhoneDigits {
    private PhoneDigits() {}

    static String digitsOnly(String number) {
        return number == null ? "" : number.replaceAll("[^0-9]", "");
    }

    /** Last 10 digits, so "+91 98765 43210", "098765 43210" and "9876543210" compare equal. */
    static String key(String number) {
        String d = digitsOnly(number);
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    static boolean same(String a, String b) {
        String ka = key(a), kb = key(b);
        return ka.length() >= 6 && ka.equals(kb);
    }

    /**
     * Digits spaced out with a pause between groups, so TTS reads them one by one:
     * "+91 98765 43210" -> "plus 9 1, 9 8 7 6 5, 4 3 2 1 0".
     */
    static String spoken(String number, boolean tamil) {
        if (number == null) return "";
        String trimmed = number.trim();
        boolean plus = trimmed.startsWith("+");
        String d = digitsOnly(trimmed);
        if (d.isEmpty()) return trimmed;
        StringBuilder sb = new StringBuilder();
        String rest = d;
        if (plus && d.length() > 10) {
            String cc = d.substring(0, d.length() - 10);
            sb.append(tamil ? "பிளஸ் " : "plus ").append(spaced(cc)).append(", ");
            rest = d.substring(d.length() - 10);
        } else if (d.length() == 11 && d.startsWith("0")) {
            sb.append("0, ");
            rest = d.substring(1);
        }
        if (rest.length() == 10) {
            sb.append(spaced(rest.substring(0, 5))).append(", ").append(spaced(rest.substring(5)));
        } else {
            // Landlines and short codes: groups of four from the left read naturally enough.
            for (int i = 0; i < rest.length(); i += 4) {
                if (i > 0) sb.append(", ");
                sb.append(spaced(rest.substring(i, Math.min(rest.length(), i + 4))));
            }
        }
        return sb.toString();
    }

    /** "4719" -> "4 7 1 9". */
    static String spaced(String digits) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    /** "4719" -> "4, 7, 1, 9": a short pause after each digit, for codes the user types in. */
    static String slowDigits(String digits) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    /** The last four digits spaced out, for unknown callers: "3 2 1 0". */
    static String ending(String number) {
        String d = digitsOnly(number);
        return spaced(d.length() > 4 ? d.substring(d.length() - 4) : d);
    }
}
