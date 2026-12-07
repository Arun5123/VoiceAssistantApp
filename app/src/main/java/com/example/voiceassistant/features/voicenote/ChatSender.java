package com.example.voiceassistant.features.voicenote;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.core.content.FileProvider;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sends a wish or a voice note the user already said yes to: opens the person's chat (WhatsApp by
 * number; Telegram through its share list, where the chat is tapped through accessibility) and
 * presses Send. Voice-note files are deleted a few minutes later, once the app has copied them.
 */
public final class ChatSender {
    private ChatSender() {}

    private static final String TAG = "ChatSender";
    /** FileProvider authority in the manifest ({@code ${applicationId}.files}, cache-path voice_messages/). */
    static final String AUTHORITY_SUFFIX = ".files";
    /** The receiving app reads the file when the user (or Jarvis) presses Send; keep it until then. */
    static final long DELETE_AFTER_MS = 5 * 60_000L;

    // ------------------------------------------------------------------ text

    public static void sendText(Conversation c, MessagingApps.App app, Contact contact, String text) {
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
            pickThenSend(c, app, pkg, contact, null);
            return;
        }
        pressSend(c, app, pkg, contact, null);
    }

    // ------------------------------------------------------------------ audio

    /** Shares {@code file} into the person's chat and presses Send. WhatsApp, WhatsApp Business or Telegram. */
    public static void sendAudio(Conversation c, MessagingApps.App app, Contact contact, File file) {
        Context ctx = c.context();
        boolean whatsapp = app == MessagingApps.App.WHATSAPP || app == MessagingApps.App.WHATSAPP_BUSINESS;
        String phone = contact.getPhoneNumber() == null ? "" : contact.getPhoneNumber();
        try {
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + AUTHORITY_SUFFIX, file);
            Intent i = new Intent(Intent.ACTION_SEND)
                    .setType(mimeType(file.getName()))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .setPackage(app.packageName)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (whatsapp && phone.replaceAll("[^0-9]", "").length() >= 6) {
                // Straight to this person's chat instead of WhatsApp's contact picker.
                i.putExtra("jid", internationalNumber(phone, countryCode(ctx)) + "@s.whatsapp.net");
            }
            i.setClipData(ClipData.newRawUri("", uri));
            ctx.startActivity(i);
        } catch (ActivityNotFoundException | IllegalArgumentException | SecurityException e) {
            Log.e(TAG, "Could not share the voice note: " + e.getMessage());
            deleteLater(file, 0);
            c.reply(c.t(app.label(true) + " திறக்க முடியவில்லை.", "Sorry, I couldn't open " + app.english + "."));
            return;
        }
        deleteLater(file, DELETE_AFTER_MS);
        if (whatsapp && phone.replaceAll("[^0-9]", "").length() >= 6) {
            pressSend(c, app, app.packageName, contact, file);
        } else {
            pickThenSend(c, app, app.packageName, contact, file);
        }
    }

    // ------------------------------------------------------------------ shared steps

    private static void pickThenSend(Conversation c, MessagingApps.App app, String pkg, Contact contact, File file) {
        if (!AssistantAccessibilityService.isRunning()) {
            c.say(c.t(app.label(true) + " திறந்துள்ளது. " + contact.getName() + " அவர்களைத் தேர்ந்தெடுத்து அனுப்புங்கள்.",
                    app.english + " is open. Pick " + contact.getName() + " and tap send. To let me do that for you, "
                            + "turn on Jarvis under Accessibility in the app's Settings."), false, null);
            return;
        }
        c.progress(c.t(contact.getName() + " அவர்களைத் தேடுகிறேன்...", "Finding " + ContactDates.firstName(contact.getName()) + "'s chat..."), null);
        ChatPicker.pick(pkg, names(contact), picked -> {
            if (!picked) {
                c.say(c.t(contact.getName() + " அவர்களின் சாட் கிடைக்கவில்லை. நீங்களே தேர்ந்தெடுத்து அனுப்புங்கள்.",
                        "I couldn't find " + contact.getName() + " in " + app.english + "'s list. Please pick the chat and tap send."), false, null);
                return;
            }
            pressSend(c, app, pkg, contact, file);
        });
    }

    private static void pressSend(Conversation c, MessagingApps.App app, String pkg, Contact contact, File file) {
        String what = file == null ? c.t("செய்தி", "message") : c.t("குரல் செய்தி", "voice note");
        if (pkg == null || pkg.isEmpty() || !AssistantAccessibilityService.isRunning()) {
            c.say(c.t(what + " " + app.label(true) + " இல் தயார். அனுப்பு பட்டனை அழுத்துங்கள்.",
                    "Your " + what + " is ready in " + app.english + ". Please tap send."), false, null);
            return;
        }
        c.progress(c.t("அனுப்புகிறேன்...", "Sending it..."), null);
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(pkg, sent -> c.say(sent
                        ? c.t(contact.getName() + " அவர்களுக்கு அனுப்பப்பட்டது.", "Done, it's sent to " + ContactDates.firstName(contact.getName()) + ".")
                        : c.t("அனுப்பு பட்டன் கிடைக்கவில்லை, நீங்களே அழுத்துங்கள்.", "I couldn't find the send button. Please tap it."),
                false, null));
        if (!armed) {
            c.say(c.t(what + " தயார், அனுப்பு பட்டனை அழுத்துங்கள்.", "Your " + what + " is ready. Please tap send."), false, null);
        }
    }

    private static List<String> names(Contact contact) {
        List<String> out = new ArrayList<>();
        String name = contact.getName() == null ? "" : contact.getName().trim();
        out.add(name);
        String first = ContactDates.firstName(name);
        if (!first.equalsIgnoreCase(name)) out.add(first);
        return out;
    }

    /** Removes a voice-note file after {@code delayMs} (0: now). */
    public static void deleteLater(File file, long delayMs) {
        if (file == null) return;
        Runnable delete = () -> {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        };
        if (delayMs <= 0) delete.run();
        else MainThread.get().postDelayed(delete, delayMs);
    }

    // ------------------------------------------------------------------ pure helpers

    public static String mimeType(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        if (n.endsWith(".ogg") || n.endsWith(".opus")) return "audio/ogg";
        if (n.endsWith(".wav")) return "audio/wav";
        return "audio/mp4";
    }

    /** "098765 43210" + "91" -> "919876543210"; "+44 7700 900123" -> "447700900123". */
    public static String internationalNumber(String phone, String countryCode) {
        String digits = phone.replaceAll("[^0-9+]", "");
        if (digits.startsWith("+")) return digits.substring(1).replace("+", "");
        if (digits.startsWith("00")) return digits.substring(2);
        if (digits.startsWith("0")) digits = digits.substring(1);
        return digits.length() <= 10 ? countryCode + digits : digits;
    }

    private static String countryCode(Context context) {
        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        String iso = tm == null ? "" : tm.getSimCountryIso();
        switch (iso == null ? "" : iso.toLowerCase(Locale.ROOT)) {
            case "us": case "ca": return "1";
            case "gb": return "44";
            case "ae": return "971";
            case "sg": return "65";
            case "my": return "60";
            case "lk": return "94";
            case "au": return "61";
            default: return "91";
        }
    }
}
