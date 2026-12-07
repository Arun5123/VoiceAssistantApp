package com.example.voiceassistant.features.vision;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.vision.VisionCommand.Mode;

import org.junit.Test;

public class VisionCommandTest {

    private static Mode mode(String c) {
        VisionCommand vc = VisionCommand.parse(c);
        return vc == null ? null : vc.mode;
    }

    @Test
    public void codePhrases() {
        assertEquals(Mode.CODES, mode("scan a qr code"));
        assertEquals(Mode.CODES, mode("scan this barcode"));
        assertEquals(Mode.CODES, mode("scan the bar code"));
        assertEquals(Mode.CODES, mode("please scan this q r code"));
        assertEquals(Mode.CODES, mode("open qr scanner"));
        assertEquals(Mode.CODES, mode("qr code scanner"));
        assertEquals(Mode.CODES, mode("scan the wifi qr code"));
        assertEquals(Mode.CODES, mode("scan and pay"));
        assertEquals(Mode.CODES, mode("jarvis read this qr code"));
    }

    @Test
    public void textPhrases() {
        assertEquals(Mode.TEXT, mode("read this text"));
        assertEquals(Mode.TEXT, mode("read the text in front of me"));
        assertEquals(Mode.TEXT, mode("read this sign board"));
        assertEquals(Mode.TEXT, mode("can you read this label"));
        assertEquals(Mode.TEXT, mode("read out this notice"));
        assertEquals(Mode.TEXT, mode("what does this sign say"));
        assertEquals(Mode.TEXT, mode("read what is written here"));
        assertEquals(Mode.TEXT, mode("read text using the camera"));
    }

    @Test
    public void documentPhrases() {
        assertEquals(Mode.DOCUMENT, mode("read this document"));
        assertEquals(Mode.DOCUMENT, mode("read this page"));
        assertEquals(Mode.DOCUMENT, mode("scan this document"));
        assertEquals(Mode.DOCUMENT, mode("read out this letter"));
    }

    @Test
    public void translatePhrases() {
        assertEquals(Mode.TRANSLATE, mode("translate this sign"));
        assertEquals(Mode.TRANSLATE, mode("translate this board"));
        assertEquals(Mode.TRANSLATE, mode("translate this sign board"));
        assertEquals(Mode.TRANSLATE, mode("translate the menu"));
        assertEquals(Mode.TRANSLATE, mode("translate what is written here"));
        assertEquals(Mode.TRANSLATE, mode("read this board in tamil"));
        assertEquals(Mode.TRANSLATE, mode("read this document into tamil"));
        assertEquals(Mode.TRANSLATE, mode("translate this sign into tamil"));
        assertEquals(Mode.TRANSLATE, mode("translate this text for me"));
    }

    @Test
    public void tamilScriptIsFlagged() {
        assertTrue(VisionCommand.parse("read this tamil text").tamilScript);
        assertTrue(VisionCommand.parse("translate this tamil board").tamilScript);
        assertTrue(VisionCommand.parse("read what is written in tamil").tamilScript);
        assertTrue(VisionCommand.parse("translate this tamil board to english").tamilScript);
        assertFalse(VisionCommand.parse("translate this sign").tamilScript);
        assertFalse(VisionCommand.parse("read this board in tamil").tamilScript);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(mode("read my messages"));
        assertNull(mode("read the text message from ravi"));
        assertNull(mode("read my notes"));
        assertNull(mode("read my notifications"));
        assertNull(mode("read the news"));
        assertNull(mode("what is a qr code"));
        assertNull(mode("how do barcodes work"));
        assertNull(mode("translate hello into tamil"));
        assertNull(mode("translate good morning"));
        assertNull(mode("turn on wifi"));
        assertNull(mode("open camera"));
        assertNull(mode("read this email"));
        assertNull(mode("translate this text message"));
        assertNull(mode("send a message to ravi"));
        assertNull(mode("what time is it"));
        assertNull(mode("read the last text"));
        assertNull(mode("read the text from amma"));
        assertNull(mode("read that text"));
        assertNull(mode("read my texts"));
        assertNull(mode("translate the text good morning friends into tamil"));
        assertNull(mode(""));
        assertNull(mode(null));
    }
}
