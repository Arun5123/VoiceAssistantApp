package com.example.voiceassistant.features.digest;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.learning.LearningSchedule;
import com.example.voiceassistant.features.meetingprep.MeetingPrepSchedule;
import com.example.voiceassistant.features.meetingprep.RecentMessages;

/**
 * App start (which also runs before the boot receiver and after an update): books the daily
 * digest, the learning-mode word and the next meeting prep, and starts keeping recent messages
 * for meeting prep. Each part on its own, so one failure never stops the others.
 */
public final class DigestHooks {
    private DigestHooks() {}

    public static void onAppStart(Context context) {
        run("digest", () -> DigestSchedule.schedule(context));
        run("learning", () -> LearningSchedule.schedule(context));
        run("meetingprep.messages", RecentMessages::register);
        run("meetingprep.plan", () -> MeetingPrepSchedule.planAsync(context));
    }

    private static void run(String name, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            Log.e("DigestHooks", name + " failed", e);
        }
    }
}
