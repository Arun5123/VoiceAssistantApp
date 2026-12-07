package com.example.voiceassistant.features.delivery;

/** One order's latest known state, merged from the messages about it. Immutable; pure. */
public final class DeliveryItem {
    public enum Status { ORDERED, SHIPPED, OUT_FOR_DELIVERY, DELIVERED, FAILED, CANCELLED, RETURNED }

    /** Shop or courier name as written ("Flipkart", "Amazon"); "" when unknown. */
    public final String app;
    /** What was ordered; "" when the message doesn't name it. */
    public final String item;
    /** The order id; "" when none. */
    public final String orderId;
    public final Status status;
    /** Expected delivery day as yyyymmdd (see {@link DeliveryDates}); 0 when none. */
    public final int expectedDay;
    /** The delivery OTP digits; "" when none. Never spoken on a locked phone. */
    public final String otp;
    /** A tracking link from the message; "" when none. */
    public final String link;
    /** Where the newest message came from. */
    public final String source;
    /** When the newest message about this order came. */
    public final long atMillis;

    public DeliveryItem(String app, String item, String orderId, Status status, int expectedDay, String otp, String link,
                        String source, long atMillis) {
        this.app = nz(app);
        this.item = nz(item);
        this.orderId = nz(orderId);
        this.status = status == null ? Status.ORDERED : status;
        this.expectedDay = Math.max(0, expectedDay);
        this.otp = nz(otp);
        this.link = nz(link);
        this.source = nz(source);
        this.atMillis = atMillis;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** "Flipkart earbuds", or "Flipkart order" when the item isn't named. */
    public String name() {
        if (!item.isEmpty()) return item;
        return app.isEmpty() ? "Order" : app + " order";
    }

    /** This (newer) state with the blanks filled from an older message about the same order. */
    public DeliveryItem fillFrom(DeliveryItem older) {
        if (older == null) return this;
        return new DeliveryItem(app.isEmpty() ? older.app : app, item.isEmpty() ? older.item : item,
                orderId.isEmpty() ? older.orderId : orderId, status,
                expectedDay == 0 ? older.expectedDay : expectedDay, otp.isEmpty() ? older.otp : otp,
                link.isEmpty() ? older.link : link, source, atMillis);
    }

}
