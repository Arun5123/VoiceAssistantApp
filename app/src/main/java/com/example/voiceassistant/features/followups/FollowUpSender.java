package com.example.voiceassistant.features.followups;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.ContactHelper;

/**
 * Sends the polite reminder the user said yes to, in the app the promise came from:
 * <ol>
 *   <li>the person's chat notification's reply box when one is still there (silent);</li>
 *   <li>WhatsApp, Signal or SMS: the chat opened with the text, then Send pressed by accessibility;</li>
 *   <li>Telegram and Teams can't be opened at a person's chat from outside: the share sheet opens with
 *       the text and the user picks the chat; mail apps get a new email with the text filled in.</li>
 * </ol>
 * Only ever called after the user's yes to this exact text.
 */
final class FollowUpSender {
    private FollowUpSender() {}

    private static final String TAG = "FollowUpSender";

    static void send(Context context, Promise p, String text, boolean tamil, FollowUpFlow.Sent sent) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                sendNow(app, p, text, tamil, sent);
            } catch (RuntimeException e) {
                Log.e(TAG, "Sending the reminder failed", e);
                done(sent, false, tamil ? "மன்னிக்கவும், அனுப்ப முடியவில்லை." : "Sorry, I couldn't send it.");
            }
        }, "followup-send").start();
    }

    private static void sendNow(Context app, Promise p, String text, boolean tamil, FollowUpFlow.Sent sent) {
        String name = FollowUpFlow.name(p);
        if (replyToNotification(app, p, text)) {
            done(sent, true, "");
            return;
        }
        if (isMail(p.app)) {
            openMail(app, p.app, text);
            done(sent, true, tamil ? "புதிய மெயிலில் நினைவூட்டலை எழுதி வைத்திருக்கிறேன். " + name + "ஐச் சேர்த்து Send அழுத்துங்கள்."
                    : "I've opened a new email with the reminder written. Add " + name + " and press send.");
            return;
        }
        MessagingApps.App chat = chatApp(p.app);
        if (chat == MessagingApps.App.TELEGRAM || chat == MessagingApps.App.TEAMS) {
            String opened = MessagingApps.openChat(app, chat, "", null, text);
            done(sent, opened != null, opened == null
                    ? (tamil ? "மன்னிக்கவும், " + chat.label(true) + " திறக்க முடியவில்லை." : "Sorry, I couldn't open " + chat.english + ".")
                    : (tamil ? chat.label(true) + " திறந்திருக்கிறேன். " + name + " சாட்டைத் தேர்ந்தெடுத்து அனுப்புங்கள்."
                    : "I've opened " + chat.english + " with the message. Pick " + name + "'s chat and press send."));
            return;
        }
        Contact contact = ContactHelper.hasPermission(app) ? ContactHelper.findContactByName(app, p.who) : null;
        String number = contact == null ? null : contact.getPhoneNumber();
        if (number == null || number.replaceAll("[^0-9]", "").length() < 6) {
            done(sent, false, tamil ? "மன்னிக்கவும், " + name + " எண் காண்டாக்ட்டில் இல்லை." : "Sorry, I couldn't find " + name + "'s number in your contacts.");
            return;
        }
        MessagingApps.App target = chat != null ? chat : MessagingApps.installed(app).contains(MessagingApps.App.WHATSAPP)
                ? MessagingApps.App.WHATSAPP : MessagingApps.App.SMS;
        MainThread.get().post(() -> {
            String opened = MessagingApps.openChat(app, target, number, contact.getId(), text);
            if (opened == null) {
                sent.result(false, tamil ? "மன்னிக்கவும், அனுப்ப முடியவில்லை." : "Sorry, I couldn't open the chat.");
                return;
            }
            boolean armed = AssistantAccessibilityService.pressSendWhenReady(opened, ok -> MainThread.get().post(() -> {
                AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
                sent.result(ok, ok ? "" : tamil ? "சாட்டைத் திறந்து மெசேஜை எழுதி வைத்திருக்கிறேன்; Send அழுத்துங்கள்."
                        : "I've opened the chat with the message typed. Please press send.");
            }));
            if (!armed) {
                sent.result(true, tamil ? "சாட்டைத் திறந்து மெசேஜை எழுதி வைத்திருக்கிறேன்; Send அழுத்துங்கள்."
                        : "I've opened the chat with the message typed. Please press send.");
            }
        });
    }

    /** Replies through the newest one-to-one notification from that person that has a reply box. */
    private static boolean replyToNotification(Context app, Promise p, String text) {
        if (!NotificationReaderService.isEnabled(app)) return false;
        NotificationReaderService.Item best = null;
        for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
            if (!p.app.isEmpty() && !p.app.equals(item.packageName)) continue;
            if (item.groupChat || !item.canReply() || !People.same(item.title, p.who)) continue;
            if (best == null || item.time >= best.time) best = item;
        }
        if (best == null) return false;
        try {
            return NotificationReaderService.reply(app, best, text);
        } catch (RuntimeException e) {
            Log.w(TAG, "Notification reply failed", e);
            return false;
        }
    }

    static boolean isMail(String pkg) {
        return pkg != null && pkg.matches("com\\.google\\.android\\.gm|com\\.microsoft\\.office\\.outlook|com\\.samsung\\.android\\.email\\.provider"
                + "|com\\.yahoo\\.mobile\\.client\\.android\\.mail|ch\\.protonmail\\.android");
    }

    private static MessagingApps.App chatApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (MessagingApps.App a : MessagingApps.App.values()) if (pkg.equals(a.packageName)) return a;
        if (pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms")) return MessagingApps.App.SMS;
        return null;
    }

    private static void openMail(Context app, String pkg, String text) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_SUBJECT, "Quick reminder")
                .putExtra(Intent.EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setPackage(pkg);
        try {
            app.startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            i.setPackage(null);
            try {
                app.startActivity(i);
            } catch (ActivityNotFoundException | SecurityException e2) {
                Log.w(TAG, "No mail app", e2);
            }
        }
    }

    private static void done(FollowUpFlow.Sent sent, boolean ok, String line) {
        MainThread.get().post(() -> sent.result(ok, line));
    }
}
