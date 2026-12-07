package com.example.voiceassistant.features.recorder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The Stop button on the "Recording a voice note" notification. */
public class RecorderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && VoiceRecorder.ACTION_STOP.equals(intent.getAction())) {
            VoiceRecorder.stopAndAnnounce(context, SilenceDetector.Verdict.CONTINUE);
        }
    }
}
