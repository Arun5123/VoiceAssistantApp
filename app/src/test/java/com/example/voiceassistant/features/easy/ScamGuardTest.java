package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScamGuardTest {
    private static ScamGuard.Level level(String s) {
        return ScamGuard.assess(s).level;
    }

    @Test
    public void genuineBankOtpMessagesAreNotScams() {
        String[] ok = {
                "123456 is your OTP for login to HDFC Bank NetBanking. Valid for 10 minutes. Do not share this OTP with anyone. -HDFC Bank",
                "Dear Customer, OTP for txn of Rs.2,500.00 at AMAZON is 482910. Do not share this OTP with anyone. Bank never asks for OTP. -SBI",
                "839201 is your Swiggy OTP. Do not share it with anyone.",
                "Your OTP for Paytm login is 4821. Never share it with anyone. Paytm will never call you to ask for it.",
                "OTP is 771204 for Aadhaar authentication. Valid for 10 mins. Do not share. -UIDAI",
                "Use 556677 as your ICICI Bank login code. Do not disclose it to anyone, including bank staff.",
        };
        for (String s : ok) {
            ScamGuard.Verdict v = ScamGuard.assess(s);
            assertEquals(s, ScamGuard.Level.SAFE, v.level);
            assertTrue("genuine otp: " + s, v.genuineOtp);
        }
    }

    @Test
    public void genuineTransactionMessagesAreNotScams() {
        String[] ok = {
                "Rs.500.00 debited from A/c XX1234 on 12-11-26 to VPA ravi@oksbi (UPI Ref No 432198765432). If not you, call 1800 1234 -HDFC Bank",
                "Dear Customer, your a/c no. XXXXXXXX1234 is credited by Rs.15000.00 on 05Nov26 by UPI ref 6789012345. Avl Bal Rs.20500.00. -SBI",
                "Sent Rs.200.00 from Kotak Bank AC X5678 to RAJESH on 14-11-26.UPI Ref 123456789012. Not you? Call 18602662666",
                "Your a/c XX4321 is debited for Rs 1,250.00 on 02-Nov-26 (Ref no 90210). Avl bal Rs 8,040. -Canara Bank",
                "INR 3,200.00 spent on ICICI Bank Card XX9876 on 10-Nov-26 at BIG BAZAAR. Avl Limit: INR 96,800. If not you, call 18002662 or SMS BLOCK 9876 to 9215676766.",
        };
        for (String s : ok) {
            ScamGuard.Verdict v = ScamGuard.assess(s);
            assertEquals(s, ScamGuard.Level.SAFE, v.level);
            assertTrue("genuine txn: " + s, v.genuineTransaction);
        }
    }

    @Test
    public void bankMessageWithOfficialLinkIsStillFine() {
        assertEquals(ScamGuard.Level.SAFE, level("Rs.500 debited from A/c XX1234 on 12-11-26. UPI Ref 4321. Not you? Block UPI: https://hdfcbk.io/x/abc123 -HDFC Bank"));
    }

    @Test
    public void commonIndianScamsAreWarned() {
        String[] bad = {
                "Dear customer your electricity bill is not updated, power will be disconnected tonight 9.30pm. Contact 9876543210 immediately",
                "Your SBI account will be blocked today. Update KYC now: http://sbi-kyc-update.xyz/login",
                "Congratulations! You have won Rs 25,00,000 in KBC lottery. Call +91 98765 43210 to claim your prize",
                "Dear user, your PAN card is expired, update now bit.ly/3xYz",
                "Part time job: earn Rs 5000 per day by liking YouTube videos. Join Telegram group now",
                "Your parcel is held at customs, pay Rs 49 redelivery fee: http://indiapost-track.top",
                "Share your OTP to receive the refund of Rs 4,999",
                "Your Jio plan expires tomorrow. Recharge now at http://jio-offer.live and get cashback",
                "Pre-approved loan of Rs 5 lakh, no documents needed. Click http://quick-loan.click to apply",
                "Collect request from Flipkart Refund: enter your UPI PIN to receive Rs 2,000",
                "Sir I am from CBI, there is an arrest warrant against you, do not disconnect the video call, digital arrest",
                "Please install AnyDesk so that I can help you with the refund",
        };
        for (String s : bad) assertEquals(s, ScamGuard.Level.SCAM, level(s));
    }

    @Test
    public void describedCallsAreWarned() {
        assertEquals(ScamGuard.Level.SCAM, level("someone called and asked for my OTP"));
        assertEquals(ScamGuard.Level.SCAM, level("a man is asking me to send my card number and pin"));
        assertEquals(ScamGuard.Level.SCAM, level("someone says I won a lottery"));
        assertEquals(ScamGuard.Level.SCAM, level("a person says my electricity will be disconnected tonight call this number immediately"));
        assertEquals(ScamGuard.Level.SCAM, level("a caller says my bank kyc has expired and my account will be blocked"));
    }

    @Test
    public void ordinaryMessagesAreLeftAlone() {
        String[] fine = {"Hi Amma, I will reach home by 6", "Your order has been delivered. Thank you for shopping.", "Meeting at 4 pm tomorrow, please be on time",
                "Happy birthday Ravi!", "Your appointment with Dr. Mehta is on 15 Nov at 10 am"};
        for (String s : fine) assertEquals(s, ScamGuard.Level.SAFE, level(s));
    }

    @Test
    public void linkChecker() {
        assertEquals(ScamGuard.Level.SAFE, ScamGuard.checkLink("https://www.sbi.co.in/web/personal-banking").level);
        assertEquals(ScamGuard.Level.SAFE, ScamGuard.checkLink("https://uidai.gov.in").level);
        assertEquals(ScamGuard.Level.SCAM, ScamGuard.checkLink("http://sbi-kyc-update.com/login").level);
        assertEquals(ScamGuard.Level.SCAM, ScamGuard.checkLink("http://192.168.4.5/pay").level);
        assertEquals(ScamGuard.Level.SCAM, ScamGuard.checkLink("http://win-prize.xyz").level);
        assertEquals(ScamGuard.Level.CAUTION, ScamGuard.checkLink("bit.ly/3abc").level);
        assertEquals(ScamGuard.Level.CAUTION, ScamGuard.checkLink("https://myshop-example.com/offer").level);
        assertFalse("never says plain safe for an unknown site", ScamGuard.explainLink(ScamGuard.checkLink("https://myshop-example.com")).en.toLowerCase().contains("is safe"));
    }

    @Test
    public void explanationIsPlainAndHasBothLanguages() {
        ScamGuard.Verdict v = ScamGuard.assess("Your SBI account will be blocked today. Update KYC now: http://sbi-kyc-update.xyz/login");
        Say s = ScamGuard.explain(v);
        assertTrue(s.en.startsWith("This is a cheat message."));
        assertTrue(s.en.contains("1930"));
        assertTrue(s.ta.contains("1930"));
        assertTrue(s.ta.contains("ஏமாற்று"));
    }

    @Test
    public void findsLinks() {
        assertEquals("http://abc.xyz/q", ScamGuard.firstLink("click http://abc.xyz/q now"));
        assertEquals("", ScamGuard.firstLink("pay 1.5 lakh by 4.30 pm"));
    }
}
