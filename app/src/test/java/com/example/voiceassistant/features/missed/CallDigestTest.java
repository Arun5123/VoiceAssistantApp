package com.example.voiceassistant.features.missed;

import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class CallDigestTest {
    private static final long MIDNIGHT = at(0, 0);

    @Test
    public void groupsMissedCallsByPersonNewestFirst() {
        List<Report.Call> calls = new ArrayList<>();
        calls.add(new Report.Call("Ravi", "+91 98765 43210", Report.Call.MISSED, at(10, 0)));
        calls.add(new Report.Call("Amma", "9444012345", Report.Call.MISSED, at(15, 0)));
        calls.add(new Report.Call("Ravi", "098765-43210", Report.Call.MISSED, at(16, 30)));
        List<CallDigest.Caller> out = CallDigest.missedSince(calls, MIDNIGHT);
        assertEquals(2, out.size());
        assertEquals("Ravi", out.get(0).name);
        assertEquals(2, out.get(0).count);
        assertEquals(at(16, 30), out.get(0).latest);
        assertEquals("Amma", out.get(1).name);
        assertEquals(3, CallDigest.total(out));
    }

    @Test
    public void dropsCallsAlreadyReturnedOrFromYesterday() {
        List<Report.Call> calls = new ArrayList<>();
        calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(10, 0)));
        calls.add(new Report.Call("Ravi", "+919876543210", Report.Call.OUTGOING, at(10, 5)));
        calls.add(new Report.Call("Old", "9000000000", Report.Call.MISSED, MIDNIGHT - 3_600_000L));
        calls.add(new Report.Call("Amma", "9444012345", Report.Call.INCOMING, at(9, 0)));
        calls.add(new Report.Call("Amma", "9444012345", Report.Call.MISSED, at(11, 0)));
        List<CallDigest.Caller> out = CallDigest.missedSince(calls, MIDNIGHT);
        assertEquals(1, out.size());
        assertEquals("Amma", out.get(0).name); // talked earlier, but missed her later call
    }

    @Test
    public void unknownAndHiddenNumbers() {
        List<Report.Call> calls = new ArrayList<>();
        calls.add(new Report.Call(null, "8012345678", Report.Call.MISSED, at(12, 0)));
        calls.add(new Report.Call(null, "-2", Report.Call.MISSED, at(13, 0)));
        List<CallDigest.Caller> out = CallDigest.missedSince(calls, MIDNIGHT);
        assertEquals(2, out.size());
        assertFalse(out.get(0).callable()); // the private number, newest
        assertTrue(out.get(1).callable());
        assertEquals("", out.get(1).name);
    }
}
