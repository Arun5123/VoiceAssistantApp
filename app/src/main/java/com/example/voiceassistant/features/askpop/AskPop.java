package com.example.voiceassistant.features.askpop;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Batch 14b: a question Jarvis asked that nobody answered becomes ONE notification ("Jarvis asked: ..."); tapping it opens
 * {@link AskPopActivity}, a dialog-themed Activity (never an overlay window: overlays make payment apps refuse) with the options as
 * buttons. A tap is delivered to the {@link Handler} registered for the question's owner, the same way a spoken answer reaches its
 * owner. Safety (see {@link AskRules}): a confirm with an outside effect (send, delete, call, pay, share) shows its full read-back,
 * works only on an unlocked phone, and a tap is the fresh yes only for that same question and only within 10 minutes.
 * <p>
 * Contract for other features: {@code AskPop.post(ctx, new AskPop.Question(...))} and {@code AskPop.register(owner, handler)}
 * (register at app start: the process may have been restarted by the time the notification is tapped).
 */
public final class AskPop {
    private AskPop() {}

    private static final String TAG = "AskPop";
    public static final String CHANNEL = "askpop_questions";

    /** One question for the pop-up. */
    public static final class Question {
        public final String id, owner, text, readBack;
        public final List<String> options;
        public final boolean freeText, outsideEffect;
        public final long expiresAt;
        /** Notification and pop-up title; default "Jarvis asked: ...". */
        public final String title;
        /** A newer question of the same slot replaces this one (default: the owner). */
        public final String slot;
        /** Opaque text for the owner (a phone number, a stage). */
        public final String extra;

        public Question(String id, String owner, String text, List<String> options, boolean freeText, boolean outsideEffect,
                String readBack, long expiresAt) {
            this(id, owner, text, options, freeText, outsideEffect, readBack, expiresAt, "", owner, "");
        }

        Question(String id, String owner, String text, List<String> options, boolean freeText, boolean outsideEffect,
                String readBack, long expiresAt, String title, String slot, String extra) {
            this.id = id == null ? "" : id;
            this.owner = owner == null ? "" : owner;
            this.text = text == null ? "" : text;
            this.options = options == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(options));
            this.freeText = freeText;
            this.outsideEffect = outsideEffect;
            this.readBack = readBack == null ? "" : readBack;
            this.expiresAt = expiresAt;
            this.title = title == null ? "" : title;
            this.slot = slot == null || slot.isEmpty() ? this.owner : slot;
            this.extra = extra == null ? "" : extra;
        }

        public Question withTitle(String t) {
            return new Question(id, owner, text, options, freeText, outsideEffect, readBack, expiresAt, t, slot, extra);
        }

        public Question withSlot(String s) {
            return new Question(id, owner, text, options, freeText, outsideEffect, readBack, expiresAt, title, s, extra);
        }

        public Question withExtra(String e) {
            return new Question(id, owner, text, options, freeText, outsideEffect, readBack, expiresAt, title, slot, e);
        }

        Question withExpiry(long e) {
            return new Question(id, owner, text, options, freeText, outsideEffect, readBack, e, title, slot, extra);
        }
    }

    /** What the owner gets: the option tapped (or the typed words) in the form a spoken answer would have had. */
    public static final class Answer {
        public final String questionId, owner;
        /** "yes", "no", the choice in lower case, or the typed words. */
        public final String text;
        /** Index in the question's options, or -1 for typed words. */
        public final int optionIndex;

        public Answer(String questionId, String owner, String text, int optionIndex) {
            this.questionId = questionId;
            this.owner = owner;
            this.text = text;
            this.optionIndex = optionIndex;
        }
    }

    /** Takes an answer for its owner's question; true when it was used. Main thread. */
    public interface Handler {
        boolean onAnswer(Context context, Question question, Answer answer);
    }

    /** The outcome of a tap. */
    public static final class Result {
        public final AskRules.Verdict verdict;
        public final String message;
        /** A follow-up question the owner asked while taking the answer, to show in the same pop-up; or null. */
        public final Question follow;

        Result(AskRules.Verdict verdict, String message, Question follow) {
            this.verdict = verdict;
            this.message = message;
            this.follow = follow;
        }

        public boolean done() { return verdict == AskRules.Verdict.ALLOW; }
    }

    private static final Map<String, Handler> HANDLERS = new ConcurrentHashMap<>();
    private static final AskBook BOOK = new AskBook();
    private static volatile Question followUp;
    private static volatile boolean delivering;

    /** One handler per owner; registering again replaces it. */
    public static void register(String owner, Handler handler) {
        if (owner == null || handler == null) return;
        HANDLERS.put(owner, handler);
    }

    public static boolean hasHandler(String owner) {
        return owner != null && HANDLERS.containsKey(owner);
    }

    // ------------------------------------------------------------------ posting

    /**
     * Posts the question as one notification (no second one for the same id; a newer question of the same slot replaces the older).
     * While an owner is taking an answer, a question it asks is not posted but returned to the open pop-up. Returns true when posted.
     */
    public static boolean post(Context context, Question q) {
        try {
            if (context == null || q == null || q.id.isEmpty() || q.owner.isEmpty() || q.text.isEmpty()) return false;
            long now = System.currentTimeMillis();
            Question fixed = q.withExpiry(AskRules.clampExpiry(q.outsideEffect, q.expiresAt, now));
            if (!BOOK.firstPost(fixed.id)) return false;
            if (delivering) {
                followUp = fixed;
                return true;
            }
            Context app = context.getApplicationContext();
            String old = BOOK.supersede(fixed.slot, fixed.id);
            if (old != null) cancel(app, old);
            return notifyQuestion(app, fixed);
        } catch (RuntimeException e) {
            Log.w(TAG, "post failed", e);
            return false;
        }
    }

    /** Whether the phone is locked right now (the keyguard is showing). */
    public static boolean isLocked(Context context) {
        try {
            KeyguardManager km = context.getSystemService(KeyguardManager.class);
            return km != null && km.isKeyguardLocked();
        } catch (RuntimeException e) {
            return true;
        }
    }

    static int notificationId(String id) {
        return 0x5A000000 | (id.hashCode() & 0xFFFFFF);
    }

    private static void cancel(Context app, String id) {
        try {
            NotificationManagerCompat.from(app).cancel(notificationId(id));
        } catch (RuntimeException ignored) {
            // nothing to dismiss
        }
    }

    static Intent intentFor(Context context, Question q) {
        Intent i = new Intent(context, AskPopActivity.class);
        i.setData(Uri.parse("askpop://question/" + Uri.encode(q.id)));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_HISTORY);
        i.putExtra("id", q.id).putExtra("owner", q.owner).putExtra("text", q.text).putExtra("readBack", q.readBack)
                .putExtra("freeText", q.freeText).putExtra("outside", q.outsideEffect).putExtra("expires", q.expiresAt)
                .putExtra("title", q.title).putExtra("slot", q.slot).putExtra("extra", q.extra)
                .putStringArrayListExtra("options", new ArrayList<>(q.options));
        return i;
    }

    static Question fromIntent(Intent i) {
        if (i == null || i.getStringExtra("id") == null) return null;
        List<String> options = i.getStringArrayListExtra("options");
        return new Question(i.getStringExtra("id"), i.getStringExtra("owner"), i.getStringExtra("text"), options,
                i.getBooleanExtra("freeText", false), i.getBooleanExtra("outside", false), i.getStringExtra("readBack"),
                i.getLongExtra("expires", 0), i.getStringExtra("title"), i.getStringExtra("slot"), i.getStringExtra("extra"));
    }

    private static boolean notifyQuestion(Context app, Question q) {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        boolean tamil = Jarvis.tamil(app);
        ensureChannel(app);
        String title = q.title.isEmpty() ? AskLines.notificationTitle(q.text, tamil) : q.title;
        PendingIntent open = PendingIntent.getActivity(app, notificationId(q.id), intentFor(app, q),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        // The lock screen never shows the question (it can hold message text or money).
        android.app.Notification hidden = new NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(tamil ? "Jarvis ஒரு கேள்வி கேட்டது" : "Jarvis has a question").build();
        try {
            NotificationManagerCompat.from(app).notify(notificationId(q.id), new NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title)
                    .setContentText(q.text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(q.text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(hidden)
                    .setTimeoutAfter(Math.max(60_000L, q.expiresAt - System.currentTimeMillis()))
                    .build());
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * A plain notification on the questions channel whose tap runs {@code tap} (an Activity intent); for owners that must hand the
     * user a screen a background app may not open itself (the system "add contact" form). Quietly skipped without permission.
     */
    public static void notifyTap(Context context, int id, String title, String text, Intent tap) {
        try {
            Context app = context.getApplicationContext();
            if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
            ensureChannel(app);
            tap.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent open = PendingIntent.getActivity(app, id, tap, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationManagerCompat.from(app).notify(id, new NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title).setContentText(text).setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open).setAutoCancel(true).build());
        } catch (RuntimeException e) {
            Log.w(TAG, "notifyTap failed", e);
        }
    }

    private static void ensureChannel(Context app) {
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean tamil = Jarvis.tamil(app);
            NotificationChannel ch = new NotificationChannel(CHANNEL, tamil ? "Jarvis கேள்விகள்" : "Jarvis questions",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Questions Jarvis asked that were not answered. Tap to answer with buttons.");
            nm.createNotificationChannel(ch);
        }
    }

    // ------------------------------------------------------------------ answering

    /**
     * Delivers a tap (or typed words) to the owner after the safety checks. Main thread. The owner's handler runs inside; a question it
     * posts meanwhile comes back in {@link Result#follow}.
     */
    public static Result answer(Context context, Question q, String optionOrText) {
        boolean tamil = Jarvis.tamil(context);
        try {
            long now = System.currentTimeMillis();
            boolean locked = isLocked(context);
            AskRules.Verdict v = AskRules.check(q, q == null ? AskRules.Status.OPEN : BOOK.status(q.id), now, locked, optionOrText);
            if (v != AskRules.Verdict.ALLOW) return new Result(v, AskRules.message(v, tamil), null);
            Handler h = HANDLERS.get(q.owner);
            if (h == null) return new Result(AskRules.Verdict.STALE, AskRules.message(AskRules.Verdict.STALE, tamil), null);
            int idx = AskRules.optionIndex(q.options, optionOrText);
            String words = idx >= 0 ? AskRules.spokenForm(q.options.get(idx)) : optionOrText.trim();
            BOOK.markAnswered(q.id);
            cancel(context.getApplicationContext(), q.id);
            followUp = null;
            delivering = true;
            boolean used;
            try {
                used = h.onAnswer(context.getApplicationContext(), q, new Answer(q.id, q.owner, words, idx));
            } finally {
                delivering = false;
            }
            Question follow = followUp;
            followUp = null;
            if (!used) return new Result(AskRules.Verdict.STALE, AskRules.message(AskRules.Verdict.STALE, tamil), null);
            return new Result(AskRules.Verdict.ALLOW, "", follow);
        } catch (RuntimeException e) {
            Log.w(TAG, "answer failed", e);
            delivering = false;
            return new Result(AskRules.Verdict.STALE, AskRules.message(AskRules.Verdict.STALE, tamil), null);
        }
    }

    /** Marks a question as no longer open (its owner got the answer another way, by voice). */
    public static void forget(Context context, String id) {
        if (id == null) return;
        BOOK.markAnswered(id);
        if (context != null) cancel(context.getApplicationContext(), id);
    }
}
