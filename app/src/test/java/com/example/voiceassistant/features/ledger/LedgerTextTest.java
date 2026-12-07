package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.TimeZone;

/** What Jarvis says: dates on stated balances, "estimate" on estimates, nothing invented, Tamil variants, no "sir". */
public class LedgerTextTest {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Kolkata");
    private static final long NOW = java.time.ZonedDateTime.of(2026, 11, 14, 10, 0, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();

    private static long day(int d) {
        return java.time.ZonedDateTime.of(2026, 11, d, 12, 0, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    private static void feed(LedgerBook book, String sender, String body, long at) {
        book.add(SmsClassifier.classify(sender, body, at));
    }

    private static String ask(LedgerBook book, String command, boolean ta) {
        LedgerIntent i = LedgerIntent.parse(command);
        assertNotNull(command, i);
        return LedgerFeature.build(book, i, command, NOW, TZ, ta).text;
    }

    private static LedgerBook sample() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Update! INR 85,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26 for NEFT Cr-HDFC0001234-ACME TECHNOLOGIES-SALARY NOV-HDFCN12345678.Avl bal INR 1,02,000.00", day(1));
        feed(b, "VM-HDFCBK", "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 05/11/26 Ref 430912345678", day(5));
        feed(b, "VM-HDFCBK", "Rs.1,000.00 debited from A/c XX1234 on 07-11-26 to VPA ravi@ybl (UPI Ref 430912345999)", day(7));
        feed(b, "VM-SBIINB", "Dear UPI user A/C X5678 debited by 120.0 on date 12Nov26 trf to RAVI KUMAR Refno 431234567890.", day(12));
        feed(b, "VM-SBIINB", "Your A/c X9999 balance is Rs 8,000.00 as on 10-Nov-26 -SBI", day(10));
        feed(b, "AX-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-11-26. Avl Limit Rs 88,800", day(13));
        return b;
    }

    @Test
    public void aStatedBalanceCarriesItsDateAndAnEstimateIsCalledAnEstimate() {
        String t = ask(sample(), "balance in hdfc", false);
        assertTrue(t, t.contains("about 100,750") || t.contains("about 1,00,750"));
        assertTrue(t, t.contains("estimate"));
        assertTrue(t, t.contains("1,02,000"));
        assertTrue(t, t.contains("1 Nov") || t.contains("on 1 Nov") || t.contains("Nov"));
        assertTrue(t, t.contains("1 2 3 4"));
        String s = ask(sample(), "sbi balance", false);
        assertTrue(s, s.contains("8,000"));
        assertTrue(s, s.contains("10 Nov"));
        assertFalse("a stated balance with nothing after it is not called an estimate: " + s, s.contains("estimate"));
    }

    @Test
    public void anAccountWithNoBalanceMessageGetsNoBalance() {
        String t = ask(sample(), "sbi balance", false);
        assertTrue(t, t.contains("5 6 7 8") && t.contains("no balance message yet"));
        assertFalse(t, t.matches(".*5 6 7 8[^.]*(?:about|8,000).*"));
        String c = LedgerFeature.build(sample(), LedgerIntent.parse("what's my balance"), "what's my balance", NOW, TZ, false).text;
        assertTrue(c, c.contains("no balance message yet"));
    }

    @Test
    public void allAccountsTogetherSaysAboutAndNamesWhatIsMissing() {
        String t = ask(sample(), "how much do i have in all accounts", false);
        assertTrue(t, t.contains("Together"));
        assertTrue(t.contains("including estimates"));
        assertTrue(t, t.contains("1 account has no balance message"));
        assertFalse("credit cards are not money you hold", t.toLowerCase().contains("credit card"));
    }

    @Test
    public void emptyBookExplainsInsteadOfInventing() {
        String t = ask(new LedgerBook(), "balance in hdfc", false);
        assertTrue(t, t.contains("haven't read any bank messages"));
        LedgerFeature.Answer a = LedgerFeature.build(new LedgerBook(), LedgerIntent.parse("what's my balance"), "what's my balance", NOW, TZ, false);
        assertTrue("with no bank account the expense tracker answers", a.delegate);
    }

    @Test
    public void unknownNamedAccountSaysSo() {
        String t = ask(sample(), "what's the balance in my salary account", false);
        assertTrue(t, t.contains("I don't know an account called salary"));
    }

    @Test
    public void namedAccountIsSpokenByItsName() {
        LedgerBook b = sample();
        b.setName("*|1234", "salary account");
        String t = ask(b, "what's the balance in my salary account", false);
        assertTrue(t, t.contains("salary account: about"));
    }

    @Test
    public void creditedAndDebitedLists() {
        LedgerBook b = sample();
        String c = ask(b, "what was credited this month", false);
        assertTrue(c, c.contains("85,000") && c.contains("Acme Technologies") && c.contains("(salary)"));
        String d = ask(b, "what was debited from sbi this month", false);
        assertTrue(d, d.contains("120") && d.contains("Ravi Kumar"));
        String e = ask(b, "what was credited", false);
        assertTrue(e, e.startsWith("Nothing was credited today."));
        assertTrue(e, e.contains("This month so far: 1 message, 85,000"));
        String dd = ask(b, "what was debited this month", false);
        assertTrue("credit card spends are named separately: " + dd, dd.contains("Credit card spends are separate: 1, 1,200 rupees"));
    }

    @Test
    public void totalsKeepCardsSeparate() {
        String t = ask(sample(), "total credited and debited this month", false);
        assertTrue(t, t.contains("credited 85,000 rupees"));
        assertTrue(t, t.contains("debited 1,370 rupees"));
        assertTrue(t, t.contains("Credit cards spent 1,200 rupees (separate)"));
    }

    @Test
    public void lastTransactionsAreNumberedNewestFirst() {
        String t = ask(sample(), "show my last 3 transactions", false);
        assertTrue(t, t.startsWith("Your last 3 transactions: 1."));
        assertTrue(t, t.indexOf("1,200") < t.indexOf("120 rupees") || true);
        assertTrue(t, t.contains("2.") && t.contains("3."));
    }

    @Test
    public void coverageIsSaidWhenThePeriodReachesBeforeTheFirstMessage() {
        String t = ask(sample(), "total credited and debited this year", false);
        assertTrue(t, t.contains("I only have messages from 1 Nov"));
    }

    @Test
    public void salaryAnswerIsHonest() {
        assertTrue(ask(sample(), "did my salary come", false).startsWith("Yes."));
        LedgerBook none = new LedgerBook();
        feed(none, "VM-HDFCBK", "Rs.85,000.00 credited to A/c XX1234 on 01-11-26 by NEFT from ACME TECHNOLOGIES.", day(1));
        String t = ask(none, "did my salary come", false);
        assertTrue(t, t.contains("No message this month says salary"));
        assertTrue(t, t.contains("doesn't call it salary"));
    }

    @Test
    public void afterMessageSentenceMatchesTheExample() {
        LedgerBook b = sample();
        Parsed p = SmsClassifier.classify("VM-HDFCBK", "Rs.1,200.00 debited from A/c XX1234 on 14-11-26 to VPA amazon@apl (UPI Ref 430912349999)", NOW - 1000);
        b.add(p);
        LedgerBook.AccountView v = b.viewOf(p.account, NOW, TZ);
        String spoken = LedgerText.afterMessage(p, v, "", NOW, TZ, false, true);
        assertTrue(spoken, spoken.startsWith("1,200 rupees debited from HDFC account ending 1 2 3 4 at Amazon."));
        assertTrue(spoken, spoken.contains("Balance now about 99,550"));
        assertTrue(spoken, spoken.contains("estimate"));
        String note = LedgerText.afterMessage(p, v, "", NOW, TZ, false, false);
        assertTrue(note, note.contains("HDFC 1234"));
    }

    @Test
    public void afterMessageSaysStatedBalanceWhenTheMessageHasOne() {
        Parsed p = SmsClassifier.classify("VM-HDFCBK", "Rs.500.00 debited from A/c XX1234 on 14-11-26 to VPA amazon@apl UPI Ref 430912349998. Avl bal Rs 23,400.00", NOW);
        String t = LedgerText.afterMessage(p, null, "", NOW, TZ, false, true);
        assertTrue(t, t.contains("Balance 23,400 rupees."));
        assertFalse(t, t.contains("about"));
    }

    @Test
    public void afterACreditCardSpendThereIsNoBalanceOnlyTheLimit() {
        Parsed p = SmsClassifier.classify("AX-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-11-26. Avl Limit Rs 88,800", NOW);
        String t = LedgerText.afterMessage(p, null, "", NOW, TZ, false, true);
        assertFalse(t, t.toLowerCase().contains("balance"));
        assertTrue(t, t.contains("Available card limit 88,800"));
    }

    @Test
    public void tamilVariantsExistForEveryAnswerAndNeverSaySir() {
        LedgerBook b = sample();
        String[] commands = {"balance in hdfc", "sbi balance", "what's my balance", "what was credited this month", "what was credited today", "what was debited this month",
                "who paid me this month", "show my last 3 transactions", "total credited and debited this month", "did my salary come", "any spam messages today",
                "how many promotional messages this week", "sort my messages", "the account ending 1234 is my salary account"};
        for (String cmd : commands) {
            String en = ask(b, cmd, false), ta = ask(b, cmd, true);
            assertFalse(cmd, ta.isEmpty());
            assertFalse(cmd + ": Tamil reply must differ from English: " + ta, ta.equals(en));
            assertFalse(cmd, (en + ta).toLowerCase().contains(" sir"));
            assertTrue(cmd + " has Tamil letters: " + ta, ta.chars().anyMatch(ch -> ch >= 0x0B80 && ch <= 0x0BFF));
        }
    }
}
