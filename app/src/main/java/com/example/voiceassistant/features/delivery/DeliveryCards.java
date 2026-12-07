package com.example.voiceassistant.features.delivery;

import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.delivery.DeliveryRules.Bucket;
import com.example.voiceassistant.features.delivery.DeliveryRules.Summary;

import java.util.List;
import java.util.TimeZone;

/** The pop-up list of orders (features/cards). Sensitive: the card hides while the phone is locked. Pure. */
public final class DeliveryCards {
    private DeliveryCards() {}

    private static final Bucket[] ORDER = {Bucket.ARRIVING_TODAY, Bucket.DELIVERED_TODAY, Bucket.NEEDS_ACTION, Bucket.LATE,
            Bucket.UPCOMING, Bucket.UNDATED};

    /** One section per bucket, one row per order: name, status and date; the code and tracking link when there are any. */
    public static Card list(Summary s, long now, TimeZone tz, boolean tamil) {
        int today = DeliveryDates.ymd(now, tz);
        Card.Builder b = Card.builder(tamil ? "டெலிவரிகள்" : "Deliveries").tamil(tamil).sensitive(true);
        b.subtitle(tamil ? "கடந்த 10 நாட்கள், இந்த போனில் மட்டும்" : "Last 10 days, kept on this phone only");
        boolean any = false;
        for (Bucket bucket : ORDER) {
            List<DeliveryItem> items = s.get(bucket);
            if (items.isEmpty()) continue;
            any = true;
            b.section(heading(bucket, tamil));
            for (DeliveryItem d : items) {
                b.row(d.name(), value(d, today, tz, tamil));
                if (!d.otp.isEmpty()) b.row(tamil ? "டெலிவரி குறியீடு" : "Delivery code", DeliveryText.maskCode(d.otp, true));
                if (!d.link.isEmpty()) b.row(tamil ? "கண்காணிப்பு" : "Track", d.link);
            }
        }
        if (!any) b.note(tamil ? "வரவிருக்கும் டெலிவரி எதுவும் இல்லை." : "No deliveries to show.");
        return b.build();
    }

    static String heading(Bucket bucket, boolean tamil) {
        switch (bucket) {
            case ARRIVING_TODAY: return tamil ? "இன்று வரும்" : "Arriving today";
            case DELIVERED_TODAY: return tamil ? "இன்று ஆகிவிட்டது" : "Delivered today";
            case NEEDS_ACTION: return tamil ? "கவனம் தேவை" : "Needs action";
            case LATE: return tamil ? "தாமதம்" : "Late";
            case UPCOMING: return tamil ? "வரவிருப்பவை" : "Coming up";
            default: return tamil ? "தேதி இல்லை" : "No date given";
        }
    }

    static String value(DeliveryItem d, int today, TimeZone tz, boolean tamil) {
        String when = d.expectedDay > 0 ? DeliveryDates.label(d.expectedDay, today, tz, tamil) : "";
        String status = tamil ? DeliveryText.statusTa(d.status) : DeliveryText.statusEn(d.status);
        if (when.isEmpty()) return status + (d.app.isEmpty() ? "" : " · " + d.app);
        return status + " · " + (tamil ? when + " வரும்" : "expected " + when);
    }
}
