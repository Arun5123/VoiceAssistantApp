package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import org.junit.Test;

/** The capture writer scrubs personal data and writes a dump the fixture loader reads back. */
public class ScreenDumpTest {
    @Test public void personalDataIsScrubbed() {
        assertEquals("[redacted]", ScreenDump.redact("Home - Mendonsa Colony, Dindigul, Tamil Nadu, India", "location_title", false));
        assertEquals("[redacted]", ScreenDump.redact("Deliver to Arun, 624001", "", false));
        assertEquals("Call [phone] now", ScreenDump.redact("Call 98765 43210 now", "", false));
        assertEquals("mail [email]", ScreenDump.redact("mail someone@example.com", "", false));
        assertEquals("Pincode [pin]", ScreenDump.redact("Pincode 624001", "", false));
        assertEquals("card [number]", ScreenDump.redact("card 4111 1111 1111 1111", "", false));
        assertEquals("[typed]", ScreenDump.redact("my secret note", "comment_box", true));
        assertEquals("poco m8", ScreenDump.redact("poco m8", "et_search_query_v2", true));
        assertEquals("[redacted]", ScreenDump.redact("Hi Arun", "", false));
    }

    @Test public void pricesRatingsAndOfferLinesSurvive() {
        String[] keep = {"₹12,499", "₹1,24,999", "4.3 (4.6K+)", "10% off up to ₹1,500 on HDFC Bank Credit Card EMI Txns, Min Txn Value: ₹5,000",
                "Get it by 20th Nov", "Home", "Hi-Fi speaker", "30-40 mins", "5% cashback on Flipkart Axis Bank Credit Card upto ₹4,000 per statement quarter"};
        for (String k : keep) assertEquals(k, ScreenDump.redact(k, "", false));
    }

    @Test public void dumpRoundTripsThroughTheFixtureFormat() throws Exception {
        Node root = new Node();
        root.cls = "android.widget.FrameLayout";
        Node a = root.add(new Node());
        a.text = "₹12,499 & <more>";
        a.id = "price";
        a.clickable = true;
        a.left = 1; a.top = 2; a.right = 30; a.bottom = 40;
        Node b = root.add(new Node());
        b.desc = "Deliver to Arun";
        String xml = ScreenDump.xml(root, "com.flipkart.android");
        assertFalse(xml.contains("Arun"));
        org.w3c.dom.Document d = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        org.w3c.dom.NodeList nodes = d.getElementsByTagName("node");
        assertEquals(3, nodes.getLength());
        org.w3c.dom.Element e = (org.w3c.dom.Element) nodes.item(1);
        assertEquals("₹12,499 & <more>", e.getAttribute("text"));
        assertEquals("com.flipkart.android:id/price", e.getAttribute("resource-id"));
        assertEquals("[1,2][30,40]", e.getAttribute("bounds"));
    }
}
