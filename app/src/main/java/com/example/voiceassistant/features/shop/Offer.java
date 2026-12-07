package com.example.voiceassistant.features.shop;

/** One row read from a results screen: a product (shopping, grocery) or a restaurant (food). Pure Java. */
public final class Offer {
    public final Platform platform;
    public String title = "";
    /** Selling price in rupees, NaN when the row shows none. */
    public double price = Double.NaN;
    public double mrp = Double.NaN;
    /** The price after a bank or exchange offer when the row states one ("₹, 25,638"), NaN otherwise. */
    public double priceWithOffer = Double.NaN;
    /** Stars out of 5, NaN when none shown. */
    public double rating = Double.NaN;
    /** How many ratings, -1 when unknown. */
    public long ratingCount = -1;
    /** The delivery promise as shown ("20th Nov", "18 mins", "25-30 mins"), "" when none. */
    public String delivery = "";
    /** Hours until it arrives, NaN when unknown. */
    public double deliveryHours = Double.NaN;
    public String seller = "";
    /** Offer text on the row ("with Bank offer", "50% OFF UPTO ₹100"). */
    public String offerText = "";
    public boolean sponsored;
    /** Pack size or unit ("5 kg", "500 ml"). */
    public String size = "";
    /** Cuisines and area for restaurants. */
    public String extra = "";
    /** True when the row says the item cannot be bought now ("Not Deliverable", "Currently unavailable", "Out of stock"). */
    public boolean unavailable;
    /** "" for the item asked for, "similar" (same family or brand, another model), "compatible" (an accessory that fits it). */
    public String relation = "";
    /** The row's live node (clickable), null in tests and after the screen is gone. */
    public transient Node node;
    /** Filled by the ranker: 0..1 how well the title matches the query. */
    public double relevance = 1;
    /** Filled by the ranker: why a row was marked as a different model. */
    public String relevanceNote = "";

    public Offer(Platform platform) {
        this.platform = platform;
    }

    public boolean hasPrice() {
        return !Double.isNaN(price);
    }

    public boolean isFood() {
        return platform.kind == Platform.Kind.FOOD;
    }

    @Override
    public String toString() {
        return platform + ": " + title + " price=" + price + " mrp=" + mrp + " off=" + priceWithOffer + " r=" + rating + "(" + ratingCount + ") d=" + delivery
                + (sponsored ? " [ad]" : "") + (offerText.isEmpty() ? "" : " {" + offerText + "}");
    }
}
