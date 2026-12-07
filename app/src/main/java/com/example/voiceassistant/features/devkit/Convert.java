package com.example.voiceassistant.features.devkit;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Developer converters. Pure Java (no Android classes). Every method returns null when the input does not fit. */
public final class Convert {
    private Convert() {}

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    // ------------------------------------------------------------------ number bases

    private static int baseOf(String w) {
        switch (w) {
            case "hex": case "hexadecimal": case "hexa": return 16;
            case "binary": case "bin": return 2;
            case "octal": case "oct": return 8;
            case "decimal": case "dec": return 10;
            default: return 0;
        }
    }

    private static String baseName(int b) {
        return b == 16 ? "hexadecimal" : b == 2 ? "binary" : b == 8 ? "octal" : "decimal";
    }

    private static String baseNameTa(int b) {
        return b == 16 ? "ஹெக்சாடெசிமல்" : b == 2 ? "பைனரி" : b == 8 ? "ஆக்டல்" : "டெசிமல்";
    }

    /** "255 to hex", "0xff to decimal", "binary 1010 to decimal", "what is 255 in binary". */
    public static Say base(String command) {
        String[] tok = command.trim().split("\\s+");
        int target = 0;
        int source = 0;
        String value = null;
        // the target is the base word after "to|in|into|as"; the source another base word or a prefix
        for (int i = 0; i < tok.length; i++) {
            int b = baseOf(tok[i]);
            if (b == 0) continue;
            boolean afterTo = i > 0 && (tok[i - 1].equals("to") || tok[i - 1].equals("in") || tok[i - 1].equals("into") || tok[i - 1].equals("as"));
            if (afterTo) target = b;
            else source = b;
        }
        if (target == 0) {
            // "hex of 255", "binary of 10": the only base word is the target
            if (source != 0) {
                target = source;
                source = 0;
            } else {
                return null;
            }
        }
        for (String t : tok) {
            if (baseOf(t) != 0) continue;
            if (t.matches("0x[0-9a-f]+")) { source = 16; value = t.substring(2); break; }
            if (t.matches("0b[01]+")) { source = 2; value = t.substring(2); break; }
            if (t.matches("0o[0-7]+")) { source = 8; value = t.substring(2); break; }
            if (t.matches("[0-9a-f]+") && !t.matches("(?:a|an|to|in|is|of|dec|bad|add|bed|fee|dad|cab|face|deaf|beef)") && value == null) value = t;
        }
        if (value == null) return null;
        if (source == 0) source = 10;
        if (source == target) return null;
        BigInteger n;
        try {
            n = new BigInteger(value, source);
        } catch (NumberFormatException e) {
            return null;
        }
        String out = n.toString(target).toUpperCase(Locale.ROOT);
        String shown = target == 16 ? "0x" + out : target == 2 ? "0b" + out : target == 8 ? "0o" + out : out;
        String said = target == 10 ? out : target == 2 ? Speak.groups(out, 4) : spaced(out);
        String from = source == 10 ? value : (source == 16 ? spaced(value.toUpperCase(Locale.ROOT)) : source == 2 ? Speak.groups(value, 4) : value);
        String written = target == 10 ? "" : " Written out: " + shown + ".";
        String writtenTa = target == 10 ? "" : " எழுத்தில்: " + shown + ".";
        return new Say(from + " in " + baseName(source) + " is " + said + " in " + baseName(target) + "." + written,
                baseNameTa(source) + " " + from + " என்பது " + baseNameTa(target) + " " + said + "." + writtenTa);
    }

    private static String spaced(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch).append(' ');
        return b.toString().trim();
    }

    /** The exact converted text for the notification, or "". */
    public static String baseLiteral(String command) {
        Say s = base(command);
        if (s == null) return "";
        Matcher m = Pattern.compile("Written out: (.*)\\.$").matcher(s.en);
        if (m.find()) return m.group(1);
        m = Pattern.compile(" is (\\d[\\d,]*) in decimal\\.$").matcher(s.en);
        return m.find() ? m.group(1).replace(",", "") : "";
    }

    // ------------------------------------------------------------------ epoch

    private static final Pattern EPOCH_NUM = Pattern.compile("\\b(\\d{9,13})\\b");

    /** "epoch 1700000000 to date": the date in India time and UTC. */
    public static Say epochToDate(String command) {
        Matcher m = EPOCH_NUM.matcher(command);
        if (!m.find()) return null;
        long v = Long.parseLong(m.group(1));
        boolean millis = m.group(1).length() >= 12;
        long seconds = millis ? v / 1000 : v;
        if (seconds < 0 || seconds > 32503680000L) return null;
        Instant at = Instant.ofEpochSecond(seconds);
        String ist = whenEn(at.atZone(IST)) + " India time";
        String utc = clock(at.atZone(ZoneId.of("UTC"))) + " UTC";
        String kind = millis ? "milliseconds" : "seconds";
        return new Say("That epoch in " + kind + " is " + ist + ", which is " + utc + ".",
                "அந்த epoch (" + (millis ? "மில்லி விநாடி" : "விநாடி") + ") என்பது இந்திய நேரப்படி " + whenEn(at.atZone(IST)) + "; UTC " + clock(at.atZone(ZoneId.of("UTC"))) + ".");
    }

    public static String epochLiteral(String command) {
        Matcher m = EPOCH_NUM.matcher(command);
        if (!m.find()) return "";
        long v = Long.parseLong(m.group(1));
        long seconds = m.group(1).length() >= 12 ? v / 1000 : v;
        return Instant.ofEpochSecond(seconds).atZone(IST).toLocalDateTime() + " IST";
    }

    public static String whenEn(ZonedDateTime t) {
        return t.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + t.getDayOfMonth() + " "
                + t.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + t.getYear() + ", " + clock(t);
    }

    public static String clock(ZonedDateTime t) {
        int h = t.getHour();
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return h12 + ":" + String.format(Locale.ROOT, "%02d", t.getMinute()) + (h < 12 ? " AM" : " PM");
    }

    public static Say nowEpoch(long nowMillis) {
        return new Say("The current epoch time is " + nowMillis / 1000 + " seconds, or " + nowMillis + " milliseconds.",
                "இப்போதைய epoch நேரம் " + nowMillis / 1000 + " விநாடி, அதாவது " + nowMillis + " மில்லி விநாடி.");
    }

    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};

    /** "epoch of 25 december 2026 at 9 am" or "epoch for tomorrow 9 am". Time zone: India. */
    public static Say dateToEpoch(String command, LocalDate today) {
        LocalDate d = DevDates.parse(command, today);
        if (d == null) {
            Matcher m = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)? (" + String.join("|", MONTHS) + ")(?: (\\d{4}))?\\b").matcher(command);
            Matcher m2 = Pattern.compile("\\b(" + String.join("|", MONTHS) + ") (\\d{1,2})(?:st|nd|rd|th)?(?:,? (\\d{4}))?\\b").matcher(command);
            try {
                if (m.find()) d = LocalDate.of(m.group(3) == null ? today.getYear() : Integer.parseInt(m.group(3)), indexOf(m.group(2)) + 1, Integer.parseInt(m.group(1)));
                else if (m2.find()) d = LocalDate.of(m2.group(3) == null ? today.getYear() : Integer.parseInt(m2.group(3)), indexOf(m2.group(1)) + 1, Integer.parseInt(m2.group(2)));
            } catch (RuntimeException e) {
                return null;
            }
        }
        if (d == null) return null;
        int[] hm = com.example.voiceassistant.utils.TimeParser.parseClockTime(command);
        LocalTime time = hm == null ? LocalTime.MIDNIGHT : LocalTime.of(hm[0], hm[1]);
        long sec = LocalDateTime.of(d, time).atZone(IST).toEpochSecond();
        return new Say("The epoch for " + whenEn(LocalDateTime.of(d, time).atZone(IST)) + " India time is " + sec + " seconds, or " + sec * 1000 + " milliseconds.",
                whenEn(LocalDateTime.of(d, time).atZone(IST)) + " இந்திய நேரத்துக்கான epoch " + sec + " விநாடி, அதாவது " + sec * 1000 + " மில்லி விநாடி.");
    }

    public static String epochOfLiteral(Say s) {
        Matcher m = Pattern.compile("is (\\d+) seconds").matcher(s.en);
        return m.find() ? m.group(1) : "";
    }

    private static int indexOf(String month) {
        for (int i = 0; i < MONTHS.length; i++) if (MONTHS[i].equals(month)) return i;
        return 0;
    }

    // ------------------------------------------------------------------ bytes

    private static final String[] UNITS = {"b", "kb", "mb", "gb", "tb", "pb"};

    private static int unitIndex(String w) {
        switch (w) {
            case "b": case "byte": case "bytes": return 0;
            case "kb": case "kilobyte": case "kilobytes": case "k": case "kib": return 1;
            case "mb": case "megabyte": case "megabytes": case "mib": return 2;
            case "gb": case "gigabyte": case "gigabytes": case "gib": return 3;
            case "tb": case "terabyte": case "terabytes": case "tib": return 4;
            case "pb": case "petabyte": case "petabytes": return 5;
            default: return -1;
        }
    }

    private static final Pattern UNIT_WORD = Pattern.compile("\\b(?:bytes?|kb|mb|gb|tb|pb|kib|mib|gib|tib|(?:kilo|mega|giga|tera|peta)bytes?)\\b");

    static boolean hasUnit(String command) {
        return UNIT_WORD.matcher(command).find();
    }

    /** "convert 2 gb to mb", "how many mb in 5 gb", "1500000 bytes in mb": 1024 per step. */
    public static Say bytes(String command) {
        String c = command.replace(",", "");
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(bytes?|kilobytes?|megabytes?|gigabytes?|terabytes?|petabytes?|kib|mib|gib|tib|kb|mb|gb|tb|pb|b)\\b").matcher(c);
        if (!m.find()) return null;
        int from = unitIndex(m.group(2));
        if (from < 0) return null;
        BigDecimal value = new BigDecimal(m.group(1));
        int to = -1;
        Matcher t = Pattern.compile("\\b(?:to|in|into|as)\\s+(bytes?|kilobytes?|megabytes?|gigabytes?|terabytes?|petabytes?|kib|mib|gib|tib|kb|mb|gb|tb|pb)\\b").matcher(c);
        if (t.find()) to = unitIndex(t.group(1));
        if (to < 0) {
            Matcher h = Pattern.compile("\\bhow many (bytes?|kilobytes?|megabytes?|gigabytes?|terabytes?|kb|mb|gb|tb|pb) (?:are |is )?(?:in|there in)\\b").matcher(c);
            if (h.find()) to = unitIndex(h.group(1));
        }
        if (to < 0 || to == from) return null;
        BigDecimal factor = new BigDecimal(BigInteger.valueOf(1024).pow(Math.abs(to - from)));
        BigDecimal out = to > from ? value.divide(factor, 6, RoundingMode.HALF_UP) : value.multiply(factor);
        String num = plain(out);
        return new Say(plain(value) + " " + UNITS[from].toUpperCase(Locale.ROOT) + " is " + num + " " + UNITS[to].toUpperCase(Locale.ROOT) + ", counting 1024 per step.",
                plain(value) + " " + UNITS[from].toUpperCase(Locale.ROOT) + " என்பது " + num + " " + UNITS[to].toUpperCase(Locale.ROOT) + ", ஒவ்வொரு படிக்கும் 1024 என கணக்கிட்டு.");
    }

    static String plain(BigDecimal d) {
        BigDecimal s = d.stripTrailingZeros();
        if (s.scale() < 0) s = s.setScale(0);
        if (s.scale() > 3) s = s.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
        String text = s.toPlainString();
        int dot = text.indexOf('.');
        String whole = dot < 0 ? text : text.substring(0, dot);
        String frac = dot < 0 ? "" : text.substring(dot);
        StringBuilder g = new StringBuilder();
        for (int i = 0; i < whole.length(); i++) {
            if (i > 0 && (whole.length() - i) % 3 == 0) g.append(',');
            g.append(whole.charAt(i));
        }
        return g + frac;
    }

    // ------------------------------------------------------------------ text encodings

    public static String base64Encode(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Null when the text is not valid base64 or not valid UTF-8 text. Padding and URL-safe letters are forgiven. */
    public static String base64Decode(String text) {
        String t = text.trim().replace(" ", "").replace('-', '+').replace('_', '/');
        while (t.endsWith("=")) t = t.substring(0, t.length() - 1);
        if (t.isEmpty() || !t.matches("[A-Za-z0-9+/]+") || t.length() % 4 == 1) return null;
        try {
            byte[] raw = Base64.getDecoder().decode(t + "====".substring(0, (4 - t.length() % 4) % 4));
            java.nio.charset.CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder();
            return dec.decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (java.nio.charset.CharacterCodingException | IllegalArgumentException e) {
            return null;
        }
    }

    public static String urlEncode(String text) {
        try {
            return java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (java.io.UnsupportedEncodingException e) {
            return null;
        }
    }

    public static String urlDecode(String text) {
        try {
            return java.net.URLDecoder.decode(text.replace("+", " "), "UTF-8");
        } catch (java.io.UnsupportedEncodingException | IllegalArgumentException e) {
            return null;
        }
    }

    public static String jsonEscape(String text) {
        StringBuilder sb = new StringBuilder();
        for (char ch : text.toCharArray()) {
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (ch < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
                    else sb.append(ch);
            }
        }
        return sb.toString();
    }

    public static String jsonUnescape(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch != '\\' || i + 1 >= text.length()) {
                sb.append(ch);
                continue;
            }
            char n = text.charAt(++i);
            switch (n) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (i + 4 < text.length() + 0 && text.substring(i + 1).length() >= 4) {
                        try {
                            sb.append((char) Integer.parseInt(text.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            return null;
                        }
                    } else {
                        return null;
                    }
                    break;
                default: sb.append(n);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ time zones

    private static final Map<String, String> ZONE_ABBR = new LinkedHashMap<>();

    static {
        ZONE_ABBR.put("ist", "Asia/Kolkata");
        ZONE_ABBR.put("india", "Asia/Kolkata");
        ZONE_ABBR.put("utc", "UTC");
        ZONE_ABBR.put("gmt", "UTC");
        ZONE_ABBR.put("pst", "America/Los_Angeles");
        ZONE_ABBR.put("pdt", "America/Los_Angeles");
        ZONE_ABBR.put("pt", "America/Los_Angeles");
        ZONE_ABBR.put("est", "America/New_York");
        ZONE_ABBR.put("edt", "America/New_York");
        ZONE_ABBR.put("et", "America/New_York");
        ZONE_ABBR.put("cst", "America/Chicago");
        ZONE_ABBR.put("cdt", "America/Chicago");
        ZONE_ABBR.put("mst", "America/Denver");
        ZONE_ABBR.put("mdt", "America/Denver");
        ZONE_ABBR.put("cet", "Europe/Paris");
        ZONE_ABBR.put("cest", "Europe/Paris");
        ZONE_ABBR.put("bst", "Europe/London");
        ZONE_ABBR.put("jst", "Asia/Tokyo");
        ZONE_ABBR.put("sgt", "Asia/Singapore");
        ZONE_ABBR.put("gst", "Asia/Dubai");
        ZONE_ABBR.put("aest", "Australia/Sydney");
        ZONE_ABBR.put("aedt", "Australia/Sydney");
    }

    /** Zone for an abbreviation or a place ("new york", "london"); null when unknown. */
    static ZoneId zone(String phrase, java.util.function.Function<String, String> placeLookup) {
        String p = phrase.trim().toLowerCase(Locale.ROOT).replaceAll("^(?:the )?", "").replaceAll("\\s+time$", "");
        String abbr = ZONE_ABBR.get(p);
        if (abbr != null) return ZoneId.of(abbr);
        if (placeLookup != null) {
            String z = placeLookup.apply(p);
            if (z != null) return ZoneId.of(z);
        }
        return null;
    }

    private static final Pattern ZONE_CONVERT = Pattern.compile(
            "(?:convert |what is |whats |what's |when is |when it is |if it is |it is |at )?(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|a m|p m)?|noon|midnight)\\s*(?:in |for |at |on )?([a-z ]+?)\\s+(?:to|in|into|is what time in|what time in|how much in|equals in)\\s+(?:the )?([a-z ]+?)(?:\\s+(?:time|please))?$");
    private static final Pattern ZONE_CONVERT2 = Pattern.compile(
            "(?:when (?:it is|it's|its) |if it is |if it's )(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|a m|p m)?)\\s+(?:in |at )?([a-z ]+?),? (?:what time (?:is it |will it be )?in|what is the time in|what's the time in) ([a-z ]+)$");

    /** "3 pm ist to est", "meeting at 10 am pst what time in india", "9 am in london to chennai". */
    public static Say zoneConvert(String command, LocalDate today, java.util.function.Function<String, String> placeLookup) {
        String c = command.replaceAll("\\b(?:the meeting is at|my meeting is at|meeting is at|meeting at|call at|standup at|stand up at|sync at|a meeting at|meeting|call|standup)\\b", " ").replaceAll("\\s+", " ").trim();
        String clockText = null;
        String fromText = null;
        String toText = null;
        Matcher m2 = ZONE_CONVERT2.matcher(c);
        Matcher m = ZONE_CONVERT.matcher(c);
        if (m2.find()) {
            clockText = m2.group(1);
            fromText = m2.group(2);
            toText = m2.group(3);
        } else if (m.find()) {
            clockText = m.group(1);
            fromText = m.group(2);
            toText = m.group(3);
        } else {
            Matcher m3 = Pattern.compile("(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|a m|p m)?)\\s+([a-z]{2,4})\\s+(?:what time )?(?:in|is what time in|to)\\s+([a-z ]+)$").matcher(c);
            if (!m3.find()) return null;
            clockText = m3.group(1);
            fromText = m3.group(2);
            toText = m3.group(3);
        }
        fromText = fromText.replaceAll("\\b(?:what|time|is|it|in|at)\\b", " ").trim();
        toText = toText.replaceAll("\\b(?:time|is|it|please)\\b", " ").trim();
        ZoneId from = zone(fromText, placeLookup);
        ZoneId to = zone(toText, placeLookup);
        if (from == null || to == null) return null;
        int[] hm = clockOf(clockText);
        if (hm == null) return null;
        ZonedDateTime src = ZonedDateTime.of(today, LocalTime.of(hm[0], hm[1]), from);
        ZonedDateTime dst = src.withZoneSameInstant(to);
        long dayShift = dst.toLocalDate().toEpochDay() - src.toLocalDate().toEpochDay();
        String day = dayShift == 0 ? "" : dayShift > 0 ? " the next day" : " the previous day";
        String dayTa = dayShift == 0 ? "" : dayShift > 0 ? " மறுநாள்" : " முந்தைய நாள்";
        String f = zoneLabel(fromText);
        String t = zoneLabel(toText);
        return new Say(clock(src) + " in " + f + " is " + clock(dst) + day + " in " + t + ".",
                f + " நேரப்படி " + clock(src) + " என்பது " + t + " நேரப்படி" + dayTa + " " + clock(dst) + ".");
    }

    private static String zoneLabel(String text) {
        String t = text.trim();
        if (t.length() <= 4 && ZONE_ABBR.containsKey(t)) return t.toUpperCase(Locale.ROOT);
        StringBuilder b = new StringBuilder();
        for (String w : t.split(" ")) if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return b.toString().trim();
    }

    private static int[] clockOf(String text) {
        String t = text.trim().replace("a m", "am").replace("p m", "pm").replaceAll("\\s+", "");
        if (t.equals("noon")) return new int[] {12, 0};
        if (t.equals("midnight")) return new int[] {0, 0};
        Matcher m = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?(am|pm)?$").matcher(t);
        if (!m.find()) return null;
        int h = Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (min > 59) return null;
        String ap = m.group(3);
        if (ap == null) {
            if (h > 23) return null;
            return new int[] {h, min};
        }
        if (h < 1 || h > 12) return null;
        if (ap.equals("pm") && h != 12) h += 12;
        if (ap.equals("am") && h == 12) h = 0;
        return new int[] {h, min};
    }

    // ------------------------------------------------------------------ sprint

    private static final Pattern SPRINT_OF = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:out of|of|over|/)\\s*(\\d+(?:\\.\\d+)?)(?:\\s*(?:story )?(?:points?|pts|tickets?|stories|tasks?|items?|issues?))?");
    private static final Pattern SPRINT_DAY = Pattern.compile("\\bday (\\d+) (?:out of|of) (?:a |the )?(\\d+)(?: day)?");

    /** "sprint progress 12 of 20 points", with optional "day 6 of 10": the percentage and the pace. */
    public static Say sprint(String command) {
        String c = command.replace(",", "");
        Integer day = null;
        Integer length = null;
        Matcher d = SPRINT_DAY.matcher(c);
        if (d.find()) {
            day = Integer.parseInt(d.group(1));
            length = Integer.parseInt(d.group(2));
            c = c.substring(0, d.start()) + " " + c.substring(d.end());
        }
        Matcher m = SPRINT_OF.matcher(c);
        if (!m.find()) return null;
        double done = Double.parseDouble(m.group(1));
        double total = Double.parseDouble(m.group(2));
        if (total <= 0 || done > total * 10) return null;
        double pct = done / total * 100.0;
        String p = pct == Math.rint(pct) ? String.valueOf((int) pct) : String.format(Locale.ROOT, "%.1f", pct);
        String en = "Your sprint is " + p + " percent done: " + num(done) + " of " + num(total) + ".";
        String ta = "உங்கள் sprint " + p + " சதவீதம் முடிந்துள்ளது: " + num(total) + "-இல் " + num(done) + ".";
        if (day != null && length != null && length > 0 && day <= length) {
            double expected = day * 100.0 / length;
            String e = String.format(Locale.ROOT, "%.0f", expected);
            if (pct + 5 < expected) {
                en += " By day " + day + " of " + length + " you would expect about " + e + " percent, so you are a little behind.";
                ta += " " + length + " நாளில் " + day + "-ஆம் நாளுக்கு சுமார் " + e + " சதவீதம் எதிர்பார்க்கலாம்; நீங்கள் சற்று பின்தங்கியுள்ளீர்கள்.";
            } else if (pct > expected + 5) {
                en += " By day " + day + " of " + length + " you would expect about " + e + " percent, so you are ahead.";
                ta += " " + length + " நாளில் " + day + "-ஆம் நாளுக்கு சுமார் " + e + " சதவீதம் எதிர்பார்க்கலாம்; நீங்கள் முன்னணியில் உள்ளீர்கள்.";
            } else {
                en += " That matches the pace for day " + day + " of " + length + ", so you are on track.";
                ta += " " + length + " நாளில் " + day + "-ஆம் நாளின் வேகத்துக்கு சரியாக உள்ளது; சரியான பாதையில் இருக்கிறீர்கள்.";
            }
        }
        return new Say(en, ta);
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    static String dayName(DayOfWeek d) {
        return d.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }
}
