package com.example.voiceassistant.features.sheets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.dues.DuesReport;
import com.example.voiceassistant.features.ledger.Account;
import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.money.Entry;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilderFactory;

public class SheetsTest {
    static final ZoneId Z = ZoneId.of("Asia/Kolkata");

    static long at(int y, int m, int d, int h, int min) {
        return java.time.ZonedDateTime.of(y, m, d, h, min, 0, 0, Z).toInstant().toEpochMilli();
    }

    static Parsed debit(long when, double amt, String party, String cat, Account a, double bal) {
        Parsed p = new Parsed();
        p.kind = Parsed.Kind.TRANSACTION;
        p.dir = Parsed.Dir.DEBIT;
        p.status = Parsed.Status.DONE;
        p.amount = amt;
        p.party = party;
        p.category = cat;
        p.account = a;
        p.balance = bal;
        p.at = when;
        return p;
    }

    static Parsed credit(long when, double amt, String party, Parsed.Sub sub, Account a) {
        Parsed p = debit(when, amt, party, "", a, Double.NaN);
        p.dir = Parsed.Dir.CREDIT;
        p.sub = sub;
        return p;
    }

    static final Account HDFC = new Account(Account.Type.BANK, "HDFC", "1234");
    static final Account CARD = new Account(Account.Type.CREDIT_CARD, "ICICI", "9876");

    static List<MoneyRows.Tx> sampleRows() {
        List<Parsed> money = new ArrayList<>();
        money.add(credit(at(2026, 10, 1, 9, 0), 50000, "ACME <Ltd> & Co", Parsed.Sub.SALARY, HDFC));
        money.add(debit(at(2026, 10, 3, 13, 5), 250.5, "Swiggy", "food", HDFC, 49749.5));
        money.add(debit(at(2026, 11, 2, 8, 0), 1000, "Fuel \"Bunk\"", "fuel", CARD, Double.NaN));
        money.add(debit(at(2026, 11, 5, 8, 0), 1000, "", "", HDFC, 40000));
        Parsed pay = debit(at(2026, 11, 6, 8, 0), 1000, "", "", HDFC, Double.NaN);
        pay.sub = Parsed.Sub.CARD_PAYMENT;
        money.add(pay);
        List<Entry> manual = new ArrayList<>();
        manual.add(new Entry(1, 120, false, "food", "lunch", at(2026, 11, 7, 12, 0)));
        manual.add(new Entry(2, 300, true, "income", "from ravi", at(2026, 11, 8, 12, 0)));
        return MoneyRows.merge(MoneyRows.fromLedger(money, a -> a.equals(HDFC) ? "salary account" : ""), MoneyRows.fromManual(manual));
    }

    // ------------------------------------------------------------------ xlsx

    static Map<String, String> unzip(byte[] bytes) {
        Map<String, String> out = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) out.put(e.getName(), new String(z.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException ex) {
            throw new AssertionError(ex);
        }
        return out;
    }

    static Document parse(String xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new AssertionError("not well-formed: " + e.getMessage() + "\n" + xml, e);
        }
    }

    @Test
    public void moneyWorkbookIsAValidZipOfWellFormedXml() {
        List<DuesReport.Line> dues = new ArrayList<>();
        dues.add(new DuesReport.Line("Credit card bill", 200000, at(2026, 12, 4, 0, 0), "this week", "SMS"));
        Xlsx.Workbook wb = SheetWorkbooks.money(sampleRows(), dues, Z);
        byte[] bytes = Xlsx.toBytes(wb);
        assertTrue(bytes.length > 500);
        assertEquals('P', bytes[0]);
        assertEquals('K', bytes[1]);
        Map<String, String> parts = unzip(bytes);
        for (String need : new String[]{"[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels",
                "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/worksheets/sheet3.xml"}) {
            assertNotNull("missing " + need, parts.get(need));
            parse(parts.get(need));
        }
        Document book = parse(parts.get("xl/workbook.xml"));
        NodeList sheets = book.getElementsByTagNameNS("*", "sheet");
        assertEquals(3, sheets.getLength());
        assertEquals("Transactions", sheets.item(0).getAttributes().getNamedItem("name").getNodeValue());
        assertEquals("Monthly", sheets.item(1).getAttributes().getNamedItem("name").getNodeValue());
        assertEquals("Dues", sheets.item(2).getAttributes().getNamedItem("name").getNodeValue());
        try {
            File out = new File("/Users/arun/Desktop/VoiceAssistantApp/.jarvis-work/batch14/sample-money.xlsx");
            if (out.getParentFile().isDirectory()) Files.write(out.toPath(), bytes);
            File out2 = new File("/Users/arun/Desktop/VoiceAssistantApp/.jarvis-work/batch14/sample-usage.xlsx");
            if (out2.getParentFile().isDirectory()) Files.write(out2.toPath(), Xlsx.toBytes(SheetWorkbooks.usage(sampleUsage())));
        } catch (java.io.IOException e) {
            // the extra sample files are optional
        }
    }

    @Test
    public void numbersAreNumbersTextIsEscapedAndDatesAreSerials() {
        Map<String, String> parts = unzip(Xlsx.toBytes(SheetWorkbooks.money(sampleRows(), null, Z)));
        String s1 = parts.get("xl/worksheets/sheet1.xml");
        assertTrue(s1.contains("ACME &lt;Ltd&gt; &amp; Co"));
        assertTrue(s1.contains("Fuel &quot;Bunk&quot;"));
        assertFalse(s1.contains("<Ltd>"));
        // salary 50000 as a plain number in the Income column (E), money style 4
        assertTrue(s1.contains("<c r=\"E2\" s=\"4\"><v>50000</v></c>"));
        assertTrue(s1.contains("<v>250.5</v>"));
        // date 2026-10-01 09:00 -> serial 46296.375
        assertTrue(s1.contains("<c r=\"A2\" s=\"3\"><v>46296.375</v></c>"));
        assertTrue(s1.contains("state=\"frozen\""));
        assertTrue(s1.contains("<cols>"));
    }

    @Test
    public void serialsMatchExcel() {
        assertEquals(25569.0, Xlsx.serial(LocalDate.of(1970, 1, 1)), 0);
        assertEquals(45658.0, Xlsx.serial(LocalDate.of(2025, 1, 1)), 0);
    }

    @Test
    public void escapeDropsControlCharactersAndNamesAreSafe() {
        assertEquals("a&amp;b&lt;c&gt;d", Xlsx.esc("a&b<c>d"));
        assertEquals("ab", Xlsx.esc("a\u0001b"));
        assertEquals("tab\tok", Xlsx.esc("tab\tok"));
        assertEquals("Tamil அத", Xlsx.esc("Tamil அத"));
        assertEquals("A B C", Xlsx.safeName("A/B:C"));
        assertEquals(31, Xlsx.safeName("x".repeat(50)).length());
        assertEquals("Sheet", Xlsx.safeName("   "));
        assertEquals("AA", Xlsx.column(26));
        assertEquals("B", Xlsx.column(1));
    }

    @Test
    public void duplicateSheetNamesGetMadeUnique() {
        Xlsx.Workbook wb = new Xlsx.Workbook().add(new Xlsx.Sheet("Data")).add(new Xlsx.Sheet("data"));
        Document d = parse(Xlsx.workbookXml(wb));
        NodeList s = d.getElementsByTagNameNS("*", "sheet");
        assertEquals("Data", s.item(0).getAttributes().getNamedItem("name").getNodeValue());
        assertEquals("data 2", s.item(1).getAttributes().getNamedItem("name").getNodeValue());
    }

    @Test
    public void nanAndInfinityNeverReachTheFile() {
        Xlsx.Sheet s = new Xlsx.Sheet("N").row(Xlsx.Cell.money(Double.NaN), Xlsx.Cell.money(2.5));
        String xml = Xlsx.sheetXml(s);
        parse(xml);
        assertFalse(xml.contains("NaN"));
        assertTrue(xml.contains("<c r=\"B1\" s=\"4\"><v>2.5</v></c>"));
    }

    // ------------------------------------------------------------------ money rows

    @Test
    public void ledgerRowsKeepIncomeSpendBalanceAndSkipCardPayments() {
        List<MoneyRows.Tx> rows = sampleRows();
        assertEquals(7, rows.size());
        MoneyRows.Tx salary = rows.get(0);
        assertEquals(Double.valueOf(50000), salary.income);
        assertNull(salary.spend);
        assertEquals("Salary", salary.category);
        assertEquals("salary account (HDFC 1234)", salary.account);
        MoneyRows.Tx swiggy = rows.get(1);
        assertEquals("Food", swiggy.category);
        assertEquals(49749.5, swiggy.balanceAfter, 0.001);
        assertEquals("SMS", swiggy.source);
        MoneyRows.Tx paid = rows.get(4);
        assertFalse(paid.counted);
        assertNull(paid.spend);
        assertTrue(paid.note.contains("1,000"));
        MoneyRows.Totals t = MoneyRows.totals(rows);
        assertEquals(50300, t.income, 0.001);
        assertEquals(250.5 + 1000 + 1000 + 120, t.spend, 0.001);
    }

    @Test
    public void manualEntriesAreMarkedManual() {
        List<MoneyRows.Tx> rows = MoneyRows.fromManual(List.of(new Entry(1, 99, false, "travel", "", at(2026, 11, 1, 1, 0))));
        assertEquals("Manual", rows.get(0).source);
        assertEquals("Travel", rows.get(0).category);
        assertEquals("Travel", rows.get(0).description);
    }

    @Test
    public void unknownAmountsAndFailedMessagesAreLeftOut() {
        Parsed p = debit(1, 5, "x", "", HDFC, Double.NaN);
        p.unknownAmount = true;
        Parsed f = debit(2, 5, "y", "", HDFC, Double.NaN);
        f.status = Parsed.Status.FAILED;
        assertTrue(MoneyRows.fromLedger(List.of(p, f), null).isEmpty());
    }

    @Test
    public void monthlyAggregationSplitsByMonthAndCategory() {
        List<MoneyRows.Tx> rows = sampleRows();
        List<MoneyRows.Month> m = MoneyRows.monthly(rows, Z);
        assertEquals(2, m.size());
        assertEquals("2026-10", m.get(0).month.toString());
        assertEquals(50000, m.get(0).income, 0.001);
        assertEquals(250.5, m.get(0).spend, 0.001);
        assertEquals(49749.5, m.get(0).net(), 0.001);
        assertEquals(300, m.get(1).income, 0.001);
        assertEquals(2120, m.get(1).spend, 0.001);
        Map<String, Map<java.time.YearMonth, Double>> cats = MoneyRows.byCategory(rows, Z);
        assertTrue(cats.keySet().containsAll(List.of("Fuel", "Other", "Food")));
        assertEquals(1000, cats.get("Fuel").get(java.time.YearMonth.of(2026, 11)), 0.001);
    }

    @Test
    public void monthBoundaryUsesTheLocalZone() {
        // 2026-11-30 23:30 IST is still November in India (it is 18:00 UTC), and 00:10 on 1 Dec is December
        List<MoneyRows.Tx> rows = MoneyRows.fromManual(List.of(
                new Entry(1, 10, false, "food", "a", at(2026, 11, 30, 23, 30)),
                new Entry(2, 20, false, "food", "b", at(2026, 12, 1, 0, 10))));
        List<MoneyRows.Month> m = MoneyRows.monthly(rows, Z);
        assertEquals(10, m.get(0).spend, 0.001);
        assertEquals(20, m.get(1).spend, 0.001);
    }

    // ------------------------------------------------------------------ period and tables

    @Test
    public void periodsCoverTheRightDays() {
        long now = at(2026, 12, 1, 10, 0); // a Tuesday
        assertEquals(LocalDate.of(2026, 12, 1), SheetPeriod.THIS_MONTH.days(now, Z)[0]);
        assertEquals(LocalDate.of(2026, 11, 1), SheetPeriod.LAST_MONTH.days(now, Z)[0]);
        assertEquals(LocalDate.of(2026, 12, 1), SheetPeriod.LAST_MONTH.days(now, Z)[1]);
        assertEquals(LocalDate.of(2026, 11, 30), SheetPeriod.THIS_WEEK.days(now, Z)[0]);
        assertEquals(LocalDate.of(2026, 11, 23), SheetPeriod.LAST_WEEK.days(now, Z)[0]);
        assertEquals(LocalDate.of(2026, 11, 25), SheetPeriod.LAST_7_DAYS.days(now, Z)[0]);
    }

    @Test
    public void moneyTableHasTotalsAndRespectsThePeriod() {
        long now = at(2026, 11, 20, 10, 0);
        SheetTable t = SheetTables.money(sampleRows(), SheetPeriod.THIS_MONTH, now, Z);
        assertEquals(5, t.rows.size());
        assertEquals("Total", t.totals[0]);
        assertEquals("₹300", t.totals[3]);
        assertEquals("₹2,120", t.totals[4]);
        assertTrue(t.summary.contains("Over by \u20B91,820"));
        assertTrue(t.summary.contains("not counted"));
        assertEquals("8 Nov", t.rows.get(0)[0]);
        SheetTable empty = SheetTables.money(sampleRows(), SheetPeriod.LAST_MONTH, at(2027, 5, 1, 1, 1), Z);
        assertTrue(empty.rows.isEmpty());
        assertTrue(empty.empty.contains("last month"));
        assertEquals(7, SheetTables.money(sampleRows(), SheetPeriod.ALL, now, Z).rows.size());
    }

    // ------------------------------------------------------------------ usage

    static Set<String> ignored() {
        Set<String> s = new HashSet<>();
        s.add("home");
        return s;
    }

    @Test
    public void usageSessionAcrossMidnightIsSplit() {
        long start = at(2026, 11, 20, 0, 0), end = at(2026, 11, 22, 0, 0);
        List<UsageMath.Ev> ev = new ArrayList<>();
        ev.add(new UsageMath.Ev("insta", UsageMath.FOREGROUND, at(2026, 11, 20, 23, 0)));
        ev.add(new UsageMath.Ev("insta", UsageMath.BACKGROUND, at(2026, 11, 21, 1, 30)));
        Map<LocalDate, Map<String, Long>> d = UsageMath.perDay(ev, start, end, Z, ignored());
        assertEquals(60 * 60_000L, (long) d.get(LocalDate.of(2026, 11, 20)).get("insta"));
        assertEquals(90 * 60_000L, (long) d.get(LocalDate.of(2026, 11, 21)).get("insta"));
    }

    @Test
    public void newAppClosesThePreviousAndScreenOffClosesAll() {
        long start = at(2026, 11, 20, 0, 0), end = at(2026, 11, 21, 0, 0);
        List<UsageMath.Ev> ev = new ArrayList<>();
        ev.add(new UsageMath.Ev("a", UsageMath.FOREGROUND, at(2026, 11, 20, 10, 0)));
        ev.add(new UsageMath.Ev("b", UsageMath.FOREGROUND, at(2026, 11, 20, 10, 10)));
        ev.add(new UsageMath.Ev("b", UsageMath.STOPPED, at(2026, 11, 20, 10, 15)));
        ev.add(new UsageMath.Ev("home", UsageMath.FOREGROUND, at(2026, 11, 20, 10, 15)));
        ev.add(new UsageMath.Ev("home", UsageMath.SCREEN_OFF, at(2026, 11, 20, 10, 20)));
        ev.add(new UsageMath.Ev("a", UsageMath.FOREGROUND, at(2026, 11, 20, 23, 50)));
        Map<String, Long> day = UsageMath.perDay(ev, start, end, Z, ignored()).get(LocalDate.of(2026, 11, 20));
        assertEquals(10 * 60_000L + 10 * 60_000L, (long) day.get("a")); // 10:00-10:10, and 23:50 to the end of the window
        assertEquals(5 * 60_000L, (long) day.get("b"));
        assertFalse(day.containsKey("home"));
    }

    static UsageData sampleUsage() {
        UsageData u = new UsageData();
        u.labels.put("com.instagram.android", "Instagram");
        u.labels.put("com.whatsapp", "WhatsApp");
        u.days.put(LocalDate.of(2026, 11, 23), Map.of("com.instagram.android", 2 * UsageMath.HOUR_MS, "com.whatsapp", UsageMath.HOUR_MS / 2));
        u.days.put(LocalDate.of(2026, 11, 24), Map.of("com.instagram.android", UsageMath.HOUR_MS));
        u.days.put(LocalDate.of(2026, 12, 1), Map.of("com.whatsapp", UsageMath.HOUR_MS));
        return u;
    }

    @Test
    public void usageRollupWeeklyAndTopApps() {
        UsageData u = sampleUsage();
        UsageMath.Rollup r = UsageMath.rollup(u.days, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 30));
        assertEquals(2, r.days);
        assertEquals((long) (3.5 * UsageMath.HOUR_MS), r.total);
        assertEquals("com.instagram.android", UsageMath.topApps(r.perApp, 1).get(0));
        List<UsageMath.Week> w = UsageMath.weekly(u.days);
        assertEquals(2, w.size());
        assertEquals(LocalDate.of(2026, 11, 23), w.get(0).monday);
        assertEquals(LocalDate.of(2026, 11, 30), w.get(1).monday);
        assertEquals(1.75, w.get(0).perDay(), 0.001);
    }

    @Test
    public void usageWorkbookIsWellFormed() {
        Map<String, String> parts = unzip(Xlsx.toBytes(SheetWorkbooks.usage(sampleUsage())));
        for (int i = 1; i <= 3; i++) parse(parts.get("xl/worksheets/sheet" + i + ".xml"));
        String perDay = parts.get("xl/worksheets/sheet1.xml");
        assertTrue(perDay.contains("Instagram"));
        assertTrue(perDay.contains("<v>2</v>")); // 2 hours of Instagram on the 23rd
        assertTrue(parts.get("xl/worksheets/sheet3.xml").contains("Week starting"));
    }

    @Test
    public void usageTableAndAppMatching() {
        SheetTable t = SheetTables.usage(sampleUsage(), SheetPeriod.ALL, at(2026, 12, 2, 1, 0), Z);
        assertEquals(3, t.rows.size());
        assertEquals("Total", t.totals[0]);
        assertEquals("4.5 h", t.totals[1]);
        assertTrue(t.summary.startsWith("Top apps: Instagram 3.0 h"));
        assertEquals("com.instagram.android", UsageMath.matchApp("instagram", sampleUsage().labels));
        assertEquals("com.whatsapp", UsageMath.matchApp("whats app", sampleUsage().labels));
        assertNull(UsageMath.matchApp("tiktok", sampleUsage().labels));
        assertNull(UsageMath.matchApp("in", sampleUsage().labels));
    }

    @Test
    public void historyTextRoundTripsAndMergeReplacesDays() {
        UsageData u = sampleUsage();
        String text = UsageMath.encode(u.days, u.labels);
        UsageData back = new UsageData();
        UsageMath.decode(text, back.days, back.labels);
        assertEquals(u.days, back.days);
        assertEquals("Instagram", back.label("com.instagram.android"));
        Map<LocalDate, Map<String, Long>> fresh = new HashMap<>();
        fresh.put(LocalDate.of(2026, 12, 1), Map.of("x", 5000L));
        UsageMath.merge(back.days, fresh, LocalDate.of(2026, 11, 24));
        assertEquals(Map.of("x", 5000L), back.days.get(LocalDate.of(2026, 12, 1)));
        assertFalse(back.days.containsKey(LocalDate.of(2026, 11, 23)));
        UsageMath.decode("garbage\n2026-01-01\tx\tnotanumber\n", back.days, back.labels);
    }

    // ------------------------------------------------------------------ words

    @Test
    public void durationsAndAnswers() {
        assertEquals("5 hours 20 minutes", SheetsText.duration((5 * 60 + 20) * 60_000L, false));
        assertEquals("1 hour", SheetsText.duration(3_600_000L, false));
        assertEquals("less than a minute", SheetsText.duration(10_000L, false));
        String a = SheetsText.appAnswer("Instagram", 2 * 3_600_000L, SheetPeriod.THIS_WEEK, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1), false);
        assertTrue(a.startsWith("You used Instagram for about 2 hours this week."));
        assertTrue(a.contains("only have data from 1 December"));
        assertTrue(SheetsText.appAnswer("X", 0, SheetPeriod.THIS_WEEK, LocalDate.of(2026, 11, 30), null, false).contains("no use of X"));
    }

    // ------------------------------------------------------------------ phrases

    private static void yes(SheetsIntent.Type t, String phrase) {
        SheetsIntent i = SheetsIntent.parse(phrase);
        assertNotNull(phrase, i);
        assertEquals(phrase, t, i.type);
    }

    private static void no(String phrase) {
        assertNull(phrase, SheetsIntent.parse(phrase));
    }

    @Test
    public void phrasesMatch() {
        yes(SheetsIntent.Type.MONEY_SHOW, "show my income and spends");
        yes(SheetsIntent.Type.MONEY_SHOW, "Show my income and expenses.");
        yes(SheetsIntent.Type.MONEY_SHOW, "open my money sheet");
        yes(SheetsIntent.Type.MONEY_SHOW, "show my spends sheet");
        yes(SheetsIntent.Type.MONEY_EXPORT, "export my spends to Excel");
        yes(SheetsIntent.Type.MONEY_EXPORT, "export my income and expenses to a spreadsheet");
        yes(SheetsIntent.Type.MONEY_EXPORT, "update my money sheet");
        yes(SheetsIntent.Type.MONEY_SHARE, "share my money sheet");
        yes(SheetsIntent.Type.USAGE_SHOW, "show my app usage hours");
        yes(SheetsIntent.Type.USAGE_SHOW, "open my app usage sheet");
        yes(SheetsIntent.Type.USAGE_EXPORT, "export my app usage to excel");
        yes(SheetsIntent.Type.USAGE_SHARE, "send my app usage sheet");
        SheetsIntent h = SheetsIntent.parse("how many hours did I use Instagram this week");
        assertEquals(SheetsIntent.Type.USAGE_APP, h.type);
        assertEquals("instagram", h.app);
        assertEquals(SheetPeriod.THIS_WEEK, h.period);
        assertEquals(SheetPeriod.LAST_MONTH, SheetsIntent.parse("how many hours did I spend on the youtube app last month").period);
        assertEquals("youtube", SheetsIntent.parse("how many hours did I spend on the youtube app last month").app);
        assertEquals(SheetPeriod.LAST_7_DAYS, SheetsIntent.parse("how many hours did I use whatsapp in the last 7 days").period);
    }

    @Test
    public void mustNotTrigger() {
        no("how much did I spend on food");
        no("show my expenses");
        no("show my spending today");
        no("how many hours did I use instagram today");
        no("how long did I use instagram");
        no("what is my screen time");
        no("show my phone usage");
        no("open my money book");
        no("export my contacts to excel");
        no("open the spreadsheet");
        no("add 200 to my expenses");
        no("what's my balance");
        no("how many hours did I sleep this week");
        no("how many hours did I use my phone this week");
        no("share my location");
        no("");
        no(null);
    }

    @Test
    public void cardSpendAndItsBankMessageCountOnce() {
        // A card spend and the bank/UPI message for the same purchase (same amount, minutes apart): only the card spend stays.
        Parsed card = debit(at(2026, 12, 1, 10, 0), 75, "Cafe", "food", CARD, Double.NaN);
        card.sub = Parsed.Sub.CARD_SPEND;
        Parsed bank = debit(at(2026, 12, 1, 10, 3), 75, "", "other", HDFC, 1000);
        bank.sub = Parsed.Sub.UPI;
        Parsed card2 = debit(at(2026, 12, 1, 15, 0), 420, "Shop", "shopping", CARD, Double.NaN);
        card2.sub = Parsed.Sub.CARD_SPEND;
        Parsed bank2 = debit(at(2026, 12, 1, 15, 1), 420, "Payment", "other", HDFC, 500);
        // Unrelated: same amount but two hours later, and a different amount minutes later.
        Parsed later = debit(at(2026, 12, 1, 12, 30), 75, "Grocer", "food", HDFC, 900);
        Parsed other = debit(at(2026, 12, 1, 10, 5), 80, "Bus", "travel", HDFC, 920);
        List<MoneyRows.Tx> rows = MoneyRows.fromLedger(Arrays.asList(card, bank, card2, bank2, later, other), a -> "");
        assertEquals(4, rows.size());
        MoneyRows.Totals t = MoneyRows.totals(rows);
        assertEquals(75 + 420 + 75 + 80, t.spend, 0.001);
    }

    @Test
    public void twoRealCardSpendsOfTheSameAmountBothStay() {
        Parsed a = debit(at(2026, 12, 1, 9, 0), 50, "Tea", "food", CARD, Double.NaN);
        a.sub = Parsed.Sub.CARD_SPEND;
        Parsed b = debit(at(2026, 12, 1, 9, 2), 50, "Tea", "food", CARD, Double.NaN);
        b.sub = Parsed.Sub.CARD_SPEND;
        assertEquals(2, MoneyRows.fromLedger(Arrays.asList(a, b), x -> "").size());
    }

    @Test
    public void manualFromSmsEntriesAreSkippedInSheets() {
        List<MoneyRows.Tx> rows = MoneyRows.fromManual(List.of(
                new Entry(1, 250, false, "food", "Swiggy (from SMS)", at(2026, 12, 1, 12, 0)),
                new Entry(2, 60, false, "food", "tea", at(2026, 12, 1, 13, 0))));
        assertEquals(1, rows.size());
        assertEquals("tea", rows.get(0).description);
    }

    @Test
    public void ownAccountTransfersAndRefundsAndEmiSplitAreHandledCleanly() {
        Account kotak = new Account(Account.Type.BANK, "Kotak", "5678");
        Parsed out = debit(at(2026, 12, 2, 8, 40), 10000, "Kotak Mahindra Bank", "other", HDFC, Double.NaN);
        Parsed transferOut = debit(at(2026, 12, 2, 8, 41), 5000, "", "other", HDFC, 20000);
        transferOut.refHash = "abc123";
        Parsed transferIn = credit(at(2026, 12, 2, 8, 41) + 20_000, 5000, "", Parsed.Sub.TRANSFER, kotak);
        transferIn.refHash = "abc123";
        transferIn.balance = 15000;
        Parsed refund = credit(at(2026, 12, 2, 10, 0), 300, "Swiggy", Parsed.Sub.REFUND, HDFC);
        Parsed emi = debit(at(2026, 12, 2, 11, 0), 15000, "", "bills", HDFC, 5000);
        emi.sub = Parsed.Sub.EMI;
        emi.emiPrincipal = 11200;
        emi.emiInterest = 3800;
        List<MoneyRows.Tx> rows = MoneyRows.fromLedger(Arrays.asList(out, transferOut, transferIn, refund, emi), null);
        MoneyRows.Totals totals = MoneyRows.totals(rows);
        assertEquals(0, totals.income, 0.001);
        assertEquals(3800 - 300, totals.spend, 0.001);
        boolean sawTransfer = false, sawPrincipal = false;
        for (MoneyRows.Tx r : rows) {
            if ("Transfer".equals(r.category) && !r.counted) sawTransfer = true;
            if ("Loan principal".equals(r.category) && !r.counted) sawPrincipal = true;
        }
        assertTrue(sawTransfer);
        assertTrue(sawPrincipal);
    }
}
