package com.example.voiceassistant.features.companion.wadelete;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.neverread.NeverRead;
import com.example.voiceassistant.features.neverread.NodeGuard;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.List;

/** The real screen: WhatsApp's windows read through Jarvis's accessibility service. Main thread only. */
final class AndroidEnv implements Flow.Env {
    private final Context context;
    private final String pkg;

    AndroidEnv(Context context, String pkg) {
        this.context = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        this.pkg = pkg;
    }

    /** A node of the real tree; keeps the platform node so actions can reach it. */
    static final class Node implements UiNode {
        final AccessibilityNodeInfo raw;
        private final Rect bounds = new Rect();

        Node(AccessibilityNodeInfo raw) {
            this.raw = raw;
            raw.getBoundsInScreen(bounds);
        }

        public String text() {
            CharSequence t = NodeGuard.text(raw); // null for a password field
            return t == null ? null : t.toString();
        }

        public String desc() {
            CharSequence d = NodeGuard.desc(raw);
            return d == null ? null : d.toString();
        }

        public String id() {
            return raw.getViewIdResourceName();
        }

        public String className() {
            CharSequence c = raw.getClassName();
            return c == null ? null : c.toString();
        }

        public int left() {
            return bounds.left;
        }

        public int top() {
            return bounds.top;
        }

        public int right() {
            return bounds.right;
        }

        public int bottom() {
            return bounds.bottom;
        }

        public boolean clickable() {
            return raw.isClickable();
        }

        public boolean longClickable() {
            return raw.isLongClickable();
        }

        public boolean checkable() {
            return raw.isCheckable();
        }

        public boolean checked() {
            return raw.isChecked();
        }

        public boolean scrollable() {
            return raw.isScrollable();
        }

        public boolean editable() {
            return raw.isEditable();
        }

        public boolean visible() {
            return raw.isVisibleToUser();
        }

        public List<UiNode> children() {
            List<UiNode> out = new ArrayList<>();
            for (int i = 0; i < raw.getChildCount(); i++) {
                AccessibilityNodeInfo c = raw.getChild(i);
                if (c != null) out.add(new Node(c));
            }
            return out;
        }

        public UiNode parent() {
            AccessibilityNodeInfo p = raw.getParent();
            return p == null ? null : new Node(p);
        }
    }

    /** All of the app's windows (the screen and any dialog) under one invisible root. */
    private static final class Merged implements UiNode {
        private final List<UiNode> kids;
        private final Rect bounds = new Rect();

        Merged(List<UiNode> kids) {
            this.kids = kids;
            for (UiNode k : kids) bounds.union(k.left(), k.top(), k.right(), k.bottom());
        }

        public String text() {
            return null;
        }

        public String desc() {
            return null;
        }

        public String id() {
            return null;
        }

        public String className() {
            return null;
        }

        public int left() {
            return bounds.left;
        }

        public int top() {
            return bounds.top;
        }

        public int right() {
            return bounds.right;
        }

        public int bottom() {
            return bounds.bottom;
        }

        public boolean clickable() {
            return false;
        }

        public boolean longClickable() {
            return false;
        }

        public boolean checkable() {
            return false;
        }

        public boolean checked() {
            return false;
        }

        public boolean scrollable() {
            return false;
        }

        public boolean editable() {
            return false;
        }

        public boolean visible() {
            return true;
        }

        public List<UiNode> children() {
            return kids;
        }

        public UiNode parent() {
            return null;
        }
    }

    @Override
    public UiNode root() {
        AccessibilityService s = AssistantAccessibilityService.service();
        if (s == null || NeverRead.isBlocked(pkg)) return null; // review S8: never a bank, UPI or password app
        try {
            List<UiNode> roots = new ArrayList<>();
            for (AccessibilityWindowInfo w : s.getWindows()) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && r.getPackageName() != null && pkg.equals(r.getPackageName().toString())) {
                    // the front-most window (a dialog) first
                    roots.add(0, new Node(r));
                }
            }
            if (roots.isEmpty()) {
                AccessibilityNodeInfo r = s.getRootInActiveWindow();
                if (r != null && r.getPackageName() != null && pkg.equals(r.getPackageName().toString())) roots.add(new Node(r));
            }
            return roots.isEmpty() ? null : new Merged(roots);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public boolean launch() {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void back() {
        AssistantAccessibilityService.goBack();
    }

    @Override
    public boolean click(UiNode n) {
        if (!(n instanceof Node)) return false;
        try {
            if (((Node) n).raw.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        } catch (RuntimeException ignored) {
            // fall through to a finger tap
        }
        return gesture(n, 60);
    }

    @Override
    public boolean longPress(UiNode n) {
        if (!(n instanceof Node)) return false;
        try {
            if (((Node) n).raw.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true;
        } catch (RuntimeException ignored) {
            // fall through to a finger press
        }
        return gesture(n, 700);
    }

    @Override
    public boolean scroll(UiNode list, boolean forward) {
        if (!(list instanceof Node)) return false;
        try {
            return ((Node) list).raw.performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public long now() {
        return SystemClock.uptimeMillis();
    }

    @Override
    public void post(Runnable r, long delayMs) {
        MainThread.get().postDelayed(r, delayMs);
    }

    private boolean gesture(UiNode n, long durationMs) {
        AccessibilityService s = AssistantAccessibilityService.service();
        if (s == null) return false;
        try {
            int cx = (n.left() + n.right()) / 2;
            int cy = (n.top() + n.bottom()) / 2;
            if (n.right() <= n.left()) return false;
            Path p = new Path();
            p.moveTo(cx, cy);
            GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, durationMs)).build();
            return s.dispatchGesture(g, null, null);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
