package com.example.voiceassistant.features.schemes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.schemes.SchemeIntent.Type;
import com.example.voiceassistant.features.schemes.Schemes.Scheme;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SchemesTest {
    private static final LocalDate T = LocalDate.of(2026, 11, 13);
    private static final List<Scheme> TABLE = Schemes.all(null);

    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static SchemeIntent parse(String spoken) {
        return SchemeIntent.parse(prepare(spoken));
    }

    private static void is(Type type, String spoken) {
        SchemeIntent i = parse(spoken);
        assertNotNull("'" + spoken + "' not recognised", i);
        assertEquals(spoken, type, i.type);
    }

    private static void has(String text, String... parts) {
        for (String p : parts) assertTrue("missing '" + p + "' in: " + text, text.contains(p));
        assertFalse(text, text.toLowerCase().contains("sir"));
        assertFalse(text, text.contains("NaN"));
    }

    @Test
    public void amountsAndSpans() {
        assertEquals(100000, Amounts.rupees("where should i keep 1 lakh for 1 year"), 0);
        assertEquals(150000, Amounts.rupees("one and a half lakhs for 2 years"), 0);
        assertEquals(250000, Amounts.rupees("2.5 lakhs"), 0);
        assertEquals(50000, Amounts.rupees("put 50 thousand in ppf"), 0);
        assertEquals(20000000, Amounts.rupees("2 crores"), 0);
        assertEquals(50000, Amounts.rupees("how much will 50000 become in 15 years"), 0);
        assertEquals(500, Amounts.rupees("500 rupees"), 0);
        assertEquals(0, Amounts.rupees("for 5 years at 7 percent"), 0);
        assertEquals(365, Amounts.days("1 lakh for 1 year"));
        assertEquals(183, Amounts.days("for six months"));
        assertEquals(1825, Amounts.days("5 years"));
        assertEquals(444, Amounts.days("444 days"));
        assertEquals(0, Amounts.days("1 lakh"));
        assertEquals(6.5, Amounts.percent("my fd gives 6.5 percent"), 0);
        assertTrue(Double.isNaN(Amounts.percent("my fd")));
    }

    @Test
    public void intents() {
        is(Type.BEST, "Best interest scheme");
        is(Type.BEST, "which scheme gives the highest interest");
        is(Type.BEST, "small savings rates");
        is(Type.BEST, "post office schemes");
        is(Type.FD_RATES, "Best FD rates");
        is(Type.FD_RATES, "fixed deposit interest rates");
        is(Type.RATE_OF, "SBI FD rate");
        is(Type.RATE_OF, "PPF interest rate");
        is(Type.RATE_OF, "what is the NSC rate");
        is(Type.RATE_OF, "senior citizen savings scheme interest");
        is(Type.RATE_OF, "Sukanya Samriddhi interest rate");
        is(Type.RATE_OF, "post office 5 year time deposit rate");
        is(Type.MATURITY, "how much will 1 lakh become in NSC");
        is(Type.SET_MY_FD, "my FD gives 6.5 percent");
        is(Type.SET_MY_FD, "I get 7 percent on my fixed deposit");
        is(Type.UPDATE_RATE, "update the PPF rate to 7.2 percent");
        SchemeIntent w = parse("Where should I keep 1 lakh for 1 year?");
        assertEquals(Type.WHERE, w.type);
        assertEquals(100000, w.amount, 0);
        assertEquals(365, w.days);
        w = parse("best place to put 5 lakhs for 5 years");
        assertEquals(Type.WHERE, w.type);
        assertEquals(500000, w.amount, 0);
        assertEquals(1825, w.days);
        assertEquals(7.2, parse("update the PPF rate to 7.2 percent").percent, 0);
        assertEquals(6.5, parse("my FD gives 6.5 percent").percent, 0);
    }

    @Test
    public void otherThingsAreLeftAlone() {
        String[] notOurs = {"home loan interest rate", "what is the interest rate", "what is PPF", "explain NSC", "dollar rate", "gold rate today",
                "SBI share price", "how is HDFC Bank doing", "where should I invest", "where should I keep my keys", "credit card interest rate",
                "what is the repo rate", "remind me to renew my FD", "open an FD", "my salary is 60000", "I spent 250 rupees on lunch",
                "where can I park my car", "update the wifi password to 1234", "what is a fixed deposit", "how are you", "best restaurants near me",
                "best scheme of work", "personal loan EMI for 5 lakhs", "my balance this month", "set my monthly budget to 20000"};
        for (String s : notOurs) {
            SchemeIntent i = parse(s);
            assertNull("'" + s + "' wrongly taken as " + (i == null ? "" : i.type), i);
        }
    }

    @Test
    public void maturityArithmetic() {
        Scheme td1 = Schemes.byId("td1", TABLE), nsc = Schemes.byId("nsc", TABLE), kvp = Schemes.byId("kvp", TABLE), mis = Schemes.byId("mis", TABLE);
        Scheme td5 = Schemes.byId("td5", TABLE), sbi = Schemes.byId("sbi1", TABLE), ppf = Schemes.byId("ppf", TABLE);
        assertEquals(107081, td1.maturity(100000, 365), 1);          // 6.9% compounded quarterly, paid at the year's end
        assertEquals(144903, nsc.maturity(100000, 5 * 365), 1);      // 7.7% compounded yearly for 5 years
        assertEquals(200000, kvp.maturity(100000, kvp.minDays), 400); // doubles in 115 months
        assertEquals(137000, mis.maturity(100000, 5 * 365), 1);      // 7.4% paid out monthly: simple
        assertEquals(138568, td5.maturity(100000, 5 * 365), 2);      // 7,714 paid out each year
        assertEquals(106398, sbi.maturity(100000, 365), 1);          // 6.25% compounded quarterly
        assertEquals(50000 * Math.pow(1.071, 15), ppf.maturity(50000, 15 * 365), 1);
        assertEquals(7.08, td1.effectiveRate(), 0.01);
        assertTrue(Schemes.byId("scss", TABLE).restricted());
        assertFalse(nsc.restricted());
    }

    @Test
    public void namedSchemesAndCorrections() {
        assertEquals("ppf", Schemes.named("ppf interest rate", TABLE, false).get(0).id);
        assertEquals("td5", Schemes.named("post office 5 year time deposit rate", TABLE, true).get(0).id);
        assertEquals(1, Schemes.named("post office 5 year time deposit rate", TABLE, true).size());
        assertEquals("td1", Schemes.named("post office fd interest rate", TABLE, true).get(0).id);
        assertTrue(Schemes.named("sbi share price", TABLE, false).isEmpty()); // banks only count when an FD is mentioned
        assertEquals("sbi1", Schemes.named("sbi fd rate", TABLE, true).get(0).id);
        assertEquals(3, Schemes.named("canara bank fd rates", TABLE, true).size());
        Map<String, String> fixes = new HashMap<>();
        fixes.put("ppf", "7.2|2027-01-02");
        fixes.put("nsc", "9.9|2026-01-01");   // older than the bundled figure: ignored
        fixes.put("kvp", "broken");
        List<Scheme> fixed = Schemes.all(fixes);
        assertEquals(7.2, Schemes.byId("ppf", fixed).rate, 0);
        assertTrue(Schemes.byId("ppf", fixed).corrected);
        assertEquals(7.7, Schemes.byId("nsc", fixed).rate, 0);
        assertEquals(7.5, Schemes.byId("kvp", fixed).rate, 0);
        has(SchemeText.rateOf(Schemes.named("ppf", fixed, false), LocalDate.of(2027, 1, 5), false), "PPF pays 7.2 percent a year, as you told me on 2 January");
    }

    @Test
    public void answersAlwaysSayTheAsOfDate() {
        String best = SchemeText.best(TABLE, T, false);
        has(best, "as of 1 October 2026", "Senior Citizens Savings Scheme at 8.2 percent, for people aged 60 and over",
                "Sukanya Samriddhi at 8.2 percent, for a daughter under 10", "National Savings Certificate at 7.7 percent", "PPF at 7.1 percent",
                "Big-bank fixed deposits are lower, about 6.25 to 6.75 percent");
        assertFalse(best, best.contains("may have changed"));
        has(SchemeText.best(TABLE, LocalDate.of(2027, 1, 10), false), "reviewed every quarter");

        has(SchemeText.rateOf(Schemes.named("ppf interest rate", TABLE, false), T, false), "PPF pays 7.1 percent a year, as of 1 October 2026", "15 years, tax-free");
        String fd = SchemeText.fdRates(TABLE, new ArrayList<>(), T, false);
        has(fd, "Canara Bank 555-day FD, 6.75 percent (as of November 2026)", "SBI 1-year FD, HDFC Bank 1-year FD, ICICI Bank 1-year FD and Axis Bank 1-year FD, 6.25 percent (as of June 2026)",
                "The post office pays more: 6.9 percent for 1 year and 7.5 percent for 5 years, as of 1 October 2026", "check before you book");
        has(SchemeText.fdRates(TABLE, Schemes.named("sbi fd rate", TABLE, true), T, false), "SBI 1-year FD, 6.25 percent (as of June 2026)");

        String ta = SchemeText.best(TABLE, T, true);
        has(ta, "2026 அக்டோபர் 1 நிலவரம்", "8.2 சதவீதம்");
        assertFalse(ta, ta.contains(" percent"));
        has(SchemeText.fdRates(TABLE, new ArrayList<>(), T, true), "2026 நவம்பர் நிலவரம்");
    }

    @Test
    public void whereToKeepOneLakhForAYear() {
        String s = SchemeText.where(TABLE, 100000, 365, false, T, false);
        has(s, "For 1,00,000 rupees over 1 year", "Post office 1-year time deposit, 6.9 percent (as of 1 October 2026), which makes about 1,07,081 rupees",
                "Kotak Mahindra Bank 1-year FD, 6.5 percent (as of June 2026), which makes about 1,06,660 rupees",
                "6.25 percent (as of June 2026), which makes about 1,06,398 rupees", "check before you book");
        assertFalse("only one of the 6.25 banks is read out: " + s, s.contains("HDFC") && s.contains("SBI"));
        assertFalse(s, s.contains("Senior Citizens")); // restricted schemes are not offered for a year
        List<SchemeText.Option> options = SchemeText.options(TABLE, 100000, 365);
        assertEquals("td1", options.get(0).scheme.id);
        for (SchemeText.Option o : options) assertEquals(365, o.days);
        has(SchemeText.where(TABLE, 100000, 365, true, T, false), "you didn't say how long, so I took a year");
        has(SchemeText.where(TABLE, 100000, 365, false, T, true), "1,00,000 ரூபாய்", "1,07,081 ரூபாய்", "2026 அக்டோபர் 1 நிலவரம்");
    }

    @Test
    public void whereForFiveYearsAndForTooShort() {
        String s = SchemeText.where(TABLE, 500000, 5 * 365, false, T, false);
        has(s, "National Savings Certificate, 7.7 percent", "7,24,517 rupees", "Post office 5-year time deposit, 7.5 percent", "If you're over 60, the Senior Citizens Savings Scheme pays 8.2 percent");
        assertEquals("nsc", SchemeText.options(TABLE, 500000, 5 * 365).get(0).scheme.id);
        has(SchemeText.where(TABLE, 100000, 90, false, T, false), "only have rates for deposits of about a year or longer", "post office savings account pays 4 percent");
    }

    @Test
    public void maturityAndFdComparison() {
        has(SchemeText.maturity(Schemes.byId("nsc", TABLE), 100000, 0, T, false), "1,00,000 rupees in National Savings Certificate at 7.7 percent for 5 years grows to about 1,44,903 rupees, as of 1 October 2026");
        has(SchemeText.maturity(Schemes.byId("mis", TABLE), 100000, 0, T, false), "returns about 1,37,000 rupees in all, counting the interest paid out");
        String beats = SchemeText.beatsFd(TABLE, 6.5, T, false);
        has(beats, "Your FD earns 6.5 percent; these pay more, as of 1 October 2026", "National Savings Certificate at 7.7 percent for 5 years");
        assertFalse(beats, beats.contains("Senior Citizens")); // not open to everyone
        assertFalse(beats, beats.contains("Bank"));
        has(SchemeText.beatsFd(TABLE, 8.5, T, false), "none of the open-to-all government schemes pays more");
        assertEquals("", SchemeText.beatsFd(TABLE, Double.NaN, T, false));
    }
}
