package com.example.voiceassistant.features.dialer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** The Answer / Decline / End buttons on the call notification. They work even when the call screen cannot open. */
public class CallActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String action = intent == null ? "" : intent.getAction();
            String key = intent == null ? null : intent.getStringExtra(CallNotifier.EXTRA_KEY);
            CallHub hub = CallHub.get();
            if (CallNotifier.ACTION_ANSWER.equals(action)) {
                if (hub.answer(key)) {
                    try {
                        context.startActivity(InCallActivity.intent(context, false));
                    } catch (RuntimeException e) {
                        Log.w("Dialer", "screen after answer: " + e.getClass().getSimpleName());
                    }
                }
            } else if (CallNotifier.ACTION_DECLINE.equals(action)) {
                hub.decline(key);
            } else if (CallNotifier.ACTION_HANGUP.equals(action)) {
                if (!hub.disconnect(key)) hub.disconnectPrimary();
            }
        } catch (RuntimeException e) {
            Log.w("Dialer", "action: " + e.getClass().getSimpleName());
        }
    }
}
