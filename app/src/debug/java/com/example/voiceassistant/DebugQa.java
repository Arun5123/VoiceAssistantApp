package com.example.voiceassistant;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Base64;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.features.devkit.DevClock;
import com.example.voiceassistant.features.easy.EasyStore;
import com.example.voiceassistant.features.friend.FriendNudges;
import com.example.voiceassistant.features.invest.DividendAlerts;
import com.example.voiceassistant.features.morning.MorningCheckIn;
import com.example.voiceassistant.features.trader.TraderClock;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfidenceGate;
import com.example.voiceassistant.utils.JarvisClock;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Debug builds only: the QA test hooks behind the debug broadcast (see DebugCommandReceiver for the access rule).
 * Everything answers in logcat under the tag JarvisDebug, one line per answer, so scripts can grep it.
 * <pre>
 *  --es qa status        screen on?, locked?, charging, QA mode, clock        -> "STATE screen=ON locked=NO ..."
 *  --es qa on / off      keep the screen on while charging, 30 min, then off by itself
 *  --es time SPEC        fake "now" for the schedulers (TestTimeParser forms, at most 14 days ahead), 30 min; "clear";
 *                        "status". Alarms are booked for the real moment the fake clock reaches them; on clear or
 *                        expiry the dated markers are put back and every alarm is booked again from real time
 *  --es tick NAME        run a scheduler as its alarm would: trader | friend-morning | friend-evening |
 *                        friend-night | friend-stretch | dividend | dev | morning | rebook
 *  --es b64 BASE64       UTF-8 text (Tamil!) typed as if spoken, through the real translate step
 *  --es textfile NAME    the same from files/qa/NAME in the app's external folder (UTF-8; deleted once read)
 *  --es tree 1           the screen's accessibility tree -> no_backup/qa/tree.txt (the log gets the count only)
 *  --es keep save|restore  save / put back the settings and records the smoke test touches (see Keep below)
 * </pre>
 */
final class DebugQa {
    private DebugQa() {}

    static final String TAG = DebugAccess.TAG;
    static final long QA_MODE_MS = 30L * 60_000L;

    private static PowerManager.WakeLock qaLock;
    private static long qaUntil;
    private static BroadcastReceiver unplugWatcher;

    /** True when {@code intent} held one of the QA commands (it has been handled). */
    static boolean handle(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        String qa = intent.getStringExtra("qa");
        if (qa != null) {
            if ("on".equals(qa)) qaOn(app);
            else if ("off".equals(qa)) qaOff(app);
            report(app);
            return true;
        }
        String open = intent.getStringExtra("open");
        if (open != null) {
            // Design review (debug only): open one of Jarvis's own screens by class name, e.g. features.shop.ShopActivity.
            try {
                String cls = open.startsWith("com.example.voiceassistant.") ? open : "com.example.voiceassistant." + open;
                if (!cls.startsWith("com.example.voiceassistant.")) return true;
                Intent i = new Intent().setClassName(app.getPackageName(), cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.startActivity(i);
                Log.i(TAG, "OPEN " + cls);
            } catch (RuntimeException e) {
                Log.w(TAG, "OPEN failed: " + e.getClass().getSimpleName());
            }
            return true;
        }
        String keep = intent.getStringExtra("keep");
        if (keep != null) {
            Keep.handle(app, keep);
            return true;
        }
        String time = intent.getStringExtra("time");
        if (time != null) {
            time(app, time);
            return true;
        }
        String tick = intent.getStringExtra("tick");
        if (tick != null) {
            tick(app, tick);
            return true;
        }
        String b64 = intent.getStringExtra("b64");
        if (b64 != null) {
            try {
                inject(new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8), intent);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "INJECT bad base64: " + e.getMessage());
            }
            return true;
        }
        String file = intent.getStringExtra("textfile");
        if (file != null) {
            File dir = qaDir(app);
            File f = new File(dir, new File(file).getName());
            try {
                inject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(), intent);
            } catch (IOException e) {
                Log.w(TAG, "INJECT cannot read " + f + ": " + e.getMessage());
            } finally {
                // one-shot: the external folder is in Android's cloud backup and device transfer, so a fixture never stays there
                if (f.exists() && !f.delete()) Log.w(TAG, "INJECT could not delete " + f.getName());
            }
            return true;
        }
        if (intent.hasExtra("tree")) {
            tree(app);
            return true;
        }
        // Batch 12 (voice V5, decision 21): --es phrase "<words>" -> "lock-policy class=... verdict=..."
        String phrase = intent.getStringExtra("phrase");
        if (phrase != null) {
            Log.i(TAG, com.example.voiceassistant.features.lockscreen.LockPolicy.explain(phrase,
                    com.example.voiceassistant.features.lockscreen.LockSettings.readMessagesOnLock(app)));
            return true;
        }
        // Batch 12 (conversation N8, decision 5 flag): --es modal off:<owner> / on:<owner>; the spoken-yes permit stays required.
        String modal = intent.getStringExtra("modal");
        if (modal != null && modal.matches("(?:on|off):.+")) {
            com.example.voiceassistant.utils.ConversationState.get().setPorted(modal.substring(modal.indexOf(':') + 1), modal.startsWith("on:"));
            Log.i(TAG, "MODAL " + modal);
            return true;
        }
        // Batch 12 (decision 16.3, owner NEEDS 11): the user-confirmed, masked test list, for pinning in the routing suites.
        if (intent.hasExtra("export_test_list")) {
            String lines = com.example.voiceassistant.features.datareview.ReplayCorpus.export(app);
            Log.i(TAG, "TESTLIST-BEGIN\n" + lines + "TESTLIST-END");
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- state

    static void report(Context app) {
        PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
        boolean on = pm != null && pm.isInteractive();
        boolean locked = km != null && km.isKeyguardLocked();
        Intent bat = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int plugged = bat == null ? 0 : bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int level = bat == null ? -1 : bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        boolean qaActive = qaLock != null && qaLock.isHeld();
        Log.i(TAG, "STATE screen=" + (on ? "ON" : "OFF") + " locked=" + (locked ? "YES" : "NO") + " charging=" + (plugged != 0 ? "YES" : "NO")
                + " battery=" + level + " qamode=" + (qaActive ? "ON(" + Math.max(0, (qaUntil - System.currentTimeMillis()) / 1000) + "s left)" : "OFF")
                + " clock=" + JarvisClock.describe() + " service=" + (serviceUp(app) ? "UP" : "DOWN")
                // Batch 12: the open claim (conversation N8) and the last lock-policy verdict (voice V5, decision 21)
                + " claim=" + com.example.voiceassistant.utils.ConversationState.get().describe()
                + " lock=" + com.example.voiceassistant.features.lockscreen.LockGate.describeLast());
    }

    @SuppressWarnings("deprecation")
    private static boolean serviceUp(Context app) {
        android.app.ActivityManager am = (android.app.ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        for (android.app.ActivityManager.RunningServiceInfo i : am.getRunningServices(200)) {
            if (VoiceAssistantService.class.getName().equals(i.service.getClassName())) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- QA mode

    @SuppressWarnings("deprecation")
    private static synchronized void qaOn(Context app) {
        if (!charging(app)) {
            Log.w(TAG, "QA mode refused: the phone is not charging (it would drain the battery)");
            return;
        }
        PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return;
        qaOff(app);
        // Keeps the screen lit (no timeout to the lock screen) for at most 30 minutes; it cannot unlock the phone.
        qaLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "jarvis:qa-mode");
        qaLock.setReferenceCounted(false);
        qaLock.acquire(QA_MODE_MS);
        qaUntil = System.currentTimeMillis() + QA_MODE_MS;
        unplugWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                Log.i(TAG, "QA mode off: unplugged");
                qaOff(c);
            }
        };
        androidx.core.content.ContextCompat.registerReceiver(app, unplugWatcher, new IntentFilter(Intent.ACTION_POWER_DISCONNECTED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (qaLock != null && !qaLock.isHeld()) qaOff(app);
        }, QA_MODE_MS + 1000);
    }

    static synchronized void qaOff(Context app) {
        if (qaLock != null && qaLock.isHeld()) qaLock.release();
        qaLock = null;
        if (unplugWatcher != null) {
            try {
                app.unregisterReceiver(unplugWatcher);
            } catch (IllegalArgumentException ignored) {
                // already gone
            }
            unplugWatcher = null;
        }
    }

    private static boolean charging(Context app) {
        Intent bat = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return bat != null && bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    // ---------------------------------------------------------------- fake clock

    /** The dated markers saved when the current fake time started (null: none is running). */
    private static java.util.Map<String, java.util.Map<String, Object>> markers;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable EXPIRY_CHECK = JarvisClock::isActive; // runs the expiry callback once it is due

    private static synchronized void time(Context app, String spec) {
        if ("clear".equals(spec)) {
            JarvisClock.clear();
            realTimeAgain(app, "cleared");
            return;
        }
        if (!"status".equals(spec)) {
            long ms = TestTimeParser.parse(spec, System.currentTimeMillis(), ZoneId.systemDefault());
            if (ms < 0) {
                Log.w(TAG, "TIME refused \"" + spec + "\": not understood, or not in the future");
                return;
            }
            if (markers == null) markers = snapshotMarkers(app); // a second "time" keeps the first, real-day values
            if (!JarvisClock.setTestTime(ms)) {
                if (!JarvisClock.isActive()) markers = null;
                Log.w(TAG, "TIME refused \"" + spec + "\": not in the future, or more than 14 days ahead");
                return;
            }
            JarvisClock.setOnExpire(() -> MAIN.post(() -> realTimeAgain(app, "expired")));
            MAIN.removeCallbacks(EXPIRY_CHECK);
            MAIN.postDelayed(EXPIRY_CHECK, Math.max(0, JarvisClock.expiresAt() - System.currentTimeMillis()) + 1000);
            tick(app, "rebook"); // the alarms fire when the fake clock reaches their time (JarvisClock.toReal)
        }
        Log.i(TAG, "TIME " + JarvisClock.describe());
    }

    /**
     * The fake time is over (cleared, or ran out): the markers its ticks saved are put back to their real-day values
     * and every alarm worked out on the fake clock is booked again from real time.
     */
    private static synchronized void realTimeAgain(Context app, String why) {
        MAIN.removeCallbacks(EXPIRY_CHECK);
        JarvisClock.setOnExpire(null);
        if (markers != null) {
            for (java.util.Map.Entry<String, java.util.Map<String, Object>> e : markers.entrySet()) {
                TestTimeStores.restore(app.getSharedPreferences(e.getKey(), Context.MODE_PRIVATE), e.getValue());
            }
            markers = null;
        }
        tick(app, "rebook");
        Log.i(TAG, "TIME " + why + ": markers restored, alarms booked again; " + JarvisClock.describe());
    }

    private static java.util.Map<String, java.util.Map<String, Object>> snapshotMarkers(Context app) {
        java.util.Map<String, java.util.Map<String, Object>> out = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, String[]> e : TestTimeStores.MARKERS.entrySet()) {
            out.put(e.getKey(), TestTimeStores.snapshot(app.getSharedPreferences(e.getKey(), Context.MODE_PRIVATE), e.getValue()));
        }
        return out;
    }

    /** Every scheduler whose alarm time comes from JarvisClock (FeatureHooks.onAppStart's clock-based set). */
    static void rebookAll(Context app) {
        Runnable[] all = {
                () -> TraderClock.schedule(app),
                () -> FriendNudges.schedule(app),
                () -> DividendAlerts.schedule(app),
                () -> DevClock.schedule(app),
                () -> com.example.voiceassistant.features.routines.RoutineScheduler.rescheduleAll(app),
                () -> com.example.voiceassistant.features.billdue.BillDue.schedule(app),
                () -> com.example.voiceassistant.features.wordquiz.WordQuiz.schedule(app),
                () -> com.example.voiceassistant.features.wishes.WishAlerts.schedule(app),
                () -> com.example.voiceassistant.features.family.FamilyCheck.schedule(app),
                () -> com.example.voiceassistant.features.subscriptions.SubscriptionAlerts.schedule(app),
                () -> com.example.voiceassistant.features.digest.DigestSchedule.schedule(app),
                () -> com.example.voiceassistant.features.learning.LearningSchedule.schedule(app),
        };
        for (Runnable r : all) {
            try {
                r.run();
            } catch (RuntimeException e) {
                Log.w(TAG, "REBOOK one scheduler failed", e);
            }
        }
    }

    private static void tick(Context app, String name) {
        try {
            switch (name) {
                case "rebook":
                    rebookAll(app);
                    break;
                case "trader": send(app, TraderClock.Receiver.class, null); break;
                case "friend-morning": send(app, FriendNudges.Receiver.class, "morning"); break;
                case "friend-evening": send(app, FriendNudges.Receiver.class, "evening"); break;
                case "friend-night": send(app, FriendNudges.Receiver.class, "night"); break;
                case "friend-stretch": send(app, FriendNudges.Receiver.class, "stretch"); break;
                case "dividend": send(app, DividendAlerts.Receiver.class, null); break;
                case "dev": send(app, DevClock.Receiver.class, null); break;
                case "morning":
                    Log.i(TAG, "TICK morning check-in started=" + MorningCheckIn.onUnlock(app));
                    return;
                default:
                    Log.w(TAG, "TICK unknown \"" + name + "\"");
                    return;
            }
            Log.i(TAG, "TICK " + name + " sent at " + JarvisClock.describe());
        } catch (RuntimeException e) {
            Log.w(TAG, "TICK " + name + " failed", e);
        }
    }

    /** The same explicit broadcast the alarm sends, so the real receiver code runs. */
    private static void send(Context app, Class<?> receiver, String friendKind) {
        Intent i = new Intent().setComponent(new ComponentName(app, receiver));
        if (friendKind != null) i.putExtra("friend_kind", friendKind);
        app.sendBroadcast(i);
    }

    // ---------------------------------------------------------------- text injection

    private static void inject(String text, Intent intent) {
        float confidence = intent.getFloatExtra("confidence", ConfidenceGate.UNKNOWN);
        Log.i(TAG, "INJECT " + text.length() + " chars, tamil=" + text.matches("(?s).*[\\u0B80-\\u0BFF].*"));
        if (text.trim().isEmpty() || !VoiceAssistantService.submitText(text, confidence)) {
            Log.w(TAG, "INJECT not delivered: assistant service is not running or text is empty");
        }
    }

    // ---------------------------------------------------------------- screen tree

    private static void tree(Context app) {
        android.accessibilityservice.AccessibilityService s = AssistantAccessibilityService.service();
        if (s == null) {
            Log.w(TAG, "TREE accessibility service is not running");
            return;
        }
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        if (root == null) {
            Log.w(TAG, "TREE no active window (screen off or locked?)");
            return;
        }
        StringBuilder sb = new StringBuilder();
        dump(root, 0, sb);
        File out = treeFile(app);
        try {
            Files.write(out.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "TREE cannot write " + out + ": " + e.getMessage());
        }
        // Only the count and the path: the screen's words (OTPs, messages, balances) never go to logcat.
        Log.i(TAG, "TREE package=" + root.getPackageName() + " nodes=" + sb.toString().split("\n").length + " file=no_backup/qa/tree.txt");
    }

    /**
     * The screen dump goes to the app's no-backup folder (never in cloud backup or device transfer); QA reads it with
     * "adb shell run-as com.example.voiceassistant cat no_backup/qa/tree.txt" (scripts/jv.sh tree does this).
     */
    static File treeFile(Context app) {
        File dir = new File(app.getNoBackupFilesDir(), "qa");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return new File(dir, "tree.txt");
    }

    private static void dump(AccessibilityNodeInfo n, int depth, StringBuilder sb) {
        if (n == null || depth > 40) return;
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(n.getClassName()).append(" id=").append(n.getViewIdResourceName());
        if (n.getText() != null) sb.append(" text=\"").append(n.getText()).append('"');
        if (n.getContentDescription() != null) sb.append(" desc=\"").append(n.getContentDescription()).append('"');
        if (n.isClickable()) sb.append(" clickable");
        sb.append('\n');
        for (int i = 0; i < n.getChildCount(); i++) dump(n.getChild(i), depth + 1, sb);
    }

    /**
     * Folder for QA text fixtures in the app's external area, the only app folder "adb push" can write to. That area IS
     * part of Android's cloud backup and device transfer, so each fixture is deleted as soon as it has been read, and
     * nothing is ever written here (the screen dump goes to {@link #treeFile}).
     */
    static File qaDir(Context app) {
        File base = app.getExternalFilesDir(null);
        File dir = new File(base != null ? base : app.getNoBackupFilesDir(), "qa");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    // ---------------------------------------------------------------- keep (smoke test: owner data)

    /**
     * Debug builds only: the smoke test runs on the owner's own phone, so the settings and records it touches (simple mode,
     * persona, the friend's life events and its nudge budget) are saved before it starts and put back after it ends.
     * <pre>
     *  --es keep save       copy the stores below to no_backup/qa/keep.txt -> "KEEP saved N"
     *                       (an earlier copy that was never put back is KEPT, so a crashed run's clean state wins)
     *  --es keep restore    put them back exactly (keys the test added are removed), then delete the copy -> "KEEP restored N"
     * </pre>
     * The copy is in the app's private no_backup folder (never in a backup) and holds only these preference files.
     */
    static final class Keep {
        private Keep() {}

        /** The JsonStore preference files the smoke test changes ("feature_" + store name). */
        static final String[] PREFS = {"feature_easy", "feature_persona", "feature_friend"};
        private static final String FILE = "keep.txt";

        static void handle(Context app, String what) {
            File f = new File(new File(app.getNoBackupFilesDir(), "qa"), FILE);
            try {
                if ("save".equals(what)) {
                    if (f.exists()) {
                        Log.i(TAG, "KEEP kept the earlier copy (a run that never restored): restore will put that back");
                        return;
                    }
                    Map<String, Map<String, ?>> all = new TreeMap<>();
                    for (String p : PREFS) all.put(p, app.getSharedPreferences(p, Context.MODE_PRIVATE).getAll());
                    File dir = f.getParentFile();
                    if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot make " + dir);
                    Files.write(f.toPath(), encode(all).getBytes(StandardCharsets.UTF_8));
                    Log.i(TAG, "KEEP saved " + count(all));
                } else if ("restore".equals(what)) {
                    if (!f.exists()) {
                        Log.i(TAG, "KEEP nothing to restore");
                        return;
                    }
                    Map<String, Map<String, Object>> all = decode(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                    for (String p : PREFS) {
                        Map<String, Object> kv = all.get(p);
                        write(app.getSharedPreferences(p, Context.MODE_PRIVATE), kv == null ? new LinkedHashMap<>() : kv);
                    }
                    EasyStore.init(app); // the simple-mode switch is cached in memory
                    if (!f.delete()) Log.w(TAG, "KEEP could not delete the copy");
                    Log.i(TAG, "KEEP restored " + count(all));
                } else {
                    Log.w(TAG, "KEEP unknown: " + what + " (save | restore)");
                }
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "KEEP failed: " + e.getMessage());
            }
        }

        @SuppressWarnings("unchecked")
        private static void write(SharedPreferences sp, Map<String, Object> kv) {
            SharedPreferences.Editor e = sp.edit().clear();
            for (Map.Entry<String, Object> x : kv.entrySet()) {
                Object v = x.getValue();
                if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
                else if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v);
                else if (v instanceof Long) e.putLong(x.getKey(), (Long) v);
                else if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
                else if (v instanceof Set) e.putStringSet(x.getKey(), (Set<String>) v);
                else if (v != null) e.putString(x.getKey(), v.toString());
            }
            e.commit();
        }

        private static int count(Map<String, ? extends Map<String, ?>> all) {
            int n = 0;
            for (Map<String, ?> m : all.values()) n += m.size();
            return n;
        }

        // ------------------------------------------------------------------ the copy's format (pure, JVM-tested)

        /** One line per value: file TAB key TAB type TAB base64(value); a string set is its members joined by NUL. */
        static String encode(Map<String, ? extends Map<String, ?>> all) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, ? extends Map<String, ?>> f : all.entrySet()) {
                sb.append("F\t").append(b64(f.getKey())).append('\n'); // the file, even when it is empty
                for (Map.Entry<String, ?> x : new TreeMap<>(f.getValue()).entrySet()) {
                    Object v = x.getValue();
                    String type, text;
                    if (v instanceof Boolean) { type = "b"; text = v.toString(); }
                    else if (v instanceof Integer) { type = "i"; text = v.toString(); }
                    else if (v instanceof Long) { type = "l"; text = v.toString(); }
                    else if (v instanceof Float) { type = "f"; text = v.toString(); }
                    else if (v instanceof Set) {
                        type = "S";
                        List<String> parts = new ArrayList<>();
                        for (Object o : (Set<?>) v) parts.add(String.valueOf(o));
                        text = String.join("\0", parts);
                    } else if (v == null) continue;
                    else { type = "s"; text = v.toString(); }
                    sb.append("V\t").append(b64(f.getKey())).append('\t').append(b64(x.getKey())).append('\t')
                            .append(type).append('\t').append(b64(text)).append('\n');
                }
            }
            return sb.toString();
        }

        static Map<String, Map<String, Object>> decode(String text) {
            Map<String, Map<String, Object>> out = new TreeMap<>();
            for (String line : text.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split("\t", -1);
                if (p[0].equals("F") && p.length == 2) {
                    out.computeIfAbsent(unb64(p[1]), k -> new LinkedHashMap<>());
                } else if (p[0].equals("V") && p.length == 5) {
                    String v = unb64(p[4]);
                    Object value;
                    switch (p[3]) {
                        case "b": value = Boolean.parseBoolean(v); break;
                        case "i": value = Integer.parseInt(v); break;
                        case "l": value = Long.parseLong(v); break;
                        case "f": value = Float.parseFloat(v); break;
                        case "S": {
                            Set<String> s = new LinkedHashSet<>();
                            if (!v.isEmpty()) for (String m : v.split("\0", -1)) s.add(m);
                            value = s;
                            break;
                        }
                        default: value = v;
                    }
                    out.computeIfAbsent(unb64(p[1]), k -> new LinkedHashMap<>()).put(unb64(p[2]), value);
                } else {
                    throw new IllegalArgumentException("bad keep line: " + line);
                }
            }
            return out;
        }

        private static String b64(String s) {
            return java.util.Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
        }

        private static String unb64(String s) {
            return new String(java.util.Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
        }
    }
}
