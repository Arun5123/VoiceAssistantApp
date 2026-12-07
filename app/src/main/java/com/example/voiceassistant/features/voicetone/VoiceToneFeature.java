package com.example.voiceassistant.features.voicetone;

import android.content.Context;
import android.content.Intent;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;

/**
 * "speak in a deeper voice", "use a female voice", "sound more cheerful", "speak softly", "what voices do you have",
 * "reset your voice", "change your voice". Speed ("talk faster/slower", "say that again slowly") stays with
 * SpeechProcessor / ReplyPost. Consulted before the built-ins because their "deeper voice" / "change your voice" /
 * "reset your voice" handlers only know pitch and one cycling voice.
 */
public class VoiceToneFeature implements Feature {
    private static final String TAG = "VoiceToneFeature";

    @Override
    public String id() {
        return "voicetone";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return VoiceToneCommands.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        try {
            VoiceToneCommands.Parsed p = VoiceToneCommands.parse(command);
            Context ctx = ApplicationClass.getAppContext();
            if (p == null) {
                c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
                return;
            }
            dispatch(c, ctx, p);
        } catch (RuntimeException e) {
            Log.w(TAG, "handle failed: " + e.getMessage());
            c.reply(c.t("மன்னிக்கவும், குரலை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the voice."));
        }
    }

    private void dispatch(Conversation c, Context ctx, VoiceToneCommands.Parsed p) {
        try {
            String lang = p.language.isEmpty() ? (ConfigManager.isTamilReplies(ctx) ? "ta" : "en") : p.language;
            switch (p.kind) {
                case PRESET:
                    VoiceTones.setTone(ctx, p.tone);
                    c.reply(c.t("சரி, இனி " + p.tone.tamil + " குரலில் பேசுகிறேன். இப்படி இருக்கிறதா?",
                            "Okay, I'll use the " + p.tone.english.toLowerCase(Locale.ROOT) + " voice. Is this better?"));
                    return;
                case GENDER:
                    gender(c, ctx, p.gender, lang);
                    return;
                case RESET:
                    reset(c, ctx);
                    return;
                case LIST:
                    list(c, ctx);
                    return;
                case CHOOSE:
                default:
                    choose(c, ctx);
                    return;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "handle failed: " + e.getMessage());
            c.reply(c.t("மன்னிக்கவும், குரலை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the voice."));
        }
    }

    private void gender(Conversation c, Context ctx, VoicePick.Gender g, String lang) {
        VoiceTones.setGender(ctx, lang, g);
        VoiceTones.setChosenVoice(ctx, lang, "");
        ConfigManager.setTtsVoice(ctx, "");
        boolean male = g == VoicePick.Gender.MALE;
        boolean forTamil = lang.equals("ta");
        c.reply(c.t((male ? "சரி, ஆண் குரலில் பேசுகிறேன்." : "சரி, பெண் குரலில் பேசுகிறேன்.")
                        + (forTamil ? " இது தமிழுக்கு மட்டும்." : " இது ஆங்கிலத்துக்கு மட்டும்."),
                "Okay, " + (male ? "a male" : "a female") + " voice for " + (forTamil ? "Tamil" : "English")
                        + ". If your phone doesn't label its voices I lower or raise the pitch to match."));
    }

    private void reset(Conversation c, Context ctx) {
        VoiceTones.reset(ctx);
        ConfigManager.setTtsPitch(ctx, 1f);
        ConfigManager.setTtsRate(ctx, 1f);
        ConfigManager.setTtsVoice(ctx, "");
        c.reply(c.t("என் வழக்கமான குரலுக்கு மாறிவிட்டேன்.", "Back to my normal voice."));
    }

    /** "change your voice": say which tone, or open the picker. */
    private void choose(Conversation c, Context ctx) {
        c.ask(c.t("எந்தக் குரல் வேண்டும்? ஆழமான, அமைதியான, மகிழ்ச்சியான, மென்மையான, வேகமான, சாதாரண, ஆண் அல்லது பெண்?",
                        "Which voice would you like? Deep, calm, cheerful, soft, fast, normal, male or female?"),
                reply -> {
                    String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT);
                    if (r.contains("cancel") || r.equals("no") || r.contains("never mind")) {
                        c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, no change."));
                        return true;
                    }
                    VoiceToneCommands.Parsed p = VoiceToneCommands.parse(r + " voice");
                    if (p == null) p = VoiceToneCommands.parse("use a " + r + " voice");
                    if (p == null && (r.contains("normal") || r.contains("default"))) {
                        reset(c, ctx);
                        return true;
                    }
                    if (p == null) {
                        openPicker(ctx);
                        c.reply(c.t("திரையில் குரல் தேர்வைத் திறந்துள்ளேன்.", "I've opened the voice picker on screen."));
                        return true;
                    }
                    dispatch(c, ctx, p);
                    return true;
                });
    }

    private void openPicker(Context ctx) {
        try {
            Intent i = new Intent(ctx, VoiceToneActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "picker not opened: " + e.getMessage());
        }
    }

    /** Previews every tone and the installed offline voices, then says a summary. */
    private void list(Conversation c, Context ctx) {
        boolean tamil = ConfigManager.isTamilReplies(ctx);
        TextToSpeech[] counter = new TextToSpeech[1];
        counter[0] = new TextToSpeech(ctx.getApplicationContext(), status -> {
            List<VoicePick.Info> all = status == TextToSpeech.SUCCESS ? VoiceTones.infos(counter[0]) : java.util.Collections.emptyList();
            try {
                if (counter[0] != null) counter[0].shutdown();
            } catch (RuntimeException e) {
                Log.w(TAG, "shutdown: " + e.getMessage());
            }
            int en = VoicePick.offlineFor(all, "en", "").size();
            int ta = VoicePick.offlineFor(all, "ta", "").size();
            List<VoicePreview.Item> items = VoicePreview.allItems(ctx, all, tamil, 3);
            VoicePreview.run(ctx, items, () -> c.reply(c.t(
                    "ஆறு குரல் வகைகள் உள்ளன: சாதாரண, ஆழமான, அமைதியான, மகிழ்ச்சியான, மென்மையான, வேகமான. போனில் " + en
                            + " ஆங்கிலக் குரல்களும் " + ta + " தமிழ்க் குரல்களும் உள்ளன. ஆண் அல்லது பெண் குரல் என்று சொல்லுங்கள்.",
                    "I have six tones: normal, deep, calm, cheerful, soft and fast. The phone has " + en
                            + " offline English voices and " + ta + " Tamil voices. Say use a male voice or a female voice to pick one.")));
        });
    }
}
