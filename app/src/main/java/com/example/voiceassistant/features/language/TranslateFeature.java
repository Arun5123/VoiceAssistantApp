package com.example.voiceassistant.features.language;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;

import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;

/**
 * "Translate good morning to Hindi", "how do you say thank you in Telugu", "what is how are you in
 * French", "say I love you in Kannada". On-device ML Kit translation from English (speech is already
 * English by the time it is routed); the target language pack downloads once.
 */
public class TranslateFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    // A loaded model translates in well under a second; a first download can take minutes on 4G.
    private static final long TRANSLATE_TIMEOUT_MS = 20_000;
    private static final long DOWNLOAD_TIMEOUT_MS = 4 * 60_000;
    // Longest the "downloading" notice can take to speak before the result is announced regardless.
    private static final long SPEECH_GRACE_MS = 20_000;

    @Override
    public String id() {
        return "translate";
    }

    @Override
    public boolean matches(String command) {
        LanguageCommands.Command cmd = LanguageCommands.parse(command);
        return cmd != null && cmd.type == LanguageCommands.Type.TRANSLATE;
    }

    /** Early pass: the text being translated may contain "call", "message", "thank you", "alarm"... */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        LanguageCommands.Command cmd = LanguageCommands.parse(command);
        if (cmd == null || cmd.type != LanguageCommands.Type.TRANSLATE) {
            c.reply(c.t("மன்னிக்கவும், எதை மொழிபெயர்க்க வேண்டும் என்று புரியவில்லை.",
                    "Sorry, I didn't catch what to translate."));
            return;
        }
        Languages.Language lang = cmd.language;
        boolean tamil = c.tamil();
        String name = Languages.spokenName(lang, tamil);
        if (!lang.supported()) {
            c.reply(c.t("மன்னிக்கவும், " + name + " மொழிக்கு போனிலேயே மொழிபெயர்க்கும் வசதி இன்னும் இல்லை. "
                            + "தமிழ், இந்தி, தெலுங்கு, கன்னடம் உட்பட 50-க்கும் மேற்பட்ட மொழிகளில் மொழிபெயர்க்க முடியும்.",
                    "Sorry, the offline translator doesn't support " + name + " yet. I can translate into "
                            + Languages.popularSupported() + ", and about 45 more languages."));
            return;
        }
        if (cmd.text.isEmpty()) {
            // "translate this to hindi": the router hands us the next utterance already in English.
            c.ask(c.t(name + " மொழியில் எதை மொழிபெயர்க்க வேண்டும்?", "Sure, what should I translate into " + name + "?"),
                    reply -> {
                        String r = reply == null ? "" : reply.trim();
                        if (r.isEmpty() || c.isNo(r) || LanguageCommands.parse(r) != null) return false;
                        start(c, lang, r, tamil);
                        return true;
                    });
            return;
        }
        start(c, lang, cmd.text, tamil);
    }

    private void start(Conversation c, Languages.Language lang, String raw, boolean tamil) {
        String text = DictionaryText.capitalize(raw);
        if ("en".equals(lang.code)) {
            c.reply(Languages.translationReply(lang, text, tamil));
            return;
        }
        Translators.isDownloaded(lang.code, downloaded -> {
            if (downloaded) translateNow(c, lang, text, tamil);
            else downloadThenAnnounce(c, lang, text, tamil);
        });
    }

    private void translateNow(Conversation c, Languages.Language lang, String text, boolean tamil) {
        boolean[] done = {false};
        Runnable timeout = () -> {
            if (done[0]) return;
            done[0] = true;
            c.reply(c.t("மன்னிக்கவும், மொழிபெயர்ப்பு நேரம் எடுத்துக்கொண்டது. மீண்டும் முயற்சிக்கவும்.",
                    "Sorry, the translation is taking too long. Please try again."));
        };
        MAIN.postDelayed(timeout, TRANSLATE_TIMEOUT_MS);
        Translators.translate(lang.code, text, result -> MAIN.post(() -> {
            if (done[0]) return;
            done[0] = true;
            MAIN.removeCallbacks(timeout);
            if (result == null || result.trim().isEmpty()) {
                c.reply(c.t("மன்னிக்கவும், அதை மொழிபெயர்க்க முடியவில்லை.", "Sorry, I couldn't translate that."));
            } else {
                c.reply(Languages.translationReply(lang, result.trim(), tamil));
            }
        }));
    }

    /**
     * First use of a language: tell the user the pack is downloading, close the turn so they aren't
     * left waiting on an open microphone, and speak the translation when it's ready.
     */
    private void downloadThenAnnounce(Conversation c, Languages.Language lang, String text, boolean tamil) {
        Context ctx = c.context().getApplicationContext();
        String name = Languages.spokenName(lang, tamil);
        // [0] speech finished, [1] delivered; result held until the notice has been spoken.
        boolean[] state = {false, false};
        String[] pending = {null};
        Runnable deliver = () -> {
            if (state[1] || !state[0] || pending[0] == null) return;
            state[1] = true;
            announce(ctx, pending[0]);
        };
        Runnable timeout = () -> {
            if (pending[0] != null) return;
            MAIN.postDelayed(() -> {
                state[0] = true;
                deliver.run();
            }, SPEECH_GRACE_MS);
            pending[0] = c.t("மன்னிக்கவும், " + name + " மொழித் தொகுப்பு இன்னும் பதிவிறங்கவில்லை. இணைய இணைப்பைச் சரிபார்த்து மீண்டும் கேளுங்கள்.",
                    "Sorry, the " + name + " language pack hasn't finished downloading. Please check the internet and ask me again.");
            deliver.run();
        };
        MAIN.postDelayed(timeout, DOWNLOAD_TIMEOUT_MS);
        Translators.translate(lang.code, text, result -> MAIN.post(() -> {
            if (pending[0] != null) return;
            MAIN.removeCallbacks(timeout);
            // If the notice was cut off (the user spoke over it), its "after" may never run: deliver anyway.
            MAIN.postDelayed(() -> {
                state[0] = true;
                deliver.run();
            }, SPEECH_GRACE_MS);
            pending[0] = result == null || result.trim().isEmpty()
                    ? c.t("மன்னிக்கவும், " + name + " மொழித் தொகுப்பைப் பதிவிறக்க முடியவில்லை. இணைய இணைப்பைச் சரிபார்க்கவும்.",
                    "Sorry, I couldn't download the " + name + " language pack. Please check the internet connection.")
                    : Languages.translationReply(lang, result.trim(), tamil);
            deliver.run();
        }));
        c.say(c.t(name + " மொழித் தொகுப்பை ஒருமுறை பதிவிறக்குகிறேன், சுமார் 30 MB. தயாரானதும் மொழிபெயர்ப்பைச் சொல்கிறேன்.",
                        "I'm downloading the " + name + " language pack. It's about 30 MB, one time only. "
                                + "I'll tell you the translation as soon as it's ready."),
                false, () -> {
                    state[0] = true;
                    deliver.run();
                });
    }

    /** Speaks proactively; when the assistant service isn't running, shows a notification instead. */
    private static void announce(Context ctx, String text) {
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.announce(text);
        } else {
            CallAssistant.post(ctx, 7301, "Jarvis translation", text);
        }
    }
}
