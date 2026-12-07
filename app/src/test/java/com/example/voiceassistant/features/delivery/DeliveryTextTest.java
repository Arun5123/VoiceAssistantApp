package com.example.voiceassistant.features.delivery;

import static com.example.voiceassistant.features.delivery.DeliveryDatesTest.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.delivery.DeliveryItem.Status;
import com.example.voiceassistant.features.delivery.DeliveryRules.Summary;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

public class DeliveryTextTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final long NOW = at(2026, 12, 1, 10, 0);

    private static DeliveryItem item(String app, String name, String id, Status s, int expected, String otp, long msgAt) {
        return new DeliveryItem(app, name, id, s, expected, otp, "https://track.example.com/" + id, "SMS", msgAt);
    }

    private static final DeliveryItem EARBUDS = item("Flipkart", "Test Earbuds", "OD1", Status.SHIPPED, 20261201, "4821", at(2026, 11, 30, 9, 0));
    private static final DeliveryItem CHARGER = item("Amazon", "Test Charger", "402-1", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 12, 1, 7, 0));
    private static final DeliveryItem BOOKS = item("Delhivery", "", "", Status.DELIVERED, 0, "", at(2026, 12, 1, 9, 0));

    private static Summary summary(DeliveryItem... items) {
        return DeliveryRules.summarize(Arrays.asList(items), NOW, IST);
    }

    private static boolean hasNoTemplateTokens(String s) {
        return !s.contains("<") && !s.contains(">") && !s.contains("{") && !s.contains("}");
    }

    @Test
    public void todayUnlockedNamesTheArrivingOrders() {
        String s = DeliveryText.today(summary(EARBUDS, CHARGER, BOOKS), NOW, IST, false, false);
        assertEquals("2 deliveries expected today: Test Earbuds and Test Charger. Delivered today: Delhivery order.", s);
    }

    @Test
    public void todayLockedSaysOnlyCounts() {
        String s = DeliveryText.today(summary(EARBUDS, CHARGER, BOOKS), NOW, IST, false, true);
        assertTrue(s.contains("2 deliveries expected today"));
        assertTrue(s.contains("Unlock the phone"));
        assertFalse(s.contains("Test"));
        assertFalse(s.contains("Flipkart"));
        assertTrue(s.contains("1 delivered today."));
    }

    @Test
    public void nothingToday() {
        assertEquals("No deliveries expected today.", DeliveryText.today(summary(), NOW, IST, false, false));
    }

    @Test
    public void failedAttemptIsSaidWithoutTheName() {
        DeliveryItem failed = item("Delhivery", "Test Lamp", "", Status.FAILED, 0, "", at(2026, 12, 1, 9, 0));
        String s = DeliveryText.today(summary(failed), NOW, IST, false, false);
        assertTrue(s.contains("A delivery attempt failed, so check the app."));
    }

    @Test
    public void headsUpLineMatchesTheBrief() {
        assertEquals("2 deliveries expected today: Test Earbuds and Test Charger.", DeliveryText.headsUp(Arrays.asList(EARBUDS, CHARGER), false, false));
        assertEquals("", DeliveryText.headsUp(new ArrayList<DeliveryItem>(), false, false));
        assertFalse(DeliveryText.headsUp(Arrays.asList(EARBUDS), false, true).contains("Test"));
    }

    @Test
    public void namesAreCappedAtFourThenCountedMore() {
        List<DeliveryItem> many = new ArrayList<>();
        for (int i = 1; i <= 6; i++) many.add(item("Meesho", "Item " + i, "M" + i, Status.OUT_FOR_DELIVERY, 0, "", NOW));
        assertEquals("Item 1, Item 2, Item 3, Item 4 and 2 more", DeliveryText.names(many, false));
    }

    @Test
    public void trackLinesSayStatusAndDate() {
        String s = DeliveryText.track(Arrays.asList(EARBUDS, CHARGER), NOW, IST, false, false, "");
        assertEquals("Test Earbuds has been shipped, expected today. Test Charger is out for delivery.", s);
    }

    @Test
    public void trackForOneCourierWithNoneSaysSo() {
        assertEquals("I don't see a Blue Dart order from the last 10 days.",
                DeliveryText.track(new ArrayList<DeliveryItem>(), NOW, IST, false, false, "Blue Dart"));
        assertEquals("I don't see any order messages from the last 10 days.",
                DeliveryText.track(new ArrayList<DeliveryItem>(), NOW, IST, false, false, ""));
    }

    @Test
    public void trackLockedSaysOnlyTheCount() {
        String s = DeliveryText.track(Arrays.asList(EARBUDS, CHARGER), NOW, IST, false, true, "");
        assertEquals("2 orders. Unlock the phone to hear the details.", s);
    }

    @Test
    public void codeIsSpokenDigitByDigitAndMasked() {
        assertEquals("4 8 2 1", DeliveryText.spokenDigits("4821"));
        assertEquals("The delivery code for Test Earbuds is 4 8 2 1.", DeliveryText.code(EARBUDS, false));
        assertEquals("\u2022\u2022\u2022\u2022" + "21", DeliveryText.maskCode("487621", false));
        assertEquals("487621", DeliveryText.maskCode("487621", true));
        assertEquals("", DeliveryText.maskCode("", false));
    }

    @Test
    public void codesOfTodaysArrivalsOnly() {
        DeliveryItem noCode = item("Amazon", "Test Charger", "402-1", Status.OUT_FOR_DELIVERY, 0, "", at(2026, 12, 1, 7, 0));
        assertEquals("The delivery code for Test Earbuds is 4 8 2 1.",
                DeliveryText.codes(Arrays.asList(EARBUDS, noCode), false));
        assertEquals("", DeliveryText.codes(Arrays.asList(noCode), false));
    }

    @Test
    public void everyLineHasATamilVariantAndNoTemplateTokens() {
        Summary s = summary(EARBUDS, CHARGER, BOOKS);
        List<String> lines = Arrays.asList(
                DeliveryText.today(s, NOW, IST, true, false),
                DeliveryText.today(s, NOW, IST, true, true),
                DeliveryText.today(summary(), NOW, IST, true, false),
                DeliveryText.track(Arrays.asList(EARBUDS, CHARGER), NOW, IST, true, false, ""),
                DeliveryText.track(Arrays.asList(EARBUDS, CHARGER), NOW, IST, true, true, ""),
                DeliveryText.track(new ArrayList<DeliveryItem>(), NOW, IST, true, false, "Blue Dart"),
                DeliveryText.headsUp(Arrays.asList(EARBUDS), true, false),
                DeliveryText.headsUp(Arrays.asList(EARBUDS), true, true),
                DeliveryText.code(EARBUDS, true));
        for (String line : lines) {
            assertTrue(line, hasNoTemplateTokens(line));
            assertTrue(line, line.chars().anyMatch(c -> c >= 0x0B80 && c <= 0x0BFF));
        }
        // the English versions are plain text too
        assertTrue(hasNoTemplateTokens(DeliveryText.today(s, NOW, IST, false, false)));
    }

    @Test
    public void cardListsEachBucketWithTheCodeMaskedOnlyInTheSpokenLine() {
        Card card = DeliveryCards.list(summary(EARBUDS, CHARGER, BOOKS), NOW, IST, false);
        assertTrue(card.sensitive);
        assertEquals("Deliveries", card.title);
        int rows = 0;
        boolean sawCode = false;
        boolean sawTrack = false;
        for (Card.Item i : card.items) {
            if (i.kind == Card.Kind.ROW) rows++;
            if (i.kind == Card.Kind.ROW && "Delivery code".equals(i.a) && "4821".equals(i.b)) sawCode = true;
            if (i.kind == Card.Kind.ROW && "Track".equals(i.a)) sawTrack = true;
        }
        assertTrue(rows >= 4);
        assertTrue(sawCode);
        assertTrue(sawTrack);
    }

    @Test
    public void emptyCardSaysNothingToShow() {
        Card card = DeliveryCards.list(summary(), NOW, IST, false);
        assertEquals(1, card.items.stream().filter(i -> i.kind == Card.Kind.NOTE).count());
    }
}
