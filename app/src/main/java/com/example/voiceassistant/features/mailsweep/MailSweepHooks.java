package com.example.voiceassistant.features.mailsweep;

import android.content.Context;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Called by the code that lets the owner act on a mail through Jarvis (reading it aloud, replying, archiving, deleting): the saved
 * copy is forgotten. Safe from any thread, never throws.
 */
public final class MailSweepHooks {
    private MailSweepHooks() {}

    private static final String TAG = "MailSweepHooks";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    /** The owner dealt with this mail (read it, replied, archived, deleted): drop it from the memory. */
    public static void acted(Context context, String sender, String subject) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                int n = MailCache.get(app).acted(sender, subject);
                if (n > 0) Log.i(TAG, "Forgot " + n + " saved mail(s) the owner dealt with");
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't forget the mail", e);
            }
        });
    }
}
