package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerRouteTest {
    private static AnswerRoute.Input quiet() {
        return new AnswerRoute.Input();
    }

    @Test
    public void quietRoomAnswersByVoice() {
        AnswerRoute.Decision d = AnswerRoute.decide(quiet());
        assertEquals(AnswerRoute.Route.VOICE, d.route);
        assertEquals("route=voice reason=smart", d.diag());
    }

    @Test
    public void alwaysTextWinsOverEverything() {
        AnswerRoute.Input in = quiet();
        in.mode = AnswerMode.ALWAYS_TEXT;
        AnswerRoute.Decision d = AnswerRoute.decide(in);
        assertEquals(AnswerRoute.Route.TEXT, d.route);
        assertEquals("route=text reason=alwaysText", d.diag());
    }

    @Test
    public void silentAndVibrateTextTheCaller() {
        for (int mode : new int[]{AnswerRoute.RINGER_SILENT, AnswerRoute.RINGER_VIBRATE}) {
            AnswerRoute.Input in = quiet();
            in.ringerMode = mode;
            assertEquals("route=text reason=silentMode", AnswerRoute.decide(in).diag());
        }
    }

    @Test
    public void doNotDisturbTextsTheCaller() {
        AnswerRoute.Input in = quiet();
        in.dnd = true;
        assertEquals("route=text reason=dnd", AnswerRoute.decide(in).diag());
    }

    @Test
    public void ownerSilencedAndOwnerNear() {
        AnswerRoute.Input in = quiet();
        in.ownerSilenced = true;
        in.ownerNear = true;
        assertEquals("route=text reason=ownerSilenced", AnswerRoute.decide(in).diag());
        in.ownerSilenced = false;
        assertEquals("route=text reason=ownerNear", AnswerRoute.decide(in).diag());
    }

    @Test
    public void noiseAboveTheThresholdTextsAndIsLogged() {
        AnswerRoute.Input in = quiet();
        in.noiseDb = -28.4;
        AnswerRoute.Decision d = AnswerRoute.decide(in);
        assertEquals(AnswerRoute.Route.TEXT, d.route);
        assertEquals("route=text reason=noise noise=-28dB", d.diag());
        in.noiseDb = -50;
        assertEquals("route=voice reason=smart noise=-50dB", AnswerRoute.decide(in).diag());
        in.noiseDb = AnswerRoute.NOISE_THRESHOLD_DBFS;
        assertEquals(AnswerRoute.Route.TEXT, AnswerRoute.decide(in).route);
    }

    @Test
    public void headsetNeedsTheDefaultDialerAndAConfirmedSpeaker() {
        AnswerRoute.Input in = quiet();
        in.headset = true;
        AnswerRoute.Decision plain = AnswerRoute.decide(in);
        assertEquals("route=text reason=headset", plain.diag());
        in.defaultDialer = true;
        AnswerRoute.Decision d = AnswerRoute.decide(in);
        assertEquals(AnswerRoute.Route.VOICE, d.route);
        assertTrue(d.requireSpeaker);
        assertEquals("route=voice reason=headsetSpeaker", d.diag());
    }

    @Test
    public void orderOfReasons() {
        AnswerRoute.Input in = quiet();
        in.ringerMode = AnswerRoute.RINGER_SILENT;
        in.dnd = true;
        in.ownerNear = true;
        in.noiseDb = -10;
        in.headset = true;
        assertEquals("route=text reason=silentMode noise=-10dB", AnswerRoute.decide(in).diag());
        in.ringerMode = AnswerRoute.RINGER_NORMAL;
        assertEquals(AnswerRoute.Why.DND, AnswerRoute.decide(in).why);
        in.dnd = false;
        assertEquals(AnswerRoute.Why.OWNER_NEAR, AnswerRoute.decide(in).why);
        in.ownerNear = false;
        assertEquals(AnswerRoute.Why.NOISE, AnswerRoute.decide(in).why);
    }

    @Test
    public void micIsSampledOnlyWhenEverythingElseSaysVoice() {
        AnswerRoute.Input in = quiet();
        assertTrue(AnswerRoute.worthSamplingNoise(in));
        in.dnd = true;
        assertFalse(AnswerRoute.worthSamplingNoise(in));
        in.dnd = false;
        in.mode = AnswerMode.ALWAYS_TEXT;
        assertFalse(AnswerRoute.worthSamplingNoise(in));
        in.mode = AnswerMode.SMART;
        in.noiseDb = -40;
        assertFalse(AnswerRoute.worthSamplingNoise(in));
    }

    @Test
    public void ownerNearRule() {
        assertTrue(AnswerRoute.ownerNear(true, -1));
        assertTrue(AnswerRoute.ownerNear(false, 59_000));
        assertFalse(AnswerRoute.ownerNear(false, 60_000));
        assertFalse(AnswerRoute.ownerNear(false, -1));
        assertTrue(AnswerRoute.ownerNear(false, 0));
    }

    @Test
    public void dbfsMath() {
        assertEquals(0.0, AnswerRoute.dbfs(32768), 0.001);
        assertEquals(-20.0, AnswerRoute.dbfs(3276.8), 0.01);
        assertTrue(Double.isNaN(AnswerRoute.dbfs(0)));
    }

    @Test
    public void voiceHeldUntilTestedTextsUnknownNumbers() {
        AnswerRoute.Input in = quiet();
        in.voiceHeld = true;
        AnswerRoute.Decision d = AnswerRoute.decide(in);
        assertEquals(AnswerRoute.Route.TEXT, d.route);
        assertEquals(AnswerRoute.Why.VOICE_HELD, d.why);
        assertTrue(d.diag().contains("reason=voiceHeldUntilTested"));
        assertFalse(AnswerRoute.worthSamplingNoise(in));
    }

    @Test
    public void voiceIsHeldOnlyForUnknownNumbersUntilTheOwnerChoosesVoice() {
        AnswerConfig def = AnswerConfig.defaults();
        assertFalse(def.voiceOk);
        assertTrue(def.voiceHeldFor(false));
        assertFalse(def.voiceHeldFor(true));
        assertFalse(def.withVoiceOk(true).voiceHeldFor(false));
        assertFalse(def.withMode(AnswerMode.ALWAYS_TEXT).voiceHeldFor(false));
        assertTrue(def.withVoiceOk(true).withEnabled(true).withDelay(15).voiceOk);
        // An older saved "smart" mode without the new key is read as not chosen: still held.
        assertTrue(new AnswerConfig(true, AnswerWho.UNKNOWN_ONLY, 20, AnswerMode.SMART).voiceHeldFor(false));
    }
}
