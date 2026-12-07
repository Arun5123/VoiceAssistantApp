package com.example.voiceassistant.services;

import android.Manifest;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.view.KeyEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.features.FeatureHooks;
import com.example.voiceassistant.features.voiceid.AudioTap;
import com.example.voiceassistant.features.voiceid.VoiceLock;
import com.example.voiceassistant.utils.AudioFocusHelper;
import com.example.voiceassistant.utils.BargeInGuard;
import com.example.voiceassistant.utils.BluetoothVoiceRoute;
import com.example.voiceassistant.utils.ConfidenceGate;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.DeviceControlHelper;
import com.example.voiceassistant.utils.Earcon;
import com.example.voiceassistant.utils.Hypotheses;
import com.example.voiceassistant.utils.SpeechProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Foreground service that owns the microphone, the speech recognizer and the conversation.
 *
 * States:
 *  PAUSED   - not listening; a tap on the bubble/notification still starts a conversation
 *  IDLE     - wake word listening is disabled in settings; waiting for a tap
 *  WAKE     - listening only for the wake word
 *  LISTENING- in a conversation, every utterance is a command; ends after a quiet follow-up window
 *  BUSY     - running a command or speaking; the recogniser is off, but while Jarvis speaks the
 *             offline wake word may listen so "Hey Jarvis" can interrupt it (barge-in)
 *
 * In a conversation (LISTENING/BUSY) Jarvis holds audio focus (music pauses while it listens and
 * ducks while it speaks) and uses a connected Bluetooth headset; at rest it holds neither.
 */
public class VoiceAssistantService extends Service implements RecognitionListener, SpeechProcessor.Listener {
    private static final String TAG = "VoiceAssistantService";
    private static final int NOTIFICATION_ID = 1;
    private static final int TAP_TO_START_NOTIFICATION_ID = 2;
    private static final long FOLLOW_UP_WINDOW_MS = 8000;
    private static final long QUESTION_WINDOW_MS = 15000;
    private static final long BUSY_WATCHDOG_MS = 120000;
    private static final long MAX_BACKOFF_MS = 30000;
    /** In a conversation people pause mid-sentence ("call... Ravi"); the wake loop stays quick. */
    private static final long LISTENING_SILENCE_MS = 2500;
    private static final long LISTENING_POSSIBLY_COMPLETE_MS = 2000;
    /** After "send a message to..." the recogniser stopped mid-sentence: how long to wait for the rest. */
    private static final long CONTINUATION_WINDOW_MS = 4000;
    /** Words a sentence doesn't end on: the user paused and has more to say. */
    private static final Pattern MID_SENTENCE = Pattern.compile("(?i).*\\b(?:and|or|but|to|the|a|an|of|for|with|about|"
            + "my|your|his|her|their|our|is|are|was|were|that|saying|say|tell|at|on|in|from|because|so|then|also|if|"
            + "than|this|some|any)$|.*(?:மற்றும்|அப்புறம்|ஆனா|என்று)$");
    private static final long WAKE_SILENCE_MS = 1500;
    /** Answering a yes/no question: a short pause is enough. */
    private static final long ANSWER_SILENCE_MS = 1000;
    /** A clear "yes"/"no" heard in the partial results is taken after this long without new words. */
    private static final long QUICK_ANSWER_MS = 700;

    public static final String ACTION_UPDATE_UI = "com.example.voiceassistant.UPDATE_UI";
    public static final String ACTION_TOGGLE = "com.example.voiceassistant.action.TOGGLE";
    public static final String ACTION_PAUSE_RESUME = "com.example.voiceassistant.action.PAUSE_RESUME";
    public static final String ACTION_REFRESH = "com.example.voiceassistant.action.REFRESH";
    public static final String ACTION_QUIT = "com.example.voiceassistant.action.QUIT";
    public static final String EXTRA_TRANSCRIPT = "transcript";
    public static final String EXTRA_RESPONSE = "response";
    public static final String EXTRA_STATE = "state";

    public enum State { STOPPED, PAUSED, IDLE, WAKE, LISTENING, BUSY }

    private static VoiceAssistantService instance;
    private static volatile State currentState = State.STOPPED;
    private static volatile String lastTranscript;
    private static volatile String lastResponse;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable listenRunnable = this::startListeningNow;
    private final Runnable busyWatchdog = this::recoverFromStuckBusy;

    private SpeechRecognizer speechRecognizer;
    private SpeechProcessor speechProcessor;
    private Earcon earcon;
    private AudioFocusHelper audioFocus;
    private BluetoothVoiceRoute bluetoothRoute;
    /** Headset/Bluetooth button: stops Jarvis talking, or starts a conversation. */
    private MediaSession mediaSession;
    /** The wake-word engine is listening for "Hey Jarvis" over Jarvis's own reply. */
    private boolean bargeInListening;
    /** The user just cut Jarvis off: a bare "stop" now ends quietly instead of with a spoken goodbye. */
    private boolean interrupted;
    /** The recogniser's confidence in the utterance being delivered (ConfidenceGate.UNKNOWN when not reported). */
    private float heardConfidence = ConfidenceGate.UNKNOWN;
    private PowerManager.WakeLock cpuLock;
    private WakeWordEngine wakeEngine;
    /** "Shall I answer?" is out while the phone rings: listening is allowed over the ringtone. */
    private boolean ringingQuestion;
    private boolean isForeground;
    private boolean paused;
    /** Microphone lent to a feature (voice recorder, radio); separate from the user's pause. */
    private boolean suspended;
    private boolean preferOffline = true;
    private long lastAnnouncement;
    private long lastUnlockGreeting;
    private static final long ANNOUNCE_GAP_MS = 20_000;
    private static final long UNLOCK_GREETING_GAP_MS = 15 * 60_000;

    /** Phone unlocked: if messages are waiting, greet and offer to read them. */
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Batch 12 (decision 5, conversation N1): a lock ends every open claim at once; an unlock is noted.
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                com.example.voiceassistant.features.lockscreen.LockGate.noteLocked(true);
                return;
            }
            com.example.voiceassistant.features.lockscreen.LockGate.noteLocked(false);
            long now = System.currentTimeMillis();
            if (paused || (currentState != State.WAKE && currentState != State.IDLE)) return;
            // Talking morning: the first unlock between 5 and 11 AM starts the check-in instead.
            if (com.example.voiceassistant.features.morning.MorningCheckIn.onUnlock(context)) {
                lastUnlockGreeting = now;
                return;
            }
            // Once ever: offer the one-minute tour (daytime, and not while driving, busy, in a call or in focus).
            if (offerTourOnce(context)) {
                lastUnlockGreeting = now;
                return;
            }
            if (now - lastUnlockGreeting < UNLOCK_GREETING_GAP_MS || !hasUnreadMessages()) return;
            lastUnlockGreeting = now;
            speechProcessor.startConversation();
        }
    };
    private static boolean offerTourOnce(Context context) {
        try {
            if (com.example.voiceassistant.features.persona.Persona.toured(context)
                    || com.example.voiceassistant.features.persona.Persona.tourOffered(context)) return false;
            int hour = java.time.LocalTime.now().getHour();
            if (hour < 9 || hour >= 21) return false;
            if (!com.example.voiceassistant.features.friend.FriendApi.mayStartConversation(context)) return false;
            return com.example.voiceassistant.features.api.Jarvis.converse(
                    com.example.voiceassistant.features.persona.PersonaFeature::offerTour);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private int errorStreak;
    private long conversationDeadline;
    /** The recogniser heard the user start speaking in this listening attempt. */
    private boolean heardSpeech;
    /** "Sorry, I didn't catch that" was already said since the last understood command. */
    private boolean promptedRepeat;
    /** The latest partial transcript in this listening attempt, used if the final result never comes. */
    private String lastPartial;
    /** The first half of a sentence the user paused in ("send a message to"), waiting for the rest. */
    private String heldPrefix;
    private long speechStartedAt;
    private long speechMillis;
    /**
     * Voice lock inside a conversation (Android 13+): Jarvis's own microphone feeding the recogniser
     * in this listening attempt, so what was said can be checked before acting on it. Null when the
     * lock is off or the recogniser doesn't take outside audio (it then listens as usual).
     */
    private AudioTap audioTap;
    /** Counts listening attempts, so a voice check that finishes late for an older one is dropped. */
    private int listenAttempt;
    /** Listening attempts in a row where Jarvis's microphone heard speech but the recogniser gave nothing back. */
    private int tapMisses;
    /** Recogniser errors in a row while given Jarvis's audio and not reading it. */
    private int tapErrors;
    private boolean tapGotResults;
    private long listenStartedAt;
    private long firstPartialAt;
    private long speechEndedAt;

    // ------------------------------------------------------------------ static API for UI/receivers

    public static State getState() {
        return currentState;
    }

    public static String getLastTranscript() {
        return lastTranscript;
    }

    public static String getLastResponse() {
        return lastResponse;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    /**
     * Running and neither paused nor suspended (by the recorder or the radio). Whether "Hey Jarvis" can wake it
     * also needs active listening on. Unlike {@link #getState()}, it stays false while a paused Jarvis answers a tap.
     */
    public static boolean isWakeWordArmed() {
        VoiceAssistantService s = instance;
        return s != null && !s.paused && !s.suspended;
    }

    /** When a reply was last cut off (barge-in, a tap, a stuck reply reset), or 0: "why did you stop" asks about it. */
    public static long lastCutOffAt() {
        return lastCutOffAt;
    }

    private static volatile long lastCutOffAt;

    /** Starts the service (or delivers an action to it). Returns false when Android refused. */
    public static boolean start(Context context, @Nullable String action) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        Intent intent = new Intent(context, VoiceAssistantService.class);
        if (action != null) intent.setAction(action);
        try {
            if (instance != null) {
                context.startService(intent);
            } else {
                ContextCompat.startForegroundService(context, intent);
            }
            return true;
        } catch (IllegalStateException | SecurityException e) {
            Log.e(TAG, "Could not start service: " + e.getMessage());
            return false;
        }
    }

    /** Handles typed text as a command, exactly like a spoken one. Main thread only. */
    /**
     * Starts a conversation Jarvis begins itself (an incoming call), unless the user is mid-request.
     * False when the assistant isn't running or is busy.
     */
    public static boolean converse(java.util.function.Consumer<com.example.voiceassistant.utils.Conversation> flow) {
        if (instance == null || instance.speechProcessor == null || instance.paused) return false;
        if (currentState == State.BUSY) return false;
        instance.ringingQuestion = true;
        instance.speechProcessor.converse(flow);
        return true;
    }

    /**
     * Starts a conversation Jarvis begins itself (a reminder that asks a question), only while it's
     * resting: never in the middle of the user's own conversation. False when it can't talk now.
     */
    public static boolean converseWhenIdle(java.util.function.Consumer<com.example.voiceassistant.utils.Conversation> flow) {
        if (instance == null || instance.speechProcessor == null || instance.paused) return false;
        if (currentState != State.WAKE && currentState != State.IDLE) return false;
        if (DeviceControlHelper.isInCall(instance)) return false;
        instance.speechProcessor.converse(flow);
        return true;
    }

    /** The call stopped ringing: drop "Shall I answer?" if it's still waiting. */
    public static void endCallQuestion() {
        if (instance == null || !instance.ringingQuestion) return;
        instance.ringingQuestion = false;
        if (currentState == State.LISTENING && instance.speechProcessor.hasPendingQuestion()) instance.endConversationQuietly();
    }

    public static boolean submitText(String text) {
        return submitText(text, ConfidenceGate.UNKNOWN);
    }

    /** Typed text with a recogniser confidence (debug builds use it to test "Did you say ...?"). */
    public static boolean submitText(String text, float confidence) {
        // Blank text would leave the service busy with no reply to finish the turn.
        if (instance == null || instance.speechProcessor == null || text == null || text.trim().isEmpty()) return false;
        ConversationLog.add(instance, true, text);
        broadcastUi(instance, text, null);
        instance.onSpeakingStarted();
        instance.speechProcessor.processCommand(text, null, confidence);
        return true;
    }

    /**
     * Jarvis is about to send a media key itself ("pause the music", "next song"): its headset-button
     * session steps aside for a moment so the key reaches the music app. Main thread only.
     */
    public static void yieldMediaButtons() {
        VoiceAssistantService s = instance;
        if (s == null || s.mediaSession == null) return;
        s.mediaSession.setActive(false);
        s.handler.removeCallbacks(s.reactivateButtons);
        s.handler.postDelayed(s.reactivateButtons, 1500);
    }

    /** Debug builds: acts as if "Hey Jarvis" was heard over Jarvis's reply. False when it isn't speaking or busy. */
    public static boolean debugInterrupt() {
        if (instance == null || currentState != State.BUSY) return false;
        instance.interruptAndListen("debug");
        return true;
    }

    /**
     * Stops listening so a feature can use the microphone or play audio without being transcribed
     * (voice recorder, radio). Call {@link #resumeListening()} when done. Main thread only.
     */
    public static void suspendListening() {
        if (instance == null) return;
        instance.suspended = true;
        com.example.voiceassistant.features.listenviz.ListenState.setPaused(true);
        instance.stopBargeIn();
        if (currentState != State.BUSY && currentState != State.LISTENING) instance.enterBaseMode();
    }

    public static void resumeListening() {
        if (instance == null || !instance.suspended) return;
        instance.suspended = false;
        com.example.voiceassistant.features.listenviz.ListenState.setPaused(false);
        if (currentState != State.BUSY && currentState != State.LISTENING) instance.enterBaseMode();
    }

    /** Speaks a message (e.g. a reminder) if the assistant is running. Main thread only. */
    public static void announce(String text) {
        if (instance != null && instance.speechProcessor != null) {
            instance.speechProcessor.speak(text, false, null);
        }
    }

    public static void broadcastUi(Context context, @Nullable String transcript, @Nullable String response) {
        if (transcript != null) lastTranscript = transcript;
        if (response != null) lastResponse = response;
        Intent intent = new Intent(ACTION_UPDATE_UI)
                .putExtra(EXTRA_STATE, currentState.name());
        if (transcript != null) intent.putExtra(EXTRA_TRANSCRIPT, transcript);
        if (response != null) intent.putExtra(EXTRA_RESPONSE, response);
        LocalBroadcastManager.getInstance(context).sendBroadcast(intent);
    }

    /** Used where Android doesn't allow starting a microphone service (boot on 14+, background restarts). */
    public static void postTapToStartNotification(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        NotificationManagerCompat.from(context).notify(TAP_TO_START_NOTIFICATION_ID,
                new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                        .setSmallIcon(R.drawable.ic_mic)
                        .setContentTitle(context.getString(R.string.app_name))
                        .setContentText(context.getString(R.string.tap_to_start))
                        .setContentIntent(open)
                        .setAutoCancel(true)
                        .build());
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        if (!startForegroundSafely()) {
            // Android refused (typically a microphone service from the background on 14+): one clear notification.
            com.example.voiceassistant.features.survival.Survival.notifyStopped(this,
                    com.example.voiceassistant.features.survival.Survival.Why.REFUSED,
                    com.example.voiceassistant.features.survival.SurvivalLogic.episodeKey(
                            com.example.voiceassistant.features.survival.Survival.store(this).lastHeartbeat()));
            stopSelf();
            return;
        }
        NotificationManagerCompat.from(this).cancel(TAP_TO_START_NOTIFICATION_ID);
        speechProcessor = new SpeechProcessor(this, this);
        audioFocus = new AudioFocusHelper(this);
        bluetoothRoute = new BluetoothVoiceRoute(this);
        earcon = new Earcon();
        updateMediaSession();
        com.example.voiceassistant.features.morning.MorningCheckIn.setRunner(cmd -> speechProcessor.processCommand(cmd));
        if (WakeWordEngine.isAvailable(this)) wakeEngine = new WakeWordEngine(this);
        NotificationReaderService.setListener(this::onNewNotification);
        IntentFilter lockFilter = new IntentFilter(Intent.ACTION_USER_PRESENT);
        lockFilter.addAction(Intent.ACTION_SCREEN_OFF);
        ContextCompat.registerReceiver(this, unlockReceiver, lockFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
        updateFloatingWidget();
        enterBaseMode();
        FeatureHooks.onServiceStart(this);
        com.example.voiceassistant.features.survival.Survival.onServiceStart(this); // heartbeat, exit info, 15-minute watchdog
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isForeground) {
            // Android refused the foreground start in onCreate; this instance is shutting down.
            return START_NOT_STICKY;
        }
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_QUIT.equals(action)) {
            ConfigManager.setAssistantEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }
        ConfigManager.setAssistantEnabled(this, true);
        if (ACTION_TOGGLE.equals(action)) {
            toggleConversation();
        } else if (ACTION_PAUSE_RESUME.equals(action)) {
            paused = !paused;
            if (currentState != State.BUSY && currentState != State.LISTENING) enterBaseMode();
            else updateNotification();
        } else if (ACTION_REFRESH.equals(action)) {
            preferOffline = true;
            updateFloatingWidget();
            updateMediaSession();
            if (currentState != State.BUSY && currentState != State.LISTENING) enterBaseMode();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (speechProcessor != null) {
            FeatureHooks.onServiceStop(this);
            com.example.voiceassistant.features.survival.Survival.onServiceStop(this);
        }
        handler.removeCallbacksAndMessages(null);
        com.example.voiceassistant.features.payguard.AutoReenable.stop();
        NotificationReaderService.setListener(null);
        com.example.voiceassistant.features.morning.MorningCheckIn.setRunner(null);
        if (speechProcessor != null) {
            try {
                unregisterReceiver(unlockReceiver);
            } catch (IllegalArgumentException ignored) {
            }
        }
        destroyRecognizer();
        bargeInListening = false;
        if (wakeEngine != null) wakeEngine.stop();
        holdCpuWhileBusy(false);
        // Everything a conversation holds goes back: focus, the headset route, the button session.
        if (audioFocus != null) audioFocus.release();
        if (bluetoothRoute != null) bluetoothRoute.stop();
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (speechProcessor != null) speechProcessor.shutdown();
        if (earcon != null) earcon.release();
        audioFocus = null;
        stopService(new Intent(this, FloatingWidgetService.class));
        instance = null;
        setState(State.STOPPED);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private boolean startForegroundSafely() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "RECORD_AUDIO not granted; not starting");
            return false;
        }
        int types = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0;
        // Location too when it is granted, so the SOS and the saved location keep working with the screen off.
        boolean location = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED);
        if (location) {
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(),
                        types | ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
                isForeground = true;
                return true;
            } catch (RuntimeException e) {
                Log.w(TAG, "startForeground with location refused, using microphone only: " + e.getMessage());
            }
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), types);
            isForeground = true;
            return true;
        } catch (RuntimeException e) {
            // ForegroundServiceStartNotAllowedException / SecurityException when started from the
            // background on Android 12+/14+.
            Log.e(TAG, "startForeground refused: " + e.getMessage());
            return false;
        }
    }

    private void updateFloatingWidget() {
        if (com.example.voiceassistant.features.payguard.PayGuard.isStepping()) return;
        Intent widget = new Intent(this, FloatingWidgetService.class);
        if (ConfigManager.isFloatingWidgetEnabled(this) && Settings.canDrawOverlays(this)) {
            try {
                startService(widget);
            } catch (IllegalStateException e) {
                Log.w(TAG, "Could not start floating widget: " + e.getMessage());
            }
        } else {
            stopService(widget);
        }
    }

    // ------------------------------------------------------------------ state machine

    private void setState(State state) {
        currentState = state;
        com.example.voiceassistant.features.listenviz.ListenState.onService(state.name());
        if (state != State.LISTENING) handler.removeCallbacks(quickAnswer);
        // Barge-in listens only while busy; leaving that state ends it.
        if (state != State.BUSY) stopBargeIn();
        // Otherwise only the wake state listens for "Hey Jarvis"; everything else needs the microphone free.
        if (state != State.WAKE && !bargeInListening && wakeEngine != null && wakeEngine.isRunning()) wakeEngine.stop();
        // Voice lock's own microphone is only for the recogniser: let it go while Jarvis talks or works.
        if (state != State.WAKE && state != State.LISTENING) AudioTap.releaseMic();
        if (state != State.BUSY) handler.removeCallbacks(busyWatchdog);
        holdCpuWhileBusy(state == State.BUSY);
        updateConversationAudio(state);
        if (isForeground) updateNotification();
        broadcastUi(this, null, null);
    }

    /**
     * With the screen off the CPU may sleep mid-answer (a web request, a translation): keep it
     * awake while busy. The timeout is a backstop; it's released as soon as the turn ends.
     */
    private void holdCpuWhileBusy(boolean busy) {
        if (busy) {
            if (cpuLock == null) {
                PowerManager pm = getSystemService(PowerManager.class);
                if (pm == null) return;
                cpuLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Jarvis:busy");
                cpuLock.setReferenceCounted(false);
            }
            cpuLock.acquire(BUSY_WATCHDOG_MS);
        } else if (cpuLock != null && cpuLock.isHeld()) {
            cpuLock.release();
        }
    }

    /**
     * In a conversation: hold audio focus (pause other audio while listening, duck it while speaking)
     * and use a connected Bluetooth headset. At rest: let both go, so music resumes.
     */
    private void updateConversationAudio(State state) {
        if (audioFocus == null) return;
        if (state == State.LISTENING || state == State.BUSY) {
            if (!bluetoothRoute.isActive() && !DeviceControlHelper.isInCall(this) && bluetoothRoute.start()) {
                onVoiceRouteChanged(true);
            }
            if (state == State.LISTENING) audioFocus.listening();
            else audioFocus.speaking();
        } else {
            audioFocus.release();
            if (bluetoothRoute.isActive()) {
                bluetoothRoute.stop();
                onVoiceRouteChanged(false);
            }
        }
    }

    private void onVoiceRouteChanged(boolean bluetooth) {
        audioFocus.setBluetooth(bluetooth);
        speechProcessor.setSpeechAttributes(audioFocus.attributes());
    }

    // ------------------------------------------------------------------ barge-in & headset button

    /**
     * Jarvis started saying {@code text}: listen for "Hey Jarvis" over it with the offline wake word
     * (a higher score is needed while the speaker plays), unless the reply says the wake word itself.
     */
    @Override
    public void onSpeechOutput(String text) {
        if (currentState != State.BUSY || wakeEngine == null || paused || suspended) return;
        if (!ConfigManager.isBargeIn(this) || !ConfigManager.isOfflineWakeWord(this)) return;
        if (BargeInGuard.mentionsWakeWord(text, ConfigManager.getWakeWords(this))) {
            if (bargeInListening) Log.i(TAG, "Reply says the wake word: not listening for an interruption");
            stopBargeIn();
            return;
        }
        if (bargeInListening || wakeEngine.isRunning() || DeviceControlHelper.isInCall(this)
                || ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        float threshold = BargeInGuard.speakingThreshold(WakeWordEngine.threshold(this));
        bargeInListening = wakeEngine.start(new WakeWordEngine.Listener() {
            @Override
            public void onWakeWord() {
                if (!bargeInListening || currentState != State.BUSY) return;
                bargeInListening = false;
                interruptAndListen("wake word");
            }

            @Override
            public void onFailed() {
                bargeInListening = false;
            }
        }, threshold);
        if (bargeInListening) Log.i(TAG, "Listening for an interruption while speaking (threshold " + threshold + ")");
    }

    private void stopBargeIn() {
        if (!bargeInListening) return;
        bargeInListening = false;
        if (wakeEngine != null) wakeEngine.stop();
    }

    /** "Hey Jarvis" or the headset button while Jarvis talks or works: stop at once, chime and listen. */
    private void interruptAndListen(String why) {
        Log.i(TAG, "Interrupted (" + why + ")");
        lastCutOffAt = System.currentTimeMillis();
        speechProcessor.interrupt();
        interrupted = true;
        heldPrefix = null;
        promptedRepeat = false;
        conversationDeadline = System.currentTimeMillis() + QUESTION_WINDOW_MS;
        setState(State.LISTENING);
        playCommandStartSound();
        scheduleListen(150);
    }

    private final Runnable reactivateButtons = () -> {
        if (mediaSession != null) mediaSession.setActive(true);
    };

    /** Creates or releases the headset-button session to match the setting. */
    private void updateMediaSession() {
        if (!ConfigManager.isHeadsetButton(this)) {
            if (mediaSession != null) {
                mediaSession.release();
                mediaSession = null;
            }
            return;
        }
        if (mediaSession != null) return;
        try {
            MediaSession session = new MediaSession(this, "Jarvis");
            session.setCallback(new MediaSession.Callback() {
                @Override
                public boolean onMediaButtonEvent(@NonNull Intent intent) {
                    KeyEvent event = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent.class);
                    if (event == null || !isTalkKey(event.getKeyCode())) return super.onMediaButtonEvent(intent);
                    if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) onHeadsetButton();
                    return true;
                }
            }, handler);
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE)
                    .setState(PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                    .build());
            session.setActive(true);
            mediaSession = session;
        } catch (RuntimeException e) {
            Log.w(TAG, "No headset button session: " + e.getMessage());
        }
    }

    private static boolean isTalkKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_HEADSETHOOK || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE;
    }

    private void onHeadsetButton() {
        Log.i(TAG, "Headset button (" + currentState + ")");
        if (currentState == State.BUSY) interruptAndListen("headset button");
        else toggleConversation();
    }

    /** Where the assistant rests between conversations. */
    private void enterBaseMode() {
        conversationDeadline = 0;
        interrupted = false;
        promptedRepeat = false;
        heldPrefix = null;
        ringingQuestion = false;
        if (paused || suspended) {
            cancelRecognizer();
            setState(State.PAUSED);
        } else if (ConfigManager.isActiveListening(this)) {
            setState(State.WAKE);
            if (!startOfflineWakeWord()) scheduleListen(300);
        } else {
            cancelRecognizer();
            setState(State.IDLE);
        }
    }

    /**
     * Listens for "Hey Jarvis" with the on-phone model instead of the speech recogniser. False when
     * it's off, unavailable or the microphone is busy: the recogniser loop is used instead.
     */
    private boolean startOfflineWakeWord() {
        if (wakeEngine == null || !ConfigManager.isOfflineWakeWord(this) || DeviceControlHelper.isInCall(this)
                || ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (wakeEngine.isRunning()) return true;
        cancelRecognizer();
        AudioTap.releaseMic();
        return wakeEngine.start(new WakeWordEngine.Listener() {
            @Override
            public void onWakeWord() {
                if (currentState != State.WAKE) return;
                // Heard "Hey Jarvis": chime and listen for the request.
                playCommandStartSound();
                promptedRepeat = false;
                conversationDeadline = System.currentTimeMillis() + QUESTION_WINDOW_MS;
                setState(State.LISTENING);
                scheduleListen(150);
            }

            @Override
            public void onFailed() {
                if (currentState == State.WAKE) scheduleListen(300);
            }
        });
    }

    private void toggleConversation() {
        if (currentState == State.LISTENING || currentState == State.BUSY) {
            if (currentState == State.BUSY) lastCutOffAt = System.currentTimeMillis();
            speechProcessor.stopSpeaking();
            speechProcessor.endConversation();
            broadcastUi(this, null, getString(R.string.conversation_cancelled));
            enterBaseMode();
        } else {
            startConversation();
        }
    }

    private void startConversation() {
        playCommandStartSound();
        speechProcessor.startConversation();
    }

    private static boolean hasUnreadMessages() {
        for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
            if (NotificationReaderService.isMessagingApp(item.packageName)) return true;
        }
        return false;
    }

    /** New chat/mail notification while idle: offer to read it (at most every 20 seconds). */
    private void onNewNotification(NotificationReaderService.Item item) {
        if (!ConfigManager.isAnnounceNotifications(this) || paused || speechProcessor == null) return;
        if (!NotificationReaderService.isMessagingApp(item.packageName)) return;
        // Focus mode: promotions and group chatter wait for the end-of-focus summary.
        if (com.example.voiceassistant.features.focusfilter.FocusFilter.shouldHold(this, item)) return;
        if (currentState != State.WAKE && currentState != State.IDLE) return;
        long now = System.currentTimeMillis();
        if (now - lastAnnouncement < ANNOUNCE_GAP_MS || DeviceControlHelper.isInCall(this)) return;
        lastAnnouncement = now;
        speechProcessor.offerNotification(item);
    }

    @Override
    public void onSpeakingStarted() {
        cancelRecognizer();
        if (currentState != State.BUSY) {
            setState(State.BUSY);
            handler.postDelayed(busyWatchdog, BUSY_WATCHDOG_MS);
        }
    }

    @Override
    public void onTurnFinished(boolean keepConversation) {
        if (!keepConversation) {
            enterBaseMode();
            return;
        }
        long window = speechProcessor.hasPendingQuestion() ? QUESTION_WINDOW_MS : FOLLOW_UP_WINDOW_MS;
        conversationDeadline = System.currentTimeMillis() + window;
        setState(State.LISTENING);
        scheduleListen(350);
    }

    private void recoverFromStuckBusy() {
        if (currentState != State.BUSY) return;
        Log.w(TAG, "Busy for too long; resetting conversation");
        lastCutOffAt = System.currentTimeMillis();
        speechProcessor.stopSpeaking();
        speechProcessor.endConversation();
        enterBaseMode();
    }

    private void endConversationQuietly() {
        speechProcessor.endConversation();
        enterBaseMode();
    }

    /** The follow-up window ran out (or the user said "stop" after cutting in): a soft tone says the mic closed. */
    private void endConversationWithTone() {
        if (earcon != null) earcon.end(audioFocus.attributes());
        endConversationQuietly();
    }

    // ------------------------------------------------------------------ recognizer

    private void scheduleListen(long delayMs) {
        handler.removeCallbacks(listenRunnable);
        handler.postDelayed(listenRunnable, delayMs);
    }

    private void cancelRecognizer() {
        handler.removeCallbacks(listenRunnable);
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (Exception ignored) {
            }
        }
        if (audioTap != null) audioTap.stop();
    }

    private void destroyRecognizer() {
        if (audioTap != null) audioTap.stop();
        AudioTap.releaseMic();
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }

    private boolean ensureRecognizer() {
        if (speechRecognizer != null) return true;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e(TAG, "No speech recognition service on this device");
            return false;
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(this);
        return true;
    }

    private void startListeningNow() {
        if (currentState != State.WAKE && currentState != State.LISTENING) return;
        if (currentState == State.WAKE && wakeEngine != null && wakeEngine.isRunning()) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            paused = true;
            broadcastUi(this, null, getString(R.string.mic_permission_needed));
            enterBaseMode();
            return;
        }
        if (DeviceControlHelper.isInCall(this) && !(ringingQuestion && DeviceControlHelper.isRinging(this))) {
            // The call owns the microphone; check again shortly.
            scheduleListen(5000);
            return;
        }
        if (!ensureRecognizer()) {
            paused = true;
            broadcastUi(this, null, getString(R.string.recognition_unavailable));
            enterBaseMode();
            return;
        }
        String language = ConfigManager.getSttLanguage(this);
        boolean conversation = currentState == State.LISTENING;
        boolean shortAnswer = conversation && heldPrefix == null && speechProcessor.expectsShortAnswer();
        handler.removeCallbacks(quickAnswer);
        heardSpeech = false;
        lastPartial = null;
        heardConfidence = ConfidenceGate.UNKNOWN;
        speechStartedAt = 0;
        speechMillis = 0;
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName())
                // As int: Google's recogniser reads these with getInt and ignores a long (ClassCastException).
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                        (int) (!conversation ? WAKE_SILENCE_MS : shortAnswer ? ANSWER_SILENCE_MS : LISTENING_SILENCE_MS))
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline);
        if (conversation) {
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    (int) (shortAnswer ? ANSWER_SILENCE_MS : LISTENING_POSSIBLY_COMPLETE_MS));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Let the recogniser switch between English and Tamil mid-conversation where supported.
            ArrayList<String> languages = new ArrayList<>(java.util.Arrays.asList(language,
                    language.startsWith("ta") ? "en-IN" : "ta-IN"));
            intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                    .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, languages);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Personal vocabulary (contact names, nicknames, apps, taught words) so names are heard right.
            List<String> hints = com.example.voiceassistant.features.vocabulary.Vocabulary.hints(this);
            if (!hints.isEmpty()) intent.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, new ArrayList<>(hints));
        }
        listenAttempt++;
        listenStartedAt = System.currentTimeMillis();
        firstPartialAt = 0;
        speechEndedAt = 0;
        startAudioTap(intent);
        try {
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            Log.e(TAG, "startListening failed: " + e.getMessage());
            destroyRecognizer();
            retryWithBackoff();
        }
    }

    // ------------------------------------------------------------------ voice lock in a conversation

    /**
     * Voice lock is on and the recogniser can take outside audio: Jarvis records the microphone itself
     * and hands it to the recogniser through a pipe, keeping a copy to check who spoke.
     */
    private void startAudioTap(Intent intent) {
        if (audioTap != null) audioTap.stop();
        audioTap = null;
        tapGotResults = false;
        if (!VoiceLock.isActive(this)) return;
        VoiceLock.preloadIfActive(this);
        AudioTap tap = AudioTap.start(this, stalled -> handler.post(() -> {
            // The recogniser opened the microphone itself: step aside, conversations aren't checked.
            AudioTap.markUnsupported(this, "the pipe was never read");
            stalled.stop();
            if (audioTap == stalled) audioTap = null;
        }));
        if (tap == null) return;
        tap.addTo(intent);
        audioTap = tap;
        Log.d(TAG, "Listening through Jarvis's own microphone (voice lock), attempt " + listenAttempt);
    }

    /**
     * Ends this attempt's own microphone. Returns it when its audio is what the recogniser heard, so
     * that can be checked; null when there's nothing to check.
     */
    @Nullable
    private AudioTap finishAudioTap() {
        AudioTap tap = audioTap;
        if (tap == null) return null;
        tap.stop();
        if (tap.stalled()) return null;
        if (tap.consumed()) AudioTap.markWorks(this);
        return tap;
    }

    /**
     * The recogniser gave nothing back though Jarvis's microphone heard someone speak: if that keeps
     * happening, the recogniser isn't really listening to Jarvis's audio, so stop using it.
     */
    private void noteTapMiss(@Nullable AudioTap tap) {
        if (tap == null || tapGotResults) return;
        if (!VoiceLock.hasSpeech(tap.audio())) return;
        if (++tapMisses >= 3) {
            Log.w(TAG, "The recogniser keeps missing speech given as Jarvis's audio; listening the usual way");
            AudioTap.markUnsupported(this, "results kept missing speech");
            tapMisses = 0;
        }
    }

    /**
     * Voice lock: runs {@code act} once what was just said is known to be the owner's (at once when it
     * isn't checked). Someone else's words are ignored quietly and listening goes on.
     */
    private void whenOwner(@Nullable AudioTap tap, Runnable act) {
        if (tap == null) {
            act.run();
            return;
        }
        short[] heard = tap.audio();
        if (VoiceLock.isMuted(heard)) {
            // Android gave Jarvis's microphone silence: the recogniser was listening with its own.
            AudioTap.markUnsupported(this, "Jarvis's microphone got silence");
            act.run();
            return;
        }
        int attempt = listenAttempt;
        State state = currentState;
        VoiceLock.allowsAsync(this, heard, state == State.WAKE ? "Wake phrase" : "Speech", owner -> {
            if (attempt != listenAttempt || currentState != state) return; // moved on meanwhile
            if (owner) {
                act.run();
                return;
            }
            broadcastUi(this, getString(R.string.voice_lock_ignored), null);
            if (currentState == State.LISTENING && System.currentTimeMillis() > conversationDeadline) {
                endConversationWithTone();
            } else {
                scheduleListen(150);
            }
        });
    }

    private void retryWithBackoff() {
        long delay = Math.min(MAX_BACKOFF_MS, 500L << Math.min(errorStreak, 6));
        errorStreak++;
        scheduleListen(delay);
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
        com.example.voiceassistant.features.listenviz.ListenState.set(com.example.voiceassistant.features.listenviz.ListenState.S.LISTENING);
        com.example.voiceassistant.features.listenviz.ListenHaptics.tick(this);
    }

    @Override
    public void onBeginningOfSpeech() {
        // The user started talking inside the follow-up window: give them time to finish.
        if (currentState == State.LISTENING) {
            heardSpeech = true;
            speechStartedAt = System.currentTimeMillis();
            conversationDeadline = Math.max(conversationDeadline, System.currentTimeMillis() + FOLLOW_UP_WINDOW_MS);
        }
    }

    @Override
    public void onRmsChanged(float rmsdB) { com.example.voiceassistant.features.listenviz.ListenState.rms(rmsdB); }

    @Override
    public void onBufferReceived(byte[] buffer) {}

    @Override
    public void onEndOfSpeech() {
        com.example.voiceassistant.features.listenviz.ListenState.set(com.example.voiceassistant.features.listenviz.ListenState.S.THINKING);
        speechEndedAt = System.currentTimeMillis();
        com.example.voiceassistant.features.hud.HudLatency.GLOBAL.endOfSpeech();
        if (speechStartedAt > 0) speechMillis = speechEndedAt - speechStartedAt;
    }

    @Override
    public void onError(int error) {
        com.example.voiceassistant.features.listenviz.ListenState.recogError(error);
        if (currentState != State.WAKE && currentState != State.LISTENING) return;
        AudioTap tap = finishAudioTap();
        if (tap != null && AudioTap.refusedAudio(error, tap.consumed())) {
            // A recogniser that errors out on outside audio would leave voice lock deaf to everyone.
            if (++tapErrors >= AudioTap.MAX_FAILED_ATTEMPTS) {
                AudioTap.markUnsupported(this, "recogniser error " + error + " " + tapErrors + " times in a row");
                tapErrors = 0;
            }
        } else if (tap != null) {
            tapErrors = 0;
        }
        if (tap != null && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            Log.w(TAG, "Recognizer error " + error + " while taking Jarvis's audio (" + tap.stats() + ")");
        } else if (tap != null) {
            Log.d(TAG, "Nothing recognised from Jarvis's audio (error " + error + ", " + tap.stats() + ")");
        }
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                errorStreak = 0;
                if (currentState == State.LISTENING) {
                    // Words were heard but no final result came: use them rather than lose them.
                    String heard = lastPartial == null ? "" : withoutWakeWord(lastPartial);
                    if (!heard.isEmpty()) {
                        Log.i(TAG, "No final result; using the partial \"" + com.example.voiceassistant.utils.Redactor.text(heard) + "\"");
                        whenOwner(tap, () -> deliver(heard, new ArrayList<>()));
                        return;
                    }
                    if (heldPrefix != null) {
                        // Nothing more came after the pause: run what was said.
                        String held = heldPrefix;
                        heldPrefix = null;
                        process(held, new ArrayList<>());
                        return;
                    }
                }
                noteTapMiss(tap);
                // Only a real attempt at speech (not a cough or the TV) gets "say that again".
                if (error == SpeechRecognizer.ERROR_NO_MATCH && currentState == State.LISTENING && heardSpeech
                        && speechMillis >= 1500 && !promptedRepeat) {
                    // They said something we couldn't make out: ask once, then keep listening quietly.
                    promptedRepeat = true;
                    heardSpeech = false;
                    speechProcessor.promptRepeat();
                    return;
                }
                if (currentState == State.LISTENING && System.currentTimeMillis() > conversationDeadline) {
                    endConversationWithTone();
                } else {
                    scheduleListen(250);
                }
                return;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                paused = true;
                broadcastUi(this, null, getString(R.string.mic_permission_needed));
                endConversationQuietly();
                return;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
            case SpeechRecognizer.ERROR_CLIENT:
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                destroyRecognizer();
                break;
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                if (preferOffline) {
                    // Offline model for this language isn't installed; fall back to online recognition.
                    preferOffline = false;
                    // counted for "what left my phone": speech may now go to Google's online recogniser
                    com.example.voiceassistant.utils.OutboundGuard.noteOnlineSpeech();
                    scheduleListen(200);
                    return;
                }
                broadcastUi(this, null, getString(R.string.language_unavailable));
                break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
            case SpeechRecognizer.ERROR_AUDIO:
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
            default:
                Log.w(TAG, "Recognizer error " + error);
        }
        if (currentState == State.LISTENING && System.currentTimeMillis() > conversationDeadline) {
            endConversationWithTone();
            return;
        }
        retryWithBackoff();
    }

    @Override
    public void onResults(Bundle results) {
        handler.removeCallbacks(quickAnswer);
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) {
            onError(SpeechRecognizer.ERROR_NO_MATCH);
            return;
        }
        errorStreak = 0;
        AudioTap tap = finishAudioTap();
        if (tap != null) {
            tapGotResults = true;
            tapMisses = 0;
            tapErrors = 0;
        }
        long now = System.currentTimeMillis();
        Log.i(TAG, "Results " + (speechEndedAt > 0 ? (now - speechEndedAt) + " ms after end of speech" : "")
                + (firstPartialAt > 0 ? ", first partial at " + (firstPartialAt - listenStartedAt) + " ms" : "")
                + (tap != null ? ", from Jarvis's audio (" + tap.stats() + ")" : ""));
        // Alternatives the recogniser was much less sure of than its best guess are not offered.
        float[] scores = results.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
        Log.i(TAG, "Confidence " + java.util.Arrays.toString(scores));

        if (currentState == State.WAKE) {
            boolean wakeWordSaid = false;
            for (String alternative : matches) wakeWordSaid |= ConfigManager.findWakeWord(this, alternative) != null;
            if (!wakeWordSaid) {
                scheduleListen(150);
                return;
            }
            whenOwner(tap, () -> onWakeResults(matches, scores));
        } else if (currentState == State.LISTENING) {
            String command = withoutWakeWord(matches.get(0));
            if (command.isEmpty()) {
                conversationDeadline = System.currentTimeMillis() + FOLLOW_UP_WINDOW_MS;
                scheduleListen(150);
                return;
            }
            List<String> others = new ArrayList<>();
            for (int i = 1; i < matches.size(); i++) {
                if (Hypotheses.closeEnough(Hypotheses.score(scores, 0), Hypotheses.score(scores, i))) {
                    addAlternative(others, withoutWakeWord(matches.get(i)), command);
                }
            }
            heardConfidence = ConfidenceGate.topScore(scores);
            whenOwner(tap, () -> deliver(command, others));
        }
    }

    /** The wake phrase was heard by the recogniser (offline wake word off): start the conversation. */
    private void onWakeResults(List<String> matches, @Nullable float[] scores) {
        // Check every alternative: the wake word is often not in the top hypothesis.
        for (String alternative : matches) {
            String wakeWord = ConfigManager.findWakeWord(this, alternative);
            if (wakeWord == null) continue;
            String remainder = textAfter(alternative, wakeWord);
            if (remainder.isEmpty()) {
                broadcastUi(this, alternative, null);
                startConversation();
            } else {
                // Other hypotheses that also start with the wake word, for "call ravi" heard as "cool ravi".
                List<String> others = new ArrayList<>();
                float bestScore = Hypotheses.score(scores, matches.indexOf(alternative));
                for (int i = 0; i < matches.size(); i++) {
                    String other = matches.get(i);
                    String w = ConfigManager.findWakeWord(this, other);
                    if (w != null && Hypotheses.closeEnough(bestScore, Hypotheses.score(scores, i))) {
                        addAlternative(others, textAfter(other, w), remainder);
                    }
                }
                playCommandStartSound();
                heardConfidence = ConfidenceGate.scoreAt(scores, matches.indexOf(alternative));
                deliver(remainder, others);
            }
            return;
        }
        scheduleListen(150);
    }

    /**
     * A recognised utterance. When it stops mid-sentence ("send a message to"), listens a few
     * seconds more and joins the rest on, so a pause doesn't cut the user off.
     */
    private void deliver(String command, List<String> others) {
        if (heldPrefix != null) {
            command = heldPrefix + " " + command;
            others = new ArrayList<>(); // the alternatives were for the second half only
            heldPrefix = null;
        } else if (endsMidSentence(command, speechProcessor.hasPendingQuestion())) {
            heldPrefix = command;
            if (currentState != State.LISTENING) setState(State.LISTENING);
            conversationDeadline = System.currentTimeMillis() + CONTINUATION_WINDOW_MS;
            broadcastUi(this, com.example.voiceassistant.utils.Secrets.mask(command) + " …", null);
            scheduleListen(50);
            return;
        }
        process(command, others);
    }

    private void process(String command, List<String> others) {
        promptedRepeat = false;
        float confidence = heardConfidence;
        heardConfidence = ConfidenceGate.UNKNOWN;
        boolean afterInterruption = interrupted;
        interrupted = false;
        ConversationLog.add(this, true, command);
        broadcastUi(this, com.example.voiceassistant.utils.Secrets.mask(command), null);
        if (afterInterruption && BargeInGuard.isStopRequest(command)) {
            // Cut Jarvis off and said "stop" / "be quiet": no spoken goodbye, just the closing tone.
            Log.i(TAG, "Told to stop after an interruption; going quiet");
            endConversationWithTone();
            return;
        }
        onSpeakingStarted();
        speechProcessor.processCommand(command, others, confidence);
    }

    /** Two words or more ending on "to", "and", "the", ... (three when answering a question: "yes send it"). */
    public static boolean endsMidSentence(String text, boolean answering) {
        String t = text.trim();
        if (t.isEmpty() || t.split("\\s+").length < (answering ? 3 : 2)) return false;
        return MID_SENTENCE.matcher(t).matches();
    }

    private String withoutWakeWord(String spoken) {
        String wakeWord = ConfigManager.findWakeWord(this, spoken);
        return wakeWord != null ? textAfter(spoken, wakeWord) : spoken.trim();
    }

    private static void addAlternative(List<String> out, String alternative, String best) {
        if (alternative.isEmpty() || alternative.equalsIgnoreCase(best)) return;
        for (String o : out) if (o.equalsIgnoreCase(alternative)) return;
        out.add(alternative);
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        if (currentState != State.LISTENING) return;
        ArrayList<String> matches = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty() && !matches.get(0).trim().isEmpty()) {
            if (firstPartialAt == 0) firstPartialAt = System.currentTimeMillis();
            tapGotResults = true;
            lastPartial = matches.get(0).trim();
            broadcastUi(this, heldPrefix == null ? lastPartial : heldPrefix + " " + lastPartial, null);
            // "Shall I send it?" -> "yes": don't wait for the recogniser's end-of-speech timeout.
            handler.removeCallbacks(quickAnswer);
            if (heldPrefix == null && speechProcessor.expectsShortAnswer() && speechProcessor.isQuickAnswer(lastPartial)) {
                handler.postDelayed(quickAnswer, QUICK_ANSWER_MS);
            }
        }
    }

    /** A clear yes/no stayed the same for a moment: take it now ("no, make it polite" keeps adding words, so it waits). */
    private final Runnable quickAnswer = () -> {
        if (currentState != State.LISTENING || lastPartial == null || !speechProcessor.isQuickAnswer(lastPartial)) return;
        String answer = withoutWakeWord(lastPartial);
        if (answer.isEmpty()) return;
        Log.i(TAG, "Quick answer \"" + com.example.voiceassistant.utils.Redactor.text(answer) + "\"");
        lastPartial = null;
        AudioTap tap = finishAudioTap();
        cancelRecognizer();
        whenOwner(tap, () -> process(answer, new ArrayList<>()));
    };

    @Override
    public void onEvent(int eventType, Bundle params) {}

    private static String textAfter(String text, String wakeWord) {
        int idx = text.toLowerCase(Locale.ROOT).indexOf(wakeWord);
        if (idx < 0) return text.trim();
        return text.substring(idx + wakeWord.length()).replaceAll("^[\\s,.!]+", "").trim();
    }

    // ------------------------------------------------------------------ sounds & notification

    private void playCommandStartSound() {
        if (earcon != null && audioFocus != null) earcon.start(audioFocus.attributes());
    }

    private String stateDescription() {
        switch (currentState) {
            case PAUSED: return getString(R.string.state_paused);
            case IDLE: return getString(R.string.state_idle);
            case WAKE: return getString(R.string.state_wake, ConfigManager.getWakeWords(this).isEmpty()
                    ? "" : ConfigManager.getWakeWords(this).get(0));
            case LISTENING: return getString(R.string.state_listening);
            case BUSY: return getString(R.string.state_busy);
            default: return getString(R.string.state_stopped);
        }
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent talk = servicePendingIntent(ACTION_TOGGLE, 1);
        PendingIntent pause = servicePendingIntent(ACTION_PAUSE_RESUME, 2);
        PendingIntent quit = servicePendingIntent(ACTION_QUIT, 3);
        return new NotificationCompat.Builder(this, ApplicationClass.CHANNEL_SERVICE)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(stateDescription() + " " + com.example.voiceassistant.features.listenviz.ListenLabels.glyph(com.example.voiceassistant.features.listenviz.ListenState.state()))
                .setSmallIcon(R.drawable.ic_mic)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(0, getString(R.string.action_talk), talk)
                .addAction(0, getString(paused ? R.string.action_resume : R.string.action_pause), pause)
                .addAction(0, getString(R.string.action_quit), quit)
                .build();
    }

    private PendingIntent servicePendingIntent(String action, int requestCode) {
        Intent intent = new Intent(this, VoiceAssistantService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void updateNotification() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification());
        }
    }
}
