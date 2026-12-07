package com.example.voiceassistant.features.callanswer;

import android.Manifest;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.utils.Conversation;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Call answering by voice: "turn on call answering", "stop answering calls", "is call answering on",
 * "answer unknown calls for me after 20 seconds", "answer everyone except favourites", "can you answer calls for me",
 * "how did the last answered call go", "what did the last caller say".
 */
public final class CallAnswerFeature implements Feature {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "call-answer-cmd");
        t.setDaemon(true);
        return t;
    });

    @Override
    public String id() {
        return "callanswer";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return AnswerCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        AnswerCommand.Parsed p = AnswerCommand.parse(command);
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context app = c.context().getApplicationContext();
        IO.execute(() -> {
            try {
                run(c, app, p);
            } catch (RuntimeException e) {
                c.reply(c.t("மன்னிக்கவும், அது முடியவில்லை.", "Sorry, that didn't work."));
            }
        });
    }

    private static void run(Conversation c, Context app, AnswerCommand.Parsed p) {
        AnswerConfig cfg = AnswerPrefs.config(app);
        boolean ta = c.tamil();
        switch (p.kind) {
            case ON:
                cfg = cfg.withEnabled(true);
                AnswerPrefs.save(app, cfg);
                c.reply(onText(app, cfg, ta));
                return;
            case TEXT_ALWAYS:
                AnswerPrefs.save(app, cfg.withMode(AnswerMode.ALWAYS_TEXT).withEnabled(true));
                c.reply(c.t("சரி, நான் அழைப்பாளரிடம் பேசாமல், நிராகரித்து SMS மட்டும் அனுப்புவேன்.",
                        "Okay. I won't speak to callers. I'll decline and text them instead."));
                return;
            case SMART:
                // An explicit owner choice: voice answering for unknown numbers is back on (D1 hold lifted).
                AnswerPrefs.save(app, cfg.withMode(AnswerMode.SMART).withVoiceOk(true));
                c.reply(c.t("சரி. அமைதியான இடத்தில் குரலில் எடுப்பேன்; சைலன்ட், தொந்தரவு செய்யாதே, சத்தம் அல்லது நீங்கள் அருகில் இருந்தால் SMS அனுப்புவேன்.",
                        "Okay. I'll answer by voice when it's quiet, and text instead when the phone is silent, Do Not Disturb is on, it's noisy, or you're nearby."));
                return;
            case VOICE_OFF:
                AnswerPrefs.save(app, cfg.withMode(AnswerMode.SMART).withVoiceOk(false));
                c.reply(c.t("சரி. குரல் பதில் போனில் சோதிக்கப்படும் வரை, தொடர்புகளில் இல்லாத எண்களுக்கு நான் பேசாமல் SMS அனுப்புவேன். மீண்டும் இயக்க \"answer by voice when it's quiet\" என்று சொல்லுங்கள்.",
                        "Okay. Until voice answering is phone-tested, I'll text numbers that aren't in your contacts instead of speaking to them. "
                                + "Say \"answer by voice when it's quiet\" to switch voice back on."));
                return;
            case OFF:
                AnswerPrefs.save(app, cfg.withEnabled(false));
                c.reply(c.t("சரி, அழைப்புகளுக்கு நானே பதிலளிப்பதை நிறுத்தினேன்.", "Okay, I've stopped answering calls for you."));
                return;
            case SET:
                if (p.who != null) cfg = cfg.withWho(p.who);
                int asked = p.delaySec;
                if (asked > 0) cfg = cfg.withDelay(asked);
                cfg = cfg.withEnabled(true);
                AnswerPrefs.save(app, cfg);
                String clamp = asked > 0 && AnswerConfig.clamp(asked) != asked
                        ? c.t(" நான் 8 முதல் 40 வினாடி வரை மட்டுமே காத்திருப்பேன், அதனால் " + cfg.delaySec + " வினாடி வைத்தேன்.",
                        " I can only wait between 8 and 40 seconds, so I set " + cfg.delaySec + ".") : "";
                c.reply(onText(app, cfg, ta) + clamp);
                return;
            case STATUS:
                c.reply(cfg.enabled ? c.t("ஆம், அழைப்பு பதிலளிப்பு இயங்குகிறது: " + cfg.who.label(true) + ", " + cfg.delaySec + " வினாடிக்குப் பிறகு." + howText(cfg, true),
                        "Yes, call answering is on for " + cfg.who.label(false) + ", after " + cfg.delaySec + " seconds." + howText(cfg, false))
                        : c.t("இல்லை, அழைப்பு பதிலளிப்பு அணைந்திருக்கிறது. \"அழைப்பு பதிலளிப்பை ஆன் செய்\" என்று சொல்லுங்கள்.",
                        "No, call answering is off. Say \"turn on call answering\" to start it."));
                return;
            case EXPLAIN:
                c.reply(c.t("ஆம், செய்யலாம். நீங்கள் எடுக்காவிட்டால் நான் அழைப்பை எடுத்து, ஸ்பீக்கரில் போட்டு, அழைப்பாளரிடம் பேசி, அவர் சொல்வதைக் குறித்துக்கொள்வேன். "
                                + "Android அழைப்புக்குள் நேரடியாகக் குரல் அனுப்ப அனுமதிக்காது; அதனால் என் குரல் ஸ்பீக்கர் வழியாகவும், அவர் குரல் மைக் வழியாகவும் செல்லும். அமைதியான இடத்தில் நன்றாக வேலை செய்யும். \"அழைப்பு பதிலளிப்பை ஆன் செய்\" என்று சொல்லுங்கள்.",
                        "Yes, I can. If you don't pick up, I'll answer, put it on speaker, greet the caller, listen, and note what they say. "
                                + "Android doesn't let an app talk into the call line itself, so my voice goes out through the loudspeaker and the caller reaches me through the microphone. "
                                + "It works best in a quiet place. Say \"turn on call answering\" to start."));
                return;
            case LAST_DIAG:
                c.reply(lastDiag(app, ta, c));
                return;
            case LAST_SAID:
                if (LockGate.isLocked(app)) {
                    c.reply(c.t("போனைத் திறந்த பிறகு கேளுங்கள், படித்துச் சொல்கிறேன்.", "Please unlock your phone first, then ask me again and I'll read it."));
                    return;
                }
                String note = AnswerPrefs.lastNote(app);
                c.reply(note.isEmpty() ? c.t("நான் இன்னும் எந்த அழைப்பையும் எடுக்கவில்லை.", "I haven't answered any call yet.")
                        : c.t(AnswerPrefs.lastWho(app) + " அழைப்பில்: ", "On the call from " + AnswerPrefs.lastWho(app) + ": ") + note);
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    private static String onText(Context app, AnswerConfig cfg, boolean ta) {
        String owner = Jarvis.ownerName(app);
        String missing = AnswerText.missingPermissions(AnswerPhone.has(app, Manifest.permission.ANSWER_PHONE_CALLS),
                AnswerPhone.has(app, Manifest.permission.READ_PHONE_STATE), AnswerPhone.has(app, Manifest.permission.RECORD_AUDIO), ta);
        String text = ta
                ? "சரி, அழைப்பு பதிலளிப்பு ஆன். " + cfg.who.trigger(true) + ", நீங்கள் " + cfg.delaySec + " வினாடியில் எடுக்காவிட்டால், நான் எடுத்து, ஸ்பீக்கரில் போட்டு, "
                + AnswerText.owner(owner, true) + " சார்பில் பேசி, அழைப்பாளர் சொல்வதைக் குறித்து உங்களுக்குச் சொல்வேன். என் குரல் ஸ்பீக்கர் வழியாகவே செல்லும், Android அழைப்புக்குள் நேரடியாக அனுப்ப அனுமதிக்காது."
                : "Okay, call answering is on. When " + cfg.who.trigger(false) + " and you haven't picked up in " + cfg.delaySec
                + " seconds, I'll answer, put it on speaker, speak for " + AnswerText.owner(owner, false)
                + ", and note what the caller says. My voice goes out through the loudspeaker because Android doesn't let an app talk into the call line itself.";
        text = text + howText(cfg, ta);
        return missing.isEmpty() ? text : text + " " + missing;
    }

    /** One sentence on how calls are taken: always text, voice held for unknown numbers (batch 15 default), or smart. Starts with a space. */
    static String howText(AnswerConfig cfg, boolean ta) {
        if (cfg.mode == AnswerMode.ALWAYS_TEXT) {
            return ta ? " நான் பேச மாட்டேன்; நிராகரித்து SMS மட்டும் அனுப்புவேன்." : " I won't speak on calls; I'll decline and text the caller.";
        }
        if (!cfg.voiceOk) {
            return ta ? " குரல் பதில் இன்னும் போனில் சோதிக்கப்படவில்லை, அதனால் தொடர்புகளில் இல்லாத எண்களுக்கு இப்போதைக்கு SMS அனுப்புவேன். குரலில் எடுக்க \"answer by voice when it's quiet\" என்று சொல்லுங்கள்."
                    : " Voice answering hasn't been phone-tested yet, so for numbers not in your contacts I'll decline and text them for now. "
                    + "Say \"answer by voice when it's quiet\" to let me answer them by voice.";
        }
        return ta ? " அமைதியான இடத்தில் குரலில் எடுப்பேன்; இல்லையெனில் SMS." : " I'll answer by voice when it's quiet, and text otherwise.";
    }

    private static String lastDiag(Context app, boolean ta, Conversation c) {
        String line = AnswerPrefs.lastDiag(app);
        long at = AnswerPrefs.lastAt(app);
        long skipAt = AnswerPrefs.skipAt(app);
        String skip = AnswerPrefs.lastSkip(app);
        if (line.isEmpty() && skip.isEmpty()) {
            return c.t("நான் இன்னும் எந்த அழைப்பையும் எடுக்கவில்லை.", "I haven't answered any call yet.");
        }
        if (!skip.isEmpty() && skipAt > at) {
            return c.t("கடைசி அழைப்பை நான் எடுக்கவில்லை, ஏனென்றால் " + skip + ".", "I didn't answer the last call because " + skip + ".");
        }
        return AnswerDiag.parse(line).spoken(ta);
    }
}
