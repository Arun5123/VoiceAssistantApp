package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An offer line read from a product, cart or restaurant page: "10% instant discount on HDFC Bank Credit Cards, up to 1,500,
 * min order 5,000", "Flat 100 off with PhonePe UPI", "No-cost EMI on ICICI". Works out what a given card of the user's would
 * really save on a given price. Pure Java.
 */
public final class BankOffer {
    public enum Kind { PERCENT, FLAT, NO_COST_EMI }

    public final String line;
    public Kind kind;
    public double percent;
    public double flat;
    /** Largest saving the offer gives, NaN when none is stated. */
    public double cap = Double.NaN;
    /** Smallest price the offer needs, 0 when none is stated. */
    public double min;
    /** Banks / apps named (normalised, see {@link CardBook#norm}); empty for "on cards" in general. */
    public final List<String> banks = new ArrayList<>();
    /** The instrument the offer asks for; null when it says only "cards" or names nothing. */
    public PayCard.Type type;
    /** True when it says "cards" without credit or debit. */
    public boolean anyCard;

    private BankOffer(String line) {
        this.line = line;
    }

    private static final Pattern BANK = Pattern.compile("(?i)\\b(hdfc|icici|sbi card|sbi|state bank(?: of india)?|axis|kotak|yes bank|indusind|idfc(?: first)?|bob card|bank of baroda|"
            + "pnb|punjab national|canara|rbl|au small finance|federal|amex|american express|hsbc|citi|standard chartered|onecard|slice|"
            + "paytm|phonepe|phone pe|google pay|gpay|cred|amazon pay|mobikwik|freecharge|payzapp|bhim)\\b");
    private static final Pattern PERCENT = Pattern.compile("(\\d{1,2}(?:\\.\\d)?)\\s*%");
    private static final Pattern AMOUNT_OFF = Pattern.compile("(?i)(?:flat\\s+)?(?:₹|rs\\.?|inr)\\s?([0-9][0-9,]*)\\s*(?:instant\\s+)?(?:off|cashback|discount|savings?)");
    private static final Pattern FLAT_OFF = Pattern.compile("(?i)flat\\s+(?:₹|rs\\.?|inr)?\\s?([0-9][0-9,]*)\\s*(?:instant\\s+)?(?:off|cashback|discount)?");
    private static final Pattern CAP = Pattern.compile("(?i)up\\s?to\\s+(?:₹|rs\\.?|inr)?\\s?([0-9][0-9,]*)");
    private static final Pattern MIN = Pattern.compile("(?i)(?:min(?:imum)?\\.?\\s*(?:order|purchase|spend|transaction|cart|txn|value)?(?:\\s*value)?(?:\\s*of)?\\s*:?|on\\s+(?:orders?|purchases?|spends?)\\s+(?:of|above|over|worth)|above|over)\\s+(?:₹|rs\\.?|inr)?\\s?([0-9][0-9,]*)");

    /** Null when the line is not an offer tied to a payment method. */
    public static BankOffer parse(String raw) {
        if (raw == null) return null;
        String line = raw.replace(' ', ' ').replaceAll("\\s+", " ").trim();
        String l = line.toLowerCase(Locale.ROOT);
        if (line.length() < 8) return null;
        BankOffer o = new BankOffer(line);
        Matcher b = BANK.matcher(line);
        while (b.find()) {
            String n = CardBook.norm(b.group(1));
            if (!o.banks.contains(n)) o.banks.add(n);
        }
        if (l.contains("upi")) o.type = PayCard.Type.UPI;
        else if (l.contains("wallet")) o.type = PayCard.Type.WALLET;
        else if (l.contains("credit")) o.type = PayCard.Type.CREDIT;
        else if (l.contains("debit")) o.type = PayCard.Type.DEBIT;
        else if (l.matches(".*\\bcards?\\b.*")) o.anyCard = true;
        boolean payment = o.type != null || o.anyCard || !o.banks.isEmpty() || l.contains("emi");
        if (!payment) return null;
        if (l.contains("emi") && (l.contains("no cost") || l.contains("no-cost") || l.contains("zero cost")) && !PERCENT.matcher(line).find() && !AMOUNT_OFF.matcher(line).find()) {
            o.kind = Kind.NO_COST_EMI;
            return o;
        }
        Matcher m = PERCENT.matcher(line);
        if (m.find() && !l.contains("emi interest")) {
            o.kind = Kind.PERCENT;
            o.percent = Double.parseDouble(m.group(1));
        } else if ((m = AMOUNT_OFF.matcher(line)).find() || (m = FLAT_OFF.matcher(line)).find()) {
            o.kind = Kind.FLAT;
            o.flat = num(m.group(1));
        } else {
            return null;
        }
        Matcher c = CAP.matcher(line);
        if (c.find()) o.cap = num(c.group(1));
        Matcher mn = MIN.matcher(line);
        if (mn.find()) o.min = num(mn.group(1));
        return o;
    }

    private static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }

    /** True when {@code card} can use this offer. */
    public boolean appliesTo(PayCard card) {
        if (kind == Kind.NO_COST_EMI && !card.isCard()) return false;
        if (type != null && card.type != type) return false;
        if (anyCard && !card.isCard()) return false;
        if (type == null && !anyCard && banks.isEmpty() && !card.isCard()) return false;
        if (banks.isEmpty()) return true;
        String cb = CardBook.norm(card.bank);
        for (String b : banks) if (b.equals(cb)) return true;
        return false;
    }

    /** What the offer saves on {@code price} with this card: 0 when it does not apply or the price is below the minimum. */
    public double saving(PayCard card, double price) {
        if (kind == Kind.NO_COST_EMI || !appliesTo(card) || Double.isNaN(price) || price <= 0 || price < min) return 0;
        double s = kind == Kind.PERCENT ? price * percent / 100.0 : flat;
        if (!Double.isNaN(cap)) s = Math.min(s, cap);
        return Math.min(s, price);
    }

    /** One card and what it saves. */
    public static final class Pick {
        public final PayCard card;
        public final BankOffer offer;
        public final double saving;

        Pick(PayCard card, BankOffer offer, double saving) {
            this.card = card;
            this.offer = offer;
            this.saving = saving;
        }
    }

    /** The best offer for each of the user's cards on {@code price}, biggest saving first; cards that save nothing are left out. */
    public static List<Pick> rank(List<BankOffer> offers, List<PayCard> cards, double price) {
        List<Pick> out = new ArrayList<>();
        for (PayCard c : cards) {
            Pick best = null;
            for (BankOffer o : offers) {
                double s = o.saving(c, price);
                if (s > 0 && (best == null || s > best.saving)) best = new Pick(c, o, s);
            }
            if (best != null) out.add(best);
        }
        out.sort((a, b) -> Double.compare(b.saving, a.saving));
        return out;
    }

    private static final Pattern TILE_HALF = Pattern.compile("(?i)^(?:credit|debit) card(?:\\s*•.*)?$");
    /** "Apply Now" tiles advertise getting a NEW card ("5% Cashback, Flipkart Axis Bank Credit Card, Apply Now"), not an offer on this purchase. */
    private static final Pattern APPLY_PROMO = Pattern.compile("(?i).*\\bapply (?:now|for (?:the |a )?card)\\b.*");

    /** The offers among a screen's text lines (each line parsed; duplicates removed). */
    public static List<BankOffer> fromLines(List<String> lines) {
        List<BankOffer> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String s : lines) {
            if (s == null || s.length() > 220) continue;
            // The lower half of a Flipkart offer tile ("Credit Card • ₹1,000 off") without its bank is not an offer for every
            // card: OfferTiles joins it with the bank above it, so the half on its own is dropped.
            if (TILE_HALF.matcher(s.trim()).matches() || APPLY_PROMO.matcher(s).matches()) continue;
            BankOffer o = parse(s);
            if (o != null && seen.add(o.line.toLowerCase(Locale.ROOT))) out.add(o);
        }
        return out;
    }

    /** Spoken recommendation for a price: the best card and why, or an honest "none of your cards". */
    public static String advise(List<BankOffer> offers, List<PayCard> cards, double price, boolean tamil) {
        return advise(offers, cards, price, tamil, false);
    }

    /**
     * As {@link #advise(List, List, double, boolean)}, marked as an estimate when {@code estimated}: the app's offer pages have
     * not been checked against a real capture yet, so a card pick or a saving may be read wrongly. The "no offer" answers are
     * not marked (they recommend nothing).
     */
    public static String advise(List<BankOffer> offers, List<PayCard> cards, double price, boolean tamil, boolean estimated) {
        String s = adviseRaw(offers, cards, price, tamil);
        if (!estimated || cards.isEmpty() || offers.isEmpty() || rank(offers, cards, price).isEmpty()) return s;
        return tamil ? "மதிப்பீடு: " + s + " பணம் செலுத்தும் பக்கத்தில் தள்ளுபடியைச் சரிபாருங்கள்."
                : "Estimated: " + s + " Check the discount on the payment page.";
    }

    private static String adviseRaw(List<BankOffer> offers, List<PayCard> cards, double price, boolean tamil) {
        if (cards.isEmpty()) {
            return tamil ? "உங்கள் கார்டுகள் எனக்குத் தெரியாது. \"எனக்கு HDFC கிரெடிட் கார்டு இருக்கு, முடிவு 1234\" என்று சொல்லுங்கள்."
                    : "I don't know your cards yet. Say, for example: I have an HDFC credit card ending 1234.";
        }
        if (offers.isEmpty()) {
            return tamil ? "இந்தத் திரையில் வங்கி சலுகை எதுவும் படிக்க முடியவில்லை." : "I couldn't read any bank offer on this screen.";
        }
        List<Pick> picks = rank(offers, cards, price);
        if (picks.isEmpty()) {
            return tamil ? "இப்போது உள்ள சலுகைகள் உங்கள் கார்டுகளுக்குப் பொருந்தாது. எந்த கார்டிலும் சலுகை இல்லை."
                    : "None of the offers running now fit your cards, so no card gets a discount on this.";
        }
        Pick p = picks.get(0);
        String s = tamil
                ? p.card.label(true, true) + " பயன்படுத்துங்கள்: " + Money.say(p.saving) + " சேமிக்கலாம் (" + p.offer.line + ")."
                : "Pay with your " + p.card.label(true, false) + ": it saves about " + Money.say(p.saving) + " (" + p.offer.line + ").";
        if (picks.size() > 1) {
            Pick q = picks.get(1);
            s += tamil ? " அடுத்தது " + q.card.label(true, true) + ": " + Money.say(q.saving) + "."
                    : " Next best is your " + q.card.label(true, false) + ": " + Money.say(q.saving) + ".";
        }
        return s;
    }
}
