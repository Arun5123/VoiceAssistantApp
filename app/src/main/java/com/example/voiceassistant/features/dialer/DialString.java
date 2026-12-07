package com.example.voiceassistant.features.dialer;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** What the keypad typed: cleaning, USSD, emergency detection and a readable form. Pure. Emergency numbers are never blocked or delayed. */
public final class DialString {
    private DialString() {}

    /** Numbers that always mean an emergency (India first, then the common ones elsewhere). The phone's own list is checked too at run time. */
    private static final Set<String> EMERGENCY = new HashSet<>(Arrays.asList(
            "112", "100", "101", "102", "108", "1091", "1098", "1930", "911", "999", "000", "110", "118", "119", "121"));

    /** Keeps digits, plus a leading +, star and hash; drops spaces, dashes, brackets and dots. Pause and wait characters are dropped. */
    public static String clean(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ((c >= '0' && c <= '9') || c == '*' || c == '#') sb.append(c);
            else if (c == '+' && sb.length() == 0) sb.append(c);
        }
        return sb.toString();
    }

    /** From an ACTION_DIAL / ACTION_VIEW uri's scheme-specific part ("tel:+91%2098..." decoded already, or with "%23" left over). */
    public static String fromUriPart(String part) {
        if (part == null) return "";
        String p = part.replace("%20", " ").replace("%23", "#").replace("%2A", "*").replace("%2a", "*").replace("%2B", "+").replace("%2b", "+");
        int semi = p.indexOf(';'); // tel:123;phone-context=...
        if (semi >= 0) p = p.substring(0, semi);
        int comma = p.indexOf(',');
        if (comma >= 0) p = p.substring(0, comma);
        return clean(p);
    }

    /** A USSD / MMI code: starts with * or # and ends with # ("*#06#", "*123#", "#31#"). */
    public static boolean isUssd(String number) {
        String n = clean(number);
        return n.length() >= 3 && (n.charAt(0) == '*' || n.charAt(0) == '#') && n.charAt(n.length() - 1) == '#';
    }

    /** Emergency number, with or without a country-code style prefix being typed by hand ("112", "+112" is not one). */
    public static boolean isEmergency(String number) {
        String n = clean(number);
        return EMERGENCY.contains(n.toLowerCase(Locale.ROOT));
    }

    /** Something placeable: at least one digit, or a USSD code. */
    public static boolean dialable(String number) {
        String n = clean(number);
        if (isUssd(n)) return true;
        for (int i = 0; i < n.length(); i++) if (Character.isDigit(n.charAt(i))) return true;
        return false;
    }

    /** "+919876543210" -> "+91 98765 43210", "9876543210" -> "98765 43210"; anything else is left as typed. */
    public static String pretty(String number) {
        String n = clean(number);
        if (n.startsWith("+91") && n.length() == 13) return "+91 " + n.substring(3, 8) + " " + n.substring(8);
        if (n.length() == 10 && n.matches("\\d{10}")) return n.substring(0, 5) + " " + n.substring(5);
        return n;
    }

    /** The tel: scheme-specific part for TelecomManager.placeCall (Uri.fromParts encodes # and * itself). */
    public static String forPlacing(String number) {
        return clean(number);
    }

    /** One more key typed: the DTMF characters 0-9 * #. */
    public static boolean isDtmf(char c) {
        return (c >= '0' && c <= '9') || c == '*' || c == '#';
    }

    /** Backspace. */
    public static String backspace(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.substring(0, s.length() - 1);
    }
}
