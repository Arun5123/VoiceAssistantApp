package com.example.voiceassistant.features.focusfilter;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.timetools.FocusScheduler;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Smart notification filter. Say: "focus mode for 2 hours", "focus mode till 4", "only important
 * notifications", "only important notifications till 5 pm", "filter my notifications for an hour",
 * "is focus mode on", "anything important so far", "stop focus mode", "show all notifications again".
 *
 * <p>While on, Jarvis only speaks up for saved contacts, OTPs, bank debits/credits, calendar alerts,
 * emails from real people and missed calls from contacts; the same caller twice in ten minutes is said
 * at once. Promotions, group chats and unknown businesses wait. At the end: "Focus is over. You missed
 * 3 important things: ... 12 others were promotions and group chats." Driving/busy mode ("I'm in a
 * meeting till 4") and pomodoro sessions filter the same way. Other apps' notifications stay as they are.
 */
public class FocusFilterFeature implements Feature {
    @Override
    public String id() {
        return "focusfilter";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "stop focus mode" would otherwise end the conversation
    }

    @Override
    public boolean matches(String command) {
        return FocusCommand.parse(command, FocusFilter.activeHint) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        FocusState st = FocusState.load(ctx);
        long now = System.currentTimeMillis();
        boolean on = st.activeAt(now);
        FocusCommand cmd = FocusCommand.parse(command, on || FocusFilter.activeHint);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.action) {
            case ON:
                turnOn(c, ctx, cmd, st, now);
                break;
            case OFF:
                turnOff(c, ctx, on, command);
                break;
            case STATUS:
                status(c, ctx, st, on, now);
                break;
            default:
                if (!on) {
                    c.reply(c.t("ஃபோகஸ் மோட் இப்போது இல்லை.", "Focus mode isn't on right now."));
                } else {
                    c.reply(FocusReport.soFar(c.tamil(), MessageLog.since(ctx, st.start)));
                }
                break;
        }
    }

    private static void turnOn(Conversation c, Context ctx, FocusCommand cmd, FocusState st, long now) {
        ZoneId zone = ZoneId.systemDefault();
        long until = cmd.end.isEmpty() ? -1 : FocusCommand.endAt(cmd.end, now, zone);
        boolean guessed = until <= now;
        if (guessed) until = now + FocusFilter.DEFAULT_MS;
        until = Math.min(until, now + FocusFilter.MAX_MS);
        boolean extending = st.activeAt(now);
        FocusFilter.start(ctx, until);
        String at = clock(until, zone);
        String text;
        if (extending) {
            text = c.t("சரி, ஃபோகஸ் மோட் இப்போது " + at + " வரை.", "Okay, focus mode now runs until " + at + ".");
        } else if (guessed) {
            text = c.t("ஃபோகஸ் மோட் ஒரு மணி நேரத்துக்கு, " + at + " வரை. ",
                    "Focus mode is on for an hour, until " + at + ". ")
                    + c.t("தொடர்புகள், OTP, வங்கி, காலண்டர் மட்டும் சொல்வேன்; மற்றவை காத்திருக்கும்.",
                    "I'll only speak up for your contacts, OTPs, bank alerts and calendar. The rest can wait.");
        } else {
            text = c.t("ஃபோகஸ் மோட் " + at + " வரை. தொடர்புகள், OTP, வங்கி, காலண்டர் மட்டும் சொல்வேன்; யாராவது இரண்டு முறை அழைத்தால் உடனே சொல்வேன்.",
                    "Focus mode is on until " + at + ". I'll only speak up for your contacts, OTPs, bank alerts and calendar, "
                            + "and tell you at once if someone calls twice.");
        }
        if (!NotificationReaderService.isEnabled(ctx)) {
            text += c.t(" ஆனால் அறிவிப்புகளைப் பார்க்க Settings-ல் 'Allow notification reading' அழுத்துங்கள்.",
                    " But I can't see notifications yet: tap Allow notification reading in Settings.");
        }
        c.reply(text);
    }

    private static void turnOff(Conversation c, Context ctx, boolean on, String command) {
        List<Entry> came = FocusFilter.stop(ctx);
        boolean pomodoro = false;
        // "stop focus mode" also ends a pomodoro running alongside; "show all notifications" never does.
        String said = command.toLowerCase(Locale.ROOT);
        try {
            if (on && said.contains("focus") && !said.contains("filter") && FocusScheduler.load(ctx) != null) {
                FocusScheduler.stop(ctx);
                pomodoro = true;
            }
        } catch (RuntimeException ignored) {
            // the session stays as it was
        }
        if (came == null || !on) {
            c.reply(pomodoro ? c.t("ஃபோகஸ் அமர்வு நிறுத்தப்பட்டது.", "Focus session stopped.")
                    : c.t("ஃபோகஸ் மோட் ஏற்கனவே இல்லை; எல்லா அறிவிப்புகளும் வழக்கம் போல.",
                    "Focus mode wasn't on. You'll hear notifications as usual."));
            return;
        }
        String extra = pomodoro ? c.t(" ஃபோகஸ் அமர்வையும் நிறுத்தினேன்.", " I've stopped the focus session too.") : "";
        c.reply(FocusReport.end(c.tamil(), came) + extra);
    }

    private static void status(Conversation c, Context ctx, FocusState st, boolean on, long now) {
        if (on) {
            List<Entry> came = MessageLog.since(ctx, st.start);
            int important = FocusReport.importantThings(c.tamil(), came).size();
            int held = came.size() - FocusReport.countImportant(came);
            String at = clock(st.until, ZoneId.systemDefault());
            c.reply(c.t("ஃபோகஸ் மோட் " + at + " வரை. இதுவரை " + important + " முக்கியமானவை, " + held + " நிறுத்தி வைத்தவை.",
                    "Focus mode is on until " + at + ". So far " + important + " important, " + held + " held back."));
            return;
        }
        if (FocusFilter.filtering(ctx)) {
            c.reply(c.t("உங்கள் பிஸி மோட் அல்லது ஃபோகஸ் அமர்வு நடப்பதால் விளம்பரங்களையும் குழு மெசேஜ்களையும் நிறுத்தி வைக்கிறேன்.",
                    "Your busy mode or focus session is on, so I'm holding back promotions and group chats."));
            return;
        }
        c.reply(c.t("ஃபோகஸ் மோட் இல்லை. \"இரண்டு மணி நேரம் ஃபோகஸ் மோட்\" என்று சொல்லுங்கள்.",
                "Focus mode is off. Say \"focus mode for 2 hours\" and I'll only tell you the important things."));
    }

    /** "4 PM", "5:30 PM", "tomorrow 9 AM". */
    static String clock(long at, ZoneId zone) {
        ZonedDateTime z = Instant.ofEpochMilli(at).atZone(zone);
        int h = z.getHour() % 12 == 0 ? 12 : z.getHour() % 12;
        String ampm = z.getHour() < 12 ? "AM" : "PM";
        String t = z.getMinute() == 0 ? h + " " + ampm : String.format(Locale.ENGLISH, "%d:%02d %s", h, z.getMinute(), ampm);
        boolean tomorrow = !z.toLocalDate().equals(Instant.now().atZone(zone).toLocalDate());
        return tomorrow ? "tomorrow " + t : t;
    }
}
