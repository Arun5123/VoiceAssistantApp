package com.example.voiceassistant.features.voicetone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.voicetone.VoicePick.Gender;
import com.example.voiceassistant.features.voicetone.VoicePick.Info;
import com.example.voiceassistant.features.voicetone.VoiceToneCommands.Kind;
import com.example.voiceassistant.features.voicetone.VoiceToneCommands.Parsed;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class VoiceToneTest {
    private static Info v(String name, String lang, String country, int q, boolean net, boolean missing, String feats) {
        return new Info(name, lang, country, q, net, missing, feats);
    }

    @Test
    public void presetsComposeWithUserSettings() {
        assertEquals(0.78f, VoiceTone.effectivePitch(1f, VoiceTone.DEEP, 1f), 0.001f);
        assertEquals(1.3f, VoiceTone.effectiveRate(1f, VoiceTone.FAST), 0.001f);
        // the user's own slower speed still applies, and "say that again slowly" scales the result by 0.75
        assertEquals(0.85f * 0.85f, VoiceTone.effectiveRate(0.85f, VoiceTone.CALM), 0.001f);
        assertEquals(0.5f, VoiceTone.effectiveRate(0.5f, VoiceTone.CALM), 0.001f); // clamped
        assertEquals(2.0f, VoiceTone.effectivePitch(2f, VoiceTone.CHEERFUL, 1.12f), 0.001f);
        assertEquals(VoiceTone.NORMAL, VoiceTone.fromKey("nonsense"));
        assertEquals(1f, VoiceTone.NORMAL.pitch, 0f);
    }

    @Test
    public void offlineOnlyAndLanguage() {
        List<Info> all = new ArrayList<>();
        all.add(v("en-in-x-ena-network", "en", "IN", 500, true, false, ""));
        all.add(v("en-in-x-end-local", "en", "IN", 300, false, false, ""));
        all.add(v("en-us-x-tpd-local", "en", "US", 400, false, false, ""));
        all.add(v("en-in-x-enc-local", "en", "IN", 300, false, true, "notinstalled"));
        all.add(v("ta-in-x-taa-local", "ta", "IN", 300, false, false, ""));
        List<Info> en = VoicePick.offlineFor(all, "en", "IN");
        assertEquals(2, en.size());
        assertEquals("en-in-x-end-local", en.get(0).name); // Indian country bonus beats quality 400
        for (Info i : en) assertTrue(!i.network);
        assertEquals(1, VoicePick.offlineFor(all, "ta", "IN").size());
    }

    @Test
    public void genderHints() {
        assertEquals(Gender.FEMALE, VoicePick.genderOf(v("x-Female-voice", "en", "US", 1, false, false, "")));
        assertEquals(Gender.MALE, VoicePick.genderOf(v("English male 2", "en", "US", 1, false, false, "")));
        assertEquals(Gender.FEMALE, VoicePick.genderOf(v("whatever", "en", "US", 1, false, false, "female")));
        assertEquals(Gender.FEMALE, VoicePick.genderOf(v("en-in-x-ena-local", "en", "IN", 1, false, false, "")));
        assertEquals(Gender.MALE, VoicePick.genderOf(v("ta-in-x-tab-local", "ta", "IN", 1, false, false, "")));
        assertEquals(Gender.UNKNOWN, VoicePick.genderOf(v("en-in-language", "en", "IN", 1, false, false, "")));
    }

    @Test
    public void bestSkipsNetworkVoicesEvenIfLabelled() {
        List<Info> all = new ArrayList<>();
        all.add(v("en-in-x-ena-network", "en", "IN", 900, true, false, ""));
        assertNull(VoicePick.best(all, "en", "IN", Gender.FEMALE));
        all.add(v("en-in-x-enc-local", "en", "IN", 100, false, false, ""));
        assertNotNull(VoicePick.best(all, "en", "IN", Gender.FEMALE));
        assertNull(VoicePick.best(all, "en", "IN", Gender.MALE));
        assertEquals(0.85f, VoicePick.genderShift(Gender.MALE), 0f);
    }

    private static Parsed p(String s) {
        return VoiceToneCommands.parse(s);
    }

    @Test
    public void phrases() {
        assertEquals(VoiceTone.DEEP, p("speak in a deep voice").tone);
        assertEquals(VoiceTone.DEEP, p("use a deep voice").tone);
        assertEquals(Gender.FEMALE, p("use a female voice").gender);
        assertEquals(Gender.MALE, p("use a male voice").gender);
        assertEquals(Gender.FEMALE, p("use a female voice in tamil").gender);
        assertEquals("ta", p("use a female voice in tamil").language);
        assertEquals(VoiceTone.CHEERFUL, p("sound more cheerful").tone);
        assertEquals(VoiceTone.SOFT, p("speak softly").tone);
        assertEquals(VoiceTone.CALM, p("sound calm").tone);
        assertEquals(VoiceTone.FAST, p("use the fast voice").tone);
        assertEquals(Kind.LIST, p("what voices do you have").kind);
        assertEquals(Kind.RESET, p("reset your tone").kind);
        assertEquals(Kind.CHOOSE, p("change your tone").kind);
        assertEquals(Kind.CHOOSE, p("voice tone").kind);
    }

    @Test
    public void mustNotTrigger() {
        // speed is owned by SpeechProcessor / ReplyPost
        for (String s : new String[]{"talk faster", "speak slower", "slow down", "say that again slowly", "speak normally",
                "normal speed", "reset your speed", "play a calm song", "play some soft songs", "learn my voice",
                "record my voice", "send a voice message", "what is my voice like", "play my voice note",
                "what's the weather", "who is the male lead in leo", "call the woman"}) {
            assertNull(s, p(s));
        }
    }
}
