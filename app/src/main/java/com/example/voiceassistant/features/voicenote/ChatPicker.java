package com.example.voiceassistant.features.voicenote;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Picks a person in an app's "share to" chat list (Telegram, Teams) through the accessibility
 * service: waits for the list, finds the row showing their name and taps it. Gives up after a few
 * seconds (the person may not be in the recent chats), so the user can tap it instead.
 */
public final class ChatPicker {
    private ChatPicker() {}

    private static final String TAG = "ChatPicker";
    private static final long STEP_MS = 700;
    private static final int TRIES = 12;

    /** Taps the chat for one of {@code names} (full name first) in {@code pkg}; {@code done} on the main thread. */
    public static void pick(String pkg, List<String> names, Consumer<Boolean> done) {
        MainThread.get().postDelayed(() -> attempt(pkg, names, done, 0), STEP_MS);
    }

    private static void attempt(String pkg, List<String> names, Consumer<Boolean> done, int tries) {
        boolean tapped = false;
        try {
            tapped = tapName(pkg, names);
        } catch (RuntimeException e) {
            Log.w(TAG, "Picking the chat failed", e);
        }
        if (tapped) {
            done.accept(true);
        } else if (tries + 1 >= TRIES) {
            done.accept(false);
        } else {
            MainThread.get().postDelayed(() -> attempt(pkg, names, done, tries + 1), STEP_MS);
        }
    }

    private static boolean tapName(String pkg, List<String> names) {
        AccessibilityService svc = AssistantAccessibilityService.service();
        if (svc == null) return false;
        AccessibilityNodeInfo root = svc.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) return false;
        for (String name : names) {
            if (name == null || name.trim().length() < 2) continue;
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(name.trim());
            if (nodes == null) continue;
            for (AccessibilityNodeInfo node : nodes) {
                if (node.isEditable()) continue; // the search box echoing the name
                CharSequence shown = node.getText() != null ? node.getText() : node.getContentDescription();
                if (shown == null || !matchesName(shown.toString(), name)) continue;
                AccessibilityNodeInfo target = node;
                while (target != null && !target.isClickable()) target = target.getParent();
                if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
        }
        return false;
    }

    /** A chat row's title is the name itself, maybe with a suffix ("Ravi Kumar, online"); not "Ravi's group". */
    public static boolean matchesName(String shown, String name) {
        if (shown == null || name == null) return false;
        String s = shown.trim().toLowerCase(Locale.ROOT);
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return false;
        if (s.equals(n)) return true;
        return s.startsWith(n) && s.length() > n.length() && ",(".indexOf(s.charAt(n.length())) >= 0;
    }
}
