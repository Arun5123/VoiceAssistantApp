package com.example.voiceassistant.features.shop;

import java.util.regex.Pattern;

/**
 * Writes a {@link Node} tree as a uiautomator-style XML dump (the format the parser tests load), with personal data scrubbed:
 * e-mails, phone numbers, PIN codes, long card / account numbers, the delivery name and address, and anything typed in a
 * field other than a search box. Used by the debug "capture the shop screen" command and by the adb capture script, so a
 * fixture never carries the user's details. Pure Java.
 */
public final class ScreenDump {
    private ScreenDump() {}

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<![0-9₹,.])(?:\\d[ -]?){12,19}(?![0-9])");
    private static final Pattern PHONE = Pattern.compile("(?<![0-9₹,.])(?:\\+?91[ -]?)?[6-9]\\d{4}[ -]?\\d{5}(?![0-9])");
    private static final Pattern PIN = Pattern.compile("(?<![0-9₹,.])[1-9]\\d{2} ?\\d{3}(?![0-9,.])");
    /** Lines that carry who / where the user is. */
    private static final Pattern PLACE_LINE = Pattern.compile("(?i)^(?:deliver(?:ing)? to|delivery to)\\b.*|^(?:home|work|other)\\s*[-–:,]\\s*\\S.*|^(?:hi|hello|hey|welcome)(?: back)?,? [a-z]+!?$|.*\\b(?:colony|nagar|street|road|apartment|flat no|house no|layout|tamil nadu)\\b.*");
    /** View ids that hold the address, the account or the user's name. */
    private static final Pattern PRIVATE_ID = Pattern.compile("(?i).*(?:location|address|addr|user_?name|profile|account|pincode|deliver_to|greeting).*");

    /** One line with personal data replaced by [email], [phone], [pin], [number] or [redacted]. */
    public static String redact(String s, String id, boolean editable) {
        if (s == null || s.isEmpty()) return "";
        if (id != null && PRIVATE_ID.matcher(id).matches()) return "[redacted]";
        if (editable && (id == null || !id.toLowerCase(java.util.Locale.ROOT).contains("search")) && !s.matches("(?i)search.*|.*\\.\\.\\.$")) return "[typed]";
        if (PLACE_LINE.matcher(s.trim()).matches()) return "[redacted]";
        String t = EMAIL.matcher(s).replaceAll("[email]");
        t = LONG_NUMBER.matcher(t).replaceAll("[number]");
        t = PHONE.matcher(t).replaceAll("[phone]");
        t = PIN.matcher(t).replaceAll("[pin]");
        return t;
    }

    /** The whole tree as XML, redacted. {@code pkg} becomes each node's package attribute. */
    public static String xml(Node root, String pkg) {
        StringBuilder b = new StringBuilder("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=\"0\">");
        if (root != null) node(b, root, pkg, 0);
        return b.append("</hierarchy>").toString();
    }

    private static void node(StringBuilder b, Node n, String pkg, int depth) {
        String fullId = n.id.isEmpty() ? "" : pkg + ":id/" + n.id;
        b.append("<node text=\"").append(esc(redact(n.text, n.id, n.editable)))
                .append("\" resource-id=\"").append(esc(fullId))
                .append("\" class=\"").append(esc(n.cls))
                .append("\" package=\"").append(esc(pkg))
                .append("\" content-desc=\"").append(esc(redact(n.desc, n.id, false)))
                .append("\" clickable=\"").append(n.clickable)
                .append("\" scrollable=\"").append(n.scrollable)
                .append("\" bounds=\"[").append(n.left).append(',').append(n.top).append("][").append(n.right).append(',').append(n.bottom).append("]\">");
        if (depth < 60) for (Node c : n.children) node(b, c, pkg, depth + 1);
        b.append("</node>");
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                default:
                    if (ch < 0x20 && ch != '\n' && ch != '\t') b.append(' ');
                    else b.append(ch);
            }
        }
        return b.toString();
    }
}
