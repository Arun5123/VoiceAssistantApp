package com.example.voiceassistant.features.flight;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.guard.SafetySet;
import com.example.voiceassistant.utils.Conversation;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The flight recorder's voice commands: "what went wrong today", "that was wrong", "that was annoying",
 * "log: it didn't hear me at market open", "weekly usage report", "wipe all logs", "turn on debug text" (24 h) and
 * "turn off debug text". Reading the log needs the phone unlocked (it can hold the user's notes); flagging and
 * logging do not say anything private.
 */
public class FlightFeature implements Feature {
    @Override
    public String id() {
        return "flight";
    }

    @Override
    public boolean matches(String command) {
        return FlightCommands.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "wipe all logs" is not "clear notes"; "that was annoying" is about Jarvis's last reply
    }

    @Override
    public void handle(Conversation c, String command) {
        FlightCommands.Command cmd = FlightCommands.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (cmd.kind) {
            case FLAG_WRONG:
            case FLAG_ANNOYING:
                flag(c, cmd.kind == FlightCommands.Kind.FLAG_WRONG);
                return;
            case NOTE:
                if (Flight.note(cmd.text)) {
                    c.reply(c.t("குறித்துக்கொண்டேன். கடைசி 20 நிகழ்வுகளுடன் சேமித்தேன்.",
                            "Logged it, with the last 20 things that happened."));
                } else {
                    c.reply(c.t("அதைச் சேமிக்க முடியவில்லை.", "I couldn't save that."));
                }
                return;
            case DEBUG_ON:
                Flight.setDebugText(true);
                c.reply(c.t("சரி. அடுத்த 24 மணி நேரம் உங்கள் வார்த்தைகளைப் பதிவில் வைக்கிறேன், ரகசியங்களை அல்ல. பிறகு தானாக நின்று அவை அழிக்கப்படும்.",
                        "Okay. For the next 24 hours I'll keep your words in the log, never secrets. Then it switches itself off and the words are deleted."));
                return;
            case DEBUG_OFF:
                Flight.setDebugText(false);
                c.reply(c.t("சரி, இனி உங்கள் வார்த்தைகளைப் பதிவில் வைக்கமாட்டேன். வைத்தவையும் அழிக்கப்பட்டன.",
                        "Done. I won't keep your words in the log, and the ones I kept are gone."));
                return;
            case WIPE:
                c.ask(c.t("எல்லா பதிவுகளையும் குறிப்புகளையும் அழிக்கட்டுமா?", "Delete all of Jarvis's logs and your log notes?"), reply -> {
                    if (c.isYes(reply)) {
                        Flight.onRecorderThread(() -> {
                            Flight.wipe();
                            post(() -> c.reply(c.t("எல்லா பதிவுகளையும் அழித்துவிட்டேன்.", "All logs are wiped.")));
                        });
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, nothing deleted."));
                        return true;
                    }
                    return false;
                });
                return;
            case WEEKLY:
                ScreenGate.whenUnlocked(c, c.t("பயன்பாட்டு அறிக்கை", "your usage report"), () -> week(c));
                return;
            case WHAT_WENT_WRONG:
            default:
                ScreenGate.whenUnlocked(c, c.t("பிழைப் பதிவு", "the error log"), () -> today(c));
        }
    }

    private static void flag(Conversation c, boolean wrong) {
        boolean flagged = Flight.flagPrevious(wrong ? FlightRecord.WRONG : FlightRecord.ANNOYING);
        if (!flagged) {
            c.reply(c.t("இதற்கு முன் நான் எதுவும் சொல்லவில்லை.", "I haven't said anything before this to flag."));
            return;
        }
        c.reply(wrong
                ? c.t("மன்னிக்கவும். அதைத் தவறு என்று குறித்துக்கொண்டேன். சரியானதை மீண்டும் கேளுங்கள்.",
                "Sorry about that. I've marked it as wrong. Ask me again in other words if you like.")
                : c.t("மன்னிக்கவும். அதை எரிச்சல் என்று குறித்துக்கொண்டேன்.", "Sorry. I've noted that it was annoying."));
    }

    private static void today(Conversation c) {
        boolean tamil = c.tamil();
        Flight.read(all -> {
            ZoneId zone = ZoneId.systemDefault();
            long now = Flight.now();
            long dayStart = ZonedDateTime.now(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
            String text = FlightStats.today(all, Math.min(dayStart, now), now, zone, tamil);
            post(() -> c.reply(text));
        });
    }

    private static void week(Conversation c) {
        boolean tamil = c.tamil();
        List<String> ids = new ArrayList<>();
        for (Feature f : FeatureRegistry.all()) {
            if (!ids.contains(f.id())) ids.add(f.id());
        }
        ids.remove("flight");
        Flight.read(all -> {
            long now = Flight.now();
            String text = FlightStats.week(all, now - 7L * 24 * 60 * 60 * 1000, now, ids, SafetySet.FEATURE_IDS, tamil);
            post(() -> c.reply(text));
        });
    }

    private static void post(Runnable r) {
        try {
            MainThread.get().post(r);
        } catch (RuntimeException e) {
            r.run(); // JVM tests: no main looper
        }
    }
}
