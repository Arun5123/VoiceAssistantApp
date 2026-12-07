package com.example.voiceassistant.features.morning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.provider.CalendarContract;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * "Good morning" on Robolectric with the real check-in (store, calendar permission, calendar
 * provider). Commands the flow would run (weather, kural) are only recorded.
 */
@RunWith(RobolectricTestRunner.class)
public class MorningConversationTest {
    private Application app;
    private FakeConversation c;
    private final List<String> ran = new ArrayList<>();
    private final MorningFeature feature = new MorningFeature();

    /** Today's calendar: one all-day holiday. */
    public static class FakeCalendar extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            MatrixCursor m = new MatrixCursor(projection);
            long start = LocalDate.now().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
            m.addRow(new Object[]{"Diwali", start, start + 86_400_000L, 1});
            return m;
        }

        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String s, String[] a) { return 0; }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    }

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ConfigManager.setOwnerName(app, "Arun");
        MorningCheckIn.setRunner(ran::add);
    }

    @After
    public void tearDown() {
        MorningCheckIn.setRunner(null);
    }

    private static void waitFor(BooleanSupplier done) {
        long end = System.currentTimeMillis() + 5000;
        while (!done.getAsBoolean() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle();
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("timed out", done.getAsBoolean());
    }

    /** Answers the sleep question and waits for the calendar read. */
    private void answerSleep(String reply) {
        int before = c.said.size();
        assertTrue(c.user(reply));
        waitFor(() -> c.said.size() > before);
    }

    @Test
    public void happyPathWithCalendarThenWeather() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR);
        Robolectric.buildContentProvider(FakeCalendar.class).create(CalendarContract.AUTHORITY);
        feature.handle(c, "good morning");
        assertEquals("Good morning, Arun! Did you sleep well?", c.last());
        answerSleep("yes i slept well");
        String day = c.last();
        assertTrue(day, day.startsWith("Wonderful!"));
        assertTrue(day, day.contains("Diwali"));
        assertTrue(day, day.endsWith("Shall I tell you the weather?"));
        assertTrue(c.user("yes"));
        assertEquals(List.of(MorningFlow.WEATHER_COMMAND), ran);
        assertTrue(MorningCheckIn.ranToday(app));
    }

    @Test
    public void noToWeatherOffersKuralThenLaterSaysBye() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR);
        feature.handle(c, "good morning");
        answerSleep("not really, i woke up many times");
        assertTrue(c.last(), c.last().startsWith("Oh, I'm sorry to hear that, Arun."));
        assertTrue(c.last(), c.last().contains("Your calendar is free today"));
        assertTrue(c.user("no"));
        assertEquals("Okay. Shall I read today's Thirukkural?", c.last());
        assertTrue(c.user("later"));
        // The goodbye now carries the day's tip between the "Alright." and "Have a lovely day".
        assertTrue(c.last(), c.last().startsWith("Alright. ") && c.last().endsWith("Have a lovely day, Arun!"));
        assertTrue(c.last(), c.last().contains("Tip for today"));
        assertFalse(c.waiting());
        assertTrue(ran.isEmpty());
    }

    @Test
    public void unrelatedRepliesRunAsNewCommands() {
        feature.handle(c, "good morning");
        assertFalse(c.user("call ravi"));
        assertTrue(ran.isEmpty());

        FakeConversation again = new FakeConversation(app);
        MorningFlow.Plan p = new MorningFlow.Plan();
        p.name = "Arun";
        p.runner = ran::add;
        MorningFlow.start(again, p);
        assertTrue(again.user("good"));
        assertFalse(again.user("tell me a joke"));
        assertTrue(ran.isEmpty());
    }

    @Test
    public void withoutCalendarPermissionItNamesTheButton() {
        feature.handle(c, "good morning");
        answerSleep("so so");
        assertTrue(c.last(), c.last().contains("Allow feature permissions"));
        assertTrue(c.last(), c.last().endsWith("Shall I tell you the weather?"));
        assertTrue(c.user("stop"));
        // The goodbye now carries the day's tip between the "Okay." and "Have a lovely day".
        assertTrue(c.last(), c.last().startsWith("Okay. ") && c.last().endsWith("Have a lovely day, Arun!"));
        assertTrue(c.last(), c.last().contains("Tip for today"));
        assertTrue(ran.isEmpty());
    }

    @Test
    public void sleepQuestionOnlyOnceADay() {
        feature.handle(c, "good morning");
        answerSleep("fine");
        FakeConversation second = new FakeConversation(app);
        feature.handle(second, "good morning");
        waitFor(() -> !second.said.isEmpty());
        assertTrue(second.last(), second.last().startsWith("Good morning, Arun! "));
        assertFalse(second.last(), second.last().contains("sleep"));
    }

    @Test
    public void turningItOffAndOn() {
        feature.handle(c, "stop the morning check-in");
        assertTrue(c.last(), c.last().startsWith("Okay, no more morning check-ins."));
        assertFalse(MorningCheckIn.isOn(app));
        assertFalse(MorningCheckIn.onUnlock(app));
        feature.handle(c, "turn on the morning check-in");
        assertTrue(MorningCheckIn.isOn(app));
    }
}
