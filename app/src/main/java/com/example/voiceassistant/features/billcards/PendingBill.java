package com.example.voiceassistant.features.billcards;

import java.time.LocalDate;
import java.util.Locale;

/** One thing to pay, from any source Jarvis knows. Pure data. */
public final class PendingBill {
    public enum Source {
        SMS("SMS", "எஸ்எம்எஸ்"), EMAIL("email", "மின்னஞ்சல்"), WHATSAPP("WhatsApp", "வாட்ஸ்அப்"),
        CARD_SMS("card statement SMS", "கார்டு எஸ்எம்எஸ்"), AUTODEBIT("auto-debit", "ஆட்டோ டெபிட்"), APP("app", "ஆப்");

        public final String english;
        public final String tamil;

        Source(String english, String tamil) {
            this.english = english;
            this.tamil = tamil;
        }

        public String label(boolean ta) {
            return ta ? tamil : english;
        }
    }

    /** One of {@link BillTypes#ALL}. */
    public final String type;
    /** "TNEB", "Airtel", "HDFC credit card"; "" when unknown. */
    public final String biller;
    /** Bill / consumer / account / mobile number; "" when the message does not say. */
    public final String billId;
    /** 0 when unknown. */
    public final double amount;
    /** Null when unknown. For a recharge: the day the validity ends. */
    public final LocalDate due;
    public final Source source;
    public final boolean recharge;
    /** Charged by itself: nothing to pay by hand. */
    public final boolean auto;
    public final long seenAt;
    /** Where the owner's "mark it paid" is stored: "billdue", "expenses" or "billcards", and the key used there. */
    public final String paidStore;
    public final String paidKey;

    public PendingBill(String type, String biller, String billId, double amount, LocalDate due, Source source,
                       boolean recharge, boolean auto, long seenAt, String paidStore, String paidKey) {
        this.type = type == null || type.isEmpty() ? BillTypes.OTHER : type;
        this.biller = biller == null ? "" : biller.trim();
        this.billId = billId == null ? "" : billId.trim();
        this.amount = Math.max(0, amount);
        this.due = due;
        this.source = source == null ? Source.SMS : source;
        this.recharge = recharge;
        this.auto = auto;
        this.seenAt = seenAt;
        this.paidStore = paidStore == null ? "billcards" : paidStore;
        this.paidKey = paidKey == null || paidKey.isEmpty() ? key() : paidKey;
    }

    /** Identity for de-duplication and the "paid" list: type, biller, id and due date. */
    public String key() {
        return type + "|" + biller.toLowerCase(Locale.ROOT) + "|" + billId + "|" + (due == null ? "?" : due.toString());
    }

    @Override
    public String toString() {
        return key() + (amount > 0 ? " Rs" + amount : "") + " " + source + (recharge ? " recharge" : "") + (auto ? " auto" : "");
    }
}
