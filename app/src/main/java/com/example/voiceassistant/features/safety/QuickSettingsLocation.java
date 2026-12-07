package com.example.voiceassistant.features.safety;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * SOS only (the owner asked for this): when Location is off, opens quick settings through Jarvis's
 * accessibility service, taps the Location tile if it reads off, and closes the panel. Main thread;
 * reports exactly once. Never used outside an SOS.
 */
final class QuickSettingsLocation {
    enum Result { TURNED_ON, ALREADY_ON, NO_ACCESSIBILITY, NOT_FOUND, FAILED }

    interface Done {
        void on(Result result);
    }

    private static final String TAG = "QsLocation";
    private static final long PANEL_OPEN_MS = 900;
    private static final long PAGE_MS = 600;
    private static final long CHECK_MS = 700;
    private static final int MAX_PAGES = 3;
    private static final int MAX_CHECKS = 6;

    private final Context ctx;
    private final Done done;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AccessibilityService service;
    private boolean finished;

    private QuickSettingsLocation(Context ctx, Done done) {
        this.ctx = ctx.getApplicationContext();
        this.done = done;
    }

    /** Whether Jarvis could try it now: Location off, permission held, accessibility running. */
    static boolean canTry(Context ctx) {
        return !Locator.locationOn(ctx) && Locator.hasPermission(ctx) && AssistantAccessibilityService.service() != null;
    }

    static void turnOn(Context ctx, Done done) {
        new QuickSettingsLocation(ctx, done).run();
    }

    private void run() {
        if (Locator.locationOn(ctx)) {
            finish(Result.ALREADY_ON, false);
            return;
        }
        service = AssistantAccessibilityService.service();
        if (service == null) {
            finish(Result.NO_ACCESSIBILITY, false);
            return;
        }
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) {
            finish(Result.FAILED, false);
            return;
        }
        main.postDelayed(() -> look(0), PANEL_OPEN_MS);
    }

    private void look(int page) {
        if (finished) return;
        try {
            List<AccessibilityNodeInfo> roots = systemUiRoots();
            AccessibilityNodeInfo tile = null;
            LocationTile.State state = LocationTile.State.NOT_TILE;
            for (AccessibilityNodeInfo root : roots) {
                for (AccessibilityNodeInfo n : nodes(root)) {
                    LocationTile.State s = classify(n);
                    if (s == LocationTile.State.NOT_TILE) continue;
                    // A tile with a readable state beats a bare label.
                    if (tile == null || (state == LocationTile.State.UNKNOWN && s != LocationTile.State.UNKNOWN)) {
                        tile = n;
                        state = s;
                    }
                }
            }
            if (tile == null) {
                if (page + 1 < MAX_PAGES && nextPage(roots)) {
                    main.postDelayed(() -> look(page + 1), PAGE_MS);
                } else {
                    finish(Result.NOT_FOUND, true);
                }
                return;
            }
            boolean on = Locator.locationOn(ctx);
            if (!LocationTile.shouldTap(state, on)) {
                finish(on ? Result.ALREADY_ON : Result.FAILED, true);
                return;
            }
            AccessibilityNodeInfo target = clickable(tile);
            if (target == null || !target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                finish(Result.FAILED, true);
                return;
            }
            main.postDelayed(() -> check(0), CHECK_MS);
        } catch (RuntimeException e) {
            Log.w(TAG, "Quick settings: " + e.getMessage());
            finish(Result.FAILED, true);
        }
    }

    private void check(int n) {
        if (finished) return;
        if (Locator.locationOn(ctx)) finish(Result.TURNED_ON, true);
        else if (n + 1 < MAX_CHECKS) main.postDelayed(() -> check(n + 1), CHECK_MS);
        else finish(Result.FAILED, true); // e.g. the lock screen asked to unlock first
    }

    private static LocationTile.State classify(AccessibilityNodeInfo n) {
        CharSequence stateDesc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? n.getStateDescription() : null;
        return LocationTile.classify(n.getPackageName(), n.getText(), n.getContentDescription(), stateDesc,
                n.isCheckable(), n.isChecked());
    }

    private List<AccessibilityNodeInfo> systemUiRoots() {
        List<AccessibilityNodeInfo> roots = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : service.getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && r.getPackageName() != null && LocationTile.SYSTEM_UI.contentEquals(r.getPackageName())) {
                    roots.add(r);
                }
            }
        } catch (RuntimeException ignored) {
        }
        if (roots.isEmpty()) {
            AccessibilityNodeInfo r = service.getRootInActiveWindow();
            if (r != null) roots.add(r);
        }
        return roots;
    }

    private static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        Deque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty() && out.size() < 1500) {
            AccessibilityNodeInfo n = q.poll();
            out.add(n);
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch != null) q.add(ch);
            }
        }
        return out;
    }

    /** The tile itself, or the nearest clickable parent of its label. */
    private static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
        }
        return null;
    }

    /** Swipes the quick-settings pager forward; false when there is no further page. */
    private static boolean nextPage(List<AccessibilityNodeInfo> roots) {
        for (AccessibilityNodeInfo root : roots) {
            for (AccessibilityNodeInfo n : nodes(root)) {
                if (n.isScrollable() && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true;
            }
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void finish(Result result, boolean closePanel) {
        if (finished) return;
        finished = true;
        main.removeCallbacksAndMessages(null);
        if (closePanel && service != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
                } else {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
                }
            } catch (RuntimeException ignored) {
            }
        }
        Log.i(TAG, "Result: " + result);
        done.on(result);
    }
}
