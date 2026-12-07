package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;

public class InsuranceWarrantyExtractorTest {

    @Test
    public void motorPolicySchedule() {
        String ocr = "ICICI Lombard General Insurance Company Limited\nPrivate Car Package Policy - Certificate of Insurance cum Policy Schedule\n"
                + "Policy No. : 3001/123456789/00/000\nInsured Name : RAVI KUMAR\nRegistration No : TN-09-AB-1234\n"
                + "Period of Insurance : From 00:00 hrs of 15/03/2025 to Midnight of 14/03/2026\n"
                + "IDV (Rs.) 4,85,000\nTotal Premium (incl. GST) Rs. 12,345.00\nCustomer care 1800 2666";
        VaultDoc d = InsuranceExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("3001/123456789/00/000", d.number);
        assertEquals("ICICI Lombard", d.field(VaultDoc.INSURER));
        assertEquals("car", d.field(VaultDoc.KIND));
        assertEquals("car insurance", d.label);
        assertEquals("TN 09 AB 1234", d.field(VaultDoc.VEHICLE));
        assertEquals(LocalDate.of(2026, 3, 14), d.expiry);
        assertEquals("12345", d.field(VaultDoc.PREMIUM));
        assertEquals("485000", d.field(VaultDoc.SUM));
    }

    @Test
    public void periodFromToWithoutExpiryWords() {
        String ocr = "Bajaj Allianz General Insurance\nTwo Wheeler Package Policy\nPolicy Number: OG-25-1202-1802-00012345\n"
                + "Policy Period: 02-Jan-2025 to O1-Jan-2O26\nPremium Amount: ₹ 1,850";
        VaultDoc d = InsuranceExtractor.extract(ocr);
        assertEquals("OG-25-1202-1802-00012345", d.number);
        assertEquals("bike", d.field(VaultDoc.KIND));
        assertEquals(LocalDate.of(2026, 1, 1), d.expiry);
        assertEquals("1850", d.field(VaultDoc.PREMIUM));
        assertEquals("Bajaj Allianz", d.field(VaultDoc.INSURER));
    }

    @Test
    public void healthPolicyExpiryDate() {
        String ocr = "Star Health and Allied Insurance Co. Ltd.\nFamily Health Optima Insurance Plan\nPolicy No: P/181211/01/2025/012345\n"
                + "Policy Start Date: 20/07/2025\nPolicy Expiry Date: 19/07/2026\nSum Insured: Rs. 5,00,000\n"
                + "Gross Premium: 14,250.00\nNet Premium 12,076.27";
        VaultDoc d = InsuranceExtractor.extract(ocr);
        assertEquals("health", d.field(VaultDoc.KIND));
        assertEquals("Star Health", d.field(VaultDoc.INSURER));
        assertEquals(LocalDate.of(2026, 7, 19), d.expiry);
        assertEquals("14250", d.field(VaultDoc.PREMIUM));   // gross over net
        assertEquals("500000", d.field(VaultDoc.SUM));
        assertEquals("P/181211/01/2025/012345", d.number);
    }

    @Test
    public void lifePolicyNextPremiumDue() {
        String ocr = "Life Insurance Corporation of India\nPolicy Number : 712345678\nPlan: Jeevan Anand\nSum Assured: 10,00,000\n"
                + "Installment Premium: 24,560\nDue Date of Next Premium: 28/02/2026\nDate of Maturity: 28/02/2045";
        VaultDoc d = InsuranceExtractor.extract(ocr);
        assertEquals("LIC", d.field(VaultDoc.INSURER));
        assertEquals("life", d.field(VaultDoc.KIND));
        assertEquals(LocalDate.of(2026, 2, 28), d.expiry);
        assertEquals("2045-02-28", d.field(VaultDoc.MATURITY));
        assertEquals("24560", d.field(VaultDoc.PREMIUM));
    }

    @Test
    public void premiumDueDateIsNotAnAmount() {
        String ocr = "HDFC ERGO General Insurance\nHealth Suraksha\nPolicy No 2856 2034 5678 9000\nPremium Due Date 12/03/2026\nPremium: 9,800";
        VaultDoc d = InsuranceExtractor.extract(ocr);
        assertEquals("9800", d.field(VaultDoc.PREMIUM));
        assertEquals("HDFC ERGO", d.field(VaultDoc.INSURER));
    }

    @Test
    public void unreadableTextIsNotAPolicy() {
        assertNull(InsuranceExtractor.extract("Hello world\nnothing here"));
    }

    @Test
    public void warrantyCardWithPeriod() {
        String ocr = "SAMSUNG\nWarranty Card\nProduct: 253L Frost Free Double Door Refrigerator\nModel No: RT28C3053S8\n"
                + "Serial No: 0AB12CDE345678\nDate of Purchase: 10/06/2025\nWarranty: 1 Year comprehensive, 20 years on Digital Inverter Compressor\n"
                + "Customer care: 1800 40 SAMSUNG\nPhone: 1800-5-726786";
        VaultDoc d = WarrantyExtractor.extract(ocr);
        assertNotNull(d);
        assertEquals("fridge", d.field(VaultDoc.ITEM));
        assertEquals("Samsung", d.field(VaultDoc.BRAND));
        assertEquals("Samsung fridge warranty", d.label);
        assertEquals("0AB12CDE345678", d.number);
        assertEquals("2025-06-10", d.field(VaultDoc.PURCHASE));
        assertEquals("12", d.field(VaultDoc.MONTHS));
        assertEquals(LocalDate.of(2026, 6, 9), d.expiry);
    }

    @Test
    public void invoiceWithMonthsWarranty() {
        String ocr = "Reliance Digital\nTax Invoice\nInvoice Date: 2O-Nov-2025\nItem Description: LG 55 inch 4K Smart LED TV\n"
                + "IMEI/Serial: n/a\n24 months manufacturer warranty\nTotal Rs 52,990";
        VaultDoc d = WarrantyExtractor.extract(ocr);
        assertEquals("TV", d.field(VaultDoc.ITEM));
        assertEquals("LG", d.field(VaultDoc.BRAND));
        assertEquals(LocalDate.of(2027, 11, 19), d.expiry);
    }

    @Test
    public void explicitWarrantyEndDateWins() {
        String ocr = "Apple\niPhone 15\nPurchase Date: 01/09/2024\nWarranty: 1 year\nWarranty valid till: 31/08/2026 (AppleCare+)";
        VaultDoc d = WarrantyExtractor.extract(ocr);
        assertEquals("phone", d.field(VaultDoc.ITEM));
        assertEquals(LocalDate.of(2026, 8, 31), d.expiry);
    }

    @Test
    public void spelledOutPeriod() {
        assertEquals(24, WarrantyExtractor.months("This product carries two years warranty"));
        assertEquals(36, WarrantyExtractor.months("Warranty period: 3 (three) years"));
        assertEquals(6, WarrantyExtractor.months("Guarantee for 6 months"));
        assertEquals(0, WarrantyExtractor.months("Thank you for shopping"));
    }

    @Test
    public void serviceCentrePhoneIsNotTheProduct() {
        VaultDoc d = WarrantyExtractor.extract("Warranty Card\nPrestige mixer grinder\nCall us on our phone helpline 1800 123 3344\nDate: 05/05/2025\n2 years warranty");
        assertEquals("mixer", d.field(VaultDoc.ITEM));
        assertEquals("Prestige mixer warranty", d.label);
    }
}
