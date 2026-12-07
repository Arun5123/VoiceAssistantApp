package com.example.voiceassistant.features.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmsParserTest {
    @Test
    public void readsUpiAndCardDebits() {
        SmsParser.Transaction t = SmsParser.transaction("AX-HDFCBK",
                "Rs.450.00 debited from a/c **1234 on 31-10-26 to VPA swiggy.instamart@icici (UPI Ref No 4321). Avl Bal Rs 12,345.67");
        assertNotNull(t);
        assertEquals(450.0, t.amount, 0.001);
        assertFalse(t.credit);
        assertEquals("Swiggy Instamart", t.merchant);

        t = SmsParser.transaction("VM-ICICIT",
                "INR 1,299.00 spent on ICICI Bank Card XX4321 on 30-Oct-26 at AMAZON PAY. Avl Limit: INR 55,000.00");
        assertNotNull(t);
        assertEquals(1299.0, t.amount, 0.001);
        assertEquals("Amazon Pay", t.merchant);

        t = SmsParser.transaction("JD-SBIUPI",
                "Dear UPI user A/C X5678 debited by 200.0 on date 31Oct26 trf to RAVI KUMAR Refno 1234. If not u? call 1800. -SBI");
        // No currency sign: not trusted as an amount.
        assertNull(t);
    }

    @Test
    public void readsCredits() {
        SmsParser.Transaction t = SmsParser.transaction("AD-KOTAKB",
                "Rs 25,000.00 credited to your A/c XX9876 on 31-10-2026 by NEFT. Avl Bal Rs 40,000");
        assertNotNull(t);
        assertTrue(t.credit);
        assertEquals(25000.0, t.amount, 0.001);
    }

    @Test
    public void ignoresOtpsDueAndPeople() {
        assertNull(SmsParser.transaction("AX-HDFCBK", "OTP for txn of Rs 500 at AMAZON is 123456. Do not share."));
        assertNull(SmsParser.transaction("AX-HDFCBK", "Rs 3,000 will be debited from your a/c on 05-Nov for your SIP."));
        assertNull(SmsParser.transaction("+919876543210", "I paid Rs 500 to the account, check"));
        assertNull(SmsParser.transaction("AX-HDFCBK", "Txn of Rs 999 at FLIPKART on card XX12 declined."));
    }

    @Test
    public void readsDeliveries() {
        SmsParser.Delivery d = SmsParser.delivery("AZ-AMAZON",
                "Out for delivery: Your package with boAt Airdopes 141 will be delivered today by 8 PM. Track: amzn.in/d/x");
        assertNotNull(d);
        assertEquals("Amazon", d.shop);
        assertEquals("out for delivery", d.status);
        assertEquals("Boat Airdopes 141", d.item);

        d = SmsParser.delivery("VK-FLPKRT", "Shipped: Your order for Philips Trimmer has been shipped. Order ID OD123456789.");
        assertNotNull(d);
        assertEquals("Flipkart", d.shop);
        assertEquals("shipped", d.status);
        assertEquals("OD123456789", d.orderId);

        assertNull(SmsParser.delivery("AZ-AMAZON", "Great deals on Amazon this Diwali!"));
    }

    @Test
    public void readsBillsDue() {
        SmsParser.Bill b = SmsParser.bill("VM-TNEBLT",
                "Dear consumer, your electricity bill of Rs 1,240 for service 0123 is due on 05-Nov-2026. Pay online to avoid disconnection.");
        assertNotNull(b);
        assertEquals("Electricity", b.biller);
        assertEquals(1240.0, b.amount, 0.001);
        assertEquals("05-Nov-2026", b.dueDate);

        b = SmsParser.bill("AX-HDFCBK", "Your HDFC Credit Card statement: Total due Rs 8,450.00, minimum due Rs 423. Pay by 12 Nov.");
        assertNotNull(b);
        assertEquals("Credit card", b.biller.toLowerCase().replace("credit card", "Credit card"));
        assertEquals("12 Nov", b.dueDate);

        assertNull(SmsParser.bill("VM-TNEBLT", "Payment of Rs 1,240 received for your electricity bill. Thank you."));
    }

    @Test
    public void wordsEndingInRsAreNotRupees() {
        assertEquals(-1, SmsParser.paymentAmount("Delivered within 24 hours 5 items to your a/c"), 0.001);
        assertEquals(500, SmsParser.paymentAmount("Rs500 debited"), 0.001);
        assertEquals(75.5, SmsParser.paymentAmount("₹75.50 paid"), 0.001);
    }

    @Test
    public void collectRequestsAreNotCredits() {
        assertNull(SmsParser.transaction("AX-PAYTMB",
                "You have received a collect request of Rs 2,000 from abc@ybl on your UPI account. Ignore if not you."));
        assertNull(SmsParser.transaction("AX-HDFCBK", "Ravi has requested money Rs 500 from your UPI a/c."));
    }

    @Test
    public void oddFormatsDoNotCrash() {
        String[] odd = {"", " ", "Rs", "Rs.", "INR ,", "Rs 1,,,", "debited a/c", "Order #", "due", "bill due",
                "Rs 99999999999999999999999 debited from a/c", "\u0000\n\t"};
        for (String body : odd) {
            SmsParser.transaction("AX-HDFCBK", body);
            SmsParser.transaction(null, body);
            SmsParser.delivery(null, body);
            SmsParser.delivery("AZ-AMAZON", body);
            SmsParser.bill(null, body);
            SmsParser.billPaid(null, body);
        }
        assertNull(SmsParser.transaction("AX-HDFCBK", null));
        assertNull(SmsParser.delivery(null, null));
        assertNull(SmsParser.bill(null, null));
    }

    @Test
    public void willBeDeliveredIsNotDelivered() {
        SmsParser.Delivery d = SmsParser.delivery("AZ-AMAZON", "Your Amazon package will be delivered tomorrow.");
        assertNotNull(d);
        assertEquals("arriving", d.status);
        d = SmsParser.delivery("AZ-AMAZON", "Your Amazon package was delivered. Order 402-1234567-1234567");
        assertEquals("delivered", d.status);
        assertEquals("402-1234567-1234567", d.orderId);
        d = SmsParser.delivery("VK-FLPKRT", "Delivery attempt failed for your Flipkart order. We will try again tomorrow.");
        assertEquals("delivery failed", d.status);
    }

    @Test
    public void orderIdNeedsADigit() {
        SmsParser.Delivery d = SmsParser.delivery("VK-FLPKRT", "Order confirmed! Thank you for your order on Flipkart.");
        assertNotNull(d);
        assertEquals("ordered", d.status);
        assertEquals("", d.orderId);
    }

    @Test
    public void dueToIsNotABill() {
        assertNull(SmsParser.bill("AX-HDFCBK", "Due to scheduled maintenance, net banking will be unavailable tonight."));
        assertNull(SmsParser.bill("+919876543210", "Pay the electricity bill by 5 Nov da"));
        assertEquals("Electricity", SmsParser.billPaid("VM-TNEBLT", "Payment of Rs 1,240 received for your electricity bill. Thank you."));
        assertNull(SmsParser.billPaid("VM-TNEBLT", "Your electricity bill of Rs 1,240 is due on 05-Nov-2026."));
    }
}
