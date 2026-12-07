package com.example.voiceassistant.features.comms;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.TimeZone;

/**
 * Driving / busy mode: "I'm driving", "driving mode on", "I'm in a meeting until 4 pm", "busy mode",
 * "driving mode off", "I'm back", "is driving mode on", "who messaged me while I was driving".
 * Early pass: "meeting" would otherwise go to the calendar and "busy"/"back" to small talk.
 */
public class DrivingModeFeature implements Feature {
    @Override
    public String id() {
        return "comms.modes";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        if (cmd == null) return false;
        switch (cmd.kind) {
            case DRIVING_ON: case BUSY_ON: case MODE_OFF: case MODE_STATUS: case MODE_SUMMARY:
                return true;
            case MODE_OFF_SOFT:
                // "I'm back" / "I've reached" only mean something while a mode is on.
                return CommsModes.activeHint;
            default:
                return false;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        Context ctx = c.context();
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        CommsModes.init(ctx);
        switch (cmd.kind) {
            case DRIVING_ON:
            case BUSY_ON:
                turnOn(c, cmd);
                break;
            case MODE_OFF:
            case MODE_OFF_SOFT:
                turnOff(c, cmd.kind == CommsCommand.Kind.MODE_OFF_SOFT);
                break;
            case MODE_STATUS:
                status(c);
                break;
            case MODE_SUMMARY:
                summary(c);
                break;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    private void turnOn(Conversation c, CommsCommand cmd) {
        Context ctx = c.context();
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        boolean driving = cmd.kind == CommsCommand.Kind.DRIVING_ON;
        long end = ModeState.resolveEnd(cmd.until, now, tz);
        boolean spoken = end > now;
        if (!spoken) end = now + (driving ? ModeState.DRIVING_MAX_MS : ModeState.BUSY_DEFAULT_MS);
        if (driving) end = Math.min(end, now + 12 * 3_600_000L);
        if (!cmd.until.isEmpty() && !spoken) {
            // They said "until something" we couldn't read: ask rather than guess silently.
            c.reply(c.t("எப்போது வரை என்று புரியவில்லை. உதாரணமாக \"4 மணி வரை பிஸி\" என்று சொல்லுங்கள்.",
                    "Sorry, I didn't get until when. Try \"I'm busy until 4 pm\" or \"busy mode for 1 hour\"."));
            return;
        }
        ModeState preview = new ModeState();
        String mode = driving ? ModeState.DRIVING : ModeState.BUSY;
        String reason = driving ? "driving" : cmd.reason;
        preview.start(mode, reason, now, end, spoken);
        String message = preview.autoReplyText(tz);
        String endTa = TimeWords.when(end, now, tz, true);
        String endEn = TimeWords.when(end, now, tz, false);
        String nameTa = driving ? "டிரைவிங் மோட்" : "பிஸி மோட்";
        String nameEn = driving ? "Driving mode" : "Busy mode";
        long finalEnd = end;
        c.ask(c.t(nameTa + ": " + endTa + " வரை, WhatsApp போன்ற ஆப்களில் மெசேஜ் அனுப்புபவர்களுக்கு \"" + message
                        + "\" என்று தானாக பதில் அனுப்பட்டுமா?",
                nameEn + " until " + endEn + ": I'll auto-reply \"" + message
                        + "\" to people who message you on chat apps, once an hour each, but not to groups. Shall I turn it on?"),
                reply -> {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, ஆன் செய்யவில்லை.", "Okay, I've left it off."));
                        return true;
                    }
                    if (!c.isYes(reply)) return false;
                    CommsModes.start(ctx, mode, reason, finalEnd, spoken);
                    if (!NotificationReaderService.isEnabled(ctx)) {
                        c.say(c.t(nameTa + " ஆன். ஆனால் தானாக பதில் அனுப்ப Notification access வேண்டும்; அந்த அமைப்பைத் திறக்கிறேன், Jarvis-ஐ ஆன் செய்யுங்கள்.",
                                nameEn + " is on, but to auto-reply I need notification access. I'm opening that setting; please switch Jarvis on."),
                                false, () -> {
                                    try {
                                        Intent i = NotificationReaderService.settingsIntent();
                                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                        ctx.startActivity(i);
                                    } catch (RuntimeException ignored) {
                                        // Nothing more to do: the spoken hint explains it.
                                    }
                                });
                        return true;
                    }
                    c.reply(driving
                            ? c.t("டிரைவிங் மோட் ஆன். பாதுகாப்பாக ஓட்டுங்கள்!", "Driving mode is on. Drive safely!")
                            : c.t("பிஸி மோட் " + endTa + " வரை ஆன்.", "Busy mode is on until " + endEn + "."));
                    return true;
                });
    }

    private void turnOff(Conversation c, boolean soft) {
        Context ctx = c.context();
        ModeState st = CommsModes.state(ctx);
        String nameTa = ModeState.DRIVING.equals(st.mode) ? "டிரைவிங் மோட்" : "பிஸி மோட்";
        String nameEn = ModeState.DRIVING.equals(st.mode) ? "Driving mode" : "Busy mode";
        String summary = CommsModes.stop(ctx, c.tamil());
        if (summary == null) {
            c.reply(soft ? c.t("மீண்டும் வருக!", "Welcome back!")
                    : c.t("டிரைவிங் அல்லது பிஸி மோட் எதுவும் ஆனில் இல்லை.", "Driving or busy mode wasn't on."));
            return;
        }
        String welcome = soft ? c.t("மீண்டும் வருக! ", "Welcome back! ") : "";
        c.reply(welcome + c.t(nameTa + " ஆஃப். ", nameEn + " is off. ") + summary);
    }

    private void status(Conversation c) {
        ModeState st = CommsModes.state(c.context());
        long now = System.currentTimeMillis();
        if (!st.isActive(now)) {
            c.reply(c.t("டிரைவிங் அல்லது பிஸி மோட் எதுவும் ஆனில் இல்லை.", "Neither driving nor busy mode is on."));
            return;
        }
        TimeZone tz = TimeZone.getDefault();
        boolean driving = ModeState.DRIVING.equals(st.mode);
        int people = st.senders.size();
        c.reply(c.t((driving ? "டிரைவிங் மோட்" : "பிஸி மோட்") + " " + TimeWords.when(st.until, now, tz, true) + " வரை ஆனில் உள்ளது. இதுவரை "
                        + people + " பேர் மெசேஜ் அனுப்பினார்கள்.",
                (driving ? "Driving mode" : "Busy mode") + " is on until " + TimeWords.when(st.until, now, tz, false) + ". "
                        + (people == 0 ? "Nobody has messaged yet." : people == 1 ? "One person has messaged so far."
                        : people + " people have messaged so far.")));
    }

    private void summary(Conversation c) {
        Context ctx = c.context();
        ModeState st = CommsModes.state(ctx);
        if (!st.isOn()) st = CommsModes.lastEnded(ctx);
        if (!st.isOn()) {
            c.reply(c.t("சமீபத்தில் டிரைவிங் அல்லது பிஸி மோட் பயன்படுத்தவில்லை.",
                    "You haven't used driving or busy mode recently."));
            return;
        }
        c.reply(st.summary(c.tamil()));
    }
}
