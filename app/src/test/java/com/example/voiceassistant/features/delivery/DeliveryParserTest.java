package com.example.voiceassistant.features.delivery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.TimeZone;

/** Synthetic order messages in the shapes couriers and shops send. Invented ids, items and names; nothing real. */
public class DeliveryParserTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final long NOW = DeliveryDatesTest.at(2026, 12, 1, 10, 0);

    private static DeliveryItem parse(String sender, String body, String source, long at) {
        return DeliveryParser.parse(new DeliveryMessage(sender, body, source, at), IST);
    }

    private static DeliveryItem sms(String sender, String body) {
        return parse(sender, body, "SMS", NOW);
    }

    @Test
    public void shippedWithADateAndATrackingLink() {
        DeliveryItem d = sms("VK-FLPKRT", "Your order for Test Earbuds has been shipped. Order ID OD1234567890. "
                + "Expected by 3 Dec. Track https://track.example.com/x1");
        assertEquals("Flipkart", d.app);
        assertEquals("Test Earbuds", d.item);
        assertEquals("OD1234567890", d.orderId);
        assertEquals(DeliveryItem.Status.SHIPPED, d.status);
        assertEquals(20261203, d.expectedDay);
        assertEquals("https://track.example.com/x1", d.link);
        assertEquals("", d.otp);
    }

    @Test
    public void deliveredWithNoDate() {
        DeliveryItem d = sms("AZ-AMAZON", "Your Amazon order 402-1234567-1234567 has been delivered. Thank you for shopping with us.");
        assertEquals("Amazon", d.app);
        assertEquals("402-1234567-1234567", d.orderId);
        assertEquals(DeliveryItem.Status.DELIVERED, d.status);
        assertEquals(0, d.expectedDay);
    }

    @Test
    public void outForDeliveryTodayWithTheOtp() {
        DeliveryItem d = sms("JD-AMZNIN", "Out for delivery: your order for Test Charger is out for delivery today. "
                + "Delivery OTP 4821. Do not share this OTP.");
        assertEquals("Amazon", d.app);
        assertEquals("Test Charger", d.item);
        assertEquals(DeliveryItem.Status.OUT_FOR_DELIVERY, d.status);
        assertEquals(20261201, d.expectedDay);
        assertEquals("4821", d.otp);
    }

    @Test
    public void courierNamedInTheBodyWithAPackageAndAnOtpAfterIsSaid() {
        DeliveryItem d = sms("DL-DELHIV", "Delhivery: your package with Test Books is out for delivery. Delivery OTP is 552031.");
        assertEquals("Delhivery", d.app);
        assertEquals("Test Books", d.item);
        assertEquals("552031", d.otp);
        assertEquals(DeliveryItem.Status.OUT_FOR_DELIVERY, d.status);
    }

    @Test
    public void meeshoExpectedDateWithAWeekday() {
        DeliveryItem d = sms("VM-MEESHO", "Your order for Test Saree from Meesho is expected by Thu, 3 Dec. Track: https://meesho.example/t1");
        assertEquals("Meesho", d.app);
        assertEquals("Test Saree", d.item);
        assertEquals(20261203, d.expectedDay);
        assertEquals("https://meesho.example/t1", d.link);
    }

    @Test
    public void whatsAppBlueDartDeliveredTodayWithNoOrderId() {
        DeliveryItem d = parse("Blue Dart", "Blue Dart: your parcel was delivered today. AWB 7812345678.", "WhatsApp", NOW);
        assertEquals("Blue Dart", d.app);
        assertEquals(DeliveryItem.Status.DELIVERED, d.status);
        assertEquals("", d.orderId);
        assertEquals("WhatsApp", d.source);
    }

    @Test
    public void dtdcDeliveredOnADateIsNotAnExpectedDate() {
        DeliveryItem d = sms("DT-DTDCIN", "DTDC: consignment delivered to you on 30 Nov.");
        assertEquals("DTDC", d.app);
        assertEquals(DeliveryItem.Status.DELIVERED, d.status);
        assertEquals(0, d.expectedDay);
    }

    @Test
    public void swiggyInstamartArrivingInMinutes() {
        DeliveryItem d = parse("Swiggy Instamart", "Your Instamart order is arriving in 12 mins. Order #INS-998877 is on the way.",
                "WhatsApp", NOW);
        assertEquals("Swiggy", d.app);
        assertEquals("INS-998877", d.orderId);
        assertEquals(DeliveryItem.Status.SHIPPED, d.status);
        assertEquals(20261201, d.expectedDay);
    }

    @Test
    public void zeptoOutForDeliveryWithAnOrderId() {
        DeliveryItem d = sms("VM-ZEPTOI", "Zepto: Your order is out for delivery. Enjoy! Order ID: ZP123456.");
        assertEquals("Zepto", d.app);
        assertEquals("ZP123456", d.orderId);
        assertEquals(DeliveryItem.Status.OUT_FOR_DELIVERY, d.status);
    }

    @Test
    public void adsWithAShippingWordAreNotOrders() {
        assertNull(sms("AD-FLIPKT", "Flipkart Big Sale: flat 50% off on electronics. Shop now! Free delivery on orders above 499."));
    }

    @Test
    public void cancellationKeepsTheCourierAndOrderId() {
        DeliveryItem d = parse("Amazon.in <order-update@amazon.in>",
                "Your Amazon.in order #408-7654321-1111111 has been cancelled. Refund initiated.", "Gmail", NOW);
        assertEquals("Amazon", d.app);
        assertEquals("408-7654321-1111111", d.orderId);
        assertEquals(DeliveryItem.Status.CANCELLED, d.status);
    }

    @Test
    public void failedAttemptTomorrow() {
        DeliveryItem d = sms("DL-DELHIV", "Delhivery: delivery attempt failed for your order with Test Lamp. We will try again tomorrow.");
        assertEquals("Delhivery", d.app);
        assertEquals("Test Lamp", d.item);
        assertEquals(DeliveryItem.Status.FAILED, d.status);
        assertEquals(20261202, d.expectedDay);
    }

    @Test
    public void mailWithADashedDateAndEkart() {
        DeliveryItem d = parse("Test Store <orders@teststore.example>",
                "Your order from Test Store will be delivered by 04-12-2026. Shipment via Ekart.", "Gmail", NOW);
        assertEquals("Ekart", d.app);
        assertEquals(DeliveryItem.Status.SHIPPED, d.status);
        assertEquals(20261204, d.expectedDay);
    }

    @Test
    public void deliveredWhatsAppMessageFromAShop() {
        DeliveryItem d = parse("Meesho", "Meesho: Your order for Test Kurta has been delivered. Rate us!", "WhatsApp", NOW);
        assertEquals("Meesho", d.app);
        assertEquals("Test Kurta", d.item);
        assertEquals(DeliveryItem.Status.DELIVERED, d.status);
    }

    @Test
    public void myntraOutForDeliveryReachingTodayWithAFourDigitCode() {
        DeliveryItem d = sms("VM-MYNTRA", "Myntra: Your order is out for delivery and will reach you today by 7 PM. Delivery OTP 9087.");
        assertEquals("Myntra", d.app);
        assertEquals("9087", d.otp);
        assertEquals(20261201, d.expectedDay);
    }

    @Test
    public void notOrdersAtAll() {
        assertNull(sms("AX-HDFCBK", "Your OTP for login is 556677. Do not share it."));
        assertNull(parse("Ravi", "are you home? the parcel with the sweets arrives tomorrow", "WhatsApp", NOW));
        assertNull(sms("VM-SHOPX", ""));
    }

    @Test
    public void amountsAreNotCodes() {
        assertEquals("", DeliveryParser.otp("Flipkart delivery OTP: Rs 12345 due on delivery"));
        assertEquals("4821", DeliveryParser.otp("Pay Rs 12345 on delivery. OTP 4821"));
    }

    @Test
    public void smsCandidatesAreTheDeliveryClassOnly() {
        assertTrue(DeliveryParser.smsCandidate("VK-FLPKRT", "Your order for Test Earbuds has been shipped. Order ID OD1234567890.", NOW));
        assertFalse(DeliveryParser.smsCandidate("AX-HDFCBK", "Rs 450 debited from a/c 1234 at Test Shop.", NOW));
    }
}
