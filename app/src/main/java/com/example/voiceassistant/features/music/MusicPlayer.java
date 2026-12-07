package com.example.voiceassistant.features.music;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Plays songs from the phone, one MediaPlayer for the whole process, the same shape as the radio
 * player: no extra foreground service (the assistant's service keeps the process alive), audio focus,
 * an ongoing notification with Pause / Next / Stop, and the wake word paused while music plays.
 * Main thread only.
 */
public final class MusicPlayer {
    private static final String TAG = "MusicPlayer";
    static final int NOTIFICATION_ID = 7342;
    private static final float DUCK_VOLUME = 0.2f;
    private static final long DUCK_POLL_MS = 500;
    /** Songs that fail in a row before giving up. */
    private static final int MAX_FAILURES = 3;

    public enum Status { IDLE, PLAYING, PAUSED }

    private static MusicPlayer instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Context app;
    private MediaPlayer player;
    private AudioFocusRequest focusRequest;
    private Status status = Status.IDLE;
    private List<MusicTrack> queue = new ArrayList<>();
    private int index;
    private int failures;
    private String label = "";
    private boolean ducked;
    private boolean focusDucked;
    private boolean pausedByFocusLoss;
    private boolean listeningSuspended;
    /** Bumped on every new song so late callbacks from an old MediaPlayer are ignored. */
    private int generation;
    /** The queue in the order it was asked for; {@link #queue} is this or a shuffled copy. */
    private List<MusicTrack> original = new ArrayList<>();
    private boolean shuffleOn;
    private int repeat = FxState.REPEAT_OFF;
    private FxState fx;
    private final MusicFx fxEngine = new MusicFx();
    private final MusicSession mediaSession = new MusicSession();
    private MusicApi.SourceResolver resolver;
    private final List<MusicApi.Listener> listeners = new ArrayList<>();
    private final Random random = new Random();
    /** True once the current MediaPlayer is prepared (position and seek are valid). */
    private boolean prepared;
    private long pendingSeekMs;

    private MusicPlayer() {}

    public static synchronized MusicPlayer get() {
        if (instance == null) instance = new MusicPlayer();
        return instance;
    }

    /** True while a song is playing or paused: then "pause", "next" and "stop" mean this player. */
    public static boolean isActive() {
        MusicPlayer p = instance;
        return p != null && p.status != Status.IDLE;
    }

    public Status status() {
        return status;
    }

    /** The song playing now (or paused), or null. */
    public MusicTrack current() {
        return status == Status.IDLE || index >= queue.size() ? null : queue.get(index);
    }

    /** Starts the list from its first song. {@code label} names the request (the mood or search words). */
    public void play(Context ctx, List<MusicTrack> list, String label) {
        playAt(ctx, list, 0, false, label);
    }

    /** Starts the list at {@code start}; with {@code shuffle} that song plays first and the rest follow in random order. */
    public void playAt(Context ctx, List<MusicTrack> list, int start, boolean shuffle, String label) {
        if (ctx == null || list == null || list.isEmpty()) return;
        app = ctx.getApplicationContext();
        original = new ArrayList<>(list);
        int first = start < 0 || start >= list.size() ? 0 : start;
        shuffleOn = shuffle;
        if (shuffle) {
            queue = MusicQueue.shuffled(original, first, random);
            first = 0;
        } else {
            queue = new ArrayList<>(original);
        }
        this.label = label == null ? "" : label;
        failures = 0;
        pendingSeekMs = 0;
        open(first, 0, false);
    }

    public void pause() {
        if (status != Status.PLAYING || player == null) return;
        try {
            player.pause();
        } catch (IllegalStateException ignored) {
            // Still preparing: the prepared listener checks the status before it starts.
        }
        status = Status.PAUSED;
        releaseSuspension();
        notifyState();
    }

    /** Resumes a paused song. False when there is nothing paused. */
    public boolean resume() {
        if (status != Status.PAUSED || app == null) return false;
        if (player == null) {
            open(index, 0, false);
            return true;
        }
        try {
            if (!prepared) throw new IllegalStateException("still preparing");
            FxState f = fx(app);
            if (f.speed != 1f || f.pitchSemitones != 0f) MusicFx.applyParams(player, f);
            player.start();
        } catch (IllegalStateException e) {
            // The player was released or never prepared: reopen the same song.
            open(index, position(), false);
            return true;
        }
        status = Status.PLAYING;
        suspendForPlayback();
        applyVolume();
        notifyState();
        handler.postDelayed(duckPoll, DUCK_POLL_MS);
        return true;
    }

    /** Next or previous song; the queue wraps around. */
    public void next(boolean forward) {
        if (queue.isEmpty() || app == null) return;
        index = MusicQueue.next(index, queue.size(), repeat, forward, false);
        failures = 0;
        open(index, 0, false);
    }

    /** A song finished by itself: repeat-one replays it, repeat-off ends after the last one. */
    private void onCompleted() {
        int n = MusicQueue.next(index, queue.size(), repeat, true, true);
        if (n < 0) {
            stop();
            return;
        }
        index = n;
        open(n, 0, false);
    }

    public void seekTo(long ms) {
        if (player == null || status == Status.IDLE) return;
        long target = Math.max(0, ms);
        MusicTrack t = current();
        if (t != null && t.durationMs > 0) target = Math.min(target, Math.max(0, t.durationMs - 500));
        if (!prepared) {
            pendingSeekMs = target;
            return;
        }
        try {
            player.seekTo((int) target);
        } catch (IllegalStateException ignored) {
            // Released meanwhile.
        }
        notifyState();
    }

    /** Playback position of the current song in milliseconds. */
    public long position() {
        if (player == null || status == Status.IDLE) return 0;
        if (!prepared) return pendingSeekMs;
        try {
            return player.getCurrentPosition();
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    public long duration() {
        if (player != null && prepared) {
            try {
                int d = player.getDuration();
                if (d > 0) return d;
            } catch (IllegalStateException ignored) {
                // Released meanwhile.
            }
        }
        MusicTrack t = current();
        return t == null ? 0 : t.durationMs;
    }

    public int audioSessionId() {
        if (player == null || status == Status.IDLE) return 0;
        try {
            return player.getAudioSessionId();
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    public List<MusicTrack> queue() {
        return new ArrayList<>(queue);
    }

    public int queueIndex() {
        return status == Status.IDLE ? -1 : index;
    }

    public String label() {
        return label;
    }

    public boolean shuffle() {
        return shuffleOn;
    }

    /** Turning shuffle on or off keeps the song playing and reorders the rest. */
    public void setShuffle(boolean on) {
        if (on == shuffleOn) return;
        shuffleOn = on;
        MusicTrack cur = current();
        if (cur != null && !queue.isEmpty()) {
            if (on) {
                queue = MusicQueue.shuffled(queue, index, random);
                index = 0;
            } else {
                int at = original.indexOf(cur);
                queue = new ArrayList<>(original);
                index = at < 0 ? 0 : at;
            }
        }
        notifyState();
    }

    public int repeat() {
        return repeat;
    }

    public void setRepeat(int mode) {
        repeat = mode < FxState.REPEAT_OFF || mode > FxState.REPEAT_ONE ? FxState.REPEAT_OFF : mode;
        notifyState();
    }

    public void setResolver(MusicApi.SourceResolver r) {
        resolver = r;
    }

    public boolean hasResolver() {
        return resolver != null;
    }

    public void addListener(MusicApi.Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(MusicApi.Listener l) {
        listeners.remove(l);
    }

    /** Current sound settings, loaded once from the saved copy. */
    public synchronized FxState fx(Context ctx) {
        if (fx == null) {
            Context c = ctx != null ? ctx : app;
            String saved = "";
            if (c != null) {
                try {
                    saved = JsonStore.of(c.getApplicationContext(), "music").string("fx", "");
                } catch (RuntimeException e) {
                    Log.w(TAG, "Could not read saved sound settings", e);
                }
            }
            fx = FxCodec.decode(saved);
        }
        return fx;
    }

    /** Saves and applies new settings; a vocal-mode change restarts the song at the same spot. */
    public void setFx(Context ctx, FxState next) {
        if (next == null) return;
        FxState old = fx(ctx);
        fx = next;
        Context c = ctx != null ? ctx : app;
        if (c != null) {
            try {
                JsonStore.of(c.getApplicationContext(), "music").put("fx", FxCodec.encode(next));
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not save sound settings", e);
            }
        }
        if (status != Status.IDLE && player != null) {
            if (old.vocalMode != next.vocalMode && app != null) {
                open(index, position(), status == Status.PAUSED);
                return;
            }
            fxEngine.apply(next);
            if (status == Status.PLAYING && prepared) MusicFx.applyParams(player, next);
        }
        notifyState();
    }

    public void stop() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        release();
        status = Status.IDLE;
        abandonFocus();
        releaseSuspension();
        mediaSession.release();
        if (app != null) NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
        fireListeners();
    }

    // ------------------------------------------------------------------ internals

    private void open(int i, long startMs, boolean startPaused) {
        if (i < 0 || i >= queue.size()) {
            stop();
            return;
        }
        index = i;
        release();
        final int gen = ++generation;
        handler.removeCallbacksAndMessages(null);
        pendingSeekMs = startMs;
        if (!startPaused && !requestFocus()) {
            stop();
            VoiceAssistantService.announce(t("மன்னிக்கவும், வேறு ஒரு ஆப் இப்போது ஸ்பீக்கரைப் பயன்படுத்துகிறது.",
                    "Sorry, another app is using the speaker right now."));
            return;
        }
        if (startPaused) {
            status = Status.PAUSED;
        } else {
            suspendForPlayback();
            status = Status.PLAYING;
        }
        MusicTrack track = queue.get(i);
        final FxState f = fx(app);
        MediaPlayer mp = new MediaPlayer();
        player = mp;
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            if (ContextCompat.checkSelfPermission(app, Manifest.permission.WAKE_LOCK) == PackageManager.PERMISSION_GRANTED) {
                mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
            }
            mp.setDataSource(app, Uri.parse(sourceFor(track, f)));
            fxEngine.attach(mp.getAudioSessionId(), f);
            mp.setOnPreparedListener(p -> {
                if (gen != generation) return;
                failures = 0;
                prepared = true;
                if (pendingSeekMs > 0) {
                    try {
                        p.seekTo((int) pendingSeekMs);
                    } catch (IllegalStateException ignored) {
                        // Released meanwhile.
                    }
                    pendingSeekMs = 0;
                }
                // A pause pressed while preparing keeps the song paused.
                if (status == Status.PLAYING) {
                    if (f.speed != 1f || f.pitchSemitones != 0f) MusicFx.applyParams(p, f);
                    p.start();
                    applyVolume();
                    handler.postDelayed(duckPoll, DUCK_POLL_MS);
                }
                notifyState();
            });
            mp.setOnCompletionListener(p -> {
                if (gen == generation) onCompleted();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                if (gen != generation) return true;
                Log.w(TAG, "Playback error " + what + "/" + extra + " for " + track.title);
                skipBroken();
                return true;
            });
            mp.prepareAsync();
            notifyState();
        } catch (Exception e) {
            Log.w(TAG, "Could not open " + track.title, e);
            skipBroken();
        }
    }

    /** A song that won't play is skipped; after a few in a row the request ends with an apology. */
    private void skipBroken() {
        failures++;
        if (failures >= MAX_FAILURES || queue.size() <= 1) {
            stop();
            VoiceAssistantService.announce(t("மன்னிக்கவும், அந்தப் பாடல்களை இயக்க முடியவில்லை.",
                    "Sorry, I couldn't play those songs."));
            return;
        }
        next(true);
    }

    /** The file to play: the voice-free copy when a vocal mode is on and the resolver has one, else the song itself. */
    private String sourceFor(MusicTrack track, FxState f) {
        MusicApi.SourceResolver r = resolver;
        if (f.vocalMode != FxState.VOCAL_NORMAL && r != null) {
            try {
                String alt = r.uriFor(app, track, f.vocalMode);
                if (alt != null && !alt.isEmpty()) return alt;
            } catch (RuntimeException e) {
                Log.w(TAG, "Source resolver failed", e);
            }
        }
        return track.uri;
    }

    private void release() {
        prepared = false;
        fxEngine.release();
        if (player == null) return;
        try {
            player.reset();
            player.release();
        } catch (RuntimeException ignored) {
            // Already released.
        }
        player = null;
    }

    private void suspendForPlayback() {
        if (!listeningSuspended) {
            listeningSuspended = true;
            VoiceAssistantService.suspendListening();
        }
    }

    private void releaseSuspension() {
        if (listeningSuspended) {
            listeningSuspended = false;
            VoiceAssistantService.resumeListening();
        }
    }

    /** Proactive messages follow the user's reply language like the rest of Jarvis. */
    private String t(String tamil, String english) {
        return app != null && ConfigManager.isTamilReplies(app) ? tamil : english;
    }

    /** Ducks while the assistant listens or speaks. */
    private final Runnable duckPoll = new Runnable() {
        @Override
        public void run() {
            if (status != Status.PLAYING) return;
            String state = VoiceAssistantService.getState().name();
            boolean duck = "LISTENING".equals(state) || "BUSY".equals(state);
            if (duck != ducked) {
                ducked = duck;
                applyVolume();
            }
            handler.postDelayed(this, DUCK_POLL_MS);
        }
    };

    private void applyVolume() {
        if (player == null) return;
        float v = ducked || focusDucked ? DUCK_VOLUME : 1f;
        try {
            player.setVolume(v, v);
        } catch (IllegalStateException ignored) {
            // Released meanwhile.
        }
    }

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                // Another app (a call, a video) took the speaker: pause, so the user can resume.
                if (status == Status.PLAYING && player != null) {
                    try {
                        player.pause();
                        pausedByFocusLoss = true;
                    } catch (IllegalStateException ignored) {
                        // Not started yet.
                    }
                    status = Status.PAUSED;
                    releaseSuspension();
                    notifyState();
                }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                focusDucked = true;
                applyVolume();
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                focusDucked = false;
                applyVolume();
                if (pausedByFocusLoss && status == Status.PAUSED) {
                    pausedByFocusLoss = false;
                    resume();
                }
                break;
            default:
                break;
        }
    };

    private boolean requestFocus() {
        AudioManager am = app.getSystemService(AudioManager.class);
        if (am == null) return true;
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(focusListener, handler)
                    .build();
        }
        int r = am.requestAudioFocus(focusRequest);
        return r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED || r == AudioManager.AUDIOFOCUS_REQUEST_DELAYED;
    }

    private void abandonFocus() {
        if (app == null || focusRequest == null) return;
        AudioManager am = app.getSystemService(AudioManager.class);
        if (am != null) am.abandonAudioFocusRequest(focusRequest);
        focusDucked = false;
        pausedByFocusLoss = false;
    }

    /** Ongoing notification with Pause/Play, Next and Stop, so the music can be run without speaking. */
    private void notifyState() {
        mediaSession.update(app, status, current(), position(), fx(app).speed);
        fireListeners();
        notification();
    }

    private void fireListeners() {
        for (MusicApi.Listener l : new ArrayList<>(listeners)) {
            try {
                l.onMusicChanged();
            } catch (RuntimeException e) {
                Log.w(TAG, "Music listener failed", e);
            }
        }
    }

    private void notification() {
        if (app == null || status == Status.IDLE) return;
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        MusicTrack track = current();
        if (track == null) return;
        boolean paused = status == Status.PAUSED;
        String text = paused ? t("இடைநிறுத்தப்பட்டது", "Paused") : t("இசை ஒலிக்கிறது", "Playing");
        if (!track.artist.isEmpty()) text = text + " - " + track.artist;
        PendingIntent open = PendingIntent.getActivity(app, NOTIFICATION_ID,
                new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent toggle = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 1,
                new Intent(app, MusicReceiver.class).setAction(MusicReceiver.ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent next = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 2,
                new Intent(app, MusicReceiver.class).setAction(MusicReceiver.ACTION_NEXT),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 3,
                new Intent(app, MusicReceiver.class).setAction(MusicReceiver.ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(app, ApplicationClass.CHANNEL_SERVICE)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(track.title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(!paused)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .addAction(0, paused ? t("இயக்கு", "Play") : t("இடைநிறுத்து", "Pause"), toggle)
                .addAction(0, t("அடுத்தது", "Next"), next)
                .addAction(0, t("நிறுத்து", "Stop"), stop)
                // Swiping away the paused notification ends the music for good.
                .setDeleteIntent(stop);
        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, b.build());
        } catch (SecurityException ignored) {
            // Permission revoked between the check and the call.
        }
    }
}
