package com.example.voiceassistant.features.companion.wadelete;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Looper;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deletes WhatsApp / WhatsApp Business chats or specific messages on the phone by driving the
 * screen through Jarvis's accessibility service. The caller has already got a live spoken yes.
 * Messages are deleted "for me" only; never "for everyone", never Clear chat / Block / Report.
 * The callback runs on the main thread and says honestly what was and was not deleted. Never throws.
 */
public final class WaDelete {
    private WaDelete() {}

    public interface Callback {
        void done(int deleted, List<String> failed, String spokenSummary);
    }

    public static final int MAX_ITEMS = 20;
    static final String PKG = "com.whatsapp";
    static final String PKG_BUSINESS = "com.whatsapp.w4b";

    private static volatile boolean busy;

    /**
     * Batch 15 (D6): pressing WhatsApp's delete is OFF until it passes a phone test. "turn on whatsapp delete" switches it on.
     * Store "wadelete", key "on". No older key existed, so every install starts off; nothing an owner chose is lost.
     */
    static final String STORE = "wadelete";
    static final String KEY_ON = "on";

    public static boolean enabled(Context ctx) {
        try {
            return ctx != null && JsonStore.of(ctx.getApplicationContext(), STORE).flag(KEY_ON, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void setEnabled(Context ctx, boolean on) {
        try {
            JsonStore.of(ctx.getApplicationContext(), STORE).put(KEY_ON, on);
        } catch (RuntimeException ignored) {
            // stays as it was
        }
    }

    /** The one honest sentence while it is off. */
    public static String offLine(boolean ta) {
        return ta ? "வாட்ஸ்அப்பில் நீக்குவது போனில் சோதிக்கப்படும் வரை அணைந்திருக்கிறது; இயக்க \"turn on whatsapp delete\" என்று சொல்லுங்கள்."
                : "WhatsApp delete is off until it passes a phone test; say \"turn on whatsapp delete\" to switch it on.";
    }

    public static void deleteChats(Context ctx, List<String> chatTitles, boolean business, Callback cb) {
        try {
            List<String> titles = clean(chatTitles);
            List<String> extra = overflow(titles);
            List<String> run = titles.subList(0, Math.min(MAX_ITEMS, titles.size()));
            begin(ctx, run, extra, business, cb, false, null);
        } catch (RuntimeException e) {
            fallback(cb, chatTitles);
        }
    }

    public static void deleteMessages(Context ctx, String chatTitle, List<String> messageTexts, boolean business, Callback cb) {
        try {
            List<String> texts = cleanKeepingDuplicates(messageTexts);
            List<String> extra = overflow(texts);
            List<String> run = texts.subList(0, Math.min(MAX_ITEMS, texts.size()));
            if (chatTitle == null || chatTitle.trim().isEmpty()) {
                reply(cb, 0, new ArrayList<>(texts), "I do not know which chat those messages are in.");
                return;
            }
            begin(ctx, run, extra, business, cb, true, chatTitle.trim());
        } catch (RuntimeException e) {
            fallback(cb, messageTexts);
        }
    }

    private static void begin(Context ctx, List<String> run, List<String> extra, boolean business, Callback cb,
                              boolean messages, String chat) {
        List<String> all = new ArrayList<>(run);
        all.addAll(extra);
        if (run.isEmpty()) {
            reply(cb, 0, all, "There was nothing to delete.");
            return;
        }
        if (!enabled(ctx)) {
            reply(cb, 0, all, offLine(false));
            return;
        }
        if (ctx == null || !AssistantAccessibilityService.isRunning()) {
            reply(cb, 0, all, "Screen reading is off, so I cannot delete in WhatsApp. Turn Jarvis on in accessibility settings.");
            return;
        }
        if (isLocked(ctx)) {
            reply(cb, 0, all, "The phone is locked. Unlock it and ask me again.");
            return;
        }
        if (busy) {
            reply(cb, 0, all, "I am already deleting something in WhatsApp. Try again in a minute.");
            return;
        }
        busy = true;
        final List<String> toRun = new ArrayList<>(run);
        final String pkg = business ? PKG_BUSINESS : PKG;
        MainThread.get().post(() -> {
            try {
                Flow.Done done = (deleted, failed, note) -> {
                    busy = false;
                    List<String> f = new ArrayList<>(failed);
                    f.addAll(extra);
                    String say = extra.isEmpty() ? note : note + " I only do " + MAX_ITEMS + " at a time, so " + extra.size() + " more were left.";
                    reply(cb, deleted, f, say);
                };
                Flow flow = messages
                        ? Flow.messages(new AndroidEnv(ctx, pkg), chat, toRun, done)
                        : Flow.chats(new AndroidEnv(ctx, pkg), toRun, done);
                flow.start();
            } catch (RuntimeException e) {
                busy = false;
                reply(cb, 0, all, "Something went wrong opening WhatsApp.");
            }
        });
    }

    private static boolean isLocked(Context ctx) {
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Trimmed, non-empty, no duplicates (case-insensitive), order kept. */
    static List<String> clean(List<String> in) {
        Map<String, String> seen = new LinkedHashMap<>();
        if (in != null) {
            for (String s : in) {
                if (s == null) continue;
                String t = s.trim();
                if (t.isEmpty()) continue;
                seen.putIfAbsent(WaLabels.norm(t), t);
            }
        }
        return new ArrayList<>(seen.values());
    }

    /** Trimmed, non-empty; the same message text twice means two bubbles, so duplicates stay. */
    static List<String> cleanKeepingDuplicates(List<String> in) {
        List<String> out = new ArrayList<>();
        if (in != null) {
            for (String s : in) {
                if (s != null && !s.trim().isEmpty()) out.add(s.trim());
            }
        }
        return out;
    }

    /** Items past the per-call limit. */
    static List<String> overflow(List<String> items) {
        return items.size() <= MAX_ITEMS ? new ArrayList<>() : new ArrayList<>(items.subList(MAX_ITEMS, items.size()));
    }

    private static void fallback(Callback cb, List<String> items) {
        reply(cb, 0, items == null ? new ArrayList<>() : new ArrayList<>(items), "Something went wrong, nothing was deleted.");
    }

    private static void reply(Callback cb, int deleted, List<String> failed, String say) {
        if (cb == null) return;
        Runnable r = () -> {
            try {
                cb.done(deleted, failed, say);
            } catch (RuntimeException ignored) {
                // the caller's problem
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else MainThread.get().post(r);
    }
}
