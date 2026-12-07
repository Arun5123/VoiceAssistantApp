package com.example.voiceassistant.features.vision;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What a QR/barcode contains, worked out from its raw text (pure Java, unit-tested). We parse the
 * raw value ourselves rather than trusting the scanner's typed fields, so UPI and Indian product
 * codes are handled the same way on every phone.
 */
public final class ScannedCode {

    public enum Kind { URL, UPI, WIFI, CONTACT, PHONE, EMAIL, SMS, GEO, PRODUCT, TEXT }

    public final Kind kind;
    public final String raw;
    /** Kind-specific fields: url, host, payee, vpa, amount, note, ssid, password, security, hidden, name, phone, email, org, number, body, lat, lon. */
    public final Map<String, String> fields;

    private ScannedCode(Kind kind, String raw, Map<String, String> fields) {
        this.kind = kind;
        this.raw = raw;
        this.fields = fields;
    }

    public String get(String key) {
        String v = fields.get(key);
        return v == null ? "" : v;
    }

    public static ScannedCode parse(String raw) {
        String s = raw == null ? "" : raw.trim();
        String lower = s.toLowerCase(Locale.ROOT);
        Map<String, String> f = new LinkedHashMap<>();

        if (lower.startsWith("upi://")) {
            Map<String, String> q = query(s);
            put(f, "vpa", q.get("pa"));
            put(f, "payee", q.get("pn"));
            put(f, "amount", q.get("am"));
            put(f, "note", q.get("tn"));
            return new ScannedCode(Kind.UPI, s, f);
        }
        if (lower.startsWith("wifi:")) {
            Map<String, String> w = meFields(s.substring(5));
            put(f, "ssid", w.get("S"));
            put(f, "password", w.get("P"));
            String t = w.get("T");
            put(f, "security", t == null || t.equalsIgnoreCase("nopass") ? "" : t.toUpperCase(Locale.ROOT));
            put(f, "hidden", "true".equalsIgnoreCase(w.get("H")) ? "true" : "");
            return new ScannedCode(Kind.WIFI, s, f);
        }
        if (lower.startsWith("begin:vcard")) {
            parseVCard(s, f);
            return new ScannedCode(Kind.CONTACT, s, f);
        }
        if (lower.startsWith("mecard:")) {
            Map<String, String> m = meFields(s.substring(7));
            String n = m.get("N");
            if (n != null && n.contains(",")) {
                // MECARD names are "Last,First".
                String[] parts = n.split(",", 2);
                n = (parts[1].trim() + " " + parts[0].trim()).trim();
            }
            put(f, "name", n);
            put(f, "phone", m.get("TEL"));
            put(f, "email", m.get("EMAIL"));
            put(f, "org", m.get("ORG"));
            return new ScannedCode(Kind.CONTACT, s, f);
        }
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
            String url = lower.startsWith("www.") ? "https://" + s : s;
            put(f, "url", url);
            put(f, "host", host(url));
            return new ScannedCode(Kind.URL, s, f);
        }
        if (lower.startsWith("tel:")) {
            put(f, "number", s.substring(4).trim());
            return new ScannedCode(Kind.PHONE, s, f);
        }
        if (lower.startsWith("mailto:")) {
            String addr = s.substring(7);
            int q = addr.indexOf('?');
            // '+' is a real character in addresses (name+tag@...), not a space.
            put(f, "email", decode((q >= 0 ? addr.substring(0, q) : addr).replace("+", "%2B")));
            return new ScannedCode(Kind.EMAIL, s, f);
        }
        if (lower.startsWith("matmsg:")) {
            Map<String, String> m = meFields(s.substring(7));
            put(f, "email", m.get("TO"));
            return new ScannedCode(Kind.EMAIL, s, f);
        }
        if (lower.startsWith("smsto:") || lower.startsWith("sms:")) {
            String rest = s.substring(s.indexOf(':') + 1);
            int colon = rest.indexOf(':');
            String number = colon >= 0 ? rest.substring(0, colon) : rest;
            int q = number.indexOf('?');
            if (q >= 0) number = number.substring(0, q);
            put(f, "number", number.trim());
            put(f, "body", colon >= 0 ? rest.substring(colon + 1).trim() : "");
            return new ScannedCode(Kind.SMS, s, f);
        }
        if (lower.startsWith("geo:")) {
            String coords = s.substring(4);
            int q = coords.indexOf('?');
            if (q >= 0) coords = coords.substring(0, q);
            String[] p = coords.split(",");
            if (p.length >= 2) {
                put(f, "lat", p[0].trim());
                put(f, "lon", p[1].trim());
            }
            return new ScannedCode(Kind.GEO, s, f);
        }
        if (s.matches("\\d{8}|\\d{12,14}")) {
            put(f, "number", s);
            return new ScannedCode(Kind.PRODUCT, s, f);
        }
        if (s.matches("\\+?\\d[\\d -]{8,14}\\d") && s.replaceAll("\\D", "").length() >= 10
                && s.replaceAll("\\D", "").length() <= 13 && (s.startsWith("+") || s.contains(" ") || s.contains("-"))) {
            put(f, "number", s);
            return new ScannedCode(Kind.PHONE, s, f);
        }
        return new ScannedCode(Kind.TEXT, s, f);
    }

    /** One spoken sentence or two about the code, in the reply language. */
    public String speech(boolean tamil) {
        switch (kind) {
            case URL:
                return tamil ? "இது " + get("host") + " இணையதளத்தின் இணைப்பு. திறக்க Open பொத்தானை அழுத்துங்கள்."
                        : "It's a link to " + get("host") + ". Tap Open to visit it.";
            case UPI: {
                String who = !get("payee").isEmpty() ? get("payee") : get("vpa");
                String amount = amountWords(get("amount"));
                if (tamil) {
                    return "இது " + who + " க்கான UPI பணம் செலுத்தும் குறியீடு"
                            + (amount.isEmpty() ? "" : ", தொகை " + amount + " ரூபாய்")
                            + ". பணம் செலுத்த விரும்பினால் Pay with UPI app பொத்தானை அழுத்துங்கள். நான் தானாக எதையும் செலுத்த மாட்டேன்.";
                }
                return "This is a UPI payment code for " + who
                        + (amount.isEmpty() ? "" : ", for " + amount + " rupees")
                        + ". If you want to pay, tap Pay with UPI app. I never pay anything by myself.";
            }
            case WIFI: {
                boolean open = get("password").isEmpty();
                if (tamil) {
                    return "இது " + get("ssid") + " என்ற வைஃபை நெட்வொர்க்கின் குறியீடு. "
                            + (open ? "இதற்கு கடவுச்சொல் தேவையில்லை." : "கடவுச்சொல் திரையில் உள்ளது.");
                }
                return "This is a Wi-Fi code for the network " + get("ssid") + ". "
                        + (open ? "It's an open network with no password." : "The password is on the screen.");
            }
            case CONTACT: {
                String name = !get("name").isEmpty() ? get("name") : (tamil ? "ஒருவர்" : "someone");
                return tamil ? "இது " + name + " அவர்களின் தொடர்பு அட்டை. சேமிக்க Save contact பொத்தானை அழுத்துங்கள்."
                        : "This is a contact card for " + name + ". Tap Save contact to add it.";
            }
            case PHONE:
                return tamil ? "இது ஒரு தொலைபேசி எண்: " + digitsSpoken(get("number")) + "."
                        : "It's a phone number: " + digitsSpoken(get("number")) + ".";
            case EMAIL:
                return tamil ? "இது ஒரு மின்னஞ்சல் முகவரி: " + get("email") + "."
                        : "It's an email address: " + get("email") + ".";
            case SMS:
                return tamil ? "இது " + digitsSpoken(get("number")) + " எண்ணுக்கு SMS எழுதும் குறியீடு. நான் எதையும் அனுப்ப மாட்டேன்."
                        : "It's a code to text " + digitsSpoken(get("number")) + ". I won't send anything myself.";
            case GEO:
                return tamil ? "இது ஒரு வரைபட இருப்பிடம். பார்க்க Open அழுத்துங்கள்."
                        : "It's a map location. Tap Open to see it on the map.";
            case PRODUCT:
                return tamil ? "இது ஒரு பொருளின் பார்கோடு, எண் " + digitsSpoken(get("number")) + "."
                        : "It's a product barcode, number " + digitsSpoken(get("number")) + ".";
            default: {
                String text = raw.length() > 300 ? raw.substring(0, 300) + "…" : raw;
                return tamil ? "குறியீட்டில் இருப்பது: " + text : "The code says: " + text;
            }
        }
    }

    /** Multi-line text for the screen. */
    public String display() {
        switch (kind) {
            case URL: return "Link\n" + get("url");
            case UPI: {
                StringBuilder b = new StringBuilder("UPI payment\n");
                if (!get("payee").isEmpty()) b.append("Pay to: ").append(get("payee")).append('\n');
                if (!get("vpa").isEmpty()) b.append("UPI ID: ").append(get("vpa")).append('\n');
                if (!get("amount").isEmpty()) b.append("Amount: ₹").append(get("amount")).append('\n');
                if (!get("note").isEmpty()) b.append("Note: ").append(get("note")).append('\n');
                return b.toString().trim();
            }
            case WIFI:
                return "Wi-Fi network\nName: " + get("ssid")
                        + "\nPassword: " + (get("password").isEmpty() ? "(none)" : get("password"))
                        + "\nSecurity: " + (get("security").isEmpty() ? "Open" : get("security"))
                        + (get("hidden").isEmpty() ? "" : "\nHidden network");
            case CONTACT: {
                StringBuilder b = new StringBuilder("Contact\n");
                if (!get("name").isEmpty()) b.append(get("name")).append('\n');
                if (!get("phone").isEmpty()) b.append("Phone: ").append(get("phone")).append('\n');
                if (!get("email").isEmpty()) b.append("Email: ").append(get("email")).append('\n');
                if (!get("org").isEmpty()) b.append("Company: ").append(get("org")).append('\n');
                return b.toString().trim();
            }
            case PHONE: return "Phone number\n" + get("number");
            case EMAIL: return "Email address\n" + get("email");
            case SMS: return "SMS to " + get("number") + (get("body").isEmpty() ? "" : "\n\"" + get("body") + "\"");
            case GEO: return "Location\n" + get("lat") + ", " + get("lon");
            case PRODUCT: return "Product barcode\n" + get("number");
            default: return raw;
        }
    }

    // ---- helpers ----

    /** "199.00" -> "199", "50.5" -> "50.50"; "" when missing or not a number. */
    static String amountWords(String am) {
        if (am == null || am.isEmpty()) return "";
        try {
            double v = Double.parseDouble(am.trim());
            if (v <= 0) return "";
            if (v == Math.rint(v)) return String.valueOf((long) v);
            return String.format(Locale.ROOT, "%.2f", v);
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** Digits spaced out so the voice says "9 8 4 ..." instead of "nine billion". */
    static String digitsSpoken(String number) {
        String d = number.replaceAll("[^0-9+]", "");
        StringBuilder b = new StringBuilder();
        for (char ch : d.toCharArray()) {
            if (b.length() > 0) b.append(' ');
            b.append(ch == '+' ? "plus" : String.valueOf(ch));
        }
        return b.toString();
    }

    static String host(String url) {
        String h = url.replaceFirst("(?i)^[a-z][a-z0-9+.-]*://", "");
        int end = h.length();
        for (char ch : new char[]{'/', '?', '#', ':'}) {
            int i = h.indexOf(ch);
            if (i >= 0 && i < end) end = i;
        }
        h = h.substring(0, end);
        int at = h.lastIndexOf('@');
        if (at >= 0) h = h.substring(at + 1);
        return h.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
    }

    private static Map<String, String> query(String uri) {
        Map<String, String> out = new LinkedHashMap<>();
        int q = uri.indexOf('?');
        if (q < 0) return out;
        for (String pair : uri.substring(q + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String key = pair.substring(0, eq).toLowerCase(Locale.ROOT);
            if (!out.containsKey(key)) out.put(key, decode(pair.substring(eq + 1)));
        }
        return out;
    }

    /** Fields of the "K:value;K:value;;" format used by WIFI:, MECARD: and MATMSG:, with \ escapes. */
    static Map<String, String> meFields(String body) {
        Map<String, String> out = new LinkedHashMap<>();
        StringBuilder cur = new StringBuilder();
        boolean escaped = false;
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (char ch : body.toCharArray()) {
            if (escaped) {
                cur.append(ch);
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == ';') {
                parts.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        if (cur.length() > 0) parts.add(cur.toString());
        for (String p : parts) {
            int colon = p.indexOf(':');
            if (colon <= 0) continue;
            String key = p.substring(0, colon).trim().toUpperCase(Locale.ROOT);
            if (!out.containsKey(key)) out.put(key, p.substring(colon + 1));
        }
        return out;
    }

    private static void parseVCard(String s, Map<String, String> f) {
        // Unfold continuation lines (RFC 6350: a line starting with a space continues the previous one).
        String unfolded = s.replace("\r\n", "\n").replace('\r', '\n').replaceAll("\n[ \t]", "");
        String structuredName = null;
        for (String line : unfolded.split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String key = line.substring(0, colon);
            String value = line.substring(colon + 1).trim().replace("\\,", ",").replace("\\;", ";");
            int semi = key.indexOf(';');
            String name = (semi >= 0 ? key.substring(0, semi) : key).toUpperCase(Locale.ROOT);
            int dot = name.indexOf('.');
            if (dot >= 0) name = name.substring(dot + 1); // "item1.TEL"
            switch (name) {
                case "FN": put(f, "name", value); break;
                case "N": structuredName = value; break;
                case "TEL": if (!f.containsKey("phone")) put(f, "phone", value.replaceFirst("(?i)^tel:", "")); break;
                case "EMAIL": if (!f.containsKey("email")) put(f, "email", value); break;
                case "ORG": put(f, "org", value.replace(';', ' ').trim()); break;
                default: break;
            }
        }
        if (!f.containsKey("name") && structuredName != null) {
            String[] p = structuredName.split(";", -1);
            String first = p.length > 1 ? p[1].trim() : "";
            String full = (first + " " + p[0].trim()).trim();
            put(f, "name", full);
        }
    }

    private static void put(Map<String, String> f, String key, String value) {
        if (value != null && !value.trim().isEmpty()) f.put(key, value.trim());
    }

    private static String decode(String s) {
        try {
            // '+' means a space in UPI names ("pn=Ravi+Stores"); a stray '%' falls back to the raw text.
            return URLDecoder.decode(s, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return s;
        }
    }
}
