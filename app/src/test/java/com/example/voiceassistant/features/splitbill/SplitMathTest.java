package com.example.voiceassistant.features.splitbill;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Parsing split requests and the maths of the shares. */
public class SplitMathTest {
    static String shares(String request) {
        SplitParser.Request r = SplitParser.parse(request);
        SplitMath.Result res = SplitMath.compute(r.total, r.parts, r.payer);
        return res.error != null ? "error:" + res.error : res.shares.toString();
    }

    @Test
    public void equalSplitWithMe() {
        assertEquals("[Ravi=800.0, Priya=800.0, me=800.0]", shares("split 2400 between ravi priya and me"));
        assertEquals("[Ravi=800.0, Priya=800.0, me=800.0]", shares("Split 2,400 between Ravi, Priya and me"));
        assertEquals("[Ravi=800.0, Priya=800.0, me=800.0]", shares("split ₹2,400 among ravi, priya and myself"));
    }

    @Test
    public void extraForOnePersonAndPayer() {
        SplitParser.Request r = SplitParser.parse("split 1,500 dinner, I paid, Ravi had extra 300");
        assertEquals(1500, r.total, 0.001);
        assertEquals("dinner", r.label);
        assertNull(r.payer);
        assertEquals("[me=600.0, Ravi=900.0]", SplitMath.compute(r.total, r.parts, r.payer).shares.toString());
        assertEquals("[me=600.0, Ravi=900.0]", shares("split 1500 dinner i paid ravi had extra 300"));
    }

    @Test
    public void unequalSharesAndLess() {
        assertEquals("[Ravi=500.0, Priya=950.0, me=950.0]", shares("split 2400 between ravi priya and me ravi's share is 500"));
        assertEquals("[Ravi=667.0, Priya=867.0, me=866.0]", shares("split 2400 between ravi priya and me ravi had 200 less"));
    }

    @Test
    public void roundingToRupeesUserTakesTheOddRupee() {
        assertEquals("[Ravi=333.0, Priya=333.0, me=334.0]", shares("split 1000 between ravi priya and me"));
        assertEquals("[Ravi=333.0, Priya=333.0, me=333.5]", shares("split 999.50 between ravi priya and me"));
        // Without the user, the last person takes it.
        assertEquals("[Ravi=333.0, Priya=333.0, Kumar=334.0]", shares("split 1000 between ravi, priya and kumar"));
    }

    @Test
    public void fullNamesWithCommas() {
        assertEquals("[Ravi Kumar=450.0, Priya=450.0, me=450.0]", shares("Divide 1350 among Ravi Kumar, Priya and me"));
    }

    @Test
    public void someoneElsePaid() {
        SplitParser.Request r = SplitParser.parse("split 1200 for the cab between ravi and me ravi paid");
        assertEquals("Ravi", r.payer);
        assertEquals("cab", r.label);
        assertEquals("[Ravi=600.0, me=600.0]", SplitMath.compute(r.total, r.parts, r.payer).shares.toString());
    }

    @Test
    public void countOnly() {
        SplitParser.Request r = SplitParser.parse("split 2400 four ways");
        assertEquals(4, r.count);
        assertEquals(2400, r.total, 0.001);
        assertTrue(r.hasPeople());
        assertEquals("That's 600 rupees each for 4 people.", SplitText.ways(2400, 4, false));
        assertEquals("That's 333 rupees each for 3 people (334 rupees for you).", SplitText.ways(1000, 3, false));
    }

    @Test
    public void errors() {
        assertEquals("error:extras", shares("split 500 between ravi and me ravi had extra 600"));
        SplitParser.Part a = new SplitParser.Part("A", false);
        a.fixed = 100;
        SplitParser.Part b = new SplitParser.Part("B", false);
        b.fixed = 100;
        List<SplitParser.Part> parts = Arrays.asList(a, b);
        assertEquals("fixed", SplitMath.compute(500, parts, null).error);
    }

    @Test
    public void missingPiecesAreReported() {
        SplitParser.Request r = SplitParser.parse("split the bill between ravi and me");
        assertEquals(0, r.total, 0.001);
        assertTrue(r.hasPeople());
        SplitParser.Request r2 = SplitParser.parse("split 1800");
        assertEquals(1800, r2.total, 0.001);
        assertTrue(!r2.hasPeople());
        assertEquals(2400, SplitParser.amountIn("it was rs 2,400"), 0.001);
        assertEquals(2400, SplitParser.amountIn("2.4k"), 0.001);
    }

    @Test
    public void isSplitOnlyForMoney() {
        assertTrue(SplitParser.isSplit("split 2400 between ravi priya and me"));
        assertTrue(SplitParser.isSplit("split the bill"));
        assertTrue(SplitParser.isSplit("can you split 900 three ways"));
        assertTrue(!SplitParser.isSplit("split screen"));
        assertTrue(!SplitParser.isSplit("split screen with youtube and whatsapp"));
        assertTrue(!SplitParser.isSplit("share my location with ravi"));
        assertTrue(!SplitParser.isSplit("share this photo with amma"));
        assertTrue(!SplitParser.isSplit("share 2 photos with ravi"));
        assertTrue(!SplitParser.isSplit("what is the split of the atom"));
    }
}
