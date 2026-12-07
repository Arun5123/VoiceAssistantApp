package com.example.voiceassistant.features.focusfilter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** The focus filter's end alarm: "Focus is over. You missed 3 important things..." */
public class FocusEndReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            FocusFilter.init(context);
            FocusFilter.onAlarm(context);
        } catch (RuntimeException e) {
            Log.e("FocusEndReceiver", "Couldn't end focus mode", e);
        }
    }
}
