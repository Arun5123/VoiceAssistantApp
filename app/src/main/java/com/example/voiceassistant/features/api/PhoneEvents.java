package com.example.voiceassistant.features.api;

import android.content.Context;
import android.util.Log;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Events features can listen to without touching the services: a message notification arrived
 * (any app: WhatsApp, Telegram, Teams, Gmail, SMS...) or a phone call ended. Listeners register
 * from a FeatureHooks hook (onAppStart/onServiceStart) and are called on the main thread; keep
 * them quick and move work to a background thread.
 *
 * <p>Batch-8 contract. The lead wires NotificationReaderService to {@link #messageArrived} and the
 * call-state handling to {@link #callEnded}.
 */
public final class PhoneEvents {
    private PhoneEvents() {}

    private static final String TAG = "PhoneEvents";

    public interface MessageListener {
        /**
         * @param app     package name, e.g. com.whatsapp
         * @param sender  the person, or "Group: Person" for group chats
         * @param text    the message text as shown in the notification
         * @param group   true when it came from a group chat
         */
        void onMessage(Context context, String app, String sender, String text, boolean group, long timeMs);
    }

    public interface CallListener {
        /** @param name contact name or "" ; {@code seconds} 0 for a missed/rejected call. */
        void onCallEnded(Context context, String number, String name, boolean incoming, long seconds);
    }

    private static final List<MessageListener> MESSAGES = new CopyOnWriteArrayList<>();
    private static final List<CallListener> CALLS = new CopyOnWriteArrayList<>();

    public static void onMessage(MessageListener l) {
        if (!MESSAGES.contains(l)) MESSAGES.add(l);
    }

    public static void onCallEnded(CallListener l) {
        if (!CALLS.contains(l)) CALLS.add(l);
    }

    /** Called by the notification reader for each new message notification. */
    public static void messageArrived(Context context, String app, String sender, String text, boolean group, long timeMs) {
        for (MessageListener l : MESSAGES) {
            try {
                l.onMessage(context, app, sender, text, group, timeMs);
            } catch (RuntimeException e) {
                Log.e(TAG, "Message listener failed", e);
            }
        }
    }

    /** Called by the call-state handling when a call ends. */
    public static void callEnded(Context context, String number, String name, boolean incoming, long seconds) {
        for (CallListener l : CALLS) {
            try {
                l.onCallEnded(context, number, name, incoming, seconds);
            } catch (RuntimeException e) {
                Log.e(TAG, "Call listener failed", e);
            }
        }
    }
}
