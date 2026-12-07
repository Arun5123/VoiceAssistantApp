package com.example.voiceassistant.features.tts;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Voice commands for managing high-quality offline Sherpa-ONNX TTS voices (Tamil, English, Hindi,
 * Kannada, Gujarati, Punjabi): download, status, enable/disable, or open the voice packs screen.
 */
public final class TtsVoicesFeature implements Feature {
    private static final Pattern OPEN_SCREEN = Pattern.compile(
            "^(?:please )?(?:open|show|manage) (?:the )?(?:(?:neural|offline|better|indian|ai) )?(?:tts )?voices?(?: screen| settings)?$"
                    + "|^(?:please )?(?:open|show|manage) (?:the )?(?:ai|neural) tts$");
    private static final Pattern STATUS = Pattern.compile(
            "^(?:what|which) (?:neural|offline|indian|ai) voices? (?:do you have|are installed|are ready)$"
                    + "|^(?:neural|offline|ai) (?:tts|voice) status$");
    private static final Pattern USE_NEURAL = Pattern.compile(
            "^(?:please )?(?:use|enable|turn on|switch to) (?:the )?(?:neural|ai) (?:tts|voice|voices)$");
    private static final Pattern USE_SYSTEM = Pattern.compile(
            "^(?:please )?(?:use|switch to) (?:the )?system (?:tts|voice|voices)$"
                    + "|^(?:disable|turn off) (?:the )?(?:neural|ai) (?:tts|voice|voices)$");
    private static final Pattern DOWNLOAD = Pattern.compile(
            "^(?:please )?(?:download|get|fetch) (?:the )?(?:(?:better|high quality|offline|neural|ai) )?"
                    + "(?:(tamil|english|uk english|british english|hindi|kannada|gujarati|punjabi) )?"
                    + "(?:(?:better|high quality|offline|neural|ai) )?(?:tts|voice)(?: model| pack)?$"
                    + "|^(?:please )?install (?:the )?(?:better|high quality|offline|neural|ai) "
                    + "(?:(tamil|english|uk english|british english|hindi|kannada|gujarati|punjabi) )?"
                    + "(?:tts|voice)(?: model| pack)?$");

    @Override
    public String id() {
        return "ttsvoices";
    }

    @Override
    public boolean overridesBuiltIns() {
        return false;
    }

    @Override
    public boolean matches(String command) {
        if (command == null || command.isEmpty()) return false;
        return OPEN_SCREEN.matcher(command).matches()
                || STATUS.matcher(command).matches()
                || USE_NEURAL.matcher(command).matches()
                || USE_SYSTEM.matcher(command).matches()
                || DOWNLOAD.matcher(command).matches();
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        if (OPEN_SCREEN.matcher(command).matches()) {
            Intent i = new Intent(ctx, TtsVoicesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            c.reply(c.t("நரம்பியல் குரல் அமைப்புத் திரையைத் திறக்கிறேன்.", "Opening the neural TTS voices screen."));
            return;
        }
        if (USE_NEURAL.matcher(command).matches()) {
            TtsModelStore.setEnabled(ctx, true);
            List<TtsVoice> installed = TtsModelStore.installedVoices(ctx);
            if (installed.isEmpty()) {
                c.reply(c.t("நரம்பியல் குரல் இயக்கப்பட்டது. ஆனால் இன்னும் எந்தக் குரலும் பதிவிறக்கப்படவில்லை. 'தமிழ் குரலைப் பதிவிறக்கு' என்று சொல்லுங்கள்.",
                        "Neural voices are enabled, though none are downloaded yet. Say download Tamil voice or download English voice."));
            } else {
                c.reply(c.t("சரி, பதிவிறக்கிய நரம்பியல் குரல்களைப் பயன்படுத்துகிறேன்.",
                        "Okay, I'll use your downloaded high-quality neural voices."));
            }
            return;
        }
        if (USE_SYSTEM.matcher(command).matches()) {
            TtsModelStore.setEnabled(ctx, false);
            c.reply(c.t("சரி, இனி போனின் இயல்புநிலைக் குரலைப் பயன்படுத்துகிறேன்.",
                    "Okay, I'll use the phone's built-in system voice instead."));
            return;
        }
        if (STATUS.matcher(command).matches()) {
            List<TtsVoice> installed = TtsModelStore.installedVoices(ctx);
            if (installed.isEmpty()) {
                c.reply(c.t("இன்னும் நரம்பியல் குரல்கள் எதுவும் பதிவிறக்கப்படவில்லை. 'தமிழ் குரலைப் பதிவிறக்கு' அல்லது 'ஆங்கிலக் குரலைப் பதிவிறக்கு' என்று சொல்லலாம்.",
                        "No neural TTS voices are downloaded yet. You can say download Tamil voice or download English voice."));
                return;
            }
            List<String> names = new ArrayList<>();
            for (TtsVoice v : installed) names.add(v.label);
            c.reply(c.t("நிறுவப்பட்ட குரல்கள்: " + String.join(", ", names) + ".",
                    "Installed neural voices: " + String.join(", ", names) + "."));
            return;
        }

        TtsVoice target = TtsVoiceCatalog.fromSpokenName(command);
        if (target == null) {
            Intent i = new Intent(ctx, TtsVoicesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            c.reply(c.t("எந்த மொழிக் குரல் வேண்டும் என்பதைத் தேர்ந்தெடுக்க குரல் திரையைத் திறக்கிறேன்.",
                    "Opening neural voices so you can pick Tamil, English, or another Indian language."));
            return;
        }
        if (TtsModelStore.isVoiceReady(ctx, target)) {
            TtsModelStore.setEnabled(ctx, true);
            TtsModelStore.setSelectedVoiceId(ctx, target.lang, target.id);
            c.reply(c.t(target.langName + " நரம்பியல் குரல் ஏற்கனவே உள்ளது, அதை இப்போது தேர்ந்தெடுத்தேன்.",
                    "The " + target.label + " voice is already installed and active."));
            return;
        }
        if (TtsModelStore.isDownloading()) {
            c.reply(c.t("இப்போது ஒரு குரல் பதிவிறக்கம் நடந்துகொண்டிருக்கிறது.",
                    "Another voice download is already in progress."));
            return;
        }
        if (!TtsModelStore.onWifi(ctx)) {
            c.reply(c.t(target.langName + " குரல் சுமார் " + target.approxMb() + " MB. Wi-Fi இல் இருக்கும்போது மீண்டும் கேளுங்கள்.",
                    "The " + target.label + " voice is about " + target.approxMb() + " megabytes. Please ask again on Wi-Fi."));
            return;
        }
        c.ask(c.t(target.langName + " உயர்தர குரல் சுமார் " + target.approxMb() + " MB. Wi-Fi வழியாக பதிவிறக்கட்டுமா?",
                "The " + target.label + " voice is about " + target.approxMb() + " megabytes. Shall I download it over Wi-Fi?"), reply -> {
            if (c.isYes(reply)) {
                TtsDownload.start(ctx, target);
                c.reply(c.t("பதிவிறக்குகிறேன். முடிந்ததும் சொல்கிறேன்.", "Downloading now. I'll tell you when it's ready."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, maybe later."));
                return true;
            }
            return false;
        });
    }
}
