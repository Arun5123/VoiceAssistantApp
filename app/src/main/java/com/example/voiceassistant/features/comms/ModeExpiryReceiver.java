package com.example.voiceassistant.features.comms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires when busy/driving mode should end (explicit-intent alarm from {@link CommsModes}). */
public class ModeExpiryReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        CommsModes.onExpired(context);
    }
}
