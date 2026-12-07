package com.example.voiceassistant.features.autoreply;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sends one approved message in Telegram through accessibility. Telegram has no "open this chat
 * with this text" link, so: open the person's chat by phone number (tg://resolve?phone=), wait
 * until the screen really shows THEIR chat (name in the title and a message box), type the text and
 * press Send, then go back home. If the chat can't be confirmed nothing is typed (FAILED), so a
 * message never lands in the wrong chat. Main thread only.
 */
final class TelegramDriver {
    private static final String TAG = "TelegramDriver";
    static final String PKG = "org.telegram.messenger";
    private static final long POLL_MS = 500;
    private static final long GIVE_UP_MS = 9_000;

    private TelegramDriver() {}

    static void drive(Context context, String number, String chatName, String text, MessageSender.Done done) {
        String phone = internationalDigits(number, "91");
        if (phone.length() < 8) {
            done.done(MessageSender.Outcome.FAILED, "no_number");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=" + phone))
                    .setPackage(PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "Telegram did not open", e);
            done.done(MessageSender.Outcome.FAILED, "open_failed");
            return;
        }
        Handler h = new Handler(Looper.getMainLooper());
        long giveUp = System.currentTimeMillis() + GIVE_UP_MS;
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                AccessibilityService svc = AssistantAccessibilityService.service();
                AccessibilityNodeInfo root = svc == null ? null : svc.getRootInActiveWindow();
                boolean telegram = root != null && root.getPackageName() != null && PKG.equals(root.getPackageName().toString());
                AccessibilityNodeInfo box = telegram ? findEditable(root) : null;
                if (telegram && box != null && titleMatches(texts(root), chatName)) {
                    typeAndSend(box, text, done);
                    return;
                }
                if (System.currentTimeMillis() < giveUp) {
                    h.postDelayed(this, POLL_MS);
                    return;
                }
                AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
                done.done(MessageSender.Outcome.FAILED, "chat_not_confirmed");
            }
        }, 1200);
    }

    private static void typeAndSend(AccessibilityNodeInfo box, String text, MessageSender.Done done) {
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        if (!box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            done.done(MessageSender.Outcome.FAILED, "could_not_type");
            return;
        }
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(PKG, ok -> {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            done.done(ok ? MessageSender.Outcome.SENT : MessageSender.Outcome.FAILED, ok ? "app" : "send_button_not_found");
        });
        if (!armed) {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            done.done(MessageSender.Outcome.FAILED, "no_accessibility");
        }
    }

    // ---------------------------------------------------------------- pure helpers (tested)

    /** "098765 43210" -> "919876543210"; "+44 7700 900123" -> "447700900123". */
    static String internationalDigits(String phone, String countryCode) {
        if (phone == null) return "";
        String d = phone.replaceAll("[^0-9+]", "");
        if (d.startsWith("+")) return d.substring(1).replace("+", "");
        if (d.startsWith("00")) return d.substring(2);
        if (d.startsWith("0")) d = d.substring(1);
        return d.length() == 10 ? countryCode + d : d;
    }

    /**
     * Whether the chat on screen is this person's: a short line (the chat title) equals their name,
     * or starts with it ("Ravi Kumar" for "Ravi"). Long lines are messages and don't count.
     */
    static boolean titleMatches(List<String> screen, String chatName) {
        String want = AutoReplySession.norm(chatName);
        if (want.isEmpty() || screen == null) return false;
        for (String line : screen) {
            String s = AutoReplySession.norm(line);
            if (s.isEmpty() || s.length() > 40) continue;
            if (s.equals(want) || s.startsWith(want + " ") || (want.startsWith(s + " ") && s.length() >= 3)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- nodes

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo f = findEditable(node.getChild(i));
            if (f != null) return f;
        }
        return null;
    }

    private static List<String> texts(AccessibilityNodeInfo root) {
        List<String> out = new ArrayList<>();
        collect(root, out, 0);
        return out;
    }

    private static void collect(AccessibilityNodeInfo node, List<String> out, int depth) {
        if (node == null || depth > 30 || out.size() > 200) return;
        if (!node.isEditable() && !com.example.voiceassistant.features.neverread.NodeGuard.hidden(node)) {
            CharSequence t = node.getText();
            if (t != null && t.length() > 0) out.add(t.toString().toLowerCase(Locale.ROOT));
            CharSequence d = node.getContentDescription();
            if (d != null && d.length() > 0 && d.length() <= 40) out.add(d.toString().toLowerCase(Locale.ROOT));
        }
        for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), out, depth + 1);
    }
}
