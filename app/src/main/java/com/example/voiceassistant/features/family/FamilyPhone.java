package com.example.voiceassistant.features.family;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.Telephony;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The real phone behind the check-ins: the call log, sent SMS, contacts, sending a message and
 * placing a call. Readers run off the main thread.
 */
final class FamilyPhone implements FamilyFlow.Env {
    private static final String TAG = "FamilyPhone";
    /** Enough history for "haven't called in a month" and the six-month regulars. */
    private static final int MAX_CALLS = 1500;
    private static final int MAX_SENT = 1500;

    static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Call-log rows since {@code since}, newest first (empty without READ_CALL_LOG). */
    static List<CheckInLogic.Call> calls(Context ctx, long since) {
        List<CheckInLogic.Call> out = new ArrayList<>();
        if (!granted(ctx, Manifest.permission.READ_CALL_LOG)) return out;
        String[] projection = {CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION};
        try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, projection, CallLog.Calls.DATE + " >= ?",
                new String[]{String.valueOf(since)}, CallLog.Calls.DATE + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext() && out.size() < MAX_CALLS) {
                out.add(new CheckInLogic.Call(c.getString(0), c.getString(1), c.getInt(2), c.getLong(3), c.getLong(4)));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Call log unreadable", e);
        }
        return out;
    }

    /** SMS the user sent since {@code since} (empty without READ_SMS). */
    static List<CheckInLogic.Sent> sent(Context ctx, long since) {
        List<CheckInLogic.Sent> out = new ArrayList<>();
        if (!granted(ctx, Manifest.permission.READ_SMS)) return out;
        try (Cursor c = ctx.getContentResolver().query(Telephony.Sms.Sent.CONTENT_URI,
                new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.DATE}, Telephony.Sms.DATE + " >= ?",
                new String[]{String.valueOf(since)}, Telephony.Sms.DATE + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext() && out.size() < MAX_SENT) out.add(new CheckInLogic.Sent(c.getString(0), c.getLong(1)));
        } catch (RuntimeException e) {
            Log.w(TAG, "Sent messages unreadable", e);
        }
        return out;
    }

    /** Contacts for a spoken name, nicknames first ("Amma" -> the contact named so). Up to 3 when unclear. */
    static List<Contact> find(Context ctx, String spoken) {
        if (spoken == null || spoken.trim().isEmpty() || !ContactHelper.hasPermission(ctx)) return Collections.emptyList();
        String alias = ContactAliases.resolve(ctx, spoken);
        String query = alias != null ? alias : spoken;
        List<Contact> matches = ContactHelper.findMatches(ctx, query, ConfigManager.getMinSimilarity(ctx));
        if (matches.isEmpty()) return matches;
        if (alias != null || !ContactHelper.isAmbiguous(ctx, query, matches)) return Collections.singletonList(matches.get(0));
        return new ArrayList<>(matches.subList(0, Math.min(3, matches.size())));
    }

    // ------------------------------------------------------------------ FamilyFlow.Env

    @Override
    public List<MessagingApps.App> apps(Context context) {
        return MessagingApps.installed(context);
    }

    @Override
    public void send(Conversation c, MessagingApps.App app, Contact contact, String text) {
        Context ctx = c.context();
        String phone = contact.getPhoneNumber() == null ? "" : contact.getPhoneNumber().trim();
        boolean needsNumber = app != MessagingApps.App.TELEGRAM && app != MessagingApps.App.TEAMS;
        if (needsNumber && phone.replaceAll("[^0-9]", "").length() < 3) {
            c.reply(c.t(contact.getName() + " அவர்களுக்கு தொலைபேசி எண் இல்லை.",
                    "I don't have a phone number for " + contact.getName() + ", so I can't send it on " + app.english + "."));
            return;
        }
        String pkg = MessagingApps.openChat(ctx, app, phone, contact.getId(), text);
        if (pkg == null) {
            c.reply(c.t(app.label(true) + " திறக்க முடியவில்லை.", "I couldn't open " + app.english + "."));
            return;
        }
        if (!MessagingApps.opensChatDirectly(ctx, app, contact.getId())) {
            c.say(c.t(app.label(true) + " திறந்துள்ளது. " + contact.getName() + " அவர்களைத் தேர்ந்தெடுத்து அனுப்புங்கள்.",
                    app.english + " is open with your message. Pick " + contact.getName() + " and tap send."), false, null);
            return;
        }
        if (pkg.isEmpty() || !AssistantAccessibilityService.isRunning()) {
            c.say(c.t("மெசேஜை " + app.label(true) + " இல் தட்டச்சு செய்துள்ளேன். அனுப்பு பட்டனை அழுத்துங்கள்.",
                    "I've typed it in " + app.english + ". Please tap send."), false, null);
            return;
        }
        c.progress(c.t("அனுப்புகிறேன்...", "Sending it..."), null);
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(pkg, sent -> c.say(sent
                        ? c.t(contact.getName() + " அவர்களுக்கு அனுப்பப்பட்டது.", "Sent. That'll make their day.")
                        : c.t("அனுப்பு பட்டன் கிடைக்கவில்லை, நீங்களே அழுத்துங்கள்.", "I couldn't find the send button. Please tap it."),
                false, null));
        if (!armed) {
            c.say(c.t("மெசேஜ் தயார், அனுப்பு பட்டனை அழுத்துங்கள்.", "Your message is ready in " + app.english + ". Please tap send."),
                    false, null);
        }
    }

    @Override
    public void call(Conversation c, String name, String number) {
        Context ctx = c.context();
        if (number == null || number.replaceAll("[^0-9]", "").length() < 3) {
            c.reply(c.t(name + " அவர்களுக்கு எண் இல்லை.", "I don't have a number for " + name + "."));
            return;
        }
        boolean direct = granted(ctx, Manifest.permission.CALL_PHONE);
        Intent intent = new Intent(direct ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Speak first: once the call starts the audio belongs to the dialer.
        String message = direct ? c.t(name + " அவர்களை அழைக்கிறேன்.", "Calling " + name + ".")
                : c.t(name + " அவர்களின் எண்ணுடன் டயலரைத் திறக்கிறேன்.", "Opening the dialer with " + name + "'s number. Just tap call.");
        c.say(message, false, () -> {
            try {
                ctx.startActivity(intent);
            } catch (RuntimeException e) {
                c.reply(c.t("அழைப்பைத் தொடங்க முடியவில்லை.", "Sorry, I couldn't start the call."));
            }
        });
    }

    @Override
    public void messaged(Context context, CheckInRule rule) {
        FamilyCheck.markMessaged(context, rule.key(), System.currentTimeMillis());
    }

    @Override
    public void remove(Context context, CheckInRule rule) {
        FamilyCheck.remove(context, rule.key());
    }
}
