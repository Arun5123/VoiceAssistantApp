package com.example.voiceassistant.features.voicetone;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import com.example.voiceassistant.utils.AudioFocusHelper;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** Speaks a short sentence per item in a different tone / voice with its own engine (offline voices only). */
public final class VoicePreview {
    private static final String TAG = "VoicePreview";

    private VoicePreview() {}

    /** One thing to hear. {@code voiceName} null = the best offline voice for the locale. */
    public static final class Item {
        public final String sentence;
        public final Locale locale;
        public final String voiceName;
        public final VoiceTone tone;
        public final VoicePick.Gender wantGender;

        public Item(String sentence, Locale locale, String voiceName, VoiceTone tone, VoicePick.Gender wantGender) {
            this.sentence = sentence;
            this.locale = locale;
            this.voiceName = voiceName;
            this.tone = tone == null ? VoiceTone.NORMAL : tone;
            this.wantGender = wantGender == null ? VoicePick.Gender.UNKNOWN : wantGender;
        }
    }

    /** Plays the items in order; {@code done} runs once on the main thread (also on failure or timeout). */
    public static void run(Context context, List<Item> items, Runnable done) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        AtomicBoolean finished = new AtomicBoolean();
        TextToSpeech[] holder = new TextToSpeech[1];
        Runnable finish = () -> {
            if (!finished.compareAndSet(false, true)) return;
            try {
                if (holder[0] != null) {
                    holder[0].stop();
                    holder[0].shutdown();
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "shutdown: " + e.getMessage());
            }
            if (done != null) done.run();
        };
        if (items == null || items.isEmpty()) {
            main.post(finish);
            return;
        }
        main.postDelayed(finish, 6000L + items.size() * 4000L);
        try {
            holder[0] = new TextToSpeech(app, status -> {
                if (status != TextToSpeech.SUCCESS) {
                    main.post(finish);
                    return;
                }
                try {
                    TextToSpeech tts = holder[0];
                    tts.setAudioAttributes(AudioFocusHelper.speechAttributes(false));
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override
                        public void onStart(String id) {}

                        @Override
                        public void onDone(String id) {
                            if ("vp_last".equals(id)) main.post(finish);
                        }

                        @Override
                        public void onError(String id) {
                            main.post(finish);
                        }
                    });
                    List<VoicePick.Info> all = VoiceTones.infos(tts);
                    float userPitch = ConfigManager.getTtsPitch(app);
                    float userRate = ConfigManager.getTtsRate(app);
                    for (int i = 0; i < items.size(); i++) {
                        Item it = items.get(i);
                        if (tts.setLanguage(it.locale) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.ENGLISH);
                        String name = it.voiceName;
                        boolean labelled = false;
                        if (name == null && it.wantGender != VoicePick.Gender.UNKNOWN) {
                            VoicePick.Info b = VoicePick.best(all, it.locale.getLanguage(), it.locale.getCountry(), it.wantGender);
                            if (b != null) {
                                name = b.name;
                                labelled = true;
                            }
                        }
                        if (name == null) {
                            List<VoicePick.Info> offline = VoicePick.offlineFor(all, it.locale.getLanguage(), it.locale.getCountry());
                            if (!offline.isEmpty()) name = offline.get(0).name;
                        }
                        if (name != null) {
                            for (Voice v : tts.getVoices()) {
                                if (v.getName().equals(name) && !v.isNetworkConnectionRequired()) {
                                    tts.setVoice(v);
                                    break;
                                }
                            }
                        }
                        tts.setPitch(VoiceTone.effectivePitch(userPitch, it.tone,
                                labelled ? 1f : VoicePick.genderShift(it.wantGender)));
                        tts.setSpeechRate(VoiceTone.effectiveRate(userRate, it.tone));
                        tts.speak(it.sentence, i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null,
                                i == items.size() - 1 ? "vp_last" : "vp_" + i);
                    }
                } catch (RuntimeException e) {
                    Log.w(TAG, "preview failed: " + e.getMessage());
                    main.post(finish);
                }
            });
        } catch (RuntimeException e) {
            main.post(finish);
        }
    }

    /** The sentence to preview a tone in the given language. */
    public static String sentence(String toneName, boolean tamil) {
        return tamil ? "வணக்கம், நான் ஜார்விஸ். இது " + toneName + " குரல்."
                : "Hello, I am Jarvis. This is the " + toneName + " voice.";
    }

    /** Items for "what voices do you have": every tone, then up to {@code maxVoices} offline voices per language. */
    public static List<Item> allItems(Context c, List<VoicePick.Info> all, boolean tamil, int maxVoices) {
        List<Item> items = new ArrayList<>();
        Locale loc = tamil ? new Locale("ta", "IN") : new Locale("en", "IN");
        for (VoiceTone t : VoiceTone.values()) {
            items.add(new Item(sentence(tamil ? t.tamil : t.english.toLowerCase(Locale.ROOT), tamil), loc, null, t,
                    VoicePick.Gender.UNKNOWN));
        }
        int n = 0;
        for (VoicePick.Info v : VoicePick.offlineFor(all, loc.getLanguage(), loc.getCountry())) {
            if (n++ >= maxVoices) break;
            VoicePick.Gender g = VoicePick.genderOf(v);
            String label = g == VoicePick.Gender.MALE ? (tamil ? "ஆண்" : "male")
                    : g == VoicePick.Gender.FEMALE ? (tamil ? "பெண்" : "female") : "";
            String text = tamil ? "வணக்கம், நான் ஜார்விஸ். குரல் எண் " + n + "."
                    : "Hello, I am Jarvis. This is voice number " + n + (label.isEmpty() ? "" : ", a " + label + " voice") + ".";
            items.add(new Item(text, loc, v.name, VoiceTone.NORMAL, VoicePick.Gender.UNKNOWN));
        }
        return items;
    }
}
