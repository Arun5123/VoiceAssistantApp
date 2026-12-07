package com.example.voiceassistant.features.delivery;

import static com.example.voiceassistant.features.delivery.DeliveryDatesTest.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.delivery.DeliveryItem.Status;
import com.example.voiceassistant.features.delivery.DeliveryRules.Bucket;
import com.example.voiceassistant.features.delivery.DeliveryRules.Summary;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

/** The "arriving today" rule on a fake clock: the phone's day is the one the test sets. */
public class DeliveryRulesTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    /** Tuesday 1 Dec 2026, 10:00. */
    private static final long NOW = at(2026, 12, 1, 10, 0);

    private static DeliveryItem item(String app, String name, String id, Status s, int expected, String otp, long msgAt) {
        return new DeliveryItem(app, name, id, s, expected, otp, "", "SMS", msgAt);
    }

    private static Bucket bucketAt(DeliveryItem d, long now) {
        return DeliveryRules.bucket(d, now, IST);
    }

    @Test
    public void expectedTodayIsArrivingToday() {
        DeliveryItem d = item("Flipkart", "Test Earbuds", "OD1", Status.SHIPPED, 20261201, "", at(2026, 11, 29, 9, 0));
        assertEquals(Bucket.ARRIVING_TODAY, bucketAt(d, NOW));
    }

    @Test
    public void outForDeliveryTodayWithNoDateIsArrivingToday() {
        DeliveryItem d = item("Amazon", "Test Charger", "", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 12, 1, 7, 30));
        assertEquals(Bucket.ARRIVING_TODAY, bucketAt(d, NOW));
    }

    @Test
    public void outForDeliveryYesterdayWithNoDateIsLateNotToday() {
        DeliveryItem d = item("Amazon", "Test Charger", "", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 11, 30, 7, 30));
        assertEquals(Bucket.LATE, bucketAt(d, NOW));
    }

    @Test
    public void shippedWithNoDateIsUndated() {
        DeliveryItem d = item("Meesho", "Test Saree", "", Status.SHIPPED, 0, "", at(2026, 11, 30, 18, 0));
        assertEquals(Bucket.UNDATED, bucketAt(d, NOW));
    }

    @Test
    public void deliveredTodayOnlyCountsTodaysMessage() {
        assertEquals(Bucket.DELIVERED_TODAY, bucketAt(item("Blue Dart", "", "", Status.DELIVERED, 0, "", at(2026, 12, 1, 9, 0)), NOW));
        assertEquals(Bucket.NONE, bucketAt(item("Blue Dart", "", "", Status.DELIVERED, 0, "", at(2026, 11, 30, 19, 0)), NOW));
    }

    @Test
    public void cancelledAndReturnedAreNeverReported() {
        assertEquals(Bucket.NONE, bucketAt(item("Amazon", "X", "", Status.CANCELLED, 20261201, "", NOW - 60_000L), NOW));
        assertEquals(Bucket.NONE, bucketAt(item("Amazon", "X", "", Status.RETURNED, 20261201, "", NOW - 60_000L), NOW));
    }

    @Test
    public void failedAttemptNeedsActionForTwoDays() {
        assertEquals(Bucket.NEEDS_ACTION, bucketAt(item("Delhivery", "Test Lamp", "", Status.FAILED, 0, "", at(2026, 11, 30, 9, 0)), NOW));
        assertEquals(Bucket.NONE, bucketAt(item("Delhivery", "Test Lamp", "", Status.FAILED, 0, "", at(2026, 11, 26, 9, 0)), NOW));
    }

    @Test
    public void laterDatesAreUpcomingAndPastDatesAreLateForAWeek() {
        assertEquals(Bucket.UPCOMING, bucketAt(item("Meesho", "A", "", Status.SHIPPED, 20261203, "", NOW), NOW));
        assertEquals(Bucket.LATE, bucketAt(item("Meesho", "A", "", Status.SHIPPED, 20261128, "", at(2026, 11, 28, 9, 0)), NOW));
        assertEquals(Bucket.NONE, bucketAt(item("Meesho", "A", "", Status.SHIPPED, 20261110, "", at(2026, 11, 10, 9, 0)), NOW));
    }

    @Test
    public void theSameOrderTomorrowIsArrivingTodayOnTheNextDaysClock() {
        DeliveryItem d = item("Flipkart", "Test Earbuds", "OD1", Status.SHIPPED, 20261202, "", at(2026, 12, 1, 9, 0));
        assertEquals(Bucket.UPCOMING, bucketAt(d, NOW));
        long nextMorning = at(2026, 12, 2, 0, 30);
        assertEquals(Bucket.ARRIVING_TODAY, bucketAt(d, nextMorning));
    }

    @Test
    public void midnightIsTheDayBoundary() {
        DeliveryItem d = item("Flipkart", "Test Earbuds", "OD1", Status.SHIPPED, 20261201, "", at(2026, 11, 29, 9, 0));
        assertEquals(Bucket.ARRIVING_TODAY, bucketAt(d, at(2026, 12, 1, 23, 59)));
        assertEquals(Bucket.LATE, bucketAt(d, at(2026, 12, 2, 0, 1)));
    }

    @Test
    public void mergeTakesTheNewestStatusAndFillsBlanksFromOlderMessages() {
        // newest first
        DeliveryItem newest = item("Flipkart", "", "OD1", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 12, 1, 8, 0));
        DeliveryItem older = item("Flipkart", "Test Earbuds", "OD1", Status.SHIPPED, 20261201, "4821", at(2026, 11, 29, 9, 0));
        List<DeliveryItem> merged = DeliveryRules.merge(Arrays.asList(newest, older), NOW);
        assertEquals(1, merged.size());
        DeliveryItem d = merged.get(0);
        assertEquals(Status.OUT_FOR_DELIVERY, d.status);
        assertEquals("Test Earbuds", d.item);
        assertEquals(20261201, d.expectedDay);
        assertEquals("4821", d.otp);
        assertEquals(Bucket.ARRIVING_TODAY, bucketAt(d, NOW));
    }

    @Test
    public void differentOrdersStayApart() {
        DeliveryItem a = item("Amazon", "Test Charger", "402-1", Status.SHIPPED, 20261201, "", at(2026, 12, 1, 9, 0));
        DeliveryItem b = item("Amazon", "Test Charger", "402-2", Status.DELIVERED, 0, "", at(2026, 12, 1, 8, 0));
        assertEquals(2, DeliveryRules.merge(Arrays.asList(a, b), NOW).size());
    }

    @Test
    public void messagesOlderThanTheWindowAreDropped() {
        DeliveryItem old = item("Amazon", "Test Charger", "402-1", Status.SHIPPED, 20261201, "", at(2026, 11, 15, 9, 0));
        assertEquals(0, DeliveryRules.merge(new ArrayList<>(Arrays.asList(old)), NOW).size());
    }

    @Test
    public void summaryKeepsOrderAndLeavesOutNone() {
        DeliveryItem first = item("Flipkart", "First", "1", Status.SHIPPED, 20261201, "", at(2026, 12, 1, 9, 0));
        DeliveryItem second = item("Amazon", "Second", "2", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 12, 1, 8, 0));
        DeliveryItem gone = item("Amazon", "Gone", "3", Status.CANCELLED, 0, "", at(2026, 12, 1, 8, 0));
        Summary s = DeliveryRules.summarize(Arrays.asList(first, second, gone), NOW, IST);
        assertEquals(2, s.get(Bucket.ARRIVING_TODAY).size());
        assertEquals("First", s.get(Bucket.ARRIVING_TODAY).get(0).item);
        assertTrue(DeliveryRules.isToday(s));
        assertEquals(1, DeliveryRules.forApp(Arrays.asList(first, second), "flip").size());
        assertEquals(2, DeliveryRules.forApp(Arrays.asList(first, second), "").size());
    }
}
