package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class VoiceProfileTest {
    @Test
    public void savesAndReadsBack() {
        List<float[]> prints = Arrays.asList(new float[]{0.1f, -0.25f, 1e-7f}, new float[]{0.3f, 0.2f, -0.123456789f});
        VoiceProfile p = new VoiceProfile(prints, 0.62f, 1_793_900_000_000L);
        VoiceProfile back = VoiceProfile.parse(p.serialize());
        assertEquals(2, back.phrases());
        assertEquals(0.62f, back.threshold(), 0f);
        assertEquals(1_793_900_000_000L, back.created());
        // "make voice lock stricter" levels above the enrolment cap survive a save
        assertEquals(0.86f, VoiceProfile.parse(p.withThreshold(0.86f).serialize()).threshold(), 0f);
        assertArrayEquals(prints.get(1), back.prints.get(1), 0f);
        assertArrayEquals(p.average, back.average, 1e-7f);
    }

    @Test
    public void ofPicksTheThresholdFromThePrints() {
        List<float[]> prints = Arrays.asList(new float[]{1, 0.1f}, new float[]{1, -0.1f}, new float[]{1, 0});
        assertEquals(VoiceMath.threshold(prints), VoiceProfile.of(prints, 5).threshold(), 0f);
    }

    @Test
    public void rejectsDamagedFiles() {
        assertNull(VoiceProfile.parse(null));
        assertNull(VoiceProfile.parse(""));
        assertNull(VoiceProfile.parse("something else\nprint 1 2"));
        assertNull(VoiceProfile.parse("jarvis-voiceid 2\ncreated 5\n")); // no prints
        assertNull(VoiceProfile.parse("jarvis-voiceid 2\nprint 1 2\nprint 1 2 3")); // different sizes
        assertNull(VoiceProfile.parse("jarvis-voiceid 2\nprint 1 x"));
        // a profile learned with the earlier model (CAM++) can't be compared: not learned
        assertNull(VoiceProfile.parse("jarvis-voiceid 1\nprint 1 2\n"));
    }

    @Test
    public void clampsAnEditedThresholdAndSkipsNewFields() {
        VoiceProfile p = VoiceProfile.parse("jarvis-voiceid 2\nthreshold 0.05\nnewfield abc\nprint 1 0\n");
        assertEquals(VoiceMath.MIN_THRESHOLD, p.threshold(), 0f);
        assertEquals(1, p.phrases());
    }
}
