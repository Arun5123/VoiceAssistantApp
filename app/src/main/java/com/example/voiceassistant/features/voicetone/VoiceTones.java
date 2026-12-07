package com.example.voiceassistant.features.voicetone;

import android.content.Context;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;

import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The one place every Jarvis TextToSpeech asks "what tone, pitch, speed and voice?". Composes with the existing
 * speed/pitch settings (ConfigManager) and the one-off "say that again slowly" (which scales the rate we return).
 * Only offline voices are ever chosen.
 */
public final class VoiceTones {
    private static final String TAG = "VoiceTones";
    private static final String PREFS = "voicetone";
    private static final String K_TONE = "tone";

    private VoiceTones() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static VoiceTone tone(Context c) {
        try {
            return VoiceTone.fromKey(prefs(c).getString(K_TONE, "normal"));
        } catch (RuntimeException e) {
            return VoiceTone.NORMAL;
        }
    }

    public static void setTone(Context c, VoiceTone t) {
        try {
            prefs(c).edit().putString(K_TONE, (t == null ? VoiceTone.NORMAL : t).key).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "tone not saved: " + e.getMessage());
        }
    }

    /** "male", "female" or "" (automatic) for "en" / "ta". */
    public static VoicePick.Gender gender(Context c, String lang) {
        try {
            String g = prefs(c).getString("gender_" + lang, "");
            return g.equals("male") ? VoicePick.Gender.MALE : g.equals("female") ? VoicePick.Gender.FEMALE : VoicePick.Gender.UNKNOWN;
        } catch (RuntimeException e) {
            return VoicePick.Gender.UNKNOWN;
        }
    }

    public static void setGender(Context c, String lang, VoicePick.Gender g) {
        try {
            prefs(c).edit().putString("gender_" + lang, g == VoicePick.Gender.MALE ? "male"
                    : g == VoicePick.Gender.FEMALE ? "female" : "").apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "gender not saved: " + e.getMessage());
        }
    }

    /** A specific voice picked in the settings screen ("" = automatic). */
    public static String chosenVoice(Context c, String lang) {
        try {
            return prefs(c).getString("voice_" + lang, "");
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static void setChosenVoice(Context c, String lang, String name) {
        try {
            prefs(c).edit().putString("voice_" + lang, name == null ? "" : name).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "voice not saved: " + e.getMessage());
        }
    }

    public static void reset(Context c) {
        try {
            prefs(c).edit().clear().apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "reset failed: " + e.getMessage());
        }
    }

    /** The speed to speak at: the user's own speed times the tone. "Say that again slowly" scales this value. */
    public static float rate(Context c) {
        return VoiceTone.effectiveRate(ConfigManager.getTtsRate(c), tone(c));
    }

    /** Offline installed voices as plain data. */
    public static List<VoicePick.Info> infos(TextToSpeech tts) {
        List<VoicePick.Info> out = new ArrayList<>();
        try {
            if (tts == null || tts.getVoices() == null) return out;
            for (Voice v : tts.getVoices()) out.add(info(v));
        } catch (RuntimeException e) {
            Log.w(TAG, "Voice list unavailable: " + e.getMessage());
        }
        return out;
    }

    static VoicePick.Info info(Voice v) {
        String feats = v.getFeatures() == null ? "" : String.join(" ", v.getFeatures());
        return new VoicePick.Info(v.getName(), v.getLocale().getLanguage(), v.getLocale().getCountry(), v.getQuality(),
                v.isNetworkConnectionRequired(), feats.toLowerCase(Locale.ROOT).contains("notinstalled"), feats);
    }

    private static Voice find(TextToSpeech tts, String name) {
        try {
            for (Voice v : tts.getVoices()) if (v.getName().equals(name)) return v;
        } catch (RuntimeException e) {
            Log.w(TAG, "Voice list unavailable: " + e.getMessage());
        }
        return null;
    }

    /**
     * Sets voice, pitch and speed on {@code tts} for {@code locale}. Call after setLanguage. Order for the voice:
     * one chosen with the old "change your voice" cycle, one picked in settings, then the best offline voice of the
     * wanted gender. Network voices are never used. Never throws.
     */
    public static void apply(Context c, TextToSpeech tts, Locale locale) {
        try {
            String lang = locale.getLanguage();
            VoicePick.Gender want = gender(c, lang);
            List<VoicePick.Info> all = infos(tts);
            Voice use = null;
            boolean genderLabelled = false;
            String legacy = ConfigManager.getTtsVoice(c);
            String saved = chosenVoice(c, lang);
            for (String name : new String[]{legacy, saved}) {
                if (use != null || name == null || name.isEmpty()) continue;
                Voice v = find(tts, name);
                if (v != null && !v.isNetworkConnectionRequired() && v.getLocale().getLanguage().equals(lang)) use = v;
            }
            if (use == null && want != VoicePick.Gender.UNKNOWN) {
                VoicePick.Info best = VoicePick.best(all, lang, locale.getCountry(), want);
                if (best != null) {
                    use = find(tts, best.name);
                    genderLabelled = use != null;
                }
            }
            if (use != null) {
                tts.setVoice(use);
                genderLabelled = genderLabelled || VoicePick.genderOf(info(use)) == want;
            } else {
                keepOffline(tts, all, locale);
            }
            float shift = want != VoicePick.Gender.UNKNOWN && !genderLabelled ? VoicePick.genderShift(want) : 1f;
            tts.setPitch(VoiceTone.effectivePitch(ConfigManager.getTtsPitch(c), tone(c), shift));
            tts.setSpeechRate(rate(c));
        } catch (RuntimeException e) {
            Log.w(TAG, "apply failed: " + e.getMessage());
        }
    }

    /** If the engine's current voice needs the network, switch to the best offline one for the language. */
    private static void keepOffline(TextToSpeech tts, List<VoicePick.Info> all, Locale locale) {
        try {
            Voice cur = tts.getVoice();
            if (cur != null && !cur.isNetworkConnectionRequired()) return;
            List<VoicePick.Info> offline = VoicePick.offlineFor(all, locale.getLanguage(), locale.getCountry());
            if (offline.isEmpty()) return;
            Voice v = find(tts, offline.get(0).name);
            if (v != null) tts.setVoice(v);
        } catch (RuntimeException e) {
            Log.w(TAG, "offline voice not set: " + e.getMessage());
        }
    }

    /** True when a labelled voice of this gender is installed for the language. */
    public static boolean hasLabelled(TextToSpeech tts, Locale locale, VoicePick.Gender g) {
        return VoicePick.best(infos(tts), locale.getLanguage(), locale.getCountry(), g) != null;
    }
}
