package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.safety.FindPhoneHistory.Entry;
import com.example.voiceassistant.features.safety.FindPhoneHistory.Kind;

import org.junit.Test;

import java.util.TimeZone;

public class FindPhoneHistoryTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    // 2027-01-15 18:42 IST
    private static final long AT = 1_768_482_720_000L;
    private static final String REPLY = "Find my phone: https://maps.google.com/?q=13.0827,80.2707 (accurate to 20 m) Battery 54%.";

    @Test public void keepsLastTwentyNewestFirst() {
        FindPhoneHistory h = new FindPhoneHistory();
        for (int i = 0; i < 25; i++) h.add(new Entry(AT + i, Kind.RING, "+91" + i, "", false));
        assertEquals(FindPhoneHistory.MAX, h.entries().size());
        assertEquals(AT + 24, h.entries().get(0).timeMs);
        assertEquals(AT + 5, h.entries().get(19).timeMs);
    }

    @Test public void roundTripsWithAwkwardText() {
        FindPhoneHistory h = new FindPhoneHistory();
        h.add(new Entry(AT, Kind.LOCATE, "+919876543210", "line1\nline2\ttab \\ back", true));
        h.add(new Entry(AT + 1, Kind.BLOCKED, null, "", false));
        FindPhoneHistory back = FindPhoneHistory.parse(h.serialize());
        assertEquals(2, back.entries().size());
        Entry loc = back.entries().get(1);
        assertEquals(Kind.LOCATE, loc.kind);
        assertEquals("line1\nline2\ttab \\ back", loc.reply);
        assertTrue(loc.sent);
        assertEquals("an unknown number", back.entries().get(0).number);
    }

    @Test public void damagedLinesSkipped() {
        FindPhoneHistory h = FindPhoneHistory.parse("x\tLOCATE\ta\tb\t1\n5\tNOPE\ta\tb\t1\n7\tRING\t+91\t\t0\n");
        assertEquals(1, h.entries().size());
        assertEquals(0, FindPhoneHistory.parse(null).entries().size());
    }

    @Test public void locateMessageSaysWhoWhenAndWhat() {
        String m = FindPhoneHistory.message(new Entry(AT, Kind.LOCATE, "+919876543210", REPLY, true), IST, false);
        assertTrue(m, m.startsWith("Your location was sent to +919876543210 at 6:42 pm by find-my-phone."));
        assertTrue(m.contains(REPLY));
        String failed = FindPhoneHistory.message(new Entry(AT, Kind.LOCATE, "+919876543210", REPLY, false), IST, false);
        assertTrue(failed.contains("could not be sent"));
    }

    @Test public void blockMessage() {
        String m = FindPhoneHistory.message(new Entry(AT, Kind.BLOCKED, "+919876543210", "", false), IST, false);
        assertEquals("3 wrong find-my-phone codes from +919876543210, blocked for an hour (at 6:42 pm). Nothing was sent to them.", m);
    }

    @Test public void lockScreenTextHasNoNumberOrLocation() {
        for (boolean ta : new boolean[]{false, true}) {
            for (Kind k : Kind.values()) {
                String pub = FindPhoneHistory.title(k, ta) + " " + FindPhoneHistory.lockedText(ta);
                assertFalse(pub.contains("maps"));
                assertFalse(pub.matches(".*\\d{4,}.*"));
            }
        }
    }

    @Test public void tamilMessagesKeepTheFacts() {
        String m = FindPhoneHistory.message(new Entry(AT, Kind.LOCATE, "+919876543210", REPLY, true), IST, true);
        assertTrue(m.contains("+919876543210"));
        assertTrue(m.contains("6:42 pm"));
        assertTrue(m.contains(REPLY));
        assertTrue(FindPhoneHistory.message(new Entry(AT, Kind.RING, "+919876543210", "", false), IST, true).contains("+919876543210"));
    }

    @Test public void listLines() {
        assertEquals("15 Jan, 6:42 pm - rung by +919876543210",
                FindPhoneHistory.listLine(new Entry(AT, Kind.RING, "+919876543210", "", false), IST));
        assertTrue(FindPhoneHistory.listLine(new Entry(AT, Kind.LOCATE, "+91", REPLY, true), IST).contains(REPLY));
    }
}
