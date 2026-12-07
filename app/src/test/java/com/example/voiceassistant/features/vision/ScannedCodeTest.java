package com.example.voiceassistant.features.vision;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.vision.ScannedCode.Kind;

import org.junit.Test;

public class ScannedCodeTest {

    @Test
    public void url() {
        ScannedCode c = ScannedCode.parse("https://www.Example.com/menu?table=4");
        assertEquals(Kind.URL, c.kind);
        assertEquals("example.com", c.get("host"));
        assertTrue(c.speech(false).contains("link to example.com"));
        assertEquals("https://www.tnebnet.org", ScannedCode.parse("www.tnebnet.org").get("url"));
    }

    @Test
    public void upi() {
        ScannedCode c = ScannedCode.parse("upi://pay?pa=ravistores@okicici&pn=Ravi%20Stores&am=150.00&cu=INR&tn=Rice+bag");
        assertEquals(Kind.UPI, c.kind);
        assertEquals("ravistores@okicici", c.get("vpa"));
        assertEquals("Ravi Stores", c.get("payee"));
        assertEquals("Rice bag", c.get("note"));
        String s = c.speech(false);
        assertTrue(s, s.contains("Ravi Stores") && s.contains("150 rupees") && s.contains("never pay"));
        assertTrue(c.speech(true).contains("150 ரூபாய்"));
        assertTrue(c.display().contains("₹150.00"));
        // Shop QR codes usually have no amount.
        ScannedCode shop = ScannedCode.parse("UPI://pay?pa=9876543210@ybl&pn=Murugan");
        assertEquals(Kind.UPI, shop.kind);
        assertTrue(shop.speech(false).startsWith("This is a UPI payment code for Murugan."));
    }

    @Test
    public void wifiWithEscapes() {
        ScannedCode c = ScannedCode.parse("WIFI:T:WPA;S:Home\\;Net;P:pa\\:ss\\\\1;H:false;;");
        assertEquals(Kind.WIFI, c.kind);
        assertEquals("Home;Net", c.get("ssid"));
        assertEquals("pa:ss\\1", c.get("password"));
        assertEquals("WPA", c.get("security"));
        assertTrue(c.display().contains("Password: pa:ss\\1"));
        assertTrue(c.speech(false).contains("password is on the screen"));
        // The password itself is never spoken aloud.
        assertTrue(!c.speech(false).contains("pa:ss"));
        ScannedCode open = ScannedCode.parse("WIFI:S:Cafe;T:nopass;;");
        assertTrue(open.speech(false).contains("no password"));
    }

    @Test
    public void vcard() {
        String vc = "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Kumar;Arun;;;\r\nTEL;TYPE=CELL:+91 98765 43210\r\n"
                + "EMAIL:arun@example.com\r\nORG:Certus;Dev\r\nEND:VCARD";
        ScannedCode c = ScannedCode.parse(vc);
        assertEquals(Kind.CONTACT, c.kind);
        assertEquals("Arun Kumar", c.get("name"));
        assertEquals("+91 98765 43210", c.get("phone"));
        assertEquals("arun@example.com", c.get("email"));
        assertEquals("Certus Dev", c.get("org"));
        ScannedCode fn = ScannedCode.parse("BEGIN:VCARD\nFN:Dr. Priya\nitem1.TEL:044 2345 6789\nEND:VCARD");
        assertEquals("Dr. Priya", fn.get("name"));
        assertEquals("044 2345 6789", fn.get("phone"));
    }

    @Test
    public void mecard() {
        ScannedCode c = ScannedCode.parse("MECARD:N:Raj,Kavya;TEL:9876543210;EMAIL:k@x.in;;");
        assertEquals(Kind.CONTACT, c.kind);
        assertEquals("Kavya Raj", c.get("name"));
        assertEquals("9876543210", c.get("phone"));
    }

    @Test
    public void otherSchemes() {
        assertEquals(Kind.PHONE, ScannedCode.parse("tel:+919876543210").kind);
        ScannedCode m = ScannedCode.parse("mailto:a+b@x.com?subject=Hi");
        assertEquals(Kind.EMAIL, m.kind);
        assertEquals("a+b@x.com", m.get("email"));
        ScannedCode sms = ScannedCode.parse("SMSTO:9876543210:Hello there");
        assertEquals(Kind.SMS, sms.kind);
        assertEquals("9876543210", sms.get("number"));
        assertEquals("Hello there", sms.get("body"));
        ScannedCode geo = ScannedCode.parse("geo:13.0827,80.2707?q=Chennai");
        assertEquals(Kind.GEO, geo.kind);
        assertEquals("80.2707", geo.get("lon"));
    }

    @Test
    public void productAndText() {
        ScannedCode p = ScannedCode.parse("8901058851625");
        assertEquals(Kind.PRODUCT, p.kind);
        assertTrue(p.speech(false).contains("8 9 0 1 0 5 8 8 5 1 6 2 5"));
        ScannedCode t = ScannedCode.parse("Table 12 - Saravana Bhavan");
        assertEquals(Kind.TEXT, t.kind);
        assertEquals("The code says: Table 12 - Saravana Bhavan", t.speech(false));
        assertEquals(Kind.TEXT, ScannedCode.parse("12345").kind);
    }

    @Test
    public void helpers() {
        assertEquals("199", ScannedCode.amountWords("199.00"));
        assertEquals("50.50", ScannedCode.amountWords("50.5"));
        assertEquals("", ScannedCode.amountWords("abc"));
        assertEquals("", ScannedCode.amountWords("0"));
        assertEquals("plus 9 1", ScannedCode.digitsSpoken("+91"));
        assertEquals("example.org", ScannedCode.host("http://user@www.example.org:8080/x"));
    }
}
