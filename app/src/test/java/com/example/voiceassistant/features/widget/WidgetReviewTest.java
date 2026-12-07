package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

/** Reviewer's checks: phrasing, no question loops, idle-only "done" line, redraw coalescing, date maths. */
public class WidgetReviewTest {
    private final WidgetFeature f = new WidgetFeature();

    @Test
    public void translatedTamilAndOtherWordings() {
        // முகப்புத் திரை comes back from the translator as "home page" or "main screen".
        assertEquals(WidgetFlow.Kind.ADD, WidgetFeature.kind("add jarvis widget on the home page"));
        assertEquals(WidgetFlow.Kind.ADD, WidgetFeature.kind("add the jarvis widget to the main screen"));
        assertEquals(WidgetFlow.Kind.ADD, WidgetFeature.kind("put jarvis on my home page"));
        assertEquals(WidgetFlow.Kind.ADD, WidgetFeature.kind("i want the jarvis widget on my home screen"));
        assertEquals(WidgetFlow.Kind.ADD, WidgetFeature.kind("i need a widget"));
        assertEquals(WidgetFlow.Kind.REMOVE, WidgetFeature.kind("remove jarvis from my home screen"));
        assertEquals(WidgetFlow.Kind.REMOVE, WidgetFeature.kind("how do i get rid of the widget"));
        assertEquals(WidgetFlow.Kind.REFRESH, WidgetFeature.kind("update widgets"));
    }

    @Test
    public void leavesEverydayCommandsToOthers() {
        String[] others = {
                "remove milk from my shopping list",
                "delete the reminder",
                "add an event to my calendar",
                "put my phone on silent",
                "add 500 to my expenses",
                "remind me to drink water at 5 pm",
                "update the app",
                "i want to talk to ravi",
                "i need a taxi",
                "pin this chat",
                "remove jarvis",
                "uninstall jarvis",
                "add jarvis to my contacts",
                "put the widget in the list",
                "what's on my home screen",
                "take a screenshot of the home screen",
        };
        for (String s : others) assertFalse(s, f.matches(s));
    }

    @Test
    public void sayingTheAddCommandAgainIsAYesNotALoop() {
        WidgetFlowTest.FakeHome home = new WidgetFlowTest.FakeHome();
        home.count = 1;
        WidgetFlowTest.ScriptedConversation c = new WidgetFlowTest.ScriptedConversation();
        WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
        assertTrue(c.user("Add the Jarvis widget to my home screen"));
        assertEquals(1, home.pins);
        assertFalse(c.waiting());

        WidgetFlowTest.FakeHome none = new WidgetFlowTest.FakeHome();
        WidgetFlowTest.ScriptedConversation c2 = new WidgetFlowTest.ScriptedConversation();
        WidgetFlow.start(c2, none, WidgetFlow.Kind.REFRESH);
        assertTrue(c2.user("put the widget on my home screen"));
        assertEquals(1, none.pins);
    }

    @Test
    public void unclearOrUnrelatedAnswersNeverPin() {
        for (String reply : new String[]{"what's the time", "remove the widget", "", "hmm"}) {
            WidgetFlowTest.FakeHome home = new WidgetFlowTest.FakeHome();
            home.count = 1;
            WidgetFlowTest.ScriptedConversation c = new WidgetFlowTest.ScriptedConversation();
            WidgetFlow.start(c, home, WidgetFlow.Kind.ADD);
            assertFalse(reply, c.user(reply));
            assertEquals(reply, 0, home.pins);
            assertEquals(reply, 0, home.refreshes);
        }
    }

    @Test
    public void pinnedLineInBothLanguages() {
        WidgetFlowTest.ScriptedConversation c = new WidgetFlowTest.ScriptedConversation();
        WidgetFlow.pinned(c);
        assertEquals("Done! The Jarvis widget is on your home screen. Tap Talk on it any time.", c.last());
        assertFalse(c.waiting());
        c.tamil = true;
        WidgetFlow.pinned(c);
        assertTrue(c.last(), c.last().startsWith("முடிந்தது!"));
    }

    @Test
    public void everyReplyHasTamil() {
        WidgetFlowTest.FakeHome home = new WidgetFlowTest.FakeHome();
        home.count = 1;
        for (WidgetFlow.Kind k : WidgetFlow.Kind.values()) {
            WidgetFlowTest.ScriptedConversation c = new WidgetFlowTest.ScriptedConversation();
            c.tamil = true;
            WidgetFlow.start(c, home, k);
            assertTrue(k + ": " + c.last(), c.last().matches(".*[\\u0B80-\\u0BFF].*"));
            assertFalse(c.last().toLowerCase().contains("sir"));
        }
        WidgetFlowTest.ScriptedConversation c = new WidgetFlowTest.ScriptedConversation();
        c.tamil = true;
        assertTrue(WidgetFlow.manual(c).matches(".*[\\u0B80-\\u0BFF].*"));
    }

    @Test
    public void aBurstOfRefreshesRedrawsOnce() {
        WidgetUpdater.started(null); // clean slate
        assertTrue(WidgetUpdater.claim(null));
        assertFalse("rides along with the queued redraw", WidgetUpdater.claim(null));
        assertFalse(WidgetUpdater.claim(null));
        assertTrue("a receiver's redraw always runs, so goAsync() finishes", WidgetUpdater.claim(() -> { }));
        WidgetUpdater.started(() -> { });
        assertFalse("a receiver's redraw doesn't release the queued one", WidgetUpdater.claim(null));
        WidgetUpdater.started(null);
        assertTrue("after it starts reading, a new change needs a new redraw", WidgetUpdater.claim(null));
        WidgetUpdater.started(null);
    }

    @Test
    public void midnightRedrawOnADaylightSavingDay() {
        TimeZone ny = TimeZone.getTimeZone("America/New_York");
        // 2026-11-01 is the US fall-back day (25 hours long).
        long now = ZonedDateTime.of(2026, 11, 1, 22, 0, 0, 0, ZoneId.of("America/New_York")).toInstant().toEpochMilli();
        long expected = ZonedDateTime.of(2026, 11, 2, 0, 1, 0, 0, ZoneId.of("America/New_York")).toInstant().toEpochMilli();
        assertEquals(expected, WidgetModel.refreshAt(null, now, ny));
        assertEquals(LocalDate.of(2026, 11, 1).toEpochDay(), WidgetModel.epochDay(now, ny));
    }

    @Test
    public void pastRemindersAreNotCountedAsMore() {
        TimeZone ist = TimeZone.getTimeZone("Asia/Kolkata");
        long now = ZonedDateTime.of(2026, 11, 3, 12, 0, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
        WidgetModel.Reminder past = new WidgetModel.Reminder("old", now - 3_600_000L);
        WidgetModel.Reminder next = new WidgetModel.Reminder("tea", now + 3_600_000L);
        WidgetModel.Reminder tomorrow = new WidgetModel.Reminder("gym", now + 86_400_000L);
        List<WidgetModel.Reminder> all = Arrays.asList(past, next, tomorrow);
        WidgetModel m = WidgetModel.build(all, 2, now, ist, false);
        assertEquals("Today 1 PM", m.reminderWhen);
        assertEquals("Tea", m.reminderText);
        assertEquals("Tuesday, 3 November", m.date);
        assertEquals(now + 3_600_000L + 60_000L, m.refreshAt);
    }

    @Test
    public void aReminderRingingRightNowStillShows() {
        TimeZone ist = TimeZone.getTimeZone("Asia/Kolkata");
        long now = ZonedDateTime.of(2026, 11, 3, 23, 59, 30, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
        WidgetModel.Reminder r = new WidgetModel.Reminder("sleep", now);
        WidgetModel m = WidgetModel.build(Arrays.asList(r), 0, now, ist, false);
        assertEquals("Sleep", m.reminderText);
        assertEquals(now + 60_000L, m.refreshAt);
    }
}
