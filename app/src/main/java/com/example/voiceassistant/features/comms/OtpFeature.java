package com.example.voiceassistant.features.comms;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;

/**
 * "What's my OTP" / "read the OTP" / "repeat the OTP": finds the newest one-time code in the
 * unread notifications and reads it digit by digit. The code is only spoken, never sent anywhere.
 */
public class OtpFeature implements Feature {
    /** OTPs older than this are probably expired; we still read them but say how old they are. */
    private static final long FRESH_MS = 15 * 60_000L;

    // The last code read out, for "repeat the OTP" (kept in memory only).
    private static String lastCode;
    private static String lastFrom;
    private static long lastTime;

    @Override
    public String id() {
        return "comms.otp";
    }

    @Override
    public boolean overridesBuiltIns() {
        // Before the built-in notification reader, which would read every notification instead.
        return true;
    }

    @Override
    public boolean matches(String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        return cmd != null && (cmd.kind == CommsCommand.Kind.OTP || cmd.kind == CommsCommand.Kind.OTP_REPEAT);
    }

    @Override
    public void handle(Conversation c, String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        long now = System.currentTimeMillis();
        if (cmd != null && cmd.kind == CommsCommand.Kind.OTP_REPEAT && lastCode != null && now - lastTime < 30 * 60_000L) {
            speak(c, lastCode, lastFrom, lastTime, now);
            return;
        }
        Context ctx = c.context();
        if (!NotificationReaderService.isEnabled(ctx)) {
            c.say(c.t("OTP-ஐப் படிக்க எனக்கு Notification access வேண்டும். அந்த அமைப்பைத் திறக்கிறேன், Jarvis-ஐ ஆன் செய்யுங்கள்.",
                    "To read your OTP I need notification access. I'm opening that setting; please switch Jarvis on."), false, () -> {
                try {
                    Intent i = NotificationReaderService.settingsIntent();
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(i);
                } catch (RuntimeException ignored) {
                    // No settings screen to open: the spoken hint is all we can do.
                }
            });
            return;
        }
        List<NotificationReaderService.Item> items = NotificationReaderService.unread();
        for (int i = items.size() - 1; i >= 0; i--) {
            NotificationReaderService.Item item = items.get(i);
            String code = OtpExtractor.extract(item.title + " " + item.text);
            if (code == null) continue;
            String from = OtpExtractor.senderLabel(item.title);
            if (from.isEmpty()) from = item.appName;
            else if (item.appName != null && !item.appName.isEmpty()) from = from + ", " + item.appName;
            lastCode = code;
            lastFrom = from;
            lastTime = item.time;
            speak(c, code, from, item.time, now);
            return;
        }
        c.reply(c.t("புதிய OTP எதுவும் அறிவிப்புகளில் இல்லை. மெசேஜ் வந்ததும் மீண்டும் கேளுங்கள்.",
                "I don't see an OTP in your notifications. Ask me again once the message arrives."));
    }

    private static void speak(Conversation c, String code, String from, long time, long now) {
        String digits = PhoneDigits.slowDigits(code);
        long minutes = Math.max(0, (now - time) / 60_000L);
        String ageTa = now - time > FRESH_MS ? " இது " + minutes + " நிமிடங்களுக்கு முன் வந்தது, காலாவதியாகி இருக்கலாம்." : "";
        String ageEn = now - time > FRESH_MS ? " It arrived " + minutes + " minutes ago, so it may have expired." : "";
        String fromTa = from == null || from.isEmpty() ? "" : " (" + from + ")";
        String fromEn = from == null || from.isEmpty() ? "" : " from " + from;
        c.reply(c.t("உங்கள் OTP" + fromTa + ": " + digits + "." + ageTa,
                "Your OTP" + fromEn + " is " + digits + "." + ageEn));
    }
}
