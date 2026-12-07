package com.example.voiceassistant.features.delivery;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class DeliveryDatesTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    /** Tuesday 1 Dec 2026, 10:00 in India: the fake "now" for these tests. */
    private static final long NOW = at(2026, 12, 1, 10, 0);

    static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(y, mo - 1, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void ymdFollowsThePhonesZone() {
        assertEquals(20261201, DeliveryDates.ymd(NOW, IST));
        // 00:30 on 2 Dec in India is 2 Dec
        assertEquals(20261202, DeliveryDates.ymd(at(2026, 12, 1, 23, 30) + 3_600_000L, IST));
    }

    @Test
    public void addDaysCrossesMonthsAndYears() {
        assertEquals(20261201, DeliveryDates.addDays(20261130, 1, IST));
        assertEquals(20270101, DeliveryDates.addDays(20261231, 1, IST));
        assertEquals(20261130, DeliveryDates.addDays(20261201, -1, IST));
    }

    @Test
    public void arrivingTodayFromWordsNearTheDeliveryWord() {
        assertEquals(20261201, DeliveryDates.expected("Your order is out for delivery today.", NOW, IST));
        assertEquals(20261201, DeliveryDates.expected("Will reach you today by 7 pm.", NOW, IST));
        assertEquals(20261201, DeliveryDates.expected("Arriving in 25 mins.", NOW, IST));
    }

    @Test
    public void todayWithoutADeliveryWordIsTheOrdersOwnDay() {
        // "placed today" is when the order was made, not when it arrives
        assertEquals(0, DeliveryDates.expected("Thank you, your order was placed today.", NOW, IST));
    }

    @Test
    public void tomorrowIsRelativeToTheMessageNotTheReadingTime() {
        long messageTime = at(2026, 11, 30, 21, 0);
        assertEquals(20261201, DeliveryDates.expected("Expected delivery tomorrow.", messageTime, IST));
        assertEquals(20261202, DeliveryDates.expected("Expected delivery day after tomorrow.", messageTime, IST));
    }

    @Test
    public void weekdayIsTheNextOneOnOrAfterTheMessage() {
        // 1 Dec 2026 is a Tuesday, so "by Thu" is 3 Dec
        assertEquals(20261203, DeliveryDates.expected("Expected by Thu.", NOW, IST));
        // and "by Tue" on a Tuesday is today
        assertEquals(20261201, DeliveryDates.expected("Expected by Tue.", NOW, IST));
    }

    @Test
    public void explicitDatesWithAKeyWord() {
        assertEquals(20261203, DeliveryDates.expected("Expected by 3 Dec.", NOW, IST));
        assertEquals(20261204, DeliveryDates.expected("Shipped on 1 Dec, expected by 4 Dec.", NOW, IST));
        assertEquals(20261203, DeliveryDates.expected("Delivery by Dec 3, 2026", NOW, IST));
        assertEquals(20261204, DeliveryDates.expected("Will be delivered by 04-12-2026.", NOW, IST));
        assertEquals(20261203, DeliveryDates.expected("Expected delivery: 3rd December", NOW, IST));
    }

    @Test
    public void orderDatesAreNotDeliveryDates() {
        assertEquals(0, DeliveryDates.expected("Order placed on 1 Dec. Thanks for shopping.", NOW, IST));
    }

    @Test
    public void impossibleDatesAreNothing() {
        assertEquals(0, DeliveryDates.expected("Expected by 31 Feb.", NOW, IST));
    }

    @Test
    public void labelsSayTodayTomorrowOrTheDate() {
        assertEquals("today", DeliveryDates.label(20261201, 20261201, IST, false));
        assertEquals("tomorrow", DeliveryDates.label(20261202, 20261201, IST, false));
        assertEquals("on 3 Dec", DeliveryDates.label(20261203, 20261201, IST, false));
        assertEquals("on 3 Jan 2027", DeliveryDates.label(20270103, 20261201, IST, false));
        assertEquals("இன்று", DeliveryDates.label(20261201, 20261201, IST, true));
    }
}
