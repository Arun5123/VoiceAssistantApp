package com.example.voiceassistant.features.meetingprep;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Meeting prep's alarms (prep and hourly re-plan). Needs a manifest entry (not exported). */
public class MeetingPrepReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        String kind = intent == null ? null : intent.getStringExtra(MeetingPrepSchedule.EXTRA_KIND);
        long event = intent == null ? -1 : intent.getLongExtra(MeetingPrepSchedule.EXTRA_EVENT, -1);
        long start = intent == null ? 0 : intent.getLongExtra(MeetingPrepSchedule.EXTRA_START, 0);
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                if (MeetingPrepSchedule.KIND_PREP.equals(kind) && event >= 0) MeetingPrepSchedule.prep(app, event, start);
                else MeetingPrepSchedule.plan(app);
            } catch (RuntimeException e) {
                Log.e("MeetingPrepReceiver", "failed", e);
            } finally {
                pending.finish();
            }
        }, "meeting-prep").start();
    }
}
