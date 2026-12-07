package com.example.voiceassistant.utils;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Keeps crashes on the phone (files/logs/crash.log, newest last, trimmed to about 64 KB) so a
 * problem can be looked at later. Nothing is sent anywhere; Settings can share the file.
 * Batch 12 (decision 9): each crash also carries the flight recorder's last 20 events and goes into the flight log;
 * exception messages are scrubbed (Redactor: release builds keep none), since they can quote the user's words.
 */
public final class CrashLog {
    private CrashLog() {}

    private static final String TAG = "CrashLog";
    private static final long MAX_BYTES = 64 * 1024;

    public static File file(Context context) {
        return new File(new File(context.getFilesDir(), "logs"), "crash.log");
    }

    /** Records uncaught exceptions, then lets Android handle the crash as usual. */
    public static void install(Context context) {
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            write(app, thread, error);
            try {
                com.example.voiceassistant.features.flight.Flight.crash(thread, error);
            } catch (RuntimeException | LinkageError ignored) {
                // Never make a crash worse.
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** The stack as printStackTrace prints it, with every message passed through {@link Redactor#error}. */
    static void printScrubbed(PrintWriter out, Throwable error) {
        Throwable t = error;
        int depth = 0;
        while (t != null && depth < 8) {
            String m = Redactor.error(t);
            String name = t.getClass().getName();
            out.println((depth == 0 ? "" : "Caused by: ") + (m.isEmpty() || m.equals(t.getClass().getSimpleName()) ? name : name + ": " + m));
            for (StackTraceElement e : t.getStackTrace()) out.println("\tat " + e);
            t = t.getCause() == t ? null : t.getCause();
            depth++;
        }
    }

    private static String lastEvents() {
        try {
            return com.example.voiceassistant.features.flight.Flight.lastEvents();
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    private static void write(Context context, Thread thread, Throwable error) {
        File f = file(context);
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return;
        if (f.length() > MAX_BYTES) {
            //noinspection ResultOfMethodCallIgnored
            f.delete(); // start over rather than grow without limit
        }
        try (PrintWriter out = new PrintWriter(new FileWriter(f, true))) {
            out.println("=== " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date())
                    + " thread " + thread.getName() + " | Android " + Build.VERSION.RELEASE + " | " + Build.MODEL);
            printScrubbed(out, error);
            String last = lastEvents();
            if (!last.isEmpty()) out.println("Last events: " + last);
            out.println();
        } catch (IOException e) {
            Log.e(TAG, "Couldn't write the crash log", e);
        }
    }
}
