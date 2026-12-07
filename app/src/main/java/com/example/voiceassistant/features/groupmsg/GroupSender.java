package com.example.voiceassistant.features.groupmsg;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.voicenote.ChatPicker;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Sends a group message the user said yes to, the quietest way that works:
 * <ol>
 *   <li>The group's own notification reply box, when one is showing (works on a locked phone).</li>
 *   <li>Otherwise (after the phone is unlocked) the app's share screen with the text: the group's
 *       row is tapped through accessibility ({@link ChatPicker}, the same code as wishes and voice
 *       notes), using the share screen's search when the group isn't in the recent list, then Send
 *       is pressed ({@link AssistantAccessibilityService#pressSendWhenReady}).</li>
 * </ol>
 * Without accessibility access the app opens with the text so the user taps the group and Send.
 * Main thread.
 */
final class GroupSender {
    private GroupSender() {}

    private static final String TAG = "GroupSender";

    static String appName(String pkg) {
        if (GroupCommand.TELEGRAM.equals(pkg)) return "Telegram";
        if (GroupCommand.WHATSAPP_BUSINESS.equals(pkg)) return "WhatsApp Business";
        return "WhatsApp";
    }

    static void send(Conversation c, GroupMatcher.Group group, String text) {
        Context ctx = c.context();
        String pkg = group.app.isEmpty() ? GroupCommand.WHATSAPP : group.app;
        String app = appName(pkg);
        if (replyToNotification(ctx, pkg, group.title, text)) {
            c.say(c.t(group.title + " குழுவுக்கு அனுப்பினேன்.", "Sent to " + group.title + "."), false, null);
            return;
        }
        ScreenGate.whenUnlocked(c, app, () -> share(c, pkg, app, group.title, text));
    }

    /** Through the newest notification of that group with a reply box. */
    static boolean replyToNotification(Context ctx, String pkg, String title, String text) {
        if (!NotificationReaderService.isEnabled(ctx)) return false;
        String want = GroupMatcher.norm(title);
        NotificationReaderService.Item best = null;
        for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
            if (!pkg.equals(item.packageName) || !item.canReply()) continue;
            String live = GroupBook.liveTitle(item);
            if (live == null || !GroupMatcher.norm(live).equals(want)) continue;
            if (best == null || item.time >= best.time) best = item;
        }
        if (best == null) return false;
        try {
            return NotificationReaderService.reply(ctx, best, text);
        } catch (RuntimeException e) {
            Log.w(TAG, "Notification reply failed", e);
            return false;
        }
    }

    private static void share(Conversation c, String pkg, String app, String title, String text) {
        Context ctx = c.context();
        try {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            c.reply(c.t(app + " திறக்க முடியவில்லை.", "Sorry, I couldn't open " + app + "."));
            return;
        }
        if (!AssistantAccessibilityService.isRunning()) {
            c.say(c.t(app + " திறந்துள்ளது. " + title + " குழுவைத் தேர்ந்தெடுத்து அனுப்புங்கள்.",
                    app + " is open with your message. Tap " + title + " and then send. To let me do that for you, "
                            + "turn on Jarvis under Accessibility in Settings."), false, null);
            return;
        }
        c.progress(c.t(title + " குழுவைத் தேடுகிறேன்...", "Finding " + title + "..."), null);
        List<String> names = Collections.singletonList(title);
        ChatPicker.pick(pkg, names, picked -> {
            if (picked) {
                pressSend(c, pkg, title);
                return;
            }
            searchFor(pkg, title, typed -> {
                if (!typed) {
                    notFound(c, app, title);
                    return;
                }
                ChatPicker.pick(pkg, names, again -> {
                    if (again) pressSend(c, pkg, title);
                    else notFound(c, app, title);
                });
            });
        });
    }

    private static void notFound(Conversation c, String app, String title) {
        c.say(c.t(title + " குழு " + app + " பட்டியலில் கிடைக்கவில்லை. நீங்களே தேர்ந்தெடுத்து அனுப்புங்கள்.",
                "I couldn't find " + title + " in " + app + "'s list. Please pick it and tap send."), false, null);
    }

    private static void pressSend(Conversation c, String pkg, String title) {
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(pkg, sent -> c.say(sent
                        ? c.t(title + " குழுவுக்கு அனுப்பினேன்.", "Done, it's sent to " + title + ".")
                        : c.t("அனுப்பு பட்டன் கிடைக்கவில்லை, நீங்களே அழுத்துங்கள்.", "I couldn't find the send button. Please tap it."),
                false, null));
        if (!armed) {
            c.say(c.t("செய்தி தயார், அனுப்பு பட்டனை அழுத்துங்கள்.", "Your message is ready. Please tap send."), false, null);
        }
    }

    // ------------------------------------------------------------------ the share screen's search

    interface Typed {
        void done(boolean ok);
    }

    /** Opens the share screen's search and types the group's name, so its row shows. */
    private static void searchFor(String pkg, String title, Typed done) {
        MainThread.get().postDelayed(() -> {
            AccessibilityNodeInfo root = root(pkg);
            if (root == null) {
                done.done(false);
                return;
            }
            if (findEditable(root) != null) {
                typeThen(pkg, title, done);
                return;
            }
            AccessibilityNodeInfo search = findSearchButton(root);
            if (search == null || !search.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                done.done(false);
                return;
            }
            // The search field slides in.
            MainThread.get().postDelayed(() -> typeThen(pkg, title, done), 600);
        }, 300);
    }

    private static void typeThen(String pkg, String title, Typed done) {
        boolean ok = false;
        try {
            AccessibilityNodeInfo root = root(pkg);
            AccessibilityNodeInfo box = root == null ? null : findEditable(root);
            if (box != null) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, title);
                ok = box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Search failed", e);
        }
        boolean result = ok;
        // Let the filtered list show before looking for the row.
        MainThread.get().postDelayed(() -> done.done(result), 900);
    }

    private static AccessibilityNodeInfo root(String pkg) {
        AccessibilityService svc = AssistantAccessibilityService.service();
        AccessibilityNodeInfo root = svc == null ? null : svc.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) return null;
        return root;
    }

    private static AccessibilityNodeInfo findSearchButton(AccessibilityNodeInfo node) {
        if (node == null) return null;
        CharSequence d = node.getContentDescription();
        if (d != null && d.toString().toLowerCase(Locale.ROOT).contains("search")) {
            AccessibilityNodeInfo t = node;
            while (t != null && !t.isClickable()) t = t.getParent();
            if (t != null) return t;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo f = findSearchButton(node.getChild(i));
            if (f != null) return f;
        }
        return null;
    }

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo f = findEditable(node.getChild(i));
            if (f != null) return f;
        }
        return null;
    }
}
