package com.example.voiceassistant.features.flight;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * The on-device flight recorder (decision 9): one record per command, kept in a ~500 KB ring buffer in app-private storage
 * that is excluded from backup and never leaves the phone unless the user exports it from Settings.
 *
 * <p>The router reports a command's life with a handful of calls, each a no-op until {@link #init} ran and each unable to
 * throw:
 * <pre>
 * Flight.begin(spoken, locked)          // a command was heard
 * Flight.claim(featureId, Flight pass)  // who handled it (last claim wins: a re-route keeps the final handler)
 * Flight.outcome(FlightRecord.ERROR)    // error / web_none / offline / unlock ...
 * Flight.replied()                      // the first spoken reply: latency
 * Flight.didYouMeanAsked() / didYouMeanAnswered(yes)
 * Flight.corrected()                    // "no, I meant ..." fixed the command before
 * </pre>
 * A command's record is written when the next one starts, 25 s after it began, or at a crash, so a repeat or a correction
 * within 20 s lands on the record itself; anything later is written as a mark pointing at it.
 *
 * <p>Words: only a salted hash and the word count, unless the opt-in debug-text switch is on; it turns itself off after 24 h
 * and words older than 24 h are dropped from the log. Every free-text field goes through {@link FlightRules#safeText}
 * (Secrets and Redactor) before it is written.
 */
public final class Flight {
    private Flight() {}

    private static final String TAG = "Flight";
    static final String PREFS = "flight";
    private static final String KEY_SALT = "salt";
    private static final String KEY_DEBUG_UNTIL = "debug_text_until";
    private static final long COMMIT_AFTER_MS = 25_000L;

    /** Where the switch and the salt live; Android prefs in the app, a map in tests. */
    interface Settings {
        String salt();

        long debugUntil();

        void setDebugUntil(long until);
    }

    private static final Object LOCK = new Object();
    private static FlightStore store;
    private static Settings settings;
    private static Executor io;
    private static LongSupplier clock = System::currentTimeMillis;
    private static File exportFile;

    /** The command being recorded (not written yet). */
    private static FlightRecord open;
    /** The last command written (for repeats, corrections and "that was wrong"). */
    private static FlightRecord previous;
    private static long dymRef;
    private static long lastPurge;
    private static long lastId;
    private static final Deque<FlightRecord> recent = new ArrayDeque<>();

    // ------------------------------------------------------------------ setup

    /** Application.onCreate. Cheap: no disk work on this thread. */
    public static void init(Context context) {
        try {
            Context app = context.getApplicationContext();
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            Settings s = new Settings() {
                @Override
                public String salt() {
                    String salt = prefs.getString(KEY_SALT, null);
                    if (salt == null) {
                        byte[] b = new byte[16];
                        new SecureRandom().nextBytes(b);
                        StringBuilder sb = new StringBuilder();
                        for (byte x : b) sb.append(String.format(java.util.Locale.ROOT, "%02x", x & 0xff));
                        salt = sb.toString();
                        prefs.edit().putString(KEY_SALT, salt).apply();
                    }
                    return salt;
                }

                @Override
                public long debugUntil() {
                    return prefs.getLong(KEY_DEBUG_UNTIL, 0);
                }

                @Override
                public void setDebugUntil(long until) {
                    prefs.edit().putLong(KEY_DEBUG_UNTIL, until).apply();
                }
            };
            Executor single = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "flight-recorder");
                t.setDaemon(true);
                return t;
            });
            setUp(new FlightStore(new File(app.getFilesDir(), "flight")), s, single, com.example.voiceassistant.utils.JarvisClock::millis,
                    new File(new File(app.getFilesDir(), "logs"), "flight-export.txt"));
            io.execute(() -> purgeOldText(true));
        } catch (RuntimeException e) {
            log("init failed", e);
        }
    }

    /** Tests: a folder, settings, a direct executor and a fake clock. */
    static void setUp(FlightStore s, Settings set, Executor executor, LongSupplier now, File export) {
        synchronized (LOCK) {
            store = s;
            settings = set;
            io = executor;
            clock = now;
            exportFile = export;
            open = null;
            previous = null;
            dymRef = 0;
            lastPurge = 0;
            lastId = 0;
            recent.clear();
        }
    }

    static boolean ready() {
        return store != null;
    }

    // ------------------------------------------------------------------ the router's calls

    /** A command was heard ({@code spoken}: the words as recognised; {@code locked}: the lock screen is showing). */
    public static void begin(String spoken, boolean locked) {
        if (!ready()) return;
        try {
            List<FlightRecord> write = new ArrayList<>();
            synchronized (LOCK) {
                long now = clock.getAsLong();
                if (open != null) {
                    write.add(open);
                    previous = open;
                    open = null;
                }
                String salt = settings.salt();
                String hash = FlightRules.hash(salt, spoken);
                // A repeat or a correction counts against the command before it.
                if (previous != null) {
                    String o = FlightRules.isRepeat(previous, hash, spoken, now) ? FlightRecord.REPEAT
                            : FlightRules.isCorrection(previous, spoken, now) ? FlightRecord.CORRECTION : null;
                    if (o != null) {
                        if (write.contains(previous)) previous.add(o);
                        else write.add(FlightRecord.mark(nextId(now), previous.at, o));
                    }
                }
                String text = FlightRules.debugTextOn(settings.debugUntil(), now) ? FlightRules.safeText(spoken) : null;
                open = FlightRecord.command(nextId(now), locked, FlightRules.words(spoken), hash, text);
                remember(open);
                final long id = open.at;
                scheduleCommit(() -> commitIfStill(id));
                if (now - lastPurge > 60 * 60 * 1000L) {
                    lastPurge = now;
                    io.execute(() -> purgeOldText(false));
                }
            }
            persist(write);
        } catch (RuntimeException e) {
            log("begin failed", e);
        }
    }

    /** Who handled the command and in which pass ({@link FlightRecord#EARLY}, NORMAL, WEB, GUARD, ANSWER, FALLBACK, BUILTIN). */
    public static void claim(String handler, String pass) {
        if (!ready() || handler == null) return;
        synchronized (LOCK) {
            if (open == null) return;
            open.handler = handler;
            open.pass = pass == null ? FlightRecord.BUILTIN : pass;
        }
    }

    /** A non-ok outcome of the current command (error, web_none, offline, unlock, ...). */
    public static void outcome(String outcome) {
        if (!ready() || outcome == null) return;
        FlightRecord mark = null;
        synchronized (LOCK) {
            if (open != null) open.add(outcome);
            else if (previous != null) mark = FlightRecord.mark(nextId(clock.getAsLong()), previous.at, outcome);
        }
        if (mark != null) persist(java.util.Collections.singletonList(mark));
    }

    /** The first spoken reply to the current command: its latency. Later replies change nothing. */
    public static void replied() {
        if (!ready()) return;
        synchronized (LOCK) {
            if (open != null && open.latencyMs < 0) open.latencyMs = Math.max(0, clock.getAsLong() - open.at);
        }
    }

    /** "Did you mean ...?" was asked about the current command. */
    public static void didYouMeanAsked() {
        if (!ready()) return;
        synchronized (LOCK) {
            if (open == null) return;
            open.add(FlightRecord.DYM_ASKED);
            dymRef = open.at;
        }
    }

    /** The answer to the last "Did you mean": marks the command that was guessed. */
    public static void didYouMeanAnswered(boolean accepted) {
        if (!ready()) return;
        mark(() -> dymRef, accepted ? FlightRecord.DYM_YES : FlightRecord.DYM_NO);
        synchronized (LOCK) {
            dymRef = 0;
        }
    }

    /** "No, I meant ..." fixed the command before. */
    public static void corrected() {
        if (!ready()) return;
        synchronized (LOCK) {
            if (previous == null || previous.outcomes.contains(FlightRecord.CORRECTION)) return;
        }
        mark(() -> previous == null ? 0 : previous.at, FlightRecord.CORRECTION);
    }

    /** "That was wrong" / "that was annoying": flags the command before this one. Returns false when there is none. */
    public static boolean flagPrevious(String outcome) {
        if (!ready()) return false;
        synchronized (LOCK) {
            if (previous == null) return false;
        }
        mark(() -> previous == null ? 0 : previous.at, outcome);
        return true;
    }

    private static void mark(LongSupplier ref, String outcome) {
        FlightRecord m = null;
        synchronized (LOCK) {
            long r = ref.getAsLong();
            if (r == 0) return;
            if (open != null && open.at == r) {
                open.add(outcome);
                return;
            }
            m = FlightRecord.mark(nextId(clock.getAsLong()), r, outcome);
            remember(m);
        }
        persist(java.util.Collections.singletonList(m));
    }

    // ------------------------------------------------------------------ notes, crashes, reading

    /** The user's own one-line log, kept (scrubbed) with the last 20 events. */
    public static boolean note(String words) {
        if (!ready()) return false;
        String safe = FlightRules.safeText(words);
        if (safe == null) return false;
        FlightRecord n;
        List<FlightRecord> write = new ArrayList<>();
        synchronized (LOCK) {
            if (open != null) {
                write.add(open);
                previous = open;
                open = null;
            }
            n = FlightRecord.note(nextId(clock.getAsLong()), safe, FlightRules.context(new ArrayList<>(recent)));
            write.add(n);
            remember(n);
        }
        persist(write);
        return true;
    }

    /** At an uncaught exception, on the crashing thread: writes the crash with the last 20 events, synchronously. */
    public static void crash(Thread thread, Throwable error) {
        if (!ready()) return;
        try {
            List<FlightRecord> write = new ArrayList<>();
            synchronized (LOCK) {
                if (open != null) {
                    open.add(FlightRecord.ERROR);
                    write.add(open);
                    open = null;
                }
                FlightRecord crash = FlightRecord.crash(nextId(clock.getAsLong()), FlightRules.errorLine(error),
                        "thread " + (thread == null ? "?" : thread.getName()) + " | " + FlightRules.stack(error),
                        FlightRules.context(new ArrayList<>(recent)));
                write.add(crash);
                remember(crash);
                store.append(write);
            }
        } catch (RuntimeException | LinkageError e) {
            // Never make a crash worse.
        }
    }

    /** "handler:outcome" of the last 20 events, oldest first (for the crash log). */
    public static String lastEvents() {
        synchronized (LOCK) {
            return FlightRules.context(new ArrayList<>(recent));
        }
    }

    /** Every record, oldest first, after writing the open one (and dropping words older than 24 h). Disk work: not on the main thread. */
    public static List<FlightRecord> readAll() {
        if (!ready()) return new ArrayList<>();
        flush();
        purgeOldText(false);
        synchronized (LOCK) {
            return store.readAll();
        }
    }

    /** Reads every record on the recorder thread (after any queued write) and hands them to {@code then} there. */
    public static void read(java.util.function.Consumer<List<FlightRecord>> then) {
        if (!ready()) {
            then.accept(new ArrayList<>());
            return;
        }
        io.execute(() -> {
            List<FlightRecord> all;
            try {
                all = readAll();
            } catch (RuntimeException e) {
                log("read failed", e);
                all = new ArrayList<>();
            }
            then.accept(all);
        });
    }

    /** Runs disk work on the recorder thread (export, wipe), after any queued write. */
    public static void onRecorderThread(Runnable r) {
        if (io == null) r.run();
        else io.execute(r);
    }

    /** Writes the open record now. */
    public static void flush() {
        if (!ready()) return;
        List<FlightRecord> write = new ArrayList<>();
        synchronized (LOCK) {
            if (open != null) {
                write.add(open);
                previous = open;
                open = null;
            }
            if (!write.isEmpty()) store.append(write);
        }
    }

    /** Deletes every log, note and export, and turns the debug-text switch off. Keeps the salt. */
    public static void wipe() {
        if (!ready()) return;
        synchronized (LOCK) {
            store.wipe();
            if (exportFile != null) //noinspection ResultOfMethodCallIgnored
                exportFile.delete();
            settings.setDebugUntil(0);
            open = null;
            previous = null;
            dymRef = 0;
            recent.clear();
        }
    }

    /** Writes the log to the export file (files/logs/, shareable) and returns it, or null. */
    public static File export() {
        if (!ready() || exportFile == null) return null;
        flush();
        purgeOldText(false);
        synchronized (LOCK) {
            String header = "# Jarvis flight recorder export. One line per event: kind, then key=value. "
                    + "Words are a salted hash (hash) and a count (len) unless debug text was on.";
            return store.export(exportFile, header) ? exportFile : null;
        }
    }

    // ------------------------------------------------------------------ debug-text switch

    public static boolean debugTextOn() {
        if (!ready()) return false;
        return FlightRules.debugTextOn(settings.debugUntil(), clock.getAsLong());
    }

    /** Turns the switch on (for 24 h from now) or off. Off drops every kept word from the log at once. */
    public static void setDebugText(boolean on) {
        if (!ready()) return;
        long now = clock.getAsLong();
        settings.setDebugUntil(on ? FlightRules.debugTextUntil(now) : 0);
        if (!on) io.execute(() -> purgeOldText(true));
    }

    /** When the switch turns itself off (ms), or 0 when it is off. */
    public static long debugTextUntil() {
        if (!ready()) return 0;
        long until = settings.debugUntil();
        return FlightRules.debugTextOn(until, clock.getAsLong()) ? until : 0;
    }

    /**
     * Drops words older than 24 h from command records; with {@code all} (the switch is off) every kept word goes once the
     * switch has run out. Notes (the user's own lines) are kept until a wipe.
     */
    static void purgeOldText(boolean all) {
        if (!ready()) return;
        synchronized (LOCK) {
            long now = clock.getAsLong();
            boolean on = FlightRules.debugTextOn(settings.debugUntil(), now);
            store.rewrite(r -> {
                if (r.isCommand() && r.text != null && (FlightRules.textExpired(r, now) || (all && !on))) r.text = null;
                return r;
            });
            for (FlightRecord r : recent) if (r.isCommand() && (FlightRules.textExpired(r, now) || (all && !on))) r.text = null;
        }
    }

    // ------------------------------------------------------------------ internals

    static long now() {
        return clock.getAsLong();
    }

    private static long nextId(long now) {
        lastId = Math.max(now, lastId + 1);
        return lastId;
    }

    private static void remember(FlightRecord r) {
        recent.addLast(r);
        while (recent.size() > FlightRules.LAST_EVENTS) recent.removeFirst();
    }

    private static void commitIfStill(long id) {
        synchronized (LOCK) {
            if (open == null || open.at != id) return;
            previous = open;
            open = null;
            if (!store.append(java.util.Collections.singletonList(previous))) log("couldn't write a record", null);
        }
    }

    /** Runs {@code r} on the recorder thread {@link #COMMIT_AFTER_MS} from now (not in tests: they commit by hand). */
    private static void scheduleCommit(Runnable r) {
        if (io == DIRECT) return;
        try {
            ScheduledExecutorService t = timer;
            if (t == null) {
                synchronized (LOCK) {
                    if (timer == null) {
                        timer = Executors.newSingleThreadScheduledExecutor(x -> {
                            Thread th = new Thread(x, "flight-commit");
                            th.setDaemon(true);
                            return th;
                        });
                    }
                    t = timer;
                }
            }
            t.schedule(() -> io.execute(r), COMMIT_AFTER_MS, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            log("schedule failed", e);
        }
    }

    /** Tests pass this as the executor: writes run at once, the 25 s commit timer doesn't run. */
    static final Executor DIRECT = Runnable::run;
    private static volatile ScheduledExecutorService timer;

    /** Android's log, which is a stub (and throws) under plain JVM tests. */
    private static void log(String message, Throwable e) {
        try {
            if (e == null) Log.w(TAG, message);
            else Log.e(TAG, message, e);
        } catch (RuntimeException ignored) {
            // JVM tests
        }
    }

    private static void persist(List<FlightRecord> write) {
        if (write.isEmpty()) return;
        io.execute(() -> {
            synchronized (LOCK) {
                if (!store.append(write)) log("couldn't write " + write.size() + " record(s)", null);
            }
        });
    }
}
