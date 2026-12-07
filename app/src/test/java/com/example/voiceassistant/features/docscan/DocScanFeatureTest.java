package com.example.voiceassistant.features.docscan;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DocScanFeatureTest {
    @Test
    public void pdfScansOnly() {
        DocScanFeature f = new DocScanFeature();
        assertTrue(f.matches("scan this to pdf"));
        assertTrue(f.matches("make a pdf of this page"));
        assertTrue(f.matches("scan this document and save it"));
        assertTrue(f.matches("create a pdf"));
        assertFalse(f.matches("scan this document"));   // the camera reads it aloud
        assertFalse(f.matches("scan a qr code"));
        assertFalse(f.matches("what is a pdf file"));
        assertFalse(f.matches("how to make a pdf"));
        assertFalse(f.matches("how do i save a pdf on my phone"));
    }
}
