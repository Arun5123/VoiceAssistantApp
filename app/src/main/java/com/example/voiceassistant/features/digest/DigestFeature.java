package com.example.voiceassistant.features.digest;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Daily digest: about thirty seconds on unread messages (grouped by person), missed calls,
 * today's meetings, bills due, the weather and the day's Thirukkural, at a time the user picks.
 * The morning check-in and "brief me" stay as they are; this is the short, scheduled round-up.
 *
 * <p>Say: "give me a daily digest at 8 am", "set my digest for 7:30", "change my digest time"
 * (Jarvis asks "What time?"), "move my digest to 9 pm", "stop the digest" / "turn off the daily
 * digest", "digest now" / "give me my digest", "when is my digest?".
 */
public class DigestFeature implements Feature {
    @Override
    public String id() {
        return "digest";
    }

    @Override
    public boolean matches(String command) {
        return DigestCommands.parse(command) != null;
    }

    /** Early: "stop the digest" must not reach the stop built-in, "digest now" not the web. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        DigestCommands.Command cmd = DigestCommands.parse(command);
        Context app = c.context().getApplicationContext();
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.type) {
            case SET:
                set(c, app, cmd.hour, cmd.minute);
                return;
            case CHANGE:
                askTime(c, app);
                return;
            case OFF:
                if (!DigestSchedule.isOn(app)) {
                    c.reply(c.t("தினசரி சுருக்கம் ஏற்கனவே நிறுத்தப்பட்டுள்ளது.", "The daily digest is already off."));
                    return;
                }
                DigestSchedule.off(app);
                c.reply(c.t("சரி, தினசரி சுருக்கத்தை நிறுத்திவிட்டேன். 'சுருக்கம் இப்போது' என்று எப்போது வேண்டுமானாலும் கேட்கலாம்.",
                        "Okay, no more daily digest. You can still say 'digest now' any time."));
                return;
            case STATUS:
                if (!DigestSchedule.isOn(app)) {
                    c.reply(c.t("தினசரி சுருக்கம் அமைக்கப்படவில்லை. 'காலை 8 மணிக்கு தினசரி சுருக்கம் கொடு' என்று சொல்லுங்கள்.",
                            "Your daily digest isn't set. Say 'give me a daily digest at 8 am' to start it."));
                } else {
                    int h = DigestSchedule.hour(app);
                    int m = DigestSchedule.minute(app);
                    c.reply(c.t("உங்கள் தினசரி சுருக்கம் தினமும் " + DigestTime.tamil(h, m) + "க்கு.",
                            "Your digest comes every day at " + DigestTime.english(h, m) + "."));
                }
                return;
            default:
                now(c, app);
        }
    }

    private static void set(Conversation c, Context app, int hour, int minute) {
        boolean wasOn = DigestSchedule.isOn(app);
        DigestSchedule.set(app, hour, minute);
        c.reply(c.t((wasOn ? "சரி, இனி " : "சரி, ") + "தினமும் " + DigestTime.tamil(hour, minute)
                        + "க்கு செய்திகள், அழைப்புகள், கூட்டங்கள், பில்கள், வானிலை, திருக்குறள் ஆகியவற்றைச் சுருக்கமாகச் சொல்கிறேன்.",
                (wasOn ? "Done, I've moved your digest to " : "Done! Every day at ")
                        + DigestTime.english(hour, minute)
                        + (wasOn ? "." : ", I'll give you a quick digest: messages, missed calls, meetings, bills, weather and a Thirukkural.")));
    }

    private static void askTime(Conversation c, Context app) {
        c.ask(c.t("எந்த நேரத்தில் சுருக்கம் வேண்டும்?", "What time would you like your digest?"), reply -> {
            int[] t = DigestTime.parse(reply);
            if (t != null) {
                set(c, app, t[0], t[1]);
                return true;
            }
            if (c.isNo(reply) || reply.matches("(?i).*\\b(?:cancel|never ?mind|forget it|leave it)\\b.*")) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I'll leave it as it is."));
                return true;
            }
            return false;
        });
    }

    private static void now(Conversation c, Context app) {
        c.progress(c.t("ஒரு நொடி, சுருக்கத்தைத் தயார் செய்கிறேன்...", "One moment, putting your digest together..."), null);
        DigestRunner.prepare(app, c.tamil(), DigestSchedule.lastDigest(app), (text, data) -> {
            DigestSchedule.markSpoken(app);
            if (DigestSchedule.isOn(app)) {
                c.reply(text);
            } else {
                c.ask(text + " " + c.t("இதை தினமும் ஒரு நேரத்தில் சொல்லட்டுமா?", "Want this every day at a set time?"), reply -> {
                    int[] t = DigestTime.parse(reply);
                    if (t != null) {
                        set(c, app, t[0], t[1]);
                        return true;
                    }
                    if (c.isYes(reply)) {
                        askTime(c, app);
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    return false;
                });
            }
        });
    }
}
