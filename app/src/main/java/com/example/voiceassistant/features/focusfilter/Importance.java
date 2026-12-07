package com.example.voiceassistant.features.focusfilter;

import com.example.voiceassistant.features.sms.SmsParser;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sorts an incoming notification into what matters while the user is busy and what can wait.
 *
 * <p>Important: saved contacts, OTPs, bank debits/credits, calendar alerts, emails from real people,
 * missed calls from contacts. Urgent (said at once): the same caller twice in ten minutes, or a
 * contact writing "urgent", "emergency", "call me now". Held: promotions, group chats, unknown
 * business senders and everything else.
 *
 * <p>The promo and OTP rules follow features.inbox.SenderClassifier and features.comms.OtpExtractor,
 * which are package-private there; a compact copy is kept here (see the batch-9 report for making
 * them public and calling them instead).
 */
public final class Importance {
    private Importance() {}

    public enum Level { URGENT, IMPORTANT, HOLD }

    public enum Kind { PERSON, EMAIL, OTP, BANK, CALENDAR, MISSED_CALL, REPEAT_CALL, GROUP, PROMO, OTHER }

    /** Who is a saved contact (by name as the app shows it, or by number). */
    public interface Book {
        boolean isContact(String sender);
    }

    /** No contacts known (no permission yet). */
    public static final Book NO_CONTACTS = s -> false;

    public static final class Verdict {
        public final Kind kind;
        public final Level level;

        Verdict(Kind kind, Level level) {
            this.kind = kind;
            this.level = level;
        }
    }

    private static final Set<String> CALENDAR_APPS = new HashSet<>(Arrays.asList(
            "com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar",
            "com.samsung.android.app.reminder", "com.google.android.apps.tasks"));
    private static final Set<String> EMAIL_APPS = new HashSet<>(Arrays.asList(
            "com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider",
            "com.yahoo.mobile.client.android.mail"));

    private static final Pattern OTP_WORD = Pattern.compile(
            "(?i)(\\botp\\b|one[ -]?time[ -]?(?:password|pass ?code|pin)|verification|\\bverify\\b|pass ?code|\\bcode\\b"
                    + "|security code|login code|authenticat|ஓடிபி|சரிபார்ப்பு)");
    private static final Pattern OTP_NUMBER = Pattern.compile("(?<![0-9₹$])(?<!rs\\.? ?)(?<!inr ?)\\b\\d{4,8}\\b(?![0-9%])",
            Pattern.CASE_INSENSITIVE);

    /** Contacts saying it can't wait. */
    private static final Pattern URGENT_WORDS = Pattern.compile(
            "(?i)\\b(?:urgent|urgently|emergency|asap|immediately|call me (?:now|back now|right now|urgently|asap)"
                    + "|pick up|hospital|accident)\\b|அவசரம்|உடனே");

    /** SMS sender IDs like "VM-HDFCBK", "AD-AMAZON-S", short codes like "56767". */
    private static final Pattern SMS_HEADER = Pattern.compile("^(?:[A-Z]{2}-[A-Z0-9]{3,9}(?:-[A-Z])?|\\d{5,6}|[A-Z]{6})$");

    private static final Pattern PROMO_TEXT = Pattern.compile(
            "(?i)\\b\\d{1,2}\\s?%\\s?(?:off|discount|cashback)|\\b(?:sale|offer|offers|deal|deals|coupon|promo ?code|voucher"
                    + "|cash ?back|discount|unsubscribe|shop now|buy now|order now|limited time|hurry|last chance|free delivery"
                    + "|exclusive|subscribe|newsletter|webinar|win a|lucky draw|pre-approved|loan offer|credit limit)\\b"
                    + "|\\b(?:bit\\.ly|tinyurl\\.com|https?://|www\\.)");

    private static final Set<String> BUSINESS_WORDS = new HashSet<>(Arrays.asList(
            "bank", "official", "care", "support", "services", "service", "ltd", "limited", "pvt", "inc", "store", "stores",
            "shop", "mart", "offers", "deals", "rewards", "alerts", "updates", "notifications", "news", "team", "noreply",
            "no-reply", "info", "marketing", "promotions", "newsletter", "digest", "insurance", "finance", "hospital", "clinic",
            "pharmacy", "academy", "jobs", "careers", "billing", "accounts", "security", "community", "club", "silks", "textiles",
            "sarees", "jewellers", "jewellery", "traders", "enterprises", "agencies", "motors", "travels", "foods", "bakery",
            "restaurant", "labs", "diagnostics", "medicals", "opticals", "collections", "fashions", "showroom", "realty"));
    private static final Set<String> BRANDS = new HashSet<>(Arrays.asList(
            "zomato", "swiggy", "blinkit", "zepto", "bigbasket", "myntra", "ajio", "nykaa", "meesho", "flipkart", "amazon",
            "jio", "airtel", "vodafone", "bsnl", "paytm", "phonepe", "gpay", "cred", "hdfc", "icici", "sbi", "axis", "kotak",
            "makemytrip", "goibibo", "redbus", "irctc", "uber", "ola", "rapido", "bookmyshow", "dominos", "kfc", "netflix",
            "hotstar", "spotify", "truecaller", "google", "youtube", "linkedin", "facebook", "instagram", "microsoft", "apple",
            "samsung", "github", "slack", "zoom", "naukri", "olx", "lic", "policybazaar", "zerodha", "groww", "upstox"));

    /** Classifies one message notification. */
    public static Verdict classify(String app, String sender, String text, boolean group, Book book) {
        String pkg = app == null ? "" : app;
        String who = sender == null ? "" : sender.trim();
        String body = text == null ? "" : text;
        Book contacts = book == null ? NO_CONTACTS : book;
        if (CALENDAR_APPS.contains(pkg)) return new Verdict(Kind.CALENDAR, Level.IMPORTANT);
        if (group) return new Verdict(Kind.GROUP, Level.HOLD);
        boolean contact = !who.isEmpty() && contacts.isContact(who);
        if (contact && !EMAIL_APPS.contains(pkg)) {
            return new Verdict(Kind.PERSON, URGENT_WORDS.matcher(body).find() ? Level.URGENT : Level.IMPORTANT);
        }
        if (isOtp(body)) return new Verdict(Kind.OTP, Level.IMPORTANT);
        if (SmsParser.transaction(who, body) != null) return new Verdict(Kind.BANK, Level.IMPORTANT);
        if (EMAIL_APPS.contains(pkg)) {
            if (contact) return new Verdict(Kind.EMAIL, Level.IMPORTANT);
            return looksLikePerson(who) && !PROMO_TEXT.matcher(body).find()
                    ? new Verdict(Kind.EMAIL, Level.IMPORTANT) : new Verdict(Kind.PROMO, Level.HOLD);
        }
        if (SMS_HEADER.matcher(who).matches() || isBusiness(who) || PROMO_TEXT.matcher(body).find()) {
            return new Verdict(Kind.PROMO, Level.HOLD);
        }
        return new Verdict(Kind.OTHER, Level.HOLD);
    }

    /** A missed call: from a contact it matters, twice in ten minutes it's urgent, unknown numbers wait. */
    public static Verdict missedCall(String number, String name, boolean repeated, Book book) {
        if (repeated) return new Verdict(Kind.REPEAT_CALL, Level.URGENT);
        boolean contact = name != null && !name.trim().isEmpty()
                || number != null && book != null && book.isContact(number);
        return contact ? new Verdict(Kind.MISSED_CALL, Level.IMPORTANT) : new Verdict(Kind.MISSED_CALL, Level.HOLD);
    }

    /** A one-time code: a code word and a 4-8 digit number that isn't an amount. */
    public static boolean isOtp(String text) {
        return text != null && OTP_WORD.matcher(text).find() && OTP_NUMBER.matcher(text).find();
    }

    /** "VM-HDFCBK", "Amazon Pay", "Pothys Silks", "HDFC Bank Alerts": not a person. */
    static boolean isBusiness(String name) {
        if (name == null || name.isEmpty()) return false;
        String n = name.toLowerCase(Locale.ROOT);
        if (n.matches(".*\\b[a-z0-9-]+\\.(?:com|in|co\\.in|net|org|io)\\b.*") || n.contains("@")) return true;
        String[] words = n.replaceAll("[^\\p{L}\\p{N}'&-]+", " ").trim().split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) return false;
        if (BRANDS.contains(words[0])) return true;
        for (String w : words) if (BUSINESS_WORDS.contains(w)) return true;
        return false;
    }

    /** A name that reads like a person's: letters, not a brand, not an SMS header or a bare number. */
    static boolean looksLikePerson(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String n = name.trim();
        if (SMS_HEADER.matcher(n).matches() || isBusiness(n)) return false;
        return n.replaceAll("[^\\p{L}]", "").length() >= 2;
    }
}
