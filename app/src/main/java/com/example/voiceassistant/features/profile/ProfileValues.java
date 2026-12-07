package com.example.voiceassistant.features.profile;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns spoken profile details into clean stored values, checks them and reads them back. Pure
 * Java (unit-tested): "nine eight seven six five four three two one zero" -> "98765 43210",
 * "arun at the rate gmail dot com" -> "arun@gmail.com", "o positive" -> "O+", "5th of march" -> "5 March".
 */
public final class ProfileValues {
    private ProfileValues() {}

    // ------------------------------------------------------------------ mobile number

    private static final Map<String, Character> DIGIT_WORDS = new HashMap<>();

    static {
        String[] words = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};
        for (int i = 0; i < words.length; i++) DIGIT_WORDS.put(words[i], (char) ('0' + i));
        DIGIT_WORDS.put("oh", '0');
        DIGIT_WORDS.put("o", '0');
    }

    /**
     * The digits in a spoken number: "98765 43210", "nine eight seven...", "double nine", "+91-98765".
     * Words that aren't digits are ignored.
     */
    public static String digits(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder();
        int repeat = 1;
        for (String w : raw.toLowerCase(Locale.ROOT).replaceAll("([0-9])", " $1 ").split("[\\s,+\\-().]+")) {
            if (w.isEmpty()) continue;
            if (w.equals("double")) {
                repeat = 2;
                continue;
            }
            if (w.equals("triple")) {
                repeat = 3;
                continue;
            }
            Character d = w.length() == 1 && Character.isDigit(w.charAt(0)) ? Character.valueOf(w.charAt(0)) : DIGIT_WORDS.get(w);
            if (d == null) continue;
            for (int i = 0; i < repeat; i++) out.append(d.charValue());
            repeat = 1;
        }
        return out.toString();
    }

    /** A 10-digit Indian mobile number (optional +91 or 0 in front), as "98765 43210"; null when invalid. */
    public static String mobile(String raw) {
        String d = national(digits(raw));
        if (d.length() != 10 || d.charAt(0) < '6') return null;
        return d.substring(0, 5) + " " + d.substring(5);
    }

    private static String national(String d) {
        if (d.length() == 12 && d.startsWith("91")) return d.substring(2);
        if (d.length() == 11 && d.startsWith("0")) return d.substring(1);
        return d;
    }

    /** Why a number isn't a mobile number, in a few words: "only 8 digits", "13 digits". English. */
    public static String mobileProblem(String raw) {
        String d = national(digits(raw));
        if (d.isEmpty()) return "no digits";
        if (d.length() < 10) return "only " + d.length() + (d.length() == 1 ? " digit" : " digits");
        if (d.length() > 10) return d.length() + " digits";
        return "a number starting with " + d.charAt(0);
    }

    /** "+91 98765-43210" (from the SIM) -> "98765 43210"; null when it isn't an Indian mobile. */
    public static String simNumber(String raw) {
        return raw == null || raw.trim().isEmpty() ? null : mobile(raw);
    }

    // ------------------------------------------------------------------ email

    private static final Pattern EMAIL = Pattern.compile("^[a-z0-9][a-z0-9._%+-]*@[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}$");

    /** "Arun Kumar at the rate gmail dot com" -> "arunkumar@gmail.com"; null when it isn't an address. */
    public static String email(String raw) {
        if (raw == null) return null;
        String s = " " + raw.toLowerCase(Locale.ROOT).trim() + " ";
        s = s.replaceAll("\\s(?:at the rate(?: of)?|at the rate sign|at sign|at)\\s", " @ ")
                .replaceAll("\\s(?:dot|period|point)\\s", " . ")
                .replaceAll("\\sunderscore\\s", " _ ")
                .replaceAll("\\s(?:dash|hyphen|minus)\\s", " - ")
                .trim();
        // "arun@gmail com": the recogniser dropped the last dot.
        s = s.replaceAll("(@[^\\s.]+)\\s+(com|in|org|net|co\\.in|co|edu|gov\\.in|io)$", "$1.$2");
        s = s.replaceAll("\\s+", "").replaceAll("\\.+$", "");
        return EMAIL.matcher(s).matches() ? s : null;
    }

    /** "arun.k@gmail.com" read aloud: "arun dot k at gmail dot com". */
    public static String spokenEmail(String email) {
        return email.replace("@", " at ").replace(".", " dot ").replace("_", " underscore ").replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ blood group

    private static final Pattern BLOOD = Pattern.compile(
            "^(a1b|a2b|a1|a2|a b|ab|a|b|be|bee|o|oh|0|zero)\\s*(positive|pos|plus|\\+|\\+ ?ve|negative|neg|minus|-|- ?ve|ve)?$");
    /** Returned by {@link #bloodGroup} when the type is clear but positive/negative wasn't heard. */
    public static final String SIGN_MISSING = "?";

    /**
     * "o positive" -> "O+", "AB negative" -> "AB-", "bombay" -> "Bombay (hh)". "O" alone gives "O?"
     * (ends with {@link #SIGN_MISSING}: ask positive or negative). Null when it isn't a blood group.
     */
    public static String bloodGroup(String raw) {
        if (raw == null) return null;
        String s = raw.toLowerCase(Locale.ROOT).trim()
                .replaceAll("\\b(?:blood group|blood type|group|type|blood|it's|its|it is|is)\\b", " ")
                .replaceAll("[.]", " ").replaceAll("\\s+", " ").trim();
        if (s.matches("(?:the )?bombay(?: blood)?(?: group)?|hh|h h")) return "Bombay (hh)";
        Matcher m = BLOOD.matcher(s);
        if (!m.matches()) return null;
        String type = m.group(1).replace(" ", "");
        switch (type) {
            case "be": case "bee": type = "b"; break;
            case "oh": case "0": case "zero": type = "o"; break;
            default: break;
        }
        type = type.toUpperCase(Locale.ROOT);
        String sign = m.group(2);
        if (sign == null || sign.equals("ve")) return type + SIGN_MISSING;
        boolean negative = sign.startsWith("neg") || sign.startsWith("minus") || sign.startsWith("-");
        return type + (negative ? "-" : "+");
    }

    /**
     * "unknown", "don't know", "no idea": the user is telling us there is no blood group to save. Answered honestly and
     * never stored (R4); distinct from any other short value, which stays refused.
     */
    public static boolean unknownBloodGroup(String raw) {
        if (raw == null) return false;
        String s = raw.toLowerCase(Locale.ROOT).trim().replaceAll("[.!?,]+$", "");
        return s.matches("(?:it's |its )?(?:unknown|not known|not sure|no idea|don't know|dont know|do not know|i don't know|"
                + "i dont know|not tested|never tested|haven't tested|havent tested)");
    }

    /** "O+" -> "O positive", for speech. */
    public static String spokenBloodGroup(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (stored.startsWith("Bombay")) return "the Bombay blood group";
        if (stored.endsWith("+")) return stored.substring(0, stored.length() - 1) + " positive";
        if (stored.endsWith("-")) return stored.substring(0, stored.length() - 1) + " negative";
        return stored;
    }

    // ------------------------------------------------------------------ birthday

    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};
    private static final Map<String, Integer> MONTH_WORDS = new HashMap<>();
    private static final Map<String, Integer> ORDINAL_WORDS = new HashMap<>();

    static {
        for (int i = 0; i < 12; i++) {
            String m = MONTHS[i].toLowerCase(Locale.ROOT);
            MONTH_WORDS.put(m, i + 1);
            MONTH_WORDS.put(m.substring(0, 3), i + 1);
        }
        MONTH_WORDS.put("sept", 9);
        String[] units = {"first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth"};
        String[] teens = {"tenth", "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth",
                "seventeenth", "eighteenth", "nineteenth"};
        for (int i = 0; i < 9; i++) ORDINAL_WORDS.put(units[i], i + 1);
        for (int i = 0; i < 10; i++) ORDINAL_WORDS.put(teens[i], i + 10);
        ORDINAL_WORDS.put("twentieth", 20);
        ORDINAL_WORDS.put("thirtieth", 30);
        for (int i = 0; i < 9; i++) ORDINAL_WORDS.put("twenty " + units[i], 21 + i);
        ORDINAL_WORDS.put("thirty first", 31);
    }

    private static final String MONTH_RX = "(january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)";
    private static final String DAY_RX = "(\\d{1,2}|(?:twenty |thirty )?(?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth)"
            + "|tenth|eleventh|twelfth|thirteenth|fourteenth|fifteenth|sixteenth|seventeenth|eighteenth|nineteenth|twentieth|thirtieth)"
            + "(?:st|nd|rd|th)?";
    private static final Pattern DAY_MONTH = Pattern.compile("^(?:the )?" + DAY_RX + " (?:of )?" + MONTH_RX + "(?: (\\d{4}))?$");
    private static final Pattern MONTH_DAY = Pattern.compile("^" + MONTH_RX + " (?:the )?" + DAY_RX + "(?: (\\d{4}))?$");
    private static final Pattern NUMERIC = Pattern.compile("^(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{4}|\\d{2}))?$");
    private static final Pattern STORED = Pattern.compile("^(\\d{1,2}) ([A-Z][a-z]+)(?: (\\d{4}))?$");

    /**
     * "5th of march", "march 5 1990", "05/03/1990" (day first, as in India) -> "5 March" or
     * "5 March 1990". Null when it isn't a real date. {@code thisYear} rejects future birth years.
     */
    public static String birthday(String raw, int thisYear) {
        if (raw == null) return null;
        String s = raw.toLowerCase(Locale.ROOT).trim().replaceAll("^(?:on )", "").replaceAll(",", " ")
                .replaceAll("(?<=\\d)(?:st|nd|rd|th)\\b", "").replaceAll("\\s+", " ").trim();
        Integer day = null;
        Integer month = null;
        String year = null;
        Matcher m;
        if ((m = DAY_MONTH.matcher(s)).matches()) {
            day = dayOf(m.group(1));
            month = MONTH_WORDS.get(m.group(2));
            year = m.group(3);
        } else if ((m = MONTH_DAY.matcher(s)).matches()) {
            month = MONTH_WORDS.get(m.group(1));
            day = dayOf(m.group(2));
            year = m.group(3);
        } else if ((m = NUMERIC.matcher(s)).matches()) {
            day = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            year = m.group(3);
            if (year != null && year.length() == 2) {
                int yy = Integer.parseInt(year);
                year = String.valueOf(yy + (2000 + yy > thisYear ? 1900 : 2000));
            }
        }
        if (day == null || month == null || month < 1 || month > 12) return null;
        try {
            MonthDay.of(month, day);
        } catch (RuntimeException e) {
            return null;
        }
        if (year != null) {
            int y = Integer.parseInt(year);
            if (y < 1900 || y > thisYear) return null;
            if (month == 2 && day == 29 && !java.time.Year.isLeap(y)) return null;
        }
        return day + " " + MONTHS[month - 1] + (year == null ? "" : " " + year);
    }

    private static Integer dayOf(String w) {
        if (w == null) return null;
        String s = w.replaceAll("(?:st|nd|rd|th)$", "");
        if (s.matches("\\d{1,2}")) return Integer.parseInt(s);
        return ORDINAL_WORDS.get(w);
    }

    /** Days from {@code today} to the next birthday (0 = today), or -1 when {@code stored} isn't one of ours. */
    public static int daysToBirthday(String stored, LocalDate today) {
        MonthDay md = monthDay(stored);
        if (md == null) return -1;
        LocalDate next = birthdayIn(md, today.getYear());
        if (next.isBefore(today)) next = birthdayIn(md, today.getYear() + 1);
        return (int) ChronoUnit.DAYS.between(today, next);
    }

    /** The age the owner turns on the next birthday, or -1 when the year isn't known. */
    public static int turning(String stored, LocalDate today) {
        Matcher m = stored == null ? null : STORED.matcher(stored);
        if (m == null || !m.matches() || m.group(3) == null) return -1;
        int days = daysToBirthday(stored, today);
        LocalDate next = today.plusDays(days);
        return next.getYear() - Integer.parseInt(m.group(3));
    }

    private static MonthDay monthDay(String stored) {
        Matcher m = stored == null ? null : STORED.matcher(stored);
        if (m == null || !m.matches()) return null;
        Integer month = MONTH_WORDS.get(m.group(2).toLowerCase(Locale.ROOT));
        if (month == null) return null;
        try {
            return MonthDay.of(month, Integer.parseInt(m.group(1)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 29 February falls on 28 February in other years. */
    private static LocalDate birthdayIn(MonthDay md, int year) {
        return md.isValidYear(year) ? md.atYear(year) : LocalDate.of(year, 2, 28);
    }

    // ------------------------------------------------------------------ address

    /**
     * A home address as spoken, tidied: "12 gandhi street anna nagar chennai 600040" ->
     * "12 Gandhi Street Anna Nagar Chennai 600040". Null when too short to be an address.
     */
    public static String address(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replaceAll("\\s+", " ").replaceAll("[.]+$", "");
        if (s.length() < 4 || (s.split(" ").length < 2 && !s.matches(".*\\d.*"))) return null;
        return isAllLower(s) ? titleCase(s) : s;
    }

    // ------------------------------------------------------------------ email signature

    private static final Pattern CLOSING = Pattern.compile("(?i)^(thanks (?:and|&) regards|thanks (?:and|&) best regards"
            + "|with (?:best |warm |kind )?regards|best regards|kind regards|warm regards|warmest regards|regards"
            + "|many thanks|thank you|thanks|yours sincerely|yours truly|yours faithfully|sincerely|cheers|best wishes|best"
            + "|warmly|love)\\b[,.]?\\s*(.*)$", Pattern.DOTALL);

    /**
     * "best regards arun kumar" -> "Best regards,\nArun Kumar"; "new line" starts a new line. A name
     * alone gets "Best regards," in front. Null when empty.
     */
    public static String signature(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replaceAll("(?i)\\s*[,.]?\\s*\\b(?:new line|next line|line break)\\b\\s*", "\n")
                .replaceAll("[ \\t]+", " ").replaceAll("^\\n+|\\n+$", "").trim();
        if (s.isEmpty()) return null;
        String closing = "Best regards";
        String rest = s;
        Matcher m = CLOSING.matcher(s);
        if (m.matches()) {
            String c = m.group(1);
            closing = Character.toUpperCase(c.charAt(0)) + c.substring(1).toLowerCase(Locale.ROOT);
            rest = m.group(2).trim();
        }
        StringBuilder out = new StringBuilder(closing).append(',');
        for (String line : rest.split("\\n")) {
            String l = line.trim().replaceAll("^[,.]\\s*", "");
            if (l.isEmpty()) continue;
            out.append('\n').append(isAllLower(l) ? titleCase(l) : l);
        }
        return out.toString();
    }

    /** The signature as one line for speech: "Best regards, Arun Kumar". */
    public static String spokenSignature(String signature) {
        return signature == null ? "" : signature.replace(",\n", ", ").replace("\n", ", ").trim();
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Recovers the user's own capitals and punctuation for {@code value} (normalised, lower-case)
     * from the utterance as spoken; {@code value} itself when it can't be found there.
     */
    public static String fromOriginal(String original, String value) {
        if (original == null || value == null || value.trim().isEmpty()) return value;
        String[] words = value.trim().split("\\s+");
        StringBuilder rx = new StringBuilder();
        for (String w : words) {
            if (rx.length() > 0) rx.append("[\\s\\p{Punct}]+");
            rx.append(Pattern.quote(w));
        }
        Matcher m = Pattern.compile(rx.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(original);
        if (!m.find()) return value;
        return original.substring(m.start(), m.end());
    }

    static boolean isAllLower(String s) {
        return s.equals(s.toLowerCase(Locale.ROOT));
    }

    /** "anna nagar" -> "Anna Nagar"; "12a" stays "12a". */
    public static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        boolean start = true;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetter(ch)) {
                sb.append(start ? Character.toUpperCase(ch) : ch);
                start = false;
            } else {
                sb.append(ch);
                start = Character.isWhitespace(ch) || ch == ',' || ch == '/' || ch == '-' || ch == '(';
            }
        }
        return sb.toString();
    }
}
