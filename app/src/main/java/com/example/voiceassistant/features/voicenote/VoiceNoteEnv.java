package com.example.voiceassistant.features.voicenote;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.util.Log;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.wishes.People;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import java.io.File;
import java.util.List;

/** The real phone behind {@link VoiceNoteFlow}: speech engine, playback, sharing and clean-up. */
final class VoiceNoteEnv implements VoiceNoteFlow.Env {
    private static final String TAG = "VoiceNoteEnv";
    /** Clips older than this are leftovers (the share already copied them). */
    private static final long OLD_MS = 10 * 60_000L;

    private static MediaPlayer player;

    @Override
    public List<MessagingApps.App> apps(Context context) {
        return MessagingApps.installed(context);
    }

    @Override
    public void synth(Context context, String text, boolean tamil, JarvisVoice.Done done) {
        JarvisVoice.synthesize(context, text, tamil, done);
    }

    /** Plays the clip; {@code after} runs on the main thread when it ends (or fails). Main thread. */
    @Override
    public void play(File file, Runnable after) {
        stopPlayer();
        MediaPlayer mp = new MediaPlayer();
        Runnable[] once = {after};
        Runnable finish = () -> {
            stopPlayer();
            Runnable a = once[0];
            once[0] = null;
            if (a != null) MainThread.get().post(a);
        };
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(file.getAbsolutePath());
            mp.setOnCompletionListener(p -> finish.run());
            mp.setOnErrorListener((p, what, extra) -> {
                finish.run();
                return true;
            });
            mp.prepare();
            player = mp;
            mp.start();
        } catch (Exception e) {
            Log.w(TAG, "Could not play the voice note", e);
            mp.release();
            player = null;
            Runnable a = once[0];
            once[0] = null;
            if (a != null) a.run();
        }
    }

    private static void stopPlayer() {
        MediaPlayer mp = player;
        player = null;
        if (mp == null) return;
        try {
            mp.stop();
        } catch (IllegalStateException ignored) {
            // already finished
        }
        mp.release();
    }

    @Override
    public void send(Conversation c, MessagingApps.App app, Contact contact, File file) {
        ChatSender.sendAudio(c, app, contact, file);
    }

    @Override
    public void discard(File file) {
        stopPlayer();
        ChatSender.deleteLater(file, 0);
    }

    @Override
    public void clearOld(Context context) {
        File dir = new File(context.getApplicationContext().getCacheDir(), JarvisVoice.DIR);
        long now = System.currentTimeMillis();
        People.WORK.execute(() -> {
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File f : files) {
                // Only Jarvis's generated clips; the user's own recordings share this folder.
                if (f.getName().startsWith("jarvis_note_") && now - f.lastModified() > OLD_MS) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        });
    }
}
