package com.example.voiceassistant.features.voiceid;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/**
 * Voice lock, "respond only to my voice". What the user can say:
 * <ul>
 *   <li>"learn my voice", "train my voice", "recognise my voice": four sentences after beeps
 *       (the first time, the 27 MB voice model is downloaded on Wi-Fi after a yes).</li>
 *   <li>"turn on voice lock", "respond only to my voice"; "turn off voice lock", "respond to everyone".</li>
 *   <li>"is voice lock on", "do you know my voice".</li>
 *   <li>"forget my voice" (asks first; voice lock turns off with it).</li>
 *   <li>"make voice lock stricter" (others got in), "make voice lock less strict" (it ignored you).</li>
 * </ul>
 * Typed commands and the Talk button are never locked, so the owner can always get back in.
 */
public class VoiceIdFeature implements Feature {
    enum Action { STATUS, OFF, FORGET, ON, LEARN, STRICTER, LOOSER }

    /** "my voice", but not "my voice notes", "my voice messages", ... */
    private static final String MY_VOICE = "my (?:own )?voice(?!\\s*(?:notes?|memos?|messages?|recordings?|mails?|"
            + "search|typing|assistant|commands?|over|clips?|calls?))\\b";
    /** "voice lock" (also heard as "voice log"), "voice ID". */
    private static final String LOCK = "voice\\s?(?:lock|log|id|verification|match)\\b";

    static final Pattern STATUS = Pattern.compile("^(?:is|was|whether)\\b.*\\b" + LOCK
            + "|\\b" + LOCK + "\\s+(?:status|on or off|enabled or disabled)\\b"
            + "|^(?:the )?" + LOCK + "$"
            + "|\\bwhat(?:'s| is| does)\\b.*\\b" + LOCK
            + "|^how (?:does|good|well|accurate|reliable|safe|secure)\\b.*\\b" + LOCK
            + "|^(?:do|does|did) you (?:know|recogni[sz]e|remember)\\b.*\\b" + MY_VOICE
            + "|^have you (?:learned|learnt|saved|got)\\b.*\\b" + MY_VOICE
            + "|^(?:is|has) " + MY_VOICE + " (?:been )?(?:learned|learnt|saved|enrolled|trained|set up)\\b");
    static final Pattern OFF = Pattern.compile("\\b(?:turn|switch|shut)\\s+off\\b.*\\b" + LOCK
            + "|\\b(?:turn|switch)\\b.*\\b" + LOCK + "\\s+off\\b"
            + "|\\b(?:disable|deactivate|stop|remove|cancel)\\b.*\\b" + LOCK
            + "|\\b" + LOCK + "\\s+(?:off|disabled?)\\b"
            // Only as the whole request: "reply to everyone in the group" belongs to messaging.
            + "|^(?:(?:please|you can|now|ok(?:ay)?)\\s+)?(?:respond|listen|answer|reply|talk)\\s+to\\s+"
            + "(?:everyone|everybody|anyone|anybody|all voices|other people|others)(?:\\s+(?:again|too|now|please))?$");
    static final Pattern FORGET = Pattern.compile("\\b(?:forget|delete|remove|erase|wipe|clear|unlearn)\\b(?:\\s+\\w+){0,2}?\\s+" + MY_VOICE);
    static final Pattern ON = Pattern.compile("\\b(?:turn|switch|put)\\s+on\\b.*\\b" + LOCK
            + "|\\b(?:turn|switch)\\b.*\\b" + LOCK + "\\s+on\\b"
            + "|\\b(?:enable|activate|start|use)\\b.*\\b" + LOCK
            + "|\\b" + LOCK + "\\s+(?:on|enabled?)\\b"
            + "|\\b(?:respond|listen|answer|reply|talk)\\b(?:\\s+\\w+)?\\s+only\\s+to\\s+(?:me|" + MY_VOICE + ")"
            + "|\\bonly\\s+(?:respond|listen|answer|reply|talk)(?:\\s+to)?\\s+(?:me|" + MY_VOICE + ")"
            + "|\\block\\b(?:\\s+\\w+)?\\s+to\\s+" + MY_VOICE);
    static final Pattern STRICTER = Pattern.compile("\\b" + LOCK + ".*\\b(?:stricter|more strict|harder|tighter|more secure|more careful)\\b"
            + "|\\b(?:stricter|tighten|harden)\\b.*\\b" + LOCK);
    static final Pattern LOOSER = Pattern.compile("\\b" + LOCK + ".*\\b(?:less strict|looser|easier|more relaxed|more lenient|less careful|relax)\\b"
            + "|\\b(?:loosen|relax|ease)\\b.*\\b" + LOCK);
    private static final Pattern SET_UP_LOCK = Pattern.compile("\\bset up (?:the |my )?" + LOCK);
    static final Pattern LEARN = Pattern.compile("\\b(?:learn|train|teach|recogni[sz]e|remember|enrol+|register|relearn|"
            + "retrain|set up|save|study)\\b(?:\\s+\\w+){0,3}?\\s+" + MY_VOICE + "|" + SET_UP_LOCK.pattern());

    @Override
    public String id() {
        return "voiceid";
    }

    /** Before the built-ins: "stop voice lock" isn't "stop", "is voice lock on" isn't a web question. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return action(command) != null;
    }

    static Action action(String command) {
        if (command == null) return null;
        if (LOOSER.matcher(command).find()) return Action.LOOSER;
        if (STRICTER.matcher(command).find()) return Action.STRICTER;
        if (STATUS.matcher(command).find()) return Action.STATUS;
        if (OFF.matcher(command).find()) return Action.OFF;
        if (FORGET.matcher(command).find()) return Action.FORGET;
        if (ON.matcher(command).find()) return Action.ON;
        if (LEARN.matcher(command).find()) return Action.LEARN;
        return null;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        Action action = action(command);
        if (action == null) action = Action.STATUS;
        switch (action) {
            case OFF:
                ConfigManager.setVoiceLock(ctx, false);
                c.reply(c.t("வாய்ஸ் லாக் ஆஃப் செய்யப்பட்டது. இனி எல்லோருக்கும் பதில் சொல்வேன்.",
                        "Voice lock is off. I'll respond to anyone again."));
                break;
            case ON:
                turnOn(c, ctx);
                break;
            case FORGET:
                forget(c, ctx);
                break;
            case STRICTER:
            case LOOSER:
                adjust(c, ctx, action == Action.STRICTER);
                break;
            case LEARN:
                if (SET_UP_LOCK.matcher(command).find() && VoiceLock.isEnrolled(ctx)) {
                    turnOn(c, ctx); // "set up voice lock" once the voice is known
                } else {
                    learn(c, ctx);
                }
                break;
            default:
                status(c, ctx);
        }
    }

    /** What's said when voice lock goes on (also after learning the voice). */
    static String lockOnText(Conversation c) {
        boolean conversation = "on".equals(AudioTap.state(c.context()));
        return c.t("வாய்ஸ் லாக் ஆன். இனி உங்கள் குரலுக்கு மட்டும் விழித்துக்கொள்வேன். தட்டச்சும் Talk பொத்தானும் எப்போதும் வேலை செய்யும்; "
                        + "'வாய்ஸ் லாக்கை ஆஃப் செய்' என்று எப்போது வேண்டுமானாலும் சொல்லலாம்.",
                "Voice lock is on: I'll wake up only for your voice"
                        + (conversation ? ", and only act on what you say." : ".")
                        + " Typing and the Talk button always work, and you can say \"turn off voice lock\" anytime.");
    }

    private void turnOn(Conversation c, Context ctx) {
        if (SpeakerModel.isBroken()) {
            c.reply(brokenText(c));
            return;
        }
        if (!VoiceLock.isEnrolled(ctx)) {
            c.ask(c.t("முதலில் உங்கள் குரலைக் கற்றுக்கொள்ள வேண்டும், சுமார் இருபது வினாடிகள். இப்போது செய்யலாமா?",
                    "First I need to learn your voice; it takes about twenty seconds. Shall we do it now?"), reply -> {
                if (c.isYes(reply)) {
                    learn(c, ctx);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, பிறகு 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்.", "Okay. Say \"learn my voice\" whenever you like."));
                    return true;
                }
                return false;
            });
            return;
        }
        ConfigManager.setVoiceLock(ctx, true);
        if (!SpeakerModel.isReady(ctx)) {
            // Learned earlier (or restored from a backup) but the model isn't on this phone yet.
            offerDownload(c, ctx, c.t("வாய்ஸ் லாக் ஆன், ஆனால் இந்த போனில் குரல் மாதிரி இல்லை. ",
                    "Voice lock is on, but it needs the voice model on this phone before it works. "));
            return;
        }
        VoiceLock.preloadIfActive(ctx);
        c.reply(lockOnText(c));
    }

    /** One step stricter or looser; the owner can always type "make voice lock less strict". */
    private void adjust(Conversation c, Context ctx, boolean stricter) {
        VoiceProfile profile = VoiceProfile.load(ctx);
        if (profile == null) {
            c.reply(c.t("முதலில் 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்.",
                    "I don't know your voice yet. Say \"learn my voice\" first."));
            return;
        }
        float level = VoiceMath.adjusted(profile.threshold(), stricter);
        if (level == profile.threshold()) {
            c.reply(stricter ? c.t("வாய்ஸ் லாக் ஏற்கனவே மிகக் கடுமையாக உள்ளது.", "Voice lock is already as strict as it goes.")
                    : c.t("வாய்ஸ் லாக் ஏற்கனவே மிகத் தளர்வாக உள்ளது.", "Voice lock is already as relaxed as it goes."));
            return;
        }
        if (!VoiceProfile.save(ctx, profile.withThreshold(level))) {
            c.reply(c.t("மன்னிக்கவும், மாற்ற முடியவில்லை.", "Sorry, I couldn't change it."));
            return;
        }
        android.util.Log.i("VoiceLock", "Accept level " + profile.threshold() + " -> " + level);
        int percent = Math.round(100 * (level - VoiceMath.MIN_THRESHOLD) / (VoiceMath.STRICTEST - VoiceMath.MIN_THRESHOLD));
        c.reply(stricter
                ? c.t("சரி, வாய்ஸ் லாக் இப்போது கொஞ்சம் கடுமையாக உள்ளது (" + percent + "%).",
                "Done, voice lock is a bit stricter now (" + percent + "%). If I start ignoring you, say \"make voice lock less strict\".")
                : c.t("சரி, வாய்ஸ் லாக் இப்போது கொஞ்சம் தளர்வாக உள்ளது (" + percent + "%).",
                "Done, voice lock is a bit more relaxed now (" + percent + "%)."));
    }

    private void forget(Conversation c, Context ctx) {
        if (!VoiceLock.isEnrolled(ctx)) {
            ConfigManager.setVoiceLock(ctx, false);
            c.reply(c.t("உங்கள் குரல் எதுவும் சேமிக்கப்படவில்லை.", "I haven't learned your voice, so there's nothing to forget."));
            return;
        }
        c.ask(c.t("உங்கள் குரலை மறந்துவிடட்டுமா? வாய்ஸ் லாக்கும் ஆஃப் ஆகும்.",
                "Shall I forget your voice? Voice lock turns off with it."), reply -> {
            if (c.isYes(reply)) {
                VoiceProfile.delete(ctx);
                ConfigManager.setVoiceLock(ctx, false);
                SpeakerModel.WORKER.execute(SpeakerModel::release);
                c.reply(c.t("சரி, உங்கள் குரலை மறந்துவிட்டேன். வாய்ஸ் லாக் ஆஃப்.",
                        "Done. I've forgotten your voice, and voice lock is off."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, உங்கள் குரலை வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private void learn(Conversation c, Context ctx) {
        if (SpeakerModel.isReady(ctx)) {
            VoiceEnrolment.start(c);
            return;
        }
        if (SpeakerModel.isBroken()) {
            c.reply(brokenText(c));
            return;
        }
        offerDownload(c, ctx, "");
    }

    /** The voice model isn't on the phone: download it (Wi-Fi only, after a yes). */
    private void offerDownload(Conversation c, Context ctx, String preface) {
        if (SpeakerModel.isDownloading()) {
            c.reply(preface + c.t("குரல் மாதிரி பதிவிறக்கம் ஆகிறது, " + ModelDownload.percent() + "%. தயாரானதும் சொல்கிறேன்.",
                    "I'm still downloading the voice model, " + ModelDownload.percent() + "% so far. I'll tell you when it's ready."));
            return;
        }
        if (!LocalAi.onWifi(ctx)) {
            c.reply(preface + c.t("உங்கள் குரலைக் கற்றுக்கொள்ள ஒரு குரல் மாதிரியை ஒருமுறை பதிவிறக்க வேண்டும், 27 MB, Wi-Fi-யில் மட்டும். "
                            + "Wi-Fi-யுடன் இணைந்து மீண்டும் கேளுங்கள்.",
                    "To learn your voice I need to download a voice model once: 27 megabytes, on Wi-Fi only. "
                            + "Connect to Wi-Fi and ask me again."));
            return;
        }
        c.ask(preface + c.t("அதற்கு ஒரு குரல் மாதிரி தேவை: 27 MB, Wi-Fi-யில் ஒருமுறை பதிவிறக்கம், போனிலேயே இருக்கும். இப்போது பதிவிறக்கட்டுமா?",
                "For that I need a voice model: 27 megabytes, downloaded once over Wi-Fi, and it stays on the phone. "
                        + "Shall I download it now?"), reply -> {
            if (c.isYes(reply)) {
                ModelDownload.start(ctx);
                c.reply(c.t("பதிவிறக்குகிறேன். தயாரானதும் சொல்கிறேன்.",
                        "Downloading it now. I'll tell you when it's ready, usually within a minute or two."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, பிறகு செய்யலாம்.", "Okay, maybe later."));
                return true;
            }
            return false;
        });
    }

    private void status(Conversation c, Context ctx) {
        boolean learned = VoiceLock.isEnrolled(ctx);
        boolean on = ConfigManager.isVoiceLock(ctx);
        if (SpeakerModel.isBroken() && on) {
            c.reply(brokenText(c));
        } else if (!learned) {
            c.reply(c.t("எனக்கு இன்னும் உங்கள் குரல் தெரியாது, அதனால் யார் பேசினாலும் பதில் சொல்வேன். வாய்ஸ் லாக்கிற்கு 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்.",
                    "I don't know your voice yet, so I respond to anyone. Say \"learn my voice\" to set up voice lock."));
        } else if (!on) {
            c.reply(c.t("உங்கள் குரல் எனக்குத் தெரியும், ஆனால் வாய்ஸ் லாக் ஆஃப்; யார் பேசினாலும் பதில் சொல்வேன்.",
                    "I know your voice, but voice lock is off, so I respond to anyone. Say \"turn on voice lock\" to respond only to you."));
        } else if (!SpeakerModel.isReady(ctx)) {
            c.reply(c.t("வாய்ஸ் லாக் ஆன், ஆனால் குரல் மாதிரி இந்த போனில் இல்லை, அதனால் அது இயங்கவில்லை. 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்.",
                    "Voice lock is on, but the voice model isn't on this phone, so it isn't working yet. Say \"learn my voice\" to get it."));
        } else {
            String conversation = AudioTap.state(ctx);
            c.reply(c.t("வாய்ஸ் லாக் ஆன்: உங்கள் குரலுக்கு மட்டும் விழித்துக்கொள்கிறேன்.",
                    "Voice lock is on: I wake up only for your voice"
                            + ("on".equals(conversation) ? ", and act only on what you say."
                            : conversation.startsWith("off")
                            ? ". Once I'm awake, this phone's speech recogniser doesn't let me check who's talking."
                            : ".")));
        }
    }

    private static String brokenText(Conversation c) {
        return c.t("மன்னிக்கவும், குரல் மாதிரி இந்த போனில் இயங்கவில்லை, அதனால் வாய்ஸ் லாக் இப்போது வேலை செய்யாது.",
                "Sorry, the voice model didn't load on this phone, so voice lock can't work right now.");
    }
}
