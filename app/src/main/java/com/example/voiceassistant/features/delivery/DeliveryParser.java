package com.example.voiceassistant.features.delivery;

import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.ledger.SmsClassifier;
import com.example.voiceassistant.features.sms.SmsParser;

import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One message to one order's state, or null when it isn't about an order. Courier, item, order id and the status words come
 * from {@link SmsParser#delivery} (the same rules the SMS feature uses); this adds the expected day, the delivery OTP, cancel /
 * return words and the tracking link. Pure.
 */
public final class DeliveryParser {
    private DeliveryParser() {}

    private static final Pattern OTP_WORD = Pattern.compile("(?i)\\botp\\b|\\bdelivery (?:code|pin)\\b|\\bone[- ]time password\\b");
    private static final Pattern DIGITS = Pattern.compile("\\b(\\d{4,6})\\b");
    private static final Pattern OTP_BEFORE = Pattern.compile("(?i)\\b(\\d{4,6})\\s+(?:is|as)\\s+(?:your\\s+)?(?:delivery\\s+)?(?:otp|code|pin)\\b");
    private static final Pattern MONEY_BEFORE = Pattern.compile("(?i)(?:rs\\.?|inr|₹)\\s*$");
    private static final Pattern LINK = Pattern.compile("https?://[^\\s)\\]>\"']+");
    private static final Pattern PROMO = Pattern.compile("(?i)\\b(?:sale|offer|off on|flat \\d+|deals?|shop now|hurry|coupon|cashback|discount|% off)\\b");
    private static final Pattern CANCELLED = Pattern.compile("(?i)\\b(?:order (?:is |has been |was )?cancel\\w*|cancell?ed|cancellation)\\b");
    private static final Pattern RETURNED = Pattern.compile("(?i)\\b(?:return (?:initiated|requested|pick ?up|has been)|pick ?up (?:scheduled|initiated)|returned to (?:seller|sender))\\b");

    /** The order this message is about, or null. {@code tz} is the phone's zone (for "tomorrow", weekdays and dates). */
    public static DeliveryItem parse(DeliveryMessage m, TimeZone tz) {
        if (m == null || m.body.trim().isEmpty()) return null;
        try {
            SmsParser.Delivery d = SmsParser.delivery(m.sender, m.body);
            if (d == null && (CANCELLED.matcher(m.body).find() || RETURNED.matcher(m.body).find())) {
                // A cancellation has no status word SmsParser knows; it still names the shop. The marker word only
                // lets SmsParser find the shop and order id, and the status below is set from the cancel words.
                d = SmsParser.delivery(m.sender, m.body + " shipped");
            }
            if (d == null) return null;
            DeliveryItem.Status status = status(m.body, d.status);
            boolean promoOnly = PROMO.matcher(m.body).find() && d.orderId.isEmpty()
                    && (status == DeliveryItem.Status.ORDERED || status == DeliveryItem.Status.SHIPPED);
            if (promoOnly) return null; // "Big sale on Flipkart, shop now" with a shipping word is an ad
            int expected = DeliveryDates.expected(m.body, m.at, tz);
            return new DeliveryItem(displayApp(d.shop), d.item, d.orderId, status, expected, otp(m.body), link(m.body), m.source, m.at);
        } catch (RuntimeException e) {
            return null; // a message that doesn't parse is just not an order
        }
    }

    /** SmsParser title-cases the shop ("Dtdc"); the few names written in capitals are put back. */
    static String displayApp(String shop) {
        if (shop == null) return "";
        return shop.equalsIgnoreCase("Dtdc") ? "DTDC" : shop;
    }

    static DeliveryItem.Status status(String body, String smsStatus) {
        if (CANCELLED.matcher(body).find()) return DeliveryItem.Status.CANCELLED;
        if (RETURNED.matcher(body).find()) return DeliveryItem.Status.RETURNED;
        if (smsStatus == null) return DeliveryItem.Status.ORDERED;
        switch (smsStatus) {
            case "out for delivery": return DeliveryItem.Status.OUT_FOR_DELIVERY;
            case "delivered": return DeliveryItem.Status.DELIVERED;
            case "delivery failed": return DeliveryItem.Status.FAILED;
            case "shipped":
            case "arriving": return DeliveryItem.Status.SHIPPED;
            default: return DeliveryItem.Status.ORDERED;
        }
    }

    /**
     * Whether an SMS is worth reading as an order: the ledger's classifier says delivery (or a code for one), or at least
     * not an advert, spam or a friend's text. Promotions are never orders.
     */
    public static boolean smsCandidate(String sender, String body, long at) {
        if (body == null || body.trim().isEmpty()) return false;
        try {
            Parsed.Kind kind = SmsClassifier.classify(sender, body, at).kind;
            return kind == Parsed.Kind.DELIVERY || kind == Parsed.Kind.OTP || kind == Parsed.Kind.OTHER;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The delivery OTP digits ("4821"), or "" when the message has none. Amounts ("Rs 12345") are not codes. */
    public static String otp(String body) {
        if (body == null) return "";
        Matcher before = OTP_BEFORE.matcher(body);
        if (before.find()) return before.group(1);
        Matcher word = OTP_WORD.matcher(body);
        while (word.find()) {
            int from = word.end();
            String after = body.substring(from, Math.min(body.length(), from + 40));
            Matcher digits = DIGITS.matcher(after);
            while (digits.find()) {
                int at = from + digits.start(1);
                String lead = body.substring(Math.max(0, at - 5), at);
                if (!MONEY_BEFORE.matcher(lead).find()) return digits.group(1);
            }
        }
        return "";
    }

    /** The first tracking link, without the punctuation that ends a sentence; "" when none. */
    public static String link(String body) {
        Matcher m = LINK.matcher(body == null ? "" : body);
        return m.find() ? m.group().replaceAll("[.,;:]+$", "") : "";
    }
}
