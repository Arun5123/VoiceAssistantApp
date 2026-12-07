package com.example.voiceassistant.assist;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.os.Handler;
import android.os.Looper;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.InboxActivity;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.List;

/**
 * Text-back call assistant. When a call isn't picked up within the user's delay, it declines the
 * call (or, if the app wasn't running, notices the missed call) and texts the caller an offer to
 * take a message. Replies are collected in {@link InboxStore}.
 *
 * Android doesn't let regular apps hear or speak into a phone call, so the conversation happens
 * by text.
 */
public final class CallAssistant {
    private static final String TAG = "CallAssistant";
    private static final String PREFS = "CallAssistantState";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable pendingDecline;

    private CallAssistant() {}

    public static String[] requiredPermissions() {
        return new String[]{Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG,
                Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS};
    }

    public static boolean hasPermissions(Context context) {
        for (String p : requiredPermissions()) {
            if (ContextCompat.checkSelfPermission(context, p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ call state (from CallStateReceiver)

    public static void onRinging(Context context, String number) {
        if (!ConfigManager.isCallAssistantEnabled(context)) return;
        SharedPreferences p = prefs(context);
        // The PHONE_STATE broadcast arrives twice (with and without the number); keep the number.
        if (number == null || number.isEmpty()) number = p.getString("number", "");
        p.edit().putString("number", number).putLong("ringing_since", System.currentTimeMillis())
                .putBoolean("answered", false).putBoolean("handled", false).apply();

        // Decline after the user's delay. This timer lives as long as the app process does (the
        // assistant's foreground service keeps it alive); otherwise the missed call is caught at IDLE.
        if (pendingDecline != null) MAIN.removeCallbacks(pendingDecline);
        Context app = context.getApplicationContext();
        pendingDecline = () -> declineIfStillRinging(app);
        MAIN.postDelayed(pendingDecline, ConfigManager.getCallAssistantDelaySeconds(context) * 1000L);
    }

    /**
     * The user dealt with this call themselves (rejected it through the announcer and was offered a
     * text): no automatic text-back for it.
     */
    public static void markHandled(Context context) {
        if (pendingDecline != null) MAIN.removeCallbacks(pendingDecline);
        prefs(context).edit().putBoolean("handled", true).apply();
    }

    public static void onOffhook(Context context) {
        prefs(context).edit().putBoolean("answered", true).apply();
        if (pendingDecline != null) MAIN.removeCallbacks(pendingDecline);
    }

    public static void onIdle(Context context) {
        if (pendingDecline != null) MAIN.removeCallbacks(pendingDecline);
        SharedPreferences p = prefs(context);
        long since = p.getLong("ringing_since", 0);
        if (since == 0 || p.getBoolean("answered", false) || p.getBoolean("handled", false)) {
            reset(p);
            return;
        }
        // Rang and nobody answered (caller hung up or it went to voicemail): text back.
        handleUnanswered(context, p.getString("number", ""), "missed");
        reset(p);
    }

    private static void declineIfStillRinging(Context context) {
        SharedPreferences p = prefs(context);
        if (p.getLong("ringing_since", 0) == 0 || p.getBoolean("answered", false)) return;
        boolean declined = false;
        TelecomManager tm = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
        // endCall exists from Android 9; on Android 8 the call rings out and is texted back at IDLE.
        if (tm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                && ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                declined = tm.endCall();
            } catch (SecurityException | UnsupportedOperationException e) {
                Log.w(TAG, "Could not decline the call: " + e.getMessage());
            }
        }
        p.edit().putBoolean("handled", true).apply();
        handleUnanswered(context, p.getString("number", ""), declined ? "declined" : "missed");
    }

    private static void reset(SharedPreferences p) {
        p.edit().putLong("ringing_since", 0).putString("number", "").apply();
    }

    // ------------------------------------------------------------------ text-back

    private static void handleUnanswered(Context context, String number, String status) {
        if (number == null || InboxStore.digits(number).length() < 6) {
            Log.i(TAG, "Hidden or short number; not texting back");
            return;
        }
        if (InboxStore.recentlyTexted(context, number)) return;
        String name = contactName(context, number);
        InboxStore.addCall(context, number, name, status);
        boolean texted = sendTextBack(context, number, name != null && !name.isEmpty());
        notifyUser(context, name != null ? name : number, texted);
    }

    /** The text-back for a caller; the owner's name only when the caller is a saved contact (S4 / D2, batch 15). */
    public static String textBackMessage(Context context, boolean savedContact) {
        return textBackMessage(savedContact ? ConfigManager.getOwnerName(context) : "");
    }

    /** Pure wording: says an automated assistant is writing (rule R7). {@code ownerName} is "" for an unknown caller. */
    static String textBackMessage(String ownerName) {
        String owner = ownerName == null ? "" : ownerName.trim();
        if (owner.isEmpty()) {
            return "Hi, this is an automated assistant. The person you called can't take your call right now. "
                    + "Please reply with your message and I'll pass it on.";
        }
        String possessive = owner.endsWith("s") ? owner + "'" : owner + "'s";
        return "Hi, this is " + possessive + " automated assistant. " + owner + " can't take your call right now. "
                + "Please reply with your message and I'll pass it on.";
    }

    private static boolean sendTextBack(Context context, String number, boolean savedContact) {
        return sendText(context, number, textBackMessage(context, savedContact));
    }

    /** Sends an SMS (the caller already agreed to this exact text). */
    static boolean sendText(Context context, String number, String text) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        try {
            SmsManager sms = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? context.getSystemService(SmsManager.class) : SmsManager.getDefault();
            if (sms == null) return false;
            sms.sendMultipartTextMessage(number, null, sms.divideMessage(text), null, null);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Text-back failed", e);
            return false;
        }
    }

    /** The contact's name for a number, or null. Reads the contacts database: not on the main thread when possible. */
    static String contactName(Context context, String number) {
        if (number == null || number.isEmpty() || !ContactHelper.hasPermission(context)) return null;
        // The phone's own number index: fast, and right for "+91 98765 43210" vs "098765 43210".
        try (android.database.Cursor c = context.getContentResolver().query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null && !c.getString(0).isEmpty()) return c.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "Phone lookup failed: " + e.getMessage());
        }
        List<Contact> contacts = ContactHelper.loadContactsWithPhones(context);
        for (Contact c : contacts) {
            if (InboxStore.sameNumber(c.getPhoneNumber(), number)) return c.getName();
        }
        return null;
    }

    private static void notifyUser(Context context, String caller, boolean texted) {
        String title = context.getString(R.string.call_assistant_missed_title, caller);
        String text = context.getString(texted ? R.string.call_assistant_texted : R.string.call_assistant_not_texted);
        post(context, (int) (System.currentTimeMillis() % 100000), title, text);
    }

    /** "Ravi replied: ..." — tapping opens the inbox. */
    public static void notifyReply(Context context, String caller, String reply) {
        post(context, (int) (System.currentTimeMillis() % 100000),
                context.getString(R.string.call_assistant_reply_title, caller), reply);
    }

    public static void post(Context context, int id, String title, String text) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(context, 500,
                new Intent(context, InboxActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        NotificationManagerCompat.from(context).notify(id, new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
