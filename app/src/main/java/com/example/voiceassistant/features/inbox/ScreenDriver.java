package com.example.voiceassistant.features.inbox;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.neverread.NodeGuard;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Drives the messaging app through Jarvis's accessibility service: opens the app on its chat list,
 * reads the list's rows (scrolling a few screens), taps a chat by its name, reads the open chat's
 * bubbles (left = theirs, right = the owner's), types a reply into the message box and lets the
 * service press Send. Main thread only; every step re-checks that the right app is in front.
 * Reading never sends; {@link #typeAndSend} is called only after the user's yes.
 */
final class ScreenDriver {
    private ScreenDriver() {}

    static final long OPEN_WAIT_MS = 2500;
    private static final long STEP_MS = 800;
    private static final int MAX_SCROLLS = 3;
    private static final Pattern DM_BUTTON = Pattern.compile("(?i)^(?:direct|messenger|messages?|direct messages?|inbox|chats?)$");
    private static final Pattern TEAMS_CHAT_TAB = Pattern.compile("(?i)^(?:chat|chats)(?:,.*)?$");
    private static final Pattern SEARCH_FIELD = Pattern.compile("(?i).*\\b(?:search|ask meta ai)\\b.*");
    private static final Pattern OWN_DESC = Pattern.compile("(?i).*\\b(?:sent|read|seen|delivered)\\b[^,.]*$");

    // ------------------------------------------------------------------ opening the app

    /** The first installed package of the app, or null. */
    static String installedPackage(Context context, InboxApp app) {
        for (String p : app.packages) {
            try {
                if (context.getPackageManager().getLaunchIntentForPackage(p) != null) return p;
            } catch (RuntimeException ignored) {
                // keep looking
            }
        }
        return null;
    }

    /** Opens the app (Instagram straight on its direct messages); false when it can't be started. */
    static boolean launch(Context context, InboxApp app, String pkg) {
        try {
            if (app == InboxApp.INSTAGRAM) {
                try {
                    context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/direct/inbox/"))
                            .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return true;
                } catch (RuntimeException e) {
                    // fall back to the launcher screen
                }
            }
            Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The window of {@code pkg} in front, or null. Null for an app on the never-read list (review S8). */
    static AccessibilityNodeInfo root(String pkg) {
        AccessibilityService s = AssistantAccessibilityService.service();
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

    // ------------------------------------------------------------------ the chat list

    /**
     * Gets the app onto its chat list (backs out of an open chat; Teams' Chat tab; Instagram's
     * messages), then reads up to {@link #MAX_SCROLLS} more screens and scrolls back to the top.
     * {@code done} gets the rows, or null when the app never came up.
     */
    static void scanList(InboxApp app, String pkg, Consumer<List<RawRow>> done) {
        prepare(app, pkg, 0, () -> collect(pkg, new LinkedHashMap<>(), 0, done), () -> done.accept(null));
    }

    private static void prepare(InboxApp app, String pkg, int attempt, Runnable ready, Runnable failed) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) {
            if (attempt < 6) MainThread.get().postDelayed(() -> prepare(app, pkg, attempt + 1, ready, failed), STEP_MS);
            else failed.run();
            return;
        }
        if (attempt < 4) {
            if (app == InboxApp.TEAMS && clickFirst(root, TEAMS_CHAT_TAB, true)) {
                MainThread.get().postDelayed(() -> prepare(app, pkg, 4, ready, failed), STEP_MS);
                return;
            }
            if (app == InboxApp.INSTAGRAM && !looksLikeDmList(root) && clickFirst(root, DM_BUTTON, false)) {
                MainThread.get().postDelayed(() -> prepare(app, pkg, attempt + 2, ready, failed), STEP_MS);
                return;
            }
            // An open chat has a message box: back out to the list.
            if (!app.email && messageBox(root) != null) {
                AssistantAccessibilityService.goBack();
                MainThread.get().postDelayed(() -> prepare(app, pkg, attempt + 1, ready, failed), STEP_MS);
                return;
            }
        }
        ready.run();
    }

    private static boolean looksLikeDmList(AccessibilityNodeInfo root) {
        List<String> texts = new ArrayList<>();
        collect(root, texts, null);
        for (String t : texts) if (t.matches("(?i)messages|requests|primary|general|your note")) return true;
        return false;
    }

    private static void collect(String pkg, Map<String, RawRow> rows, int scrolls, Consumer<List<RawRow>> done) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) {
            done.accept(new ArrayList<>(rows.values()));
            return;
        }
        AccessibilityNodeInfo list = biggestList(root);
        int before = rows.size();
        for (RawRow r : rowsOf(list != null ? list : root, list != null)) rows.putIfAbsent(r.key(), r);
        boolean more = rows.size() > before && scrolls < MAX_SCROLLS && list != null
                && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        if (more) {
            MainThread.get().postDelayed(() -> collect(pkg, rows, scrolls + 1, done), STEP_MS);
            return;
        }
        scrollToTop(pkg, scrolls + 1, () -> done.accept(new ArrayList<>(rows.values())));
    }

    private static void scrollToTop(String pkg, int times, Runnable then) {
        AccessibilityNodeInfo root = root(pkg);
        AccessibilityNodeInfo list = root == null ? null : biggestList(root);
        if (times <= 0 || list == null || !list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            MainThread.get().postDelayed(then, 300);
            return;
        }
        MainThread.get().postDelayed(() -> scrollToTop(pkg, times - 1, then), 400);
    }

    // ------------------------------------------------------------------ one chat

    /**
     * Gets back to the chat list first (an open chat is backed out of), then taps the chat called
     * {@code title}, scrolling down a little to find it; {@code done} says whether it opened.
     */
    static void openChat(InboxApp app, String pkg, String title, Consumer<Boolean> done) {
        prepare(app, pkg, 0, () -> tryOpen(pkg, title, 0, done), () -> done.accept(false));
    }

    private static void tryOpen(String pkg, String title, int scrolls, Consumer<Boolean> done) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) {
            done.accept(false);
            return;
        }
        AccessibilityNodeInfo hit = findExact(root, title.replace(" (channel)", ""));
        if (hit != null) {
            AccessibilityNodeInfo clickable = hit;
            while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
            boolean ok = clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            if (ok) MainThread.get().postDelayed(() -> done.accept(true), 1500);
            else done.accept(false);
            return;
        }
        AccessibilityNodeInfo list = biggestList(root);
        if (scrolls < MAX_SCROLLS + 1 && list != null && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            MainThread.get().postDelayed(() -> tryOpen(pkg, title, scrolls + 1, done), STEP_MS);
        } else {
            done.accept(false);
        }
    }

    /** The open chat's bubbles, oldest first (whatever is on screen: the newest ones). */
    static List<RawRow> readChat(String pkg) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) return null;
        AccessibilityNodeInfo list = biggestList(root);
        return list == null ? null : rowsOf(list, true);
    }

    /** Whether the open screen names {@code title} near the top (the right chat is open). */
    static boolean showsChat(String pkg, String title) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null) return false;
        List<String> texts = new ArrayList<>();
        collect(root, texts, null);
        String want = norm(title.replace(" (channel)", ""));
        for (int i = 0; i < Math.min(10, texts.size()); i++) if (norm(texts.get(i)).equals(want)) return true;
        return false;
    }

    /**
     * Types {@code text} into the open chat's message box, checks it is there, then lets the
     * accessibility service press Send. Call only after the user's yes to this exact text.
     */
    static void typeAndSend(String pkg, String title, String text, Consumer<Boolean> done) {
        AccessibilityNodeInfo root = root(pkg);
        if (root == null || !showsChat(pkg, title)) {
            done.accept(false);
            return;
        }
        AccessibilityNodeInfo box = messageBox(root);
        if (box == null) {
            done.accept(false);
            return;
        }
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (!box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            done.accept(false);
            return;
        }
        MainThread.get().postDelayed(() -> {
            AccessibilityNodeInfo again = root(pkg);
            AccessibilityNodeInfo typed = again == null ? null : messageBox(again);
            CharSequence now = typed == null ? null : typed.getText();
            if (now == null || !norm(now.toString()).startsWith(norm(text).substring(0, Math.min(12, norm(text).length())))) {
                done.accept(false);
                return;
            }
            if (!AssistantAccessibilityService.pressSendWhenReady(pkg, ok -> MainThread.get().post(() -> done.accept(ok)))) {
                done.accept(false);
            }
        }, 500);
    }

    /** Emails: Reply in the open email, the text typed into the body, then Send once it shows. */
    static void replyToEmail(String pkg, String text, Consumer<Boolean> done) {
        AssistantAccessibilityService.replyInMailApp(pkg, text, typed -> MainThread.get().post(() -> {
            if (!typed) {
                done.accept(false);
                return;
            }
            if (!AssistantAccessibilityService.pressEmailSendWhenReady(pkg, null, text,
                    ok -> MainThread.get().post(() -> done.accept(ok)))) {
                done.accept(false);
            }
        }));
    }

    /** Whether {@code pkg} is in front with an open chat (it has a message box). */
    static boolean inChat(String pkg) {
        AccessibilityNodeInfo root = root(pkg);
        return root != null && messageBox(root) != null;
    }

    static void back() {
        AssistantAccessibilityService.goBack();
    }

    // ------------------------------------------------------------------ nodes

    /** The visible message box: the lowest editable field that isn't a search box. */
    private static AccessibilityNodeInfo messageBox(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> editable = new ArrayList<>();
        editables(root, editable);
        AccessibilityNodeInfo best = null;
        int top = -1;
        Rect b = new Rect();
        for (AccessibilityNodeInfo n : editable) {
            CharSequence hint = n.getHintText();
            CharSequence desc = n.getContentDescription();
            String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(Locale.ROOT);
            if (id.contains("search") || hint != null && SEARCH_FIELD.matcher(hint).matches()
                    || desc != null && SEARCH_FIELD.matcher(desc).matches()) continue;
            n.getBoundsInScreen(b);
            if (b.top > top) {
                top = b.top;
                best = n;
            }
        }
        return best;
    }

    private static void editables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        if (node.isEditable() && node.isVisibleToUser()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) editables(node.getChild(i), out);
    }

    /** The largest scrolling list on screen (the chat list or the messages), or null. */
    private static AccessibilityNodeInfo biggestList(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> lists = new ArrayList<>();
        scrollables(root, lists);
        AccessibilityNodeInfo best = null;
        long area = -1;
        Rect b = new Rect();
        for (AccessibilityNodeInfo n : lists) {
            n.getBoundsInScreen(b);
            long a = (long) b.width() * b.height();
            if (a > area) {
                area = a;
                best = n;
            }
        }
        return best;
    }

    private static void scrollables(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        if (node.isScrollable() && node.isVisibleToUser()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) scrollables(node.getChild(i), out);
    }

    /** Each child of the list as a row: its texts, its icons' descriptions and which side it sits on. */
    private static List<RawRow> rowsOf(AccessibilityNodeInfo list, boolean children) {
        List<RawRow> out = new ArrayList<>();
        Rect lb = new Rect();
        list.getBoundsInScreen(lb);
        int n = children ? list.getChildCount() : 1;
        for (int i = 0; i < n; i++) {
            AccessibilityNodeInfo child = children ? list.getChild(i) : list;
            if (child == null || !child.isVisibleToUser()) continue;
            List<String> texts = new ArrayList<>();
            List<String> descs = new ArrayList<>();
            Rect union = new Rect();
            collect(child, texts, descs, union);
            if (texts.isEmpty() && descs.isEmpty()) continue;
            out.add(new RawRow(texts, descs, side(lb, union, texts, descs)));
        }
        return out;
    }

    static RawRow.Side side(Rect list, Rect content, List<String> texts, List<String> descs) {
        if (content.isEmpty() || list.width() <= 0) return RawRow.Side.LEFT;
        int leftGap = content.left - list.left;
        int rightGap = list.right - content.right;
        int slack = list.width() / 12;
        if (leftGap > rightGap + slack) return RawRow.Side.RIGHT;
        if (rightGap > leftGap + slack) return RawRow.Side.LEFT;
        // A full-width cell (Telegram draws messages itself): its description says whether it was sent.
        if (texts.isEmpty() && !descs.isEmpty() && content.width() > list.width() * 0.85) {
            return OWN_DESC.matcher(descs.get(0)).matches() ? RawRow.Side.RIGHT : RawRow.Side.LEFT;
        }
        return RawRow.Side.CENTER;
    }

    private static void collect(AccessibilityNodeInfo node, List<String> texts, List<String> descs) {
        collect(node, texts, descs, null);
    }

    private static void collect(AccessibilityNodeInfo node, List<String> texts, List<String> descs, Rect union) {
        if (node == null) return;
        CharSequence t = NodeGuard.text(node); // null for a password field
        CharSequence d = NodeGuard.desc(node);
        Rect b = new Rect();
        node.getBoundsInScreen(b);
        if (t != null && t.toString().trim().length() > 0) {
            texts.add(t.toString().trim());
            if (union != null) union.union(b);
        } else if (d != null && d.toString().trim().length() > 0 && descs != null) {
            descs.add(d.toString().trim());
            if (union != null && node.getChildCount() == 0) union.union(b);
        }
        for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), texts, descs, union);
    }

    private static AccessibilityNodeInfo findExact(AccessibilityNodeInfo root, String title) {
        List<AccessibilityNodeInfo> found;
        try {
            found = root.findAccessibilityNodeInfosByText(title);
        } catch (RuntimeException e) {
            return null;
        }
        String want = norm(title);
        AccessibilityNodeInfo partial = null;
        for (AccessibilityNodeInfo n : found) {
            if (!n.isVisibleToUser() || n.isEditable()) continue;
            CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
            if (t == null) continue;
            String got = norm(t.toString());
            if (got.equals(want)) return n;
            // Telegram: the whole row is one description that starts with (or names) the chat.
            if (partial == null && (got.startsWith(want + ".") || got.startsWith("group. " + want + ".")
                    || got.startsWith("channel. " + want + "."))) partial = n;
        }
        return partial;
    }

    private static boolean clickFirst(AccessibilityNodeInfo root, Pattern label, boolean textOnly) {
        AccessibilityNodeInfo n = find(root, label, textOnly);
        if (n == null) return false;
        while (n != null && !n.isClickable()) n = n.getParent();
        return n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, Pattern label, boolean textOnly) {
        if (node == null) return null;
        CharSequence t = node.getText();
        CharSequence d = node.getContentDescription();
        if (node.isVisibleToUser() && (t != null && label.matcher(t.toString().trim()).matches()
                || !textOnly && d != null && label.matcher(d.toString().trim()).matches()
                || textOnly && t == null && d != null && label.matcher(d.toString().trim()).matches())) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo f = find(node.getChild(i), label, textOnly);
            if (f != null) return f;
        }
        return null;
    }

    private static String norm(String s) {
        return ScreenWords.clean(s).toLowerCase(Locale.ROOT);
    }
}
