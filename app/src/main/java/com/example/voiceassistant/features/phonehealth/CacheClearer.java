package com.example.voiceassistant.features.phonehealth;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Clears other apps' caches the only way Android allows: opens each app's App info, taps Storage,
 * then taps the "Clear cache" button, through Jarvis's accessibility service, one app at a time.
 * Only labels {@link CacheButtonLabels} approves are tapped, only inside the Settings app; "Clear
 * data", "Clear storage", "Uninstall" and "Force stop" are never touched. Main thread only; runs only
 * after the user said yes to the list of apps.
 */
final class CacheClearer {
    private static final String TAG = "CacheClearer";
    private static final long STEP_MS = 700;
    private static final int TRIES = 8;

    private CacheClearer() {}

    static void clearAll(Context context, List<AppStat> apps, HealthFlow.Progress progress, Consumer<List<CacheOutcome>> done) {
        next(context.getApplicationContext(), apps, 0, new ArrayList<>(), progress, done);
    }

    private static void next(Context ctx, List<AppStat> apps, int i, List<CacheOutcome> out,
                             HealthFlow.Progress progress, Consumer<List<CacheOutcome>> done) {
        if (i >= apps.size()) {
            done.accept(out);
            return;
        }
        AppStat app = apps.get(i);
        try {
            progress.before(i, app);
        } catch (RuntimeException e) {
            Log.w(TAG, "progress", e);
        }
        clearOne(ctx, app.pkg, (outcome, depth) -> {
            out.add(outcome);
            // Back out of Storage and App info (only as far as we went in) before the next app.
            back(depth, () -> next(ctx, apps, i + 1, out, progress, done));
        });
    }

    interface Done {
        /** {@code depth}: how many Settings screens were opened (0 none, 1 App info, 2 Storage). */
        void accept(CacheOutcome outcome, int depth);
    }

    private static void back(int times, Runnable then) {
        if (times <= 0) {
            MainThread.get().postDelayed(then, STEP_MS);
            return;
        }
        AssistantAccessibilityService.goBack();
        MainThread.get().postDelayed(() -> back(times - 1, then), 450);
    }

    static void clearOne(Context ctx, String pkg, Done done) {
        try {
            ctx.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (RuntimeException e) {
            done.accept(CacheOutcome.FAILED, 0);
            return;
        }
        MainThread.get().postDelayed(() -> findAndTap(CacheButtonLabels::isStorageRow, false, 0, tapped -> {
            if (tapped != CacheOutcome.CLEARED) {
                done.accept(CacheOutcome.FAILED, settingsRoot() != null ? 1 : 0);
                return;
            }
            MainThread.get().postDelayed(() -> findAndTap(CacheButtonLabels::isClearCache, true, 0,
                    o -> MainThread.get().postDelayed(() -> done.accept(o, 2), 600)), STEP_MS + 300);
        }), STEP_MS + 500);
    }

    /**
     * Looks for a label on the Settings screen (scrolling down after a couple of tries) and taps its
     * clickable row. CLEARED means tapped; ALREADY_EMPTY means the button was there but disabled.
     */
    private static void findAndTap(Predicate<CharSequence> label, boolean strict, int attempt, Consumer<CacheOutcome> done) {
        AccessibilityNodeInfo root = settingsRoot();
        if (root != null) {
            AccessibilityNodeInfo hit = find(root, label);
            if (hit != null) {
                AccessibilityNodeInfo target = clickable(hit);
                if (target == null || (strict && !safeContainer(target))) {
                    done.accept(CacheOutcome.FAILED);
                    return;
                }
                if (!target.isEnabled() || !hit.isEnabled()) {
                    done.accept(CacheOutcome.ALREADY_EMPTY);
                    return;
                }
                done.accept(target.performAction(AccessibilityNodeInfo.ACTION_CLICK) ? CacheOutcome.CLEARED : CacheOutcome.FAILED);
                return;
            }
            if (attempt >= 2) {
                AccessibilityNodeInfo list = scrollable(root);
                if (list != null) list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            }
        }
        if (attempt + 1 >= TRIES) {
            done.accept(CacheOutcome.FAILED);
            return;
        }
        MainThread.get().postDelayed(() -> findAndTap(label, strict, attempt + 1, done), STEP_MS);
    }

    private static AccessibilityNodeInfo settingsRoot() {
        AccessibilityService s = AssistantAccessibilityService.service();
        if (s == null) return null;
        try {
            AccessibilityNodeInfo r = s.getRootInActiveWindow();
            return r != null && CacheButtonLabels.isSettingsPackage(r.getPackageName()) ? r : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static CharSequence label(AccessibilityNodeInfo n) {
        CharSequence t = n.getText();
        return t != null && t.length() > 0 ? t : n.getContentDescription();
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo n, Predicate<CharSequence> match) {
        if (n == null) return null;
        CharSequence l = label(n);
        if (l != null && match.test(l)) return n;
        for (int k = 0; k < n.getChildCount(); k++) {
            AccessibilityNodeInfo hit = find(n.getChild(k), match);
            if (hit != null) return hit;
        }
        return null;
    }

    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo c = n;
        int up = 0;
        while (c != null && !c.isClickable() && up++ < 4) c = c.getParent();
        return c != null && c.isClickable() ? c : null;
    }

    /** The tapped row must not also hold a dangerous label (e.g. a bar with both Clear data and Clear cache). */
    private static boolean safeContainer(AccessibilityNodeInfo n) {
        List<CharSequence> labels = new ArrayList<>();
        collect(n, labels, 0);
        for (CharSequence l : labels) if (CacheButtonLabels.isDangerous(l)) return false;
        return true;
    }

    private static void collect(AccessibilityNodeInfo n, List<CharSequence> out, int depth) {
        if (n == null || depth > 6) return;
        CharSequence l = label(n);
        if (l != null && l.length() > 0) out.add(l);
        for (int k = 0; k < n.getChildCount(); k++) collect(n.getChild(k), out, depth + 1);
    }

    private static AccessibilityNodeInfo scrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int k = 0; k < n.getChildCount(); k++) {
            AccessibilityNodeInfo s = scrollable(n.getChild(k));
            if (s != null) return s;
        }
        return null;
    }
}
