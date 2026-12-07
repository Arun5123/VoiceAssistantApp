package com.example.voiceassistant.features.missed;

import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.ZONE;
import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.daysAgo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BillDigestTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 31);

    @Test
    public void billDueTomorrowIsListed() {
        List<Report.Sms> inbox = new ArrayList<>();
        inbox.add(new Report.Sms("VM-TNEBLT", "Your electricity bill of Rs.1,240.00 is due on 01-11-2026. Pay online.", daysAgo(5)));
        List<BillDigest.Due> due = BillDigest.dueSoon(inbox, TODAY, 3, ZONE);
        assertEquals(1, due.size());
        assertEquals("Electricity", due.get(0).biller);
        assertEquals(1240.0, due.get(0).amount, 0.001);
        assertEquals(LocalDate.of(2026, 11, 1), due.get(0).date);
    }

    @Test
    public void farOffPastAndPaidBillsAreLeftOut() {
        List<Report.Sms> inbox = new ArrayList<>(); // newest first
        inbox.add(new Report.Sms("JM-AIRTEL", "Payment of Rs 499 received for your Airtel postpaid. Thank you.", daysAgo(1)));
        inbox.add(new Report.Sms("JM-AIRTEL", "Your Airtel postpaid bill of Rs 499 is due on 02-11-2026.", daysAgo(6)));
        inbox.add(new Report.Sms("AX-HDFCBK", "HDFC Credit Card: Total due Rs 8,450. Pay by 20 Nov.", daysAgo(2)));
        inbox.add(new Report.Sms("VM-TNEBLT", "Your electricity bill of Rs 900 is due on 25-10-2026.", daysAgo(12)));
        assertTrue(BillDigest.dueSoon(inbox, TODAY, 3, ZONE).isEmpty());
    }

    @Test
    public void newestMessagePerBillerWins() {
        List<Report.Sms> inbox = new ArrayList<>();
        inbox.add(new Report.Sms("VM-TNEBLT", "Reminder: electricity bill Rs 1,240 due on 02-11-2026.", daysAgo(1)));
        inbox.add(new Report.Sms("VM-TNEBLT", "Your electricity bill of Rs 1,240 is due on 02-11-2026.", daysAgo(8)));
        assertEquals(1, BillDigest.dueSoon(inbox, TODAY, 3, ZONE).size());
    }
}
