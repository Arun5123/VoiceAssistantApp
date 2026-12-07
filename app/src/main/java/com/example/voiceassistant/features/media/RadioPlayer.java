package com.example.voiceassistant.features.media;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.security.NetworkSecurityPolicy;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The in-app internet radio: one MediaPlayer for the whole process (no extra foreground service; the
 * assistant's own service keeps the process alive). Main thread only.
 *
 * While the radio plays, the wake-word loop is suspended so the assistant doesn't transcribe the
 * radio, and the volume ducks to 20% whenever the assistant is listening or speaking.
 */
public final class RadioPlayer {
    private static final String TAG = "RadioPlayer";
    static final int NOTIFICATION_ID = 7341;
    private static final float DUCK_VOLUME = 0.2f;
    private static final long DUCK_POLL_MS = 500;
    /** A stream that hasn't started after this long is treated as dead. */
    private static final long PREPARE_TIMEOUT_MS = 15000;
    /** Dead streams to skip before giving up. */
    private static final int MAX_ATTEMPTS = 4;

    public enum Status { IDLE, PREPARING, PLAYING, PAUSED }

    private static RadioPlayer instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Context app;
    private MediaPlayer player;
    private AudioFocusRequest focusRequest;
    private Status status = Status.IDLE;
    private List<RadioQuery.Station> stations = new ArrayList<>();
    private int index;
    private int attempts;
    private boolean ducked;
    private boolean pausedByFocusLoss;
    private boolean focusDucked;
    private boolean listeningSuspended;
    /** Bumped on every new stream so late callbacks from an old MediaPlayer are ignored. */
    private int generation;

    private RadioPlayer() {}

    public static synchronized RadioPlayer get() {
        if (instance == null) instance = new RadioPlayer();
        return instance;
    }

    /** True while tuning in, playing or paused: then "stop" and "next" alone mean the radio. */
    public static boolean isActive() {
        RadioPlayer p = instance;
        return p != null && p.status != Status.IDLE;
    }

    public Status status() {
        return status;
    }

    public RadioQuery.Station current() {
        return status == Status.IDLE || index >= stations.size() ? null : stations.get(index);
    }

    /**
     * Whether a plain-http stream on {@code host} may be played. Review S7: res/xml/network_security_config.xml allows cleartext
     * only for the radio stream hosts it lists, so this is asked per host.
     */
    public static boolean cleartextAllowed(String host) {
        try {
            return host != null && !host.isEmpty() && NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Starts playing {@code list[start]}, skipping dead streams. Failure is announced. */
    public void play(Context ctx, List<RadioQuery.Station> list, int start) {
        app = ctx.getApplicationContext();
        stations = new ArrayList<>(list);
        attempts = 0;
        open(start);
    }

    public boolean hasOtherStations() {
        return stations.size() > 1;
    }

    /** The station {@link #step} would switch to, or null. */
    public RadioQuery.Station peek(boolean forward) {
        int next = RadioQuery.step(index, stations.size(), forward);
        return next < 0 ? null : stations.get(next);
    }

    /** Next/previous station in the last search results; false when there is none. */
    public boolean step(boolean forward) {
        int next = RadioQuery.step(index, stations.size(), forward);
        if (next < 0 || app == null) return false;
        attempts = 0;
        open(next);
        return true;
    }

    public void pause() {
        if (player == null) return;
        pausedByFocusLoss = false;
        if (status == Status.PLAYING) {
            try {
                player.pause();
            } catch (IllegalStateException ignored) {
                // Not started yet.
            }
        }
        // A live stream that is paused while still connecting would start later by surprise.
        if (status == Status.PREPARING) {
            stop();
            return;
        }
        status = Status.PAUSED;
        // Nothing is playing, so the wake word may listen again until the radio resumes.
        if (listeningSuspended) {
            listeningSuspended = false;
            VoiceAssistantService.resumeListening();
        }
        notifyState();
    }

    /** Resumes a paused stream; a live stream that has gone stale reconnects. */
    public boolean resume() {
        if (status != Status.PAUSED || app == null) return false;
        attempts = 0;
        // Reopening is more reliable than MediaPlayer.start() on a live stream paused for a while.
        open(index);
        return true;
    }

    public void stop() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        release();
        status = Status.IDLE;
        abandonFocus();
        if (listeningSuspended) {
            listeningSuspended = false;
            VoiceAssistantService.resumeListening();
        }
        if (app != null) NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
    }

    // ------------------------------------------------------------------ internals

    private void open(int i) {
        if (i < 0 || i >= stations.size()) {
            fail();
            return;
        }
        index = i;
        release();
        final int gen = ++generation;
        handler.removeCallbacksAndMessages(null);
        if (!requestFocus()) {
            // Clean up fully: a station change could leave the wake word suspended and a stale notification.
            stop();
            VoiceAssistantService.announce(t("மன்னிக்கவும், வேறு ஒரு ஆப் இப்போது ஸ்பீக்கரைப் பயன்படுத்துகிறது.",
                    "Sorry, another app is using the speaker right now."));
            return;
        }
        if (!listeningSuspended) {
            listeningSuspended = true;
            VoiceAssistantService.suspendListening();
        }
        status = Status.PREPARING;
        notifyState();
        RadioQuery.Station st = stations.get(i);
        MediaPlayer mp = new MediaPlayer();
        player = mp;
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            if (ContextCompat.checkSelfPermission(app, Manifest.permission.WAKE_LOCK)
                    == PackageManager.PERMISSION_GRANTED) {
                // Keeps the CPU awake with the screen off; without it the stream stops in a minute or two.
                mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
            }
            mp.setDataSource(st.url);
            mp.setOnPreparedListener(p -> {
                if (gen != generation) return;
                handler.removeCallbacks(timeout);
                p.start();
                status = Status.PLAYING;
                attempts = 0;
                applyVolume();
                notifyState();
                handler.postDelayed(duckPoll, DUCK_POLL_MS);
            });
            mp.setOnErrorListener((p, what, extra) -> {
                if (gen != generation) return true;
                Log.w(TAG, "Stream error " + what + "/" + extra + " for " + st);
                reconnectOrSkip();
                return true;
            });
            mp.setOnCompletionListener(p -> {
                // Live streams "complete" when the connection drops: reconnect once, else move on.
                if (gen != generation) return;
                reconnectOrSkip();
            });
            mp.prepareAsync();
            handler.postDelayed(timeout, PREPARE_TIMEOUT_MS);
        } catch (Exception e) {
            Log.w(TAG, "Could not open " + st, e);
            handler.post(this::skipDead);
        }
    }

    private final Runnable timeout = () -> {
        if (status == Status.PREPARING) skipDead();
    };

    /** A stream that was playing and dropped gets one reconnect to the same station before moving on. */
    private void reconnectOrSkip() {
        if (status == Status.PLAYING && attempts == 0) {
            attempts = 1;
            open(index);
            return;
        }
        skipDead();
    }

    private void skipDead() {
        attempts++;
        int next = RadioQuery.step(index, stations.size(), true);
        if (attempts >= MAX_ATTEMPTS || attempts >= stations.size() || next < 0) {
            fail();
            return;
        }
        open(next);
    }

    private void fail() {
        String name = stations.isEmpty() ? "the radio" : RadioQuery.label(stations.get(Math.min(index, stations.size() - 1)));
        stop();
        VoiceAssistantService.announce(t("மன்னிக்கவும், " + name + " நிலையத்துடன் இணைக்க முடியவில்லை. அது இப்போது ஒலிபரப்பில் இல்லாமல் இருக்கலாம்.",
                "Sorry, I couldn't connect to " + name + ". The station may be off the air."));
    }

    /** Proactive announcements follow the user's reply language like the rest of Jarvis. */
    private String t(String tamil, String english) {
        return app != null && ConfigManager.isTamilReplies(app) ? tamil : english;
    }

    /** Ducks while the assistant listens or speaks, so the user can talk over the radio. */
    private final Runnable duckPoll = new Runnable() {
        @Override
        public void run() {
            if (status != Status.PLAYING) return;
            boolean duck = RadioQuery.shouldDuck(VoiceAssistantService.getState().name());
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

    private void release() {
        if (player == null) return;
        try {
            player.reset();
            player.release();
        } catch (RuntimeException ignored) {
            // Already released.
        }
        player = null;
    }

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                // Another music app or a call took over for good.
                stop();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (status == Status.PLAYING && player != null) {
                    try {
                        player.pause();
                        pausedByFocusLoss = true;
                    } catch (IllegalStateException ignored) {
                        // Not started.
                    }
                }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                focusDucked = true;
                applyVolume();
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                focusDucked = false;
                if (pausedByFocusLoss && player != null) {
                    pausedByFocusLoss = false;
                    try {
                        player.start();
                    } catch (IllegalStateException ignored) {
                        // Released.
                    }
                }
                applyVolume();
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

    /** Ongoing notification with Stop (and Pause/Play) so the radio can be ended without speaking. */
    private void notifyState() {
        if (app == null) return;
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        RadioQuery.Station st = current();
        if (st == null) return;
        String title = RadioQuery.label(st);
        String text = status == Status.PREPARING ? t("இணைக்கிறேன்...", "Tuning in...")
                : status == Status.PAUSED ? t("ரேடியோ இடைநிறுத்தப்பட்டது", "Radio paused") : t("நேரலை ரேடியோ ஒலிக்கிறது", "Playing live radio");
        PendingIntent open = PendingIntent.getActivity(app, NOTIFICATION_ID,
                new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 1,
                new Intent(app, RadioReceiver.class).setAction(RadioReceiver.ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean paused = status == Status.PAUSED;
        PendingIntent toggle = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 2,
                new Intent(app, RadioReceiver.class).setAction(paused ? RadioReceiver.ACTION_PLAY : RadioReceiver.ACTION_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(app, ApplicationClass.CHANNEL_SERVICE)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(!paused)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .addAction(0, paused ? t("இயக்கு", "Play") : t("இடைநிறுத்து", "Pause"), toggle)
                .addAction(0, t("நிறுத்து", "Stop"), stop)
                // Swiping away the (non-ongoing) paused notification ends the radio for good.
                .setDeleteIntent(stop);
        if (stations.size() > 1) {
            PendingIntent next = PendingIntent.getBroadcast(app, NOTIFICATION_ID + 3,
                    new Intent(app, RadioReceiver.class).setAction(RadioReceiver.ACTION_NEXT),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(0, t("அடுத்த நிலையம்", "Next station"), next);
        }
        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, b.build());
        } catch (SecurityException ignored) {
            // Permission revoked between the check and the call.
        }
    }
}
