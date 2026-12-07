package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.TimeZone;

/** Money honesty (batch 12, decision 15): the source and age of every balance, unverified senders, jumps, negatives, gaps. */
public class LedgerHonestyTest {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Kolkata");
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final long NOW = ZonedDateTime.of(2026, 11, 14, 10, 0, 0, 0, IST).toInstant().toEpochMilli();
    private static final Account HDFC = new Account(Account.Type.BANK, "HDFC", "1234");
    private static int seq;

    private static long day(int d, int hour) {
        return ZonedDateTime.of(2026, 11, d, hour, 5, 0, 0, IST).toInstant().toEpochMilli();
    }

    private static Parsed balanceMsg(long at, double balance, String sender) {
        Parsed p = new Parsed();
        p.kind = Parsed.Kind.BALANCE;
        p.account = HDFC;
        p.balance = balance;
        p.sender = sender;
        p.at = at;
        p.id = "b" + (seq++);
        return p;
    }

    private static Parsed txn(long at, Parsed.Dir dir, double amount, double balance, String sender) {
        Parsed p = new Parsed();
        p.kind = Parsed.Kind.TRANSACTION;
        p.dir = dir;
        p.status = Parsed.Status.DONE;
        p.amount = amount;
        p.account = HDFC;
        p.balance = balance;
        p.sender = sender;
        p.at = at;
        p.id = "t" + (seq++);
        p.refHash = "r" + seq;
        return p;
    }

    private static String ask(LedgerBook book, String command, boolean ta) {
        LedgerIntent i = LedgerIntent.parse(command);
        assertNotNull(command, i);
        return LedgerFeature.build(book, i, command, NOW, TZ, ta).text;
    }

    // ------------------------------------------------------------------ source and age

    @Test
    public void everyBalanceNamesItsSmsSourceAndTheTimeOfDay() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(13, 15), 20_000, "HDFCBK"));
        String t = ask(b, "balance in hdfc", false);
        assertTrue(t, t.contains("as of the HDFC SMS at 3:05 pm yesterday"));
        assertTrue(t, t.contains("20,000"));
    }

    @Test
    public void anEstimateNamesTheSmsThatItStartsFromAndWhen() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(10, 12), 20_000, "VM-HDFCBK".replace("VM-", "")));
        b.add(txn(day(12, 9), Parsed.Dir.DEBIT, 500, Double.NaN, "HDFCBK"));
        String t = ask(b, "balance in hdfc", false);
        assertTrue(t, t.contains("estimate") && t.contains("the HDFC SMS said") && t.contains("12:05 pm on 10 Nov"));
    }

    @Test
    public void aSenderTheAppDoesNotKnowIsNamedByItsHeader() {
        LedgerBook b = new LedgerBook();
        Parsed p = balanceMsg(day(13, 15), 20_000, "ZZBANK");
        p.account = new Account(Account.Type.BANK, "", "1234");
        b.add(p);
        String t = ask(b, "what's my balance", false);
        assertTrue(t, t.contains("the ZZBANK SMS") || t.contains("bank SMS"));
    }

    @Test
    public void tamilBalanceNamesTheSourceToo() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(13, 15), 20_000, "HDFCBK"));
        String t = ask(b, "balance in hdfc", true);
        assertTrue(t, t.contains("HDFC SMS") && t.contains("நிலவரப்படி") && t.contains("நேற்று"));
        assertFalse(t.toLowerCase().contains("sir"));
        assertFalse(t.contains("சார்"));
    }

    // ------------------------------------------------------------------ unverified senders

    @Test
    public void aMoneyMessageFromAnUnknownSenderStaysOutOfBalancesAndTotals() {
        SenderTrust.Lists lists = new SenderTrust.Lists();
        LedgerBook b = new LedgerBook();
        b.setExcluded(p -> SenderTrust.excluded(p, lists));
        b.add(txn(day(1, 12), Parsed.Dir.CREDIT, 85_000, 102_000, "HDFCBK"));
        b.add(txn(day(2, 12), Parsed.Dir.CREDIT, 500_000, 999_999, "QWERTY"));
        List<LedgerBook.AccountView> views = b.accounts(NOW, TZ);
        assertEquals(1, views.size());
        assertEquals("the fake message does not set the balance", 102_000, views.get(0).statedBalance, 0.001);
        LedgerBook.Totals t = b.totals(day(1, 0), NOW, null);
        assertEquals(85_000, t.credited, 0.001);
        assertEquals(1, t.credits);
        assertEquals("the message is still in the book", 2, b.all().size());
    }

    @Test
    public void trustingTheSenderCountsItAgainAndIgnoringABankHeaderDropsIt() {
        SenderTrust.Lists lists = new SenderTrust.Lists();
        LedgerBook b = new LedgerBook();
        b.setExcluded(p -> SenderTrust.excluded(p, lists));
        b.add(txn(day(2, 12), Parsed.Dir.CREDIT, 500, 9_999, "QWERTY"));
        assertTrue(b.accounts(NOW, TZ).isEmpty());
        lists.trusted.add("QWERTY");
        assertEquals(1, b.accounts(NOW, TZ).size());
        lists.ignored.add("QWERTY");
        assertTrue("ignored wins over trusted", b.accounts(NOW, TZ).isEmpty());
        lists.ignored.clear();
        lists.ignored.add("HDFCBK");
        b.add(txn(day(3, 12), Parsed.Dir.DEBIT, 100, 8_000, "HDFCBK"));
        assertEquals("a known bank the user chose to ignore is dropped too", 1, b.accounts(NOW, TZ).size());
    }

    @Test
    public void onlyMoneyMessagesWithAHeaderAreJudged() {
        SenderTrust.Lists lists = new SenderTrust.Lists();
        assertFalse("no header (older entry or a phone number)", SenderTrust.excluded(txn(1, Parsed.Dir.CREDIT, 1, 1, ""), lists));
        Parsed promo = new Parsed();
        promo.kind = Parsed.Kind.PROMOTION;
        promo.sender = "QWERTY";
        assertFalse("not money", SenderTrust.excluded(promo, lists));
        assertFalse(SenderTrust.excluded(txn(1, Parsed.Dir.CREDIT, 1, 1, "SBIINB"), lists));
        assertFalse(SenderTrust.excluded(txn(1, Parsed.Dir.CREDIT, 1, 1, "PYTMPB"), lists));
        assertTrue(SenderTrust.excluded(txn(1, Parsed.Dir.CREDIT, 1, 1, "QWERTY"), lists));
        assertEquals("HDFCBK", SenderTrust.header("VM-HDFCBK-S"));
        assertEquals("QWERTY", SenderTrust.header(" qwerty "));
    }

    @Test
    public void theSenderListIsSpokenAndEditableByVoice() {
        assertEquals(LedgerIntent.Type.IGNORE_SENDER, LedgerIntent.parse("ignore sender qwerty").type);
        assertEquals("QWERTY", LedgerIntent.parse("ignore sender qwerty").name);
        assertEquals(LedgerIntent.Type.IGNORE_SENDER, LedgerIntent.parse("don't count messages from zzbank in my money book").type);
        assertEquals(LedgerIntent.Type.TRUST_SENDER, LedgerIntent.parse("trust sender qwerty").type);
        assertEquals(LedgerIntent.Type.TRUST_SENDER, LedgerIntent.parse("count messages from vm-hdfcbk in my money book").type);
        assertEquals("HDFCBK", LedgerIntent.parse("count messages from vm-hdfcbk in my money book").name);
        assertEquals(LedgerIntent.Type.SENDERS, LedgerIntent.parse("which senders are ignored").type);
        assertEquals(LedgerIntent.Type.SENDERS, LedgerIntent.parse("show unverified senders").type);
        SenderTrust.Lists lists = new SenderTrust.Lists();
        lists.ignored.add("QWERTY");
        java.util.Map<String, Integer> ex = new java.util.LinkedHashMap<>();
        ex.put("QWERTY", 2);
        ex.put("ZZBANK", 1);
        String t = SenderTrust.listText(ex, lists, false);
        assertTrue(t, t.contains("QWERTY (2 messages, ignored by you)") && t.contains("ZZBANK (1 message)") && t.contains("trust sender"));
        assertTrue(SenderTrust.listText(new java.util.LinkedHashMap<>(), lists, false).contains("No sender is being left out"));
        assertTrue(SenderTrust.ignored("QWERTY", true).contains("QWERTY"));
        assertFalse(SenderTrust.trusted("QWERTY", false).toLowerCase().contains("sir"));
    }

    @Test
    public void normalSentencesAreNotMistakenForSenderCommands() {
        assertFalse(LedgerIntent.parse("ignore the call from ravi") != null && LedgerIntent.parse("ignore the call from ravi").type == LedgerIntent.Type.IGNORE_SENDER);
        assertFalse(LedgerIntent.parse("count messages from ravi") != null && LedgerIntent.parse("count messages from ravi").type == LedgerIntent.Type.TRUST_SENDER);
    }

    // ------------------------------------------------------------------ jumps and negatives

    @Test
    public void aBalanceFarFromWhatTheMessagesExplainIsQueriedAndLeftOutOfTheTotal() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(1, 12), 20_000, "HDFCBK"));
        b.add(txn(day(3, 12), Parsed.Dir.DEBIT, 100, 450_000, "HDFCBK"));
        LedgerBook.AccountView v = b.accounts(NOW, TZ).get(0);
        assertTrue(v.implausibleJump);
        assertEquals(20_000, v.jumpFrom, 0.001);
        String t = ask(b, "balance in hdfc", false);
        assertTrue(t, t.contains("450,000") || t.contains("4,50,000"));
        assertTrue(t, t.contains("nothing in my messages explains") && t.contains("bank's app"));
    }

    @Test
    public void anOrdinaryChangeIsNotQueried() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(1, 12), 20_000, "HDFCBK"));
        b.add(txn(day(3, 12), Parsed.Dir.DEBIT, 100, 19_900, "HDFCBK"));
        b.add(txn(day(5, 12), Parsed.Dir.CREDIT, 60_000, 79_900, "HDFCBK"));
        for (LedgerBook.AccountView v : b.accounts(NOW, TZ)) {
            assertFalse(v.implausibleJump);
            assertFalse(v.negative);
        }
        assertFalse(ask(b, "balance in hdfc", false).contains("explains"));
    }

    @Test
    public void aSmallMissingPaymentIsAGapNotAJump() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(1, 12), 20_000, "HDFCBK"));
        b.add(balanceMsg(day(3, 12), 15_000, "HDFCBK"));
        assertFalse(b.accounts(NOW, TZ).get(0).implausibleJump);
    }

    @Test
    public void aNegativeBalanceIsQueriedAndNotAddedUp() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(13, 12), -1_500, "HDFCBK"));
        Parsed other = balanceMsg(day(13, 13), 8_000, "SBIINB");
        other.account = new Account(Account.Type.BANK, "SBI", "9999");
        b.add(other);
        Parsed third = balanceMsg(day(13, 14), 2_000, "ICICIB");
        third.account = new Account(Account.Type.BANK, "ICICI", "7777");
        b.add(third);
        LedgerBook.AccountView neg = null;
        for (LedgerBook.AccountView v : b.accounts(NOW, TZ)) if (v.account.last4.equals("1234")) neg = v;
        assertTrue(neg.negative);
        String t = ask(b, "what's my balance", false);
        assertTrue(t, t.contains("below zero") && t.contains("bank's app"));
        assertTrue(t, t.contains("Together") && t.contains("10,000") && t.contains("left the balances that need checking out"));
        assertFalse(t, t.contains("8,500"));
        String ta = ask(b, "what's my balance", true);
        assertTrue(ta, ta.contains("மைனஸ"));
    }

    // ------------------------------------------------------------------ the weekly gap check

    @Test
    public void twoBalanceMessagesThatDoNotAgreeWithThePaymentsBetweenThemAreAGap() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(10, 12), 20_000, "HDFCBK"));
        b.add(txn(day(11, 12), Parsed.Dir.DEBIT, 500, 19_500, "HDFCBK"));
        assertTrue("consistent so far", LedgerGap.find(b, NOW).isEmpty());
        b.add(balanceMsg(day(13, 12), 15_000, "HDFCBK"));
        List<LedgerGap.Gap> gaps = LedgerGap.find(b, NOW);
        assertEquals(1, gaps.size());
        assertEquals(-4_500, gaps.get(0).missing, 0.001);
        String t = LedgerGap.text(gaps, NOW, TZ, false, false);
        assertTrue(t, t.contains("may be missing some SMS") && t.contains("4,500") && t.contains("went out") && t.contains("update my money book"));
        String ta = LedgerGap.text(gaps, NOW, TZ, true, false);
        assertTrue(ta, ta.contains("SMS"));
    }

    @Test
    public void nothingMissingSaysNothingUnlessAsked() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(10, 12), 20_000, "HDFCBK"));
        b.add(txn(day(11, 12), Parsed.Dir.CREDIT, 500, 20_500, "HDFCBK"));
        List<LedgerGap.Gap> none = LedgerGap.find(b, NOW);
        assertTrue(none.isEmpty());
        assertEquals("", LedgerGap.text(none, NOW, TZ, false, false));
        assertTrue(LedgerGap.text(none, NOW, TZ, false, true).contains("can't see a missing message"));
    }

    @Test
    public void aPaymentWithNoRupeeAmountMakesThePairUnjudgeable() {
        LedgerBook b = new LedgerBook();
        b.add(balanceMsg(day(10, 12), 20_000, "HDFCBK"));
        Parsed odd = txn(day(11, 12), Parsed.Dir.DEBIT, 0, Double.NaN, "HDFCBK");
        odd.unknownAmount = true;
        b.add(odd);
        b.add(balanceMsg(day(13, 12), 15_000, "HDFCBK"));
        assertTrue(LedgerGap.find(b, NOW).isEmpty());
    }

    @Test
    public void onlyTheLastTwoWeeksAreChecked() {
        LedgerBook b = new LedgerBook();
        long now = ZonedDateTime.of(2026, 11, 30, 10, 0, 0, 0, IST).toInstant().toEpochMilli();
        b.add(balanceMsg(day(1, 12), 20_000, "HDFCBK"));
        b.add(balanceMsg(day(3, 12), 15_000, "HDFCBK"));
        assertTrue("an old gap is not nagged about again", LedgerGap.find(b, now).isEmpty());
    }

    @Test
    public void theCheckRunsAtMostOnceAWeek() {
        long day = 86_400_000L;
        assertTrue(LedgerGap.due(0, NOW));
        assertFalse(LedgerGap.due(NOW - 3 * day, NOW));
        assertTrue(LedgerGap.due(NOW - 8 * day, NOW));
    }

    @Test
    public void gapCheckAndSenderPhrasesRouteToTheLedger() {
        assertEquals(LedgerIntent.Type.GAP_CHECK, LedgerIntent.parse("is my money book missing any sms").type);
        assertEquals(LedgerIntent.Type.GAP_CHECK, LedgerIntent.parse("is my money book complete").type);
        assertEquals(LedgerIntent.Type.GAP_CHECK, LedgerIntent.parse("are there gaps in my ledger").type);
        assertEquals(LedgerIntent.Type.AUDIT_BOOK, LedgerIntent.parse("check my money book").type);
        assertEquals(LedgerIntent.Type.DOUBLE_ENTRIES, LedgerIntent.parse("any double entries").type);
    }

    @Test
    public void auditReconcilesOlderGapsAndDoubleEntriesReportSuspiciousPairs() {
        LedgerBook clean = new LedgerBook();
        clean.add(balanceMsg(day(1, 12), 20_000, "HDFCBK"));
        clean.add(txn(day(2, 12), Parsed.Dir.DEBIT, 500, 19_500, "HDFCBK"));
        assertTrue(LedgerGap.audit(clean, NOW, TZ, false).contains("checks out"));
        assertTrue(LedgerGap.doubleEntriesText(clean, NOW, TZ, false).contains("didn't find any double entries"));

        LedgerBook suspect = new LedgerBook();
        Parsed a = txn(day(5, 10), Parsed.Dir.DEBIT, 400, 9_600, "HDFCBK");
        a.id = "id1";
        a.refHash = "";
        a.party = "Cafe";
        Parsed b = txn(day(5, 10) + 10 * 60_000L, Parsed.Dir.DEBIT, 400, 9_200, "HDFCBK");
        b.id = "id2";
        b.refHash = "";
        b.party = "Cafe";
        suspect.add(a);
        suspect.add(b);
        assertEquals(1, LedgerGap.doubleEntries(suspect).size());
        assertTrue(LedgerGap.doubleEntriesText(suspect, NOW, TZ, false).contains("double entry"));
    }
}
