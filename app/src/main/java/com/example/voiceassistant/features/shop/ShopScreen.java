package com.example.voiceassistant.features.shop;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Jarvis's eyes and hands on another app's screen, through the accessibility service that is already running: reads the
 * window of one package as a {@link Node} tree, taps a node (never a button that buys or pays: see {@link #SAFE_CLICK}),
 * types into a search box, scrolls, goes back. Main thread only. Every call returns false / null when the service is off.
 */
final class ShopScreen {
    private ShopScreen() {}

    /** The only button labels Jarvis will press in a shop: adding to the cart. Never buy, place order, pay or checkout. */
    static final Pattern SAFE_CLICK = Pattern.compile("(?i)^(?:add to (?:cart|bag|basket)|add|go to cart|view cart|open cart|cart)$");
    private static final Pattern FORBIDDEN = Pattern.compile("(?i).*\\b(?:buy|place order|pay|checkout|check out|proceed|confirm order|order now|book now|upi|cod|cash on delivery|continue to payment)\\b.*");

    static boolean available() {
        return AssistantAccessibilityService.service() != null;
    }

    static AccessibilityNodeInfo rootInfo(String pkg) {
        AccessibilityService s = AssistantAccessibilityService.service();
        // Review S8: a bank, UPI or password app is never read, even mid-checkout.
        if (s == null || com.example.voiceassistant.features.neverread.NeverRead.isBlocked(pkg)) return null;
        try {
            for (AccessibilityWindowInfo w : s.getWindows()) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && r.getPackageName() != null && pkg.equals(r.getPackageName().toString())) return r;
            }
            AccessibilityNodeInfo r = s.getRootInActiveWindow();
            return r != null && r.getPackageName() != null && pkg.equals(r.getPackageName().toString()) ? r : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The package of the app in front, or "". */
    static String foreground() {
        String p = AssistantAccessibilityService.foregroundPackage();
        return p == null ? "" : p;
    }

    /** The screen of {@code pkg} as a Node tree, null when that app is not in front or has nothing readable. */
    static Node read(String pkg) {
        AccessibilityNodeInfo r = rootInfo(pkg);
        if (r == null) return null;
        try {
            Node n = convert(r, 0, new int[]{ScanBudget.MAX_NODES});
            return n.children.isEmpty() && n.label().isEmpty() ? null : n;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** {@code budget[0]} = nodes still allowed: a huge screen is cut short instead of filling Jarvis's memory. */
    private static Node convert(AccessibilityNodeInfo i, int depth, int[] budget) {
        budget[0]--;
        Node n = new Node();
        boolean secret = com.example.voiceassistant.features.neverread.NodeGuard.hidden(i); // a password field: no text
        n.text = secret || i.getText() == null ? "" : clean(i.getText().toString());
        n.desc = secret || i.getContentDescription() == null ? "" : clean(i.getContentDescription().toString());
        n.cls = i.getClassName() == null ? "" : i.getClassName().toString();
        String id = i.getViewIdResourceName();
        n.id = id == null ? "" : id.substring(id.indexOf('/') + 1);
        Rect r = new Rect();
        i.getBoundsInScreen(r);
        n.left = r.left;
        n.top = r.top;
        n.right = r.right;
        n.bottom = r.bottom;
        n.clickable = i.isClickable();
        n.scrollable = i.isScrollable();
        n.editable = i.isEditable();
        n.handle = i;
        if (depth < 40) {
            for (int c = 0; c < i.getChildCount() && budget[0] > 0; c++) {
                AccessibilityNodeInfo ch = i.getChild(c);
                if (ch != null && ch.isVisibleToUser()) n.add(convert(ch, depth + 1, budget));
            }
        }
        return n;
    }

    private static String clean(String s) {
        return s.replace(' ', ' ').replace("&amp;", "&").trim();
    }

    /** A signature of what is on the screen: equal twice in a row means the results have settled. */
    static String signature(Node root) {
        if (root == null) return "";
        StringBuilder b = new StringBuilder();
        for (String t : root.texts()) b.append(t).append('\n');
        return Integer.toHexString(b.toString().hashCode()) + ":" + b.length();
    }

    static boolean tap(Node n) {
        if (n == null) return false;
        Node c = n.clickableAncestor();
        if (c == null || !(c.handle instanceof AccessibilityNodeInfo)) return false;
        try {
            return ((AccessibilityNodeInfo) c.handle).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Taps the button whose label is exactly one of the safe ones (add to cart, view cart). Refuses anything that pays. */
    static boolean tapSafe(Node button) {
        if (button == null) return false;
        String label = button.label().trim();
        if (FORBIDDEN.matcher(label).matches() || !SAFE_CLICK.matcher(label).matches()) return false;
        return tap(button);
    }

    /** The first clickable node on the screen whose text or description matches {@code label} and is safe to press. */
    static Node findSafeButton(Node root, Pattern label) {
        if (root == null) return null;
        for (Node n : root.all()) {
            String l = n.label().trim();
            if (!l.isEmpty() && label.matcher(l).matches() && SAFE_CLICK.matcher(l).matches() && !FORBIDDEN.matcher(l).matches() && n.clickableAncestor() != null) return n;
        }
        return null;
    }

    /** Types {@code text} into the first editable field (a search box). Never used on screens that ask for passwords. */
    static boolean typeInto(Node root, String text) {
        if (root == null) return false;
        for (Node n : root.all()) {
            if ((n.editable || n.cls.endsWith("EditText")) && n.handle instanceof AccessibilityNodeInfo) {
                AccessibilityNodeInfo i = (AccessibilityNodeInfo) n.handle;
                if (i.isPassword()) return false;
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                return i.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        }
        return false;
    }

    /** Scrolls the biggest scrollable list forward by one screen. */
    static boolean scrollDown(Node root) {
        if (root == null) return false;
        Node best = null;
        for (Node n : root.all()) if (n.scrollable && (best == null || n.height() * n.width() > best.height() * best.width())) best = n;
        if (best == null || !(best.handle instanceof AccessibilityNodeInfo)) return false;
        return ((AccessibilityNodeInfo) best.handle).performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
    }

    static void back() {
        AssistantAccessibilityService.goBack();
    }

    /** All text lines of a screen, for offer lines. */
    static List<String> lines(Node root) {
        return root == null ? new ArrayList<>() : root.texts();
    }
}
