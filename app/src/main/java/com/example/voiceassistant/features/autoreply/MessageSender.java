package com.example.voiceassistant.features.autoreply;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.PowerManager;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;

/**
 * Sends one message the user already approved (an allow-listed auto-reply, or a scheduled message
 * they said yes to) without anyone at the phone, by the safest way that works:
 * <ol>
 *   <li>SMS: straight through SmsManager when SEND_SMS is granted.</li>
 *   <li>The chat notification's own reply box (RemoteInput): silent, works on a locked phone.</li>
 *   <li>WhatsApp / Signal / Telegram through accessibility (open the chat, type, press Send), only
 *       when the screen is on, unlocked, no call is going on and the home screen or that app is in
 *       front, so Jarvis never takes over Maps or what the user is doing. Telegram is typed only
 *       after the screen shows that person's chat ({@link TelegramDriver}).</li>
 * </ol>
 * Teams can't be opened at a person's chat from outside, so without a notification to reply to it
 * reports FAILED rather than leave a half-sent message on screen.
 */
public final class MessageSender {
    private static final String TAG = "MessageSender";

    public enum Outcome { SENT, LATER, FAILED }

    public interface Done {
        /** Main thread. {@code how}: "sms", "notification", "app", or why it failed ("locked", "no_sms_permission", ...). */
        void done(Outcome outcome, String how);
    }

    private MessageSender() {}

    public static boolean isSmsApp(Context context, String pkg) {
        if (pkg == null || pkg.isEmpty() || "sms".equals(pkg)) return true;
        if ("com.google.android.apps.messaging".equals(pkg) || "com.samsung.android.messaging".equals(pkg) || "com.android.mms".equals(pkg)) {
            return true;
        }
        try {
            return pkg.equals(android.provider.Telephony.Sms.getDefaultSmsPackage(context));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * @param pkg                the chat app (null or "sms" for SMS)
     * @param chatName           the person as the app's notification titles them ("Amma", "Ravi Kumar")
     * @param number             their phone number ("" when unknown)
     * @param preferNotification true for auto-replies (a notification just arrived): its reply box first
     */
    public static void send(Context context, String pkg, String chatName, String number, String text,
                            boolean preferNotification, Done done) {
        Context app = context.getApplicationContext();
        if (isSmsApp(app, pkg)) {
            if (sendSms(app, number, text)) {
                post(done, Outcome.SENT, "sms");
            } else if (replyToNotification(app, pkg, chatName, text)) {
                post(done, Outcome.SENT, "notification");
            } else {
                post(done, Outcome.FAILED, hasSmsPermission(app) ? "no_number" : "no_sms_permission");
            }
            return;
        }
        if (preferNotification && replyToNotification(app, pkg, chatName, text)) {
            post(done, Outcome.SENT, "notification");
            return;
        }
        MessagingApps.App chat = drivableApp(pkg);
        boolean haveNumber = number != null && number.replaceAll("[^0-9]", "").length() >= 6;
        if (chat != null && haveNumber && AssistantAccessibilityService.isRunning()) {
            MainThread.get().post(() -> {
                String why = screenBusyReason(app, pkg);
                if (why != null) {
                    if (!preferNotification && replyToNotification(app, pkg, chatName, text)) done.done(Outcome.SENT, "notification");
                    else done.done(Outcome.LATER, why);
                    return;
                }
                driveApp(app, chat, chatName, number, text, done);
            });
            return;
        }
        if (!preferNotification && replyToNotification(app, pkg, chatName, text)) {
            post(done, Outcome.SENT, "notification");
            return;
        }
        if (chat != null && haveNumber) {
            post(done, Outcome.FAILED, "no_accessibility");
        } else {
            post(done, Outcome.FAILED, chat == null ? "app_not_drivable" : "no_number");
        }
    }

    // ---------------------------------------------------------------- the three ways

    static boolean hasSmsPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean sendSms(Context context, String number, String text) {
        if (number == null || number.replaceAll("[^0-9]", "").length() < 3 || !hasSmsPermission(context)) return false;
        try {
            SmsManager sms = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? context.getSystemService(SmsManager.class) : SmsManager.getDefault();
            if (sms == null) return false;
            sms.sendMultipartTextMessage(number, null, sms.divideMessage(text), null, null);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "SMS failed", e);
            return false;
        }
    }

    /** Replies through the newest notification of that chat that has a reply box. */
    static boolean replyToNotification(Context context, String pkg, String chatName, String text) {
        if (!NotificationReaderService.isEnabled(context)) return false;
        String want = AutoReplySession.norm(chatName);
        if (want.isEmpty()) return false;
        NotificationReaderService.Item best = null;
        for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
            if (pkg != null && !pkg.equals(item.packageName)) continue;
            if (!item.canReply()) continue;
            String title = AutoReplySession.norm(item.title);
            if (title.equals(want) && (best == null || item.time >= best.time)) best = item;
        }
        if (best == null) return false;
        try {
            return NotificationReaderService.reply(context, best, text);
        } catch (RuntimeException e) {
            Log.w(TAG, "Notification reply failed", e);
            return false;
        }
    }

    private static MessagingApps.App drivableApp(String pkg) {
        if ("com.whatsapp".equals(pkg)) return MessagingApps.App.WHATSAPP;
        if ("com.whatsapp.w4b".equals(pkg)) return MessagingApps.App.WHATSAPP_BUSINESS;
        if ("org.thoughtcrime.securesms".equals(pkg)) return MessagingApps.App.SIGNAL;
        if (TelegramDriver.PKG.equals(pkg)) return MessagingApps.App.TELEGRAM;
        return null;
    }

    /**
     * Why Jarvis must not drive an app now, or null when it may: the screen is off or locked (an
     * accessibility service can't type behind the lock screen), a call is on, or another app (Maps,
     * a video) is in front.
     */
    static String screenBusyReason(Context context, String pkg) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        if (pm != null && !pm.isInteractive()) return "screen_off";
        KeyguardManager km = context.getSystemService(KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) return "locked";
        AudioManager am = context.getSystemService(AudioManager.class);
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) return "in_call";
        String front = AssistantAccessibilityService.foregroundPackage();
        if (front == null) return "unknown_screen";
        if (front.equals(pkg) || front.equals(launcherPackage(context))) return null;
        return "screen_in_use";
    }

    private static String launcherPackage(Context context) {
        try {
            ResolveInfo ri = context.getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null || ri.activityInfo == null ? "" : ri.activityInfo.packageName;
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Opens the chat with the text typed in, presses Send, then goes back to the home screen. */
    private static void driveApp(Context context, MessagingApps.App chat, String chatName, String number, String text, Done done) {
        if (chat == MessagingApps.App.TELEGRAM) {
            TelegramDriver.drive(context, number, chatName, text, done);
            return;
        }
        String opened = MessagingApps.openChat(context, chat, number, null, text);
        if (opened == null) {
            done.done(Outcome.FAILED, "open_failed");
            return;
        }
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(opened, ok -> {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            done.done(ok ? Outcome.SENT : Outcome.FAILED, ok ? "app" : "send_button_not_found");
        });
        if (!armed) {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            done.done(Outcome.FAILED, "no_accessibility");
        }
    }

    private static void post(Done done, Outcome o, String how) {
        MainThread.get().post(() -> done.done(o, how));
    }
}
