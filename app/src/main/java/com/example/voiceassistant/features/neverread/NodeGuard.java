package com.example.voiceassistant.features.neverread;

import android.view.accessibility.AccessibilityNodeInfo;

/**
 * The accessibility side of {@link NeverRead}, for every screen reader: refuse a whole window of a blocked app, and hide
 * password fields. Never throws.
 */
public final class NodeGuard {
    private NodeGuard() {}

    /** True when this window (or node) belongs to an app Jarvis never reads. Null: false. */
    public static boolean blocked(AccessibilityNodeInfo node) {
        try {
            return node != null && NeverRead.isBlocked(node.getPackageName());
        } catch (RuntimeException e) {
            return true; // unsure: do not read
        }
    }

    /**
     * True when this node's text must not be read: a password field. Null: true. Per node only the password flag is checked
     * (cheap on a 3000-node screen); callers check the window's package once with {@link #blocked} first.
     */
    public static boolean hidden(AccessibilityNodeInfo node) {
        if (node == null) return true;
        try {
            return NeverRead.skipNode(null, node.isPassword());
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** The node's text, or null when it is hidden. */
    public static CharSequence text(AccessibilityNodeInfo node) {
        return hidden(node) ? null : node.getText();
    }

    /** The node's content description, or null when it is hidden. */
    public static CharSequence desc(AccessibilityNodeInfo node) {
        return hidden(node) ? null : node.getContentDescription();
    }
}
