package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.billdue.DueDates;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The fields a bill message carries that billdue does not keep: the bill / consumer / account id, the biller, and for a
 * mobile or DTH recharge the number, plan amount and the day the validity ends. Pure Java: text in, fields out.
 */
public final class BillFields {
    private BillFields() {}

    /** What one message says. Any field can be empty / 0 / null. */
    public static final class Result {
        public final String type;
        public final String biller;
        public final String id;
        public final double amount;
        public final LocalDate due;
        public final boolean recharge;

        Result(String type, String biller, String id, double amount, LocalDate due, boolean recharge) {
            this.type = type;
            this.biller = biller;
            this.id = id;
            this.amount = amount;
            this.due = due;
            this.recharge = recharge;
        }
    }

    private static final int F = Pattern.CASE_INSENSITIVE;

    /** body regex, sender tokens (matched inside the sender id), display name, type. Most specific first. */
    private static final String[][] BILLERS = {
            {"tneb|tangedco|tnpdcl|tamil nadu (?:electricity|generation)", "tneb|tangedco|tnpdcl", "TNEB", BillTypes.ELECTRICITY},
            {"bescom", "bescom", "BESCOM", BillTypes.ELECTRICITY},
            {"msedcl|mahavitaran", "msedcl|mahavit", "MSEDCL", BillTypes.ELECTRICITY},
            {"kseb", "kseb", "KSEB", BillTypes.ELECTRICITY},
            {"bses", "bses", "BSES", BillTypes.ELECTRICITY},
            {"airtel\\s+(?:digital\\s+tv|dth)", "airteldth", "Airtel Digital TV", BillTypes.DTH},
            {"airtel\\s+(?:xstream|fibre|fiber|broadband|black)|xstream\\s+fiber", "airtelxs", "Airtel Xstream", BillTypes.BROADBAND},
            {"act\\s+(?:fibernet|broadband)|actcorp|act\\s+fibre", "actfib|actcorp|actbb", "ACT Fibernet", BillTypes.BROADBAND},
            {"jio\\s*fibre?r?|jiofiber|jio\\s+airfiber", "jiofi|jiofb", "JioFiber", BillTypes.BROADBAND},
            {"hathway", "hathwy|hathway", "Hathway", BillTypes.BROADBAND},
            {"bsnl\\s+(?:ftth|broadband|bharat\\s+fibre|landline)", "bsnlbb", "BSNL Broadband", BillTypes.BROADBAND},
            {"tata\\s*play|tata\\s*sky|tatasky", "tataplay|tatasky|tplay|tsky", "Tata Play", BillTypes.DTH},
            {"dish\\s*tv|d2h|videocon\\s+d2h", "dishtv|d2h", "Dish TV", BillTypes.DTH},
            {"sun\\s*direct", "sundirect|sundth", "Sun Direct", BillTypes.DTH},
            {"airtel", "airtel|artl|airtlm", "Airtel", BillTypes.MOBILE},
            {"jio|myjio", "jio", "Jio", BillTypes.MOBILE},
            {"vodafone|vodafone idea|vi\\s+(?:prepaid|postpaid|app|number|plan|recharge|bill)|myvi", "vodafn|vodafone|myvi|vilpost|viinfo", "Vi", BillTypes.MOBILE},
            {"bsnl", "bsnl", "BSNL", BillTypes.MOBILE},
            {"indane|indian\\s*oil", "indane|iocl", "Indane Gas", BillTypes.GAS},
            {"hp\\s*gas|hpcl", "hpgas|hpcl", "HP Gas", BillTypes.GAS},
            {"bharat\\s*gas|bpcl", "bharatgas|bpcl", "Bharat Gas", BillTypes.GAS},
            {"metro\\s*water|cmwssb|bwssb", "cmwssb|bwssb", "Metro Water", BillTypes.WATER},
            {"lic\\b", "licind|licnd|lic", "LIC", BillTypes.INSURANCE},
    };
    private static final Pattern[] BODY = new Pattern[BILLERS.length];
    private static final Pattern[] SENDER = new Pattern[BILLERS.length];

    static {
        for (int i = 0; i < BILLERS.length; i++) {
            BODY[i] = Pattern.compile("\\b(?:" + BILLERS[i][0] + ")", F);
            SENDER[i] = Pattern.compile("(?:" + BILLERS[i][1] + ")", F);
        }
    }

    /** The bill / consumer / account key words an id follows. */
    private static final Pattern ID_KEY = Pattern.compile("\\b(?:consumer|customer|account|a/c|acct|service|connection|subscriber|"
            + "bill|policy|loan|viewing\\s+card|vc|rr|ca|meter|lpg|mobile|registered)\\s*(?:no|number|num|id|#)?\\.?\\s*(?:is|:|-|=)?\\s*"
            + "((?=[A-Z0-9/-]*\\d)[A-Z0-9][A-Z0-9/-]{3,24})", F);
    private static final Pattern DATE_LIKE = Pattern.compile("^(?:20\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}|\\d{1,2}[-/]\\d{1,2}[-/](?:20)?\\d{2})$");
    private static final Pattern MOBILE_NO = Pattern.compile("(?<!\\d)(?:\\+?91[- ]?)?([6-9]\\d{9})(?!\\d)");

    private static final Pattern RUPEES = Pattern.compile("(?:\\brs|\\binr|\\u20B9)\\.?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", F);
    private static final Pattern NOT_PAYABLE = Pattern.compile("(?:min(?:imum)?|bal(?:ance)?|limit|avl|available|cashback|save|off|reward)\\W*(?:amount\\s*)?(?:due\\s*)?\\W*$", F);
    private static final Pattern WORD_AMOUNT = Pattern.compile("\\b(?:amount|amt|total)\\s*(?:due|payable|outstanding)?\\s*(?:of|is|:|-)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\b", F);
    /** A per-unit tariff right after the figure ("Rs 0.01/sec", "1p/sms", "Rs 2 per minute"), not the price to pay (P20). */
    private static final Pattern RATE_AFTER = Pattern.compile("^\\s*(?:/|per\\s+|p\\s*/?\\s*)(?:sec(?:ond)?s?|min(?:ute)?s?|sms|call|mb|kb|gb|day)\\b", F);

    private static final Pattern BILLISH = Pattern.compile("\\b(?:bill|due|payable|outstanding|statement|premium|emi|recharge|invoice|instal?lment)\\b", F);
    private static final Pattern JUNK = Pattern.compile("\\b(?:otp|one time password|offer|cashback|win|congratulations|discount|sale|coupon)\\b", F);
    private static final Pattern RECEIPT = Pattern.compile("\\b(?:(?:payment|recharge|bill)\\b[^.]{0,40}?\\b(?:successful|successfully|received|done|completed|credited)"
            + "|thank(?:s| you) for (?:the |your )?(?:payment|recharging)|validity (?:has been )?extended|(?:has|have) been (?:paid|recharged)|already paid|payment received)\\b", F);

    /** Words that say a validity or subscription end. */
    private static final Pattern EXPIRY = Pattern.compile("\\b(?:expires?|expiring|expiry|expired|valid(?:ity)?\\s+(?:ends?|expires?|till|until|upto|up to)"
            + "|(?:plan|pack|subscription)\\s+(?:ends?|expires?|is ending|will end)|recharge\\s+(?:is\\s+)?due|recharge\\s+(?:before|by|on))\\b", F);
    private static final Pattern PLAN_WORD = Pattern.compile("\\b(?:recharge|plan|pack|validity|dth|prepaid|postpaid|subscription|set\\s*top)\\b", F);
    private static final Pattern IN_DAYS = Pattern.compile("\\b(?:in|within)\\s+(\\d{1,2})\\s+days?\\b", F);

    /** Biller row index for a sender id and text, or -1. The text wins over the sender id. */
    private static int billerRow(String sender, String text) {
        String t = text == null ? "" : text;
        for (int i = 0; i < BILLERS.length; i++) if (BODY[i].matcher(t).find()) return i;
        String core = sender == null ? "" : sender.replaceAll("[^A-Za-z0-9]", "");
        if (!core.isEmpty()) for (int i = 0; i < BILLERS.length; i++) if (SENDER[i].matcher(core).find()) return i;
        return -1;
    }

    /** The display name of the biller (known list), or "". */
    public static String biller(String sender, String text) {
        int row = billerRow(sender, text);
        return row < 0 ? "" : BILLERS[row][2];
    }

    /** The bill type: the known biller's, else the words of the message, else "other". */
    public static String type(String sender, String text) {
        int row = billerRow(sender, text);
        String words = Billers.ofMessage(text);
        // "Airtel broadband bill": the words can be more specific than the plain Airtel row.
        if (row >= 0 && !(BillTypes.MOBILE.equals(BILLERS[row][3]) && !words.isEmpty() && !BillTypes.MOBILE.equals(BillTypes.normalize(words)))) {
            return BILLERS[row][3];
        }
        if (!words.isEmpty()) return BillTypes.normalize(words);
        return row >= 0 ? BILLERS[row][3] : BillTypes.OTHER;
    }

    /** The bill / consumer / account id in the text, or "". Needs four or more digits; never a date. */
    public static String id(String text) {
        if (text == null) return "";
        Matcher m = ID_KEY.matcher(text);
        while (m.find()) {
            String id = m.group(1).replaceAll("[-/]+$", "");
            int digits = 0;
            for (char ch : id.toCharArray()) if (Character.isDigit(ch)) digits++;
            if (digits < 4 || DATE_LIKE.matcher(id).matches()) continue;
            return id.toUpperCase(Locale.ROOT);
        }
        return "";
    }

    /** A ten-digit Indian mobile number in the text (no country code), or "". */
    public static String mobileNumber(String text) {
        if (text == null) return "";
        Matcher m = MOBILE_NO.matcher(text);
        return m.find() ? m.group(1) : "";
    }

    /**
     * The amount to pay: the first rupee figure that is not a minimum, balance, limit, offer or per-unit tariff; 0 when none. A
     * recharge text often quotes a tariff first ("data at Rs 0.01/sec") and the price after it, so a figure under one rupee is
     * never the amount (P20).
     */
    public static double amount(String text) {
        if (text == null) return 0;
        Matcher m = RUPEES.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 24), m.start());
            if (NOT_PAYABLE.matcher(before).find()) continue;
            double v = number(m.group(1));
            if (v < 1) continue;
            String after = text.substring(m.end(), Math.min(text.length(), m.end() + 12));
            if (RATE_AFTER.matcher(after).find()) continue;
            return v;
        }
        Matcher w = WORD_AMOUNT.matcher(text);
        while (w.find()) {
            double v = number(w.group(1));
            if (v >= 1 && v < 10_000_000) return v;
        }
        return 0;
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** True when the text reads like a bill or a due notice (and is not an OTP, an offer or a receipt). */
    public static boolean looksLikeBill(String text) {
        if (text == null || !BILLISH.matcher(text).find()) return false;
        if (JUNK.matcher(text).find() || RECEIPT.matcher(text).find()) return false;
        return amount(text) > 0 || DueDates.find(text, LocalDate.of(2000, 1, 1)) != null;
    }

    /**
     * Everything one bill message says, or null when it does not look like a bill. {@code sent} is the day it arrived (the year of
     * a date written without one).
     */
    public static Result parse(String sender, String text, LocalDate sent) {
        if (text == null || sent == null || !looksLikeBill(text)) return null;
        String type = type(sender, text);
        String id = id(text);
        if (id.isEmpty() && BillTypes.MOBILE.equals(type)) id = mobileNumber(text);
        return new Result(type, biller(sender, text), id, amount(text), DueDates.find(text, sent), false);
    }

    /**
     * A mobile / DTH recharge notice ("plan of Rs 299 for 98xxxxxxxx expires on 12 Dec"): the number, plan amount and the validity end.
     * Null for anything else, for a receipt, and when no end date can be read.
     */
    public static Result recharge(String sender, String text, LocalDate sent) {
        if (text == null || sent == null) return null;
        if (JUNK.matcher(text).find() || RECEIPT.matcher(text).find()) return null;
        Matcher e = EXPIRY.matcher(text);
        if (!e.find() || !PLAN_WORD.matcher(text).find()) return null;
        String type = type(sender, text);
        if (!BillTypes.MOBILE.equals(type) && !BillTypes.DTH.equals(type)) {
            if (!BillTypes.OTHER.equals(type)) return null;
            type = Pattern.compile("\\b(?:dth|set\\s*top|tv)\\b", F).matcher(text).find() ? BillTypes.DTH : BillTypes.MOBILE;
        }
        LocalDate end = endDate(text.substring(e.end()), sent);
        if (end == null) end = endDate(text, sent);
        if (end == null) return null;
        String id = BillTypes.DTH.equals(type) ? id(text) : mobileNumber(text);
        if (id.isEmpty()) id = BillTypes.DTH.equals(type) ? mobileNumber(text) : id(text);
        return new Result(type, biller(sender, text), id, amount(text), end, true);
    }

    private static LocalDate endDate(String text, LocalDate sent) {
        Matcher w = Pattern.compile("\\b(today|tomorrow)\\b", F).matcher(text);
        Matcher d = IN_DAYS.matcher(text);
        LocalDate fromWords = null;
        if (d.find()) fromWords = sent.plusDays(Integer.parseInt(d.group(1)));
        LocalDate written = DueDates.parse(text, sent);
        if (written != null) return written;
        if (fromWords != null) return fromWords;
        if (w.find()) return "today".equalsIgnoreCase(w.group(1)) ? sent : sent.plusDays(1);
        return null;
    }

    /** True for a message that says a recharge went through (so an older expiry notice of the same sender is done). */
    public static boolean isRechargeReceipt(String text) {
        return text != null && RECEIPT.matcher(text).find() && PLAN_WORD.matcher(text).find();
    }

    /** True for a message that says a bill was paid. */
    public static boolean isReceipt(String text) {
        return text != null && RECEIPT.matcher(text).find();
    }
}
