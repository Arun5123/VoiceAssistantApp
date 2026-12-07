package com.example.voiceassistant.features.delivery;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Merges the messages about each order and decides which orders are arriving TODAY. Pure: every rule takes {@code now} and
 * the zone, so a test sets the clock. "Today" is the phone's calendar day.
 *
 * <ul>
 *   <li>Cancelled and returned orders are never reported.</li>
 *   <li>Arriving today: the expected day is today, or it is out for delivery and the message came today (no date given).</li>
 *   <li>Delivered today: the delivered message came today. Older deliveries are not reported.</li>
 *   <li>Failed attempt: reported as needing action for two days.</li>
 *   <li>Upcoming: expected on a later day. Late: expected earlier and no delivered message, within a week.</li>
 *   <li>Undated: placed or shipped with no date at all (listed when tracking, never spoken as "today").</li>
 * </ul>
 */
public final class DeliveryRules {
    private DeliveryRules() {}

    /** Messages older than this are not looked at. */
    public static final long WINDOW_MS = 10L * 86_400_000L;

    public enum Bucket { ARRIVING_TODAY, DELIVERED_TODAY, NEEDS_ACTION, UPCOMING, LATE, UNDATED, NONE }

    /** The orders sorted into buckets, each in the order given (newest message first). */
    public static final class Summary {
        public final Map<Bucket, List<DeliveryItem>> byBucket = new EnumMap<>(Bucket.class);

        public List<DeliveryItem> get(Bucket b) {
            List<DeliveryItem> l = byBucket.get(b);
            return l == null ? new ArrayList<DeliveryItem>() : l;
        }

        int count(Bucket b) {
            return get(b).size();
        }
    }

    /** Newest message first in, one item per order out. Messages older than {@link #WINDOW_MS} are dropped. */
    public static List<DeliveryItem> merge(List<DeliveryItem> newestFirst, long now) {
        LinkedHashMap<String, DeliveryItem> byKey = new LinkedHashMap<>();
        int solo = 0;
        for (DeliveryItem d : newestFirst) {
            if (d == null || now - d.atMillis > WINDOW_MS) continue;
            String key = key(d);
            if (key.isEmpty()) key = "solo:" + solo++; // nothing to tie it to: its own order
            byKey.put(key, byKey.containsKey(key) ? byKey.get(key).fillFrom(d) : d);
        }
        return new ArrayList<>(byKey.values());
    }

    /** The order's identity: its id, else courier and item. "" when the message names neither. */
    static String key(DeliveryItem d) {
        if (!d.orderId.isEmpty()) return "id:" + d.orderId.toLowerCase(java.util.Locale.ROOT);
        if (d.item.isEmpty() && d.app.isEmpty()) return "";
        return "app:" + d.app.toLowerCase(java.util.Locale.ROOT) + "|" + d.item.toLowerCase(java.util.Locale.ROOT);
    }

    /** The bucket of one (merged) order at {@code now}. */
    public static Bucket bucket(DeliveryItem d, long now, TimeZone tz) {
        int today = DeliveryDates.ymd(now, tz);
        int msgDay = DeliveryDates.ymd(d.atMillis, tz);
        switch (d.status) {
            case CANCELLED:
            case RETURNED:
                return Bucket.NONE;
            case DELIVERED:
                return msgDay == today ? Bucket.DELIVERED_TODAY : Bucket.NONE;
            case FAILED:
                return DeliveryDates.daysBetween(msgDay, today, tz) <= 2 ? Bucket.NEEDS_ACTION : Bucket.NONE;
            default:
                break;
        }
        if (d.expectedDay > 0) {
            if (d.expectedDay == today) return Bucket.ARRIVING_TODAY;
            if (d.expectedDay > today) return Bucket.UPCOMING;
            return DeliveryDates.daysBetween(d.expectedDay, today, tz) <= 7 ? Bucket.LATE : Bucket.NONE;
        }
        if (d.status == DeliveryItem.Status.OUT_FOR_DELIVERY) {
            if (msgDay == today) return Bucket.ARRIVING_TODAY;
            return DeliveryDates.daysBetween(msgDay, today, tz) == 1 ? Bucket.LATE : Bucket.NONE;
        }
        return Bucket.UNDATED;
    }

    /** Every order sorted into its bucket at {@code now}; NONE is left out. */
    public static Summary summarize(List<DeliveryItem> merged, long now, TimeZone tz) {
        Summary s = new Summary();
        for (DeliveryItem d : merged) {
            Bucket b = bucket(d, now, tz);
            if (b == Bucket.NONE) continue;
            List<DeliveryItem> l = s.byBucket.get(b);
            if (l == null) {
                l = new ArrayList<>();
                s.byBucket.put(b, l);
            }
            l.add(d);
        }
        return s;
    }

    /** The orders that matter for "today": arriving, delivered and failed. */
    public static boolean isToday(Summary s) {
        return s.count(Bucket.ARRIVING_TODAY) + s.count(Bucket.DELIVERED_TODAY) + s.count(Bucket.NEEDS_ACTION) > 0;
    }

    /** Orders from the given app (case-insensitive, substring match on the courier or shop name); all when {@code app} is "". */
    public static List<DeliveryItem> forApp(List<DeliveryItem> items, String app) {
        List<DeliveryItem> out = new ArrayList<>();
        String want = app == null ? "" : app.trim().toLowerCase(java.util.Locale.ROOT);
        for (DeliveryItem d : items) {
            if (want.isEmpty() || d.app.toLowerCase(java.util.Locale.ROOT).contains(want)) out.add(d);
        }
        return out;
    }
}
