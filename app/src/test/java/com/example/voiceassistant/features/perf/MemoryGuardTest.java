package com.example.voiceassistant.features.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MemoryGuardTest {
    @Test
    public void lowWhenLittleRamOrSystemFlagOrRecentTrim() {
        assertFalse(MemoryGuard.lowFor(900, false, -1));
        assertTrue(MemoryGuard.lowFor(200, false, -1));
        assertTrue(MemoryGuard.lowFor(900, true, -1));
        assertTrue(MemoryGuard.lowFor(900, false, 30_000));
        assertFalse("an old trim signal is forgotten", MemoryGuard.lowFor(900, false, 120_000));
    }

    @Test
    public void whichTrimLevelsRelease() {
        assertFalse(MemoryGuard.shouldRelease(5));   // running moderate
        assertTrue(MemoryGuard.shouldRelease(10));   // running low
        assertTrue(MemoryGuard.shouldRelease(15));   // running critical
        assertFalse("plain UI-hidden keeps the model for chat", MemoryGuard.shouldRelease(20));
        assertTrue(MemoryGuard.shouldRelease(40));
        assertTrue(MemoryGuard.shouldRelease(80));
    }

    @Test
    public void trimCallsEveryPartEvenWhenOneFails() {
        int[] got = {0, 0};
        MemoryGuard.register(l -> { got[0] = l; });
        MemoryGuard.register(l -> { throw new IllegalStateException("boom"); });
        MemoryGuard.register(l -> { got[1] = l; });
        MemoryGuard.onTrimMemory(5);
        assertEquals(0, got[0]);
        MemoryGuard.onTrimMemory(10);
        assertEquals(10, got[0]);
        assertEquals(10, got[1]);
        assertEquals(10, MemoryGuard.lastTrimLevel());
    }

    @Test
    public void busyMessageIsHonestInBothLanguages() {
        assertTrue(MemoryGuard.message(false).toLowerCase().contains("low on memory"));
        assertTrue(MemoryGuard.message(true).length() > 10);
        assertEquals(null, MemoryGuard.busy(null, false) == null ? null : "x"); // no context: cannot tell, may go ahead unless just trimmed
    }

    @Test
    public void languageModelWaitsWhileOcrOrLabellingIsLoaded() {
        assertTrue(MemoryGuard.llmAllowed(false, 0));
        assertFalse(MemoryGuard.llmAllowed(true, 0));
        assertFalse(MemoryGuard.llmAllowed(false, 1));
    }

    @Test
    public void inUseCountsEachUserAndIgnoresExtraDoneWith() {
        MemoryGuard.inUse("test-ocr");
        MemoryGuard.inUse("test-ocr");
        MemoryGuard.inUse("test-labels");
        assertTrue(MemoryGuard.inUse().contains("test-ocr"));
        MemoryGuard.doneWith("test-ocr");
        assertTrue("one user is still reading", MemoryGuard.inUse().contains("test-ocr"));
        MemoryGuard.doneWith("test-ocr");
        MemoryGuard.doneWith("test-ocr");
        assertFalse(MemoryGuard.inUse().contains("test-ocr"));
        assertTrue(MemoryGuard.inUse().contains("test-labels"));
        MemoryGuard.doneWith("test-labels");
        MemoryGuard.doneWith(null);
        MemoryGuard.inUse(null);
        assertFalse(MemoryGuard.inUse().contains("test-labels"));
    }
}
