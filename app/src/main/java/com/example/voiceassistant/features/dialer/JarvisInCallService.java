package com.example.voiceassistant.features.dialer;

import android.content.Intent;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.util.Log;

/**
 * Telecom binds this service when Jarvis is the phone app: every call, in and out, arrives here. It never decides anything itself:
 * it keeps {@link CallHub} up to date, shows the notification and the call screen, and lets everything else (the older call hooks that
 * listen to the phone-state broadcast) carry on unchanged. Everything is wrapped so one bad call can never take the service down.
 */
@SuppressWarnings("deprecation")
public class JarvisInCallService extends InCallService {
    private static final String TAG = "Dialer";

    private final Call.Callback callback = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            try {
                CallHub.get().refresh(call, getApplicationContext());
                CallNotifier.update(getApplicationContext());
                if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) showScreen(false);
            } catch (RuntimeException e) {
                Log.w(TAG, "onStateChanged: " + e.getClass().getSimpleName());
            }
        }

        @Override
        public void onDetailsChanged(Call call, Call.Details details) {
            try {
                CallHub.get().refresh(call, getApplicationContext());
            } catch (RuntimeException e) {
                Log.w(TAG, "onDetailsChanged: " + e.getClass().getSimpleName());
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        CallHub.get().bind(this);
        Proximity.init(getApplicationContext());
    }

    @Override
    public void onDestroy() {
        try {
            CallNotifier.clear(getApplicationContext());
            Proximity.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "onDestroy: " + e.getClass().getSimpleName());
        }
        CallHub.get().unbind(this);
        super.onDestroy();
    }

    @Override
    public void onCallAdded(Call call) {
        super.onCallAdded(call);
        try {
            call.registerCallback(callback);
            CallHub.get().added(call, getApplicationContext());
            CallNotifier.update(getApplicationContext());
            // An incoming call comes up through the full-screen notification (it shows as a banner when the phone is in use).
            // When notifications are off, or the call is one the owner started, open the screen directly as well.
            boolean incoming = call.getState() == Call.STATE_RINGING;
            if (!incoming || !CallNotifier.canNotify(getApplicationContext())) showScreen(false);
        } catch (RuntimeException e) {
            Log.w(TAG, "onCallAdded: " + e.getClass().getSimpleName());
            showScreen(false);
        }
    }

    @Override
    public void onCallRemoved(Call call) {
        super.onCallRemoved(call);
        try {
            call.unregisterCallback(callback);
        } catch (RuntimeException e) {
            Log.w(TAG, "unregister: " + e.getClass().getSimpleName());
        }
        try {
            CallHub.get().removed(call);
            CallNotifier.update(getApplicationContext());
        } catch (RuntimeException e) {
            Log.w(TAG, "onCallRemoved: " + e.getClass().getSimpleName());
        }
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState state) {
        super.onCallAudioStateChanged(state);
        try {
            CallHub.get().setAudio(state);
            Proximity.refresh();
        } catch (RuntimeException e) {
            Log.w(TAG, "onCallAudioStateChanged: " + e.getClass().getSimpleName());
        }
    }

    @Override
    public void onBringToForeground(boolean showDialpad) {
        super.onBringToForeground(showDialpad);
        showScreen(showDialpad);
    }

    private void showScreen(boolean dialpad) {
        try {
            Intent i = InCallActivity.intent(getApplicationContext(), dialpad);
            startActivity(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "could not open the call screen: " + e.getClass().getSimpleName());
        }
    }
}
