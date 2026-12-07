package com.example.voiceassistant.features.wishes;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.voicenote.ChatSender;
import com.example.voiceassistant.features.voicenote.VoiceNoteFlow;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** The real phone behind {@link WishFlow}. */
final class WishEnv implements WishFlow.Env {
    private static final String TAG = "WishEnv";
    /** A hung model must not leave the user waiting: fall back to the written wishes. */
    private static final long AI_TIMEOUT_MS = 40_000;

    @Override
    public List<MessagingApps.App> apps(Context context) {
        return MessagingApps.installed(context);
    }

    @Override
    public boolean aiReady(Context context) {
        try {
            return LocalAi.isReady(context);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public void aiDraft(Context context, Occasion occasion, Target target, boolean tamil, Consumer<String> done) {
        AtomicBoolean finished = new AtomicBoolean();
        MainThread.get().postDelayed(() -> {
            if (finished.compareAndSet(false, true)) done.accept(null);
        }, AI_TIMEOUT_MS);
        new Thread(() -> {
            String text = null;
            try {
                text = Jarvis.ai(context, WishWriter.AI_SYSTEM, WishWriter.aiPrompt(occasion, target.recipient(tamil), target.relation));
            } catch (RuntimeException | LinkageError e) {
                Log.w(TAG, "AI wish failed", e);
            }
            String result = text;
            MainThread.get().post(() -> {
                if (finished.compareAndSet(false, true)) done.accept(result);
            });
        }, "wish-ai").start();
    }

    @Override
    public void send(Conversation c, MessagingApps.App app, Contact contact, String text) {
        ChatSender.sendText(c, app, contact, text);
    }

    @Override
    public void voiceNote(Conversation c, Target target, String text, boolean tamil, MessagingApps.App app) {
        VoiceNoteFlow.fromText(c, target, text, tamil, app);
    }
}
