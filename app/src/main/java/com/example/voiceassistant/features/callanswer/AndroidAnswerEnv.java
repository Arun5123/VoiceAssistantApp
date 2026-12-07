package com.example.voiceassistant.features.callanswer;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import com.example.voiceassistant.features.dialer.AnswerPath;
import com.example.voiceassistant.features.dialer.AudioRoutes;
import com.example.voiceassistant.features.dialer.CallHub;
import com.example.voiceassistant.features.dialer.CallInfo;
import com.example.voiceassistant.features.dialer.CallKind;
import com.example.voiceassistant.features.dialer.DialerRole;
import com.example.voiceassistant.features.voicetone.VoiceTones;
import com.example.voiceassistant.services.VoiceAssistantService;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The real phone behind {@link AnswerEnv}. Acoustic approach: a normal app cannot put sound into the call or read the
 * caller's voice from it, so Jarvis answers, turns the loudspeaker on, speaks out loud (the phone's mic carries it to the
 * caller) and listens through the mic (the caller comes out of the speaker). Each step logs "CALLANSWER step=... ok/fail".
 * Runs on a background thread; the recogniser, TTS creation and the assistant's mic pause hop to the main thread.
 */
@SuppressWarnings("deprecation")
final class AndroidAnswerEnv implements AnswerEnv {
    private static final String TAG = "CallAnswer";
    private static final long SPEAK_MAX_MS = 25_000L;
    private static final long SETTLE_MS = 600L;

    private final Context ctx;
    private final boolean tamil;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager audio;
    private volatile TextToSpeech tts;
    private volatile boolean ttsReady;
    private int prevVoiceVolume = -1;
    private boolean prevSpeaker;
    private boolean speakerTouched;
    /** Chosen at accept(): through the in-call service when Jarvis is the phone app and holds the ringing call, else the old telecom calls. */
    private volatile AnswerPath.Path path = AnswerPath.Path.TELECOM;
    private volatile String hubKey = "";
    private int prevRoute = -1;
    private MuteTimeline timeline;

    AndroidAnswerEnv(Context context, boolean tamil) {
        this.ctx = context.getApplicationContext();
        this.tamil = tamil;
        this.audio = ctx.getSystemService(AudioManager.class);
    }

    private static void step(String name, boolean ok, String detail) {
        Log.i(TAG, "CALLANSWER step=" + name + " " + (ok ? "ok" : "fail") + (detail == null || detail.isEmpty() ? "" : " (" + detail + ")"));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public long now() {
        return System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ answer / end

    @Override
    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    public boolean accept() {
        boolean ok = false;
        String why = "";
        try {
            CallHub hub = CallHub.get();
            path = AnswerPath.choose(DialerRole.held(ctx), hub.serviceBound(), hub.hasRingingCall());
            step("path", true, path.name());
            if (path == AnswerPath.Path.IN_CALL) {
                CallInfo ring = hub.book().ringing();
                hubKey = ring == null ? "" : ring.key;
                hub.setJarvisAnswering(true);
                prevRoute = hub.route();
                if (hub.answer(hubKey)) {
                    long until = System.currentTimeMillis() + 3_500L;
                    while (System.currentTimeMillis() < until) {
                        CallInfo i = hub.book().get(hubKey);
                        if (i != null && i.kind == CallKind.ACTIVE) {
                            ok = true;
                            break;
                        }
                        sleep(100);
                    }
                    if (!ok) why = "in-call answer sent but the call never became active";
                } else {
                    why = "in-call answer was refused";
                }
                step("answered", ok, why);
                return ok;
            }
            TelecomManager tm = ctx.getSystemService(TelecomManager.class);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                why = "needs Android 8";
            } else if (!AnswerPhone.has(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) {
                why = "no ANSWER_PHONE_CALLS permission";
            } else if (tm == null) {
                why = "no telecom service";
            } else {
                tm.acceptRingingCall();
                long until = System.currentTimeMillis() + 3_500L;
                while (System.currentTimeMillis() < until) {
                    if (AnswerPhone.callState(ctx) == TelephonyManager.CALL_STATE_OFFHOOK) {
                        ok = true;
                        break;
                    }
                    sleep(150);
                }
                if (!ok) why = "call state never became offhook";
            }
        } catch (RuntimeException e) {
            why = e.getClass().getSimpleName();
        }
        step("answered", ok, why);
        return ok;
    }

    @Override
    public boolean callActive() {
        if (path == AnswerPath.Path.IN_CALL) {
            CallInfo i = CallHub.get().book().get(hubKey);
            return i != null && (i.kind == CallKind.ACTIVE || i.kind == CallKind.HOLDING);
        }
        int s = AnswerPhone.callState(ctx);
        if (s >= 0) return s == TelephonyManager.CALL_STATE_OFFHOOK;
        return audio != null && audio.getMode() == AudioManager.MODE_IN_CALL;
    }

    @Override
    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    public boolean endCall() {
        boolean ok = false;
        String why = "";
        try {
            if (path == AnswerPath.Path.IN_CALL && CallHub.get().disconnect(hubKey)) {
                step("ended", true, "in-call disconnect");
                return true;
            }
            TelecomManager tm = ctx.getSystemService(TelecomManager.class);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || tm == null) why = "unsupported";
            else if (!AnswerPhone.has(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) why = "no permission";
            else ok = tm.endCall();
        } catch (RuntimeException e) {
            why = e.getClass().getSimpleName();
        }
        step("ended", ok, why);
        return ok;
    }

    // ------------------------------------------------------------------ audio

    @Override
    public boolean speakerOn() {
        boolean ok = false;
        String why = "";
        try {
            if (path == AnswerPath.Path.IN_CALL) {
                // Through the in-call service: ask for the speaker route, then wait for the platform to report it.
                ok = CallHub.get().setRouteAndWait(AudioRoutes.SPEAKER, 1_500L);
                why = "route=" + CallHub.get().route() + " (8 is speaker)";
                step("speakerOn", ok, why);
                return ok;
            }
            if (audio == null) {
                why = "no audio service";
            } else {
                prevSpeaker = audio.isSpeakerphoneOn();
                speakerTouched = true;
                boolean device = false;
                boolean routed = false;
                // setCommunicationDevice() only says the request was accepted; the truth is getCommunicationDevice(), which can lag
                // the call connecting by a second. Ask, wait, ask again once, and trust only the device type.
                for (int attempt = 0; attempt < 2 && !routed; attempt++) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        for (AudioDeviceInfo d : audio.getAvailableCommunicationDevices()) {
                            if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                                device = audio.setCommunicationDevice(d);
                                break;
                            }
                        }
                    }
                    audio.setSpeakerphoneOn(true);
                    long until = System.currentTimeMillis() + 1_200L;
                    while (System.currentTimeMillis() < until) {
                        sleep(120);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            AudioDeviceInfo cur = audio.getCommunicationDevice();
                            routed = cur != null && cur.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
                        } else {
                            routed = audio.isSpeakerphoneOn();
                        }
                        if (routed) break;
                    }
                }
                ok = routed;
                String cur = "n/a";
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AudioDeviceInfo cd = audio.getCommunicationDevice();
                    cur = cd == null ? "none" : String.valueOf(cd.getType());
                }
                why = "setCommunicationDevice=" + device + " communicationDeviceType=" + cur + " (2 is speaker) isSpeakerphoneOn(hint)=" + audio.isSpeakerphoneOn();
            }
        } catch (RuntimeException e) {
            why = e.getClass().getSimpleName();
        }
        step("speakerOn", ok, why);
        return ok;
    }

    @Override
    public boolean raiseVolume() {
        boolean ok = false;
        String why = "";
        try {
            if (audio != null) {
                int max = audio.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
                int target = Math.max(1, Math.round(max * 0.9f));
                prevVoiceVolume = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL);
                audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, target, 0);
                int now = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL);
                ok = now >= target - 1;
                why = prevVoiceVolume + " -> " + now + " of " + max;
            }
        } catch (RuntimeException e) {
            why = e.getClass().getSimpleName();
        }
        step("volumeSet", ok, why);
        return ok;
    }

    @Override
    public void restoreAudio() {
        try {
            if (path == AnswerPath.Path.IN_CALL) {
                CallHub.get().setJarvisAnswering(false);
                if (prevRoute >= 0 && callActive()) CallHub.get().setRoute(prevRoute);
            }
            if (audio != null) {
                if (prevVoiceVolume >= 0) audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, prevVoiceVolume, 0);
                if (speakerTouched) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audio.clearCommunicationDevice();
                    audio.setSpeakerphoneOn(prevSpeaker);
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "restore audio: " + e.getClass().getSimpleName());
        }
        TextToSpeech t = tts;
        tts = null;
        if (t != null) {
            try {
                t.stop();
                t.shutdown();
            } catch (RuntimeException e) {
                Log.w(TAG, "tts shutdown: " + e.getClass().getSimpleName());
            }
        }
        step("audioRestored", true, "");
    }

    // ------------------------------------------------------------------ the assistant's own mic

    @Override
    public void pauseMic() {
        CountDownLatch l = new CountDownLatch(1);
        main.post(() -> {
            try {
                VoiceAssistantService.suspendListening();
            } catch (RuntimeException e) {
                Log.w(TAG, "pause mic: " + e.getClass().getSimpleName());
            }
            l.countDown();
        });
        try {
            l.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        sleep(300);
    }

    // ------------------------------------------------------------------ private handling (the caller must not hear the owner or the room)

    @Override
    public boolean beginPrivate() {
        boolean ok = false;
        try {
            final CallHub hub = CallHub.get();
            final boolean viaHub = path == AnswerPath.Path.IN_CALL;
            timeline = new MuteTimeline(new MuteTimeline.Control() {
                @Override
                public boolean isMuted() {
                    if (viaHub) return hub.isMuted();
                    return audio != null && audio.isMicrophoneMute();
                }

                @Override
                public void setMuted(boolean muted) {
                    boolean sent = viaHub && hub.setMuted(muted);
                    if (!sent && audio != null) audio.setMicrophoneMute(muted);
                    if (viaHub && sent) {
                        // The platform confirms through the call audio state; wait briefly so "muted" is real before speaking.
                        long until = System.currentTimeMillis() + 600L;
                        while (System.currentTimeMillis() < until && hub.isMuted() != muted) sleep(40);
                    }
                }
            }, AnswerEnvPad.INSTANCE, MuteTimeline.PAD_MS);
            ok = timeline.begin();
        } catch (RuntimeException e) {
            Log.w(TAG, "private mute: " + e.getClass().getSimpleName());
        }
        step("muted", ok, path.name());
        return ok;
    }

    @Override
    public void endPrivate() {
        MuteTimeline t = timeline;
        timeline = null;
        if (t == null) return;
        t.restore();
        step("muteRestored", true, String.valueOf(t.log()));
    }

    /** Sleeps the pad on the TTS thread. */
    private static final class AnswerEnvPad implements MuteTimeline.Pad {
        static final AnswerEnvPad INSTANCE = new AnswerEnvPad();

        @Override
        public void pause(long ms) {
            sleep(ms);
        }
    }

    @Override
    public void resumeMic() {
        main.post(() -> {
            try {
                VoiceAssistantService.resumeListening();
            } catch (RuntimeException e) {
                Log.w(TAG, "resume mic: " + e.getClass().getSimpleName());
            }
        });
    }

    // ------------------------------------------------------------------ speaking

    private boolean ensureTts() {
        if (tts != null) return ttsReady;
        CountDownLatch ready = new CountDownLatch(1);
        main.post(() -> {
            try {
                tts = new TextToSpeech(ctx, status -> {
                    ttsReady = status == TextToSpeech.SUCCESS;
                    ready.countDown();
                });
            } catch (RuntimeException e) {
                ready.countDown();
            }
        });
        try {
            ready.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        TextToSpeech t = tts;
        if (!ttsReady || t == null) return false;
        try {
            Locale want = tamil ? new Locale("ta", "IN") : new Locale("en", "IN");
            int r = t.setLanguage(want);
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                want = Locale.ENGLISH;
                t.setLanguage(want);
            }
            VoiceTones.apply(ctx, t, want);
        } catch (RuntimeException e) {
            Log.w(TAG, "tts setup: " + e.getClass().getSimpleName());
        }
        return true;
    }

    @Override
    public Spoke speak(String text, boolean mediaUsage) {
        boolean started = false;
        boolean done = false;
        boolean hung = false;
        String why = "";
        try {
            if (!ensureTts()) {
                why = "TTS engine not ready";
            } else {
                TextToSpeech t = tts;
                CountDownLatch startL = new CountDownLatch(1);
                CountDownLatch doneL = new CountDownLatch(1);
                AtomicBoolean st = new AtomicBoolean();
                AtomicBoolean err = new AtomicBoolean();
                t.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {
                        MuteTimeline mt = timeline;
                        if (mt != null) mt.speakStart();
                        st.set(true);
                        startL.countDown();
                    }

                    @Override
                    public void onDone(String id) {
                        MuteTimeline mt = timeline;
                        if (mt != null) mt.speakEnd();
                        doneL.countDown();
                    }

                    @Override
                    public void onError(String id) {
                        MuteTimeline mt = timeline;
                        if (mt != null) mt.speakEnd();
                        err.set(true);
                        startL.countDown();
                        doneL.countDown();
                    }
                });
                t.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(mediaUsage ? AudioAttributes.USAGE_MEDIA : AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                int rc = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ca" + System.nanoTime());
                if (rc != TextToSpeech.SUCCESS) {
                    why = "speak() returned " + rc;
                } else {
                    startL.await(4, TimeUnit.SECONDS);
                    started = st.get();
                    if (!started) {
                        why = err.get() ? "TTS error" : "TTS never started";
                        t.stop();
                        MuteTimeline mt0 = timeline;
                        if (mt0 != null) mt0.speakEnd();
                    } else {
                        long until = System.currentTimeMillis() + SPEAK_MAX_MS;
                        while (System.currentTimeMillis() < until) {
                            if (doneL.await(200, TimeUnit.MILLISECONDS)) {
                                done = !err.get();
                                break;
                            }
                            if (!callActive()) {
                                t.stop();
                                MuteTimeline mt = timeline;
                                if (mt != null) mt.speakEnd();
                                hung = true;
                                why = "caller hung up";
                                break;
                            }
                        }
                        if (!done && !hung && why.isEmpty()) why = err.get() ? "TTS error" : "greeting timed out";
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            why = e.getClass().getSimpleName();
        }
        MuteTimeline mt1 = timeline;
        if (mt1 != null) mt1.speakEnd(); // idempotent: the window is closed on every way out of speak()
        step(mediaUsage ? "ttsMedia" : "tts", started && done, (started ? "started" : "not started") + (why.isEmpty() ? "" : ", " + why));
        return new Spoke(started, done, hung);
    }

    // ------------------------------------------------------------------ listening

    @Override
    public Heard listen(long maxMs) {
        sleep(SETTLE_MS); // let the loudspeaker tail die so the recogniser does not hear Jarvis
        long begin = System.currentTimeMillis();
        AtomicReference<String> text = new AtomicReference<>("");
        AtomicReference<String> partial = new AtomicReference<>("");
        AtomicInteger error = new AtomicInteger(-1);
        AtomicBoolean fin = new AtomicBoolean();
        final float[] maxRms = {-2f};
        AtomicReference<SpeechRecognizer> recRef = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        main.post(() -> {
            try {
                if (!AnswerPhone.has(ctx, Manifest.permission.RECORD_AUDIO) || !SpeechRecognizer.isRecognitionAvailable(ctx)) {
                    error.set(-2);
                    fin.set(true);
                    done.countDown();
                    return;
                }
                SpeechRecognizer rec = SpeechRecognizer.createSpeechRecognizer(ctx);
                recRef.set(rec);
                rec.setRecognitionListener(new RecognitionListener() {
                    @Override
                    public void onReadyForSpeech(Bundle params) {
                    }

                    @Override
                    public void onBeginningOfSpeech() {
                    }

                    @Override
                    public void onRmsChanged(float rmsdB) {
                        if (rmsdB > maxRms[0]) maxRms[0] = rmsdB;
                    }

                    @Override
                    public void onBufferReceived(byte[] buffer) {
                    }

                    @Override
                    public void onEndOfSpeech() {
                    }

                    @Override
                    public void onError(int code) {
                        error.set(code);
                        fin.set(true);
                        done.countDown();
                    }

                    @Override
                    public void onResults(Bundle results) {
                        ArrayList<String> l = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (l != null && !l.isEmpty()) text.set(l.get(0));
                        fin.set(true);
                        done.countDown();
                    }

                    @Override
                    public void onPartialResults(Bundle partialResults) {
                        ArrayList<String> l = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (l != null && !l.isEmpty()) partial.set(l.get(0));
                    }

                    @Override
                    public void onEvent(int eventType, Bundle params) {
                    }
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
                i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
                i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
                rec.startListening(i);
            } catch (RuntimeException e) {
                error.set(-3);
                fin.set(true);
                done.countDown();
            }
        });
        boolean hung = false;
        boolean stopped = false;
        try {
            while (!done.await(200, TimeUnit.MILLISECONDS)) {
                long used = System.currentTimeMillis() - begin;
                if (!callActive()) {
                    hung = true;
                    break;
                }
                if (used > maxMs && !stopped) {
                    stopped = true;
                    main.post(() -> {
                        SpeechRecognizer r = recRef.get();
                        if (r != null) r.stopListening();
                    });
                }
                if (used > maxMs + 2_500L) break;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        main.post(() -> {
            SpeechRecognizer r = recRef.get();
            if (r != null) {
                try {
                    r.cancel();
                    r.destroy();
                } catch (RuntimeException e) {
                    Log.w(TAG, "recognizer cleanup: " + e.getClass().getSimpleName());
                }
            }
        });
        String said = text.get().isEmpty() ? partial.get() : text.get();
        int code = error.get();
        boolean recognizerOk = code == -1 || code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        boolean heard = !said.isEmpty() || code == SpeechRecognizer.ERROR_NO_MATCH;
        int rmsLevel = Math.max(0, Math.round((maxRms[0] + 2f) * 100f));
        if (!recognizerOk && !hung && said.isEmpty()) {
            long left = maxMs - (System.currentTimeMillis() - begin);
            if (left > 2_000L) heard = probeMic(left);
            Log.i(TAG, "CALLANSWER step=recognizer fail (code " + code + "), mic probe heard=" + heard);
        }
        step("micHeard", heard, "text=" + said.length() + " chars, recognizer code=" + code + ", level=" + rmsLevel + (timeline != null ? ", callMuted=true" : ""));
        return new Heard(said, heard, recognizerOk, hung, rmsLevel);
    }

    /** Fallback when the recogniser fails: listen on the raw mic just to see whether the caller spoke. */
    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    private boolean probeMic(long ms) {
        AudioRecord rec = null;
        try {
            if (!AnswerPhone.has(ctx, Manifest.permission.RECORD_AUDIO)) return false;
            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) return false;
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2);
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return false;
            rec.startRecording();
            short[] buf = new short[rate / 10];
            ArrayList<Integer> levels = new ArrayList<>();
            long until = System.currentTimeMillis() + Math.min(ms, 10_000L);
            while (System.currentTimeMillis() < until && callActive()) {
                int n = rec.read(buf, 0, buf.length);
                if (n <= 0) break;
                levels.add(Loudness.level(buf, n));
            }
            int[] arr = new int[levels.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = levels.get(i);
            return Loudness.heardSpeech(arr, 900, 3);
        } catch (RuntimeException e) {
            Log.w(TAG, "mic probe: " + e.getClass().getSimpleName());
            return false;
        } finally {
            if (rec != null) {
                try {
                    rec.stop();
                } catch (RuntimeException ignored) {
                    // not recording
                }
                rec.release();
            }
        }
    }

    @Override
    public void log(String line) {
        Log.i(TAG, "CALLANSWER diag " + line);
    }
}
