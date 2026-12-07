package com.example.voiceassistant.features.dialer;

import android.content.Context;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.VideoProfile;
import android.util.Log;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one place that holds the live telecom calls while Jarvis is the phone app. The in-call service feeds it; the call screen,
 * the notifications and call answering read and command through it. Every command catches its own exceptions and says whether it worked.
 */
@SuppressWarnings("deprecation")
public final class CallHub {
    private static final String TAG = "Dialer";
    private static final CallHub INSTANCE = new CallHub();

    public static CallHub get() {
        return INSTANCE;
    }

    private CallHub() {}

    private final CallBook book = new CallBook();
    private final Map<Call, String> keys = new IdentityHashMap<>();
    private final Map<String, Call> calls = new java.util.HashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private volatile JarvisInCallService service;
    private volatile CallAudioState audio;
    private int nextKey = 1;
    /** Jarvis (call answering) is handling the call right now: the screen says so and does not offer to answer it. */
    private volatile boolean jarvisAnswering;

    // ------------------------------------------------------------------ the service side

    void bind(JarvisInCallService s) {
        service = s;
    }

    void unbind(JarvisInCallService s) {
        if (service == s) service = null;
        synchronized (this) {
            keys.clear();
            calls.clear();
        }
        book.clear();
        jarvisAnswering = false;
        notifyListeners();
    }

    void setAudio(CallAudioState a) {
        audio = a;
        notifyListeners();
    }

    /** A new call. Returns its key. */
    String added(Call call, Context ctx) {
        String key;
        synchronized (this) {
            key = keys.get(call);
            if (key == null) {
                key = "c" + (nextKey++);
                keys.put(call, key);
                calls.put(key, call);
            }
        }
        refresh(call, ctx);
        return key;
    }

    void removed(Call call) {
        String key;
        synchronized (this) {
            key = keys.remove(call);
            if (key != null) calls.remove(key);
        }
        if (key != null) book.remove(key);
        if (book.isEmpty()) jarvisAnswering = false;
        notifyListeners();
    }

    /** Re-reads one call into the book (state, number, name). */
    void refresh(Call call, Context ctx) {
        String key;
        synchronized (this) {
            key = keys.get(call);
        }
        if (key == null) return;
        try {
            Call.Details d = call.getDetails();
            String number = "";
            if (d != null && d.getHandle() != null) number = d.getHandle().getSchemeSpecificPart();
            if (number == null) number = "";
            String name = d == null || d.getCallerDisplayName() == null ? "" : d.getCallerDisplayName();
            if (name.isEmpty() && ctx != null) name = ContactNames.nameFor(ctx, number);
            boolean canHold = d != null && d.can(Call.Details.CAPABILITY_HOLD);
            CallKind kind = CallKind.fromCode(call.getState());
            CallInfo old = book.get(key);
            boolean incoming = old != null ? old.incoming : kind == CallKind.RINGING;
            long at = old == null ? 0 : old.connectedAt;
            if (kind == CallKind.ACTIVE && at == 0) at = d != null && d.getConnectTimeMillis() > 0 ? d.getConnectTimeMillis() : System.currentTimeMillis();
            book.upsert(new CallInfo(key, kind, number, name, incoming, at, canHold));
        } catch (RuntimeException e) {
            Log.w(TAG, "refresh: " + e.getClass().getSimpleName());
        }
        notifyListeners();
    }

    // ------------------------------------------------------------------ reading

    public CallBook book() {
        return book;
    }

    public boolean serviceBound() {
        return service != null;
    }

    public boolean hasRingingCall() {
        return book.ringing() != null;
    }

    public void addListener(Runnable r) {
        if (r != null && !listeners.contains(r)) listeners.add(r);
    }

    public void removeListener(Runnable r) {
        listeners.remove(r);
    }

    private void notifyListeners() {
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (RuntimeException e) {
                Log.w(TAG, "listener: " + e.getClass().getSimpleName());
            }
        }
    }

    public boolean isJarvisAnswering() {
        return jarvisAnswering;
    }

    public void setJarvisAnswering(boolean on) {
        jarvisAnswering = on;
        notifyListeners();
    }

    public int route() {
        CallAudioState a = audio;
        return a == null ? AudioRoutes.EARPIECE : a.getRoute();
    }

    public int supportedRoutes() {
        CallAudioState a = audio;
        return a == null ? (AudioRoutes.EARPIECE | AudioRoutes.SPEAKER) : a.getSupportedRouteMask();
    }

    public boolean isMuted() {
        CallAudioState a = audio;
        return a != null && a.isMuted();
    }

    private synchronized Call callFor(String key) {
        return key == null ? null : calls.get(key);
    }

    // ------------------------------------------------------------------ commands (each returns whether it was sent)

    /** Answers a ringing call as audio only. */
    public boolean answer(String key) {
        try {
            Call c = callFor(key);
            if (c == null || c.getState() != Call.STATE_RINGING) return false;
            c.answer(VideoProfile.STATE_AUDIO_ONLY);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "answer: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Answers the ringing call; with another call going, that one is put on hold by the platform when the second is answered. */
    public boolean answerRinging() {
        CallInfo r = book.ringing();
        return r != null && answer(r.key);
    }

    /** Rejects a ringing call (the caller hears busy / voicemail). */
    public boolean decline(String key) {
        try {
            Call c = callFor(key);
            if (c == null) return false;
            c.reject(false, null);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "decline: " + e.getClass().getSimpleName());
            return false;
        }
    }

    public boolean declineRinging() {
        CallInfo r = book.ringing();
        return r != null && decline(r.key);
    }

    public boolean disconnect(String key) {
        try {
            Call c = callFor(key);
            if (c == null) return false;
            c.disconnect();
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "disconnect: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Ends the call that is up (active, else dialing, else held). */
    public boolean disconnectPrimary() {
        CallInfo p = book.primary();
        return p != null && disconnect(p.key);
    }

    public boolean hold(String key) {
        try {
            Call c = callFor(key);
            if (c == null) return false;
            c.hold();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean unhold(String key) {
        try {
            Call c = callFor(key);
            if (c == null) return false;
            c.unhold();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Call waiting: hold the active call and answer the second one, or swap the held call back. */
    public boolean swap() {
        CallInfo active = book.primary();
        CallInfo held = book.held();
        if (held == null) return false;
        if (active != null && active.kind == CallKind.ACTIVE) hold(active.key);
        return unhold(held.key);
    }

    /** Answers the waiting call and puts the current one on hold. */
    public boolean answerWaiting() {
        CallInfo r = book.ringing();
        if (r == null) return false;
        CallInfo a = book.primary();
        if (a != null && a.kind == CallKind.ACTIVE && a.canHold) hold(a.key);
        return answer(r.key);
    }

    public boolean setMuted(boolean muted) {
        try {
            JarvisInCallService s = service;
            if (s == null) return false;
            s.setMuted(muted);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean setRoute(int route) {
        try {
            JarvisInCallService s = service;
            if (s == null) return false;
            s.setAudioRoute(route);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Sets the route and waits (up to {@code timeoutMs}) until the platform reports it. Background thread only. */
    public boolean setRouteAndWait(int route, long timeoutMs) {
        if (!setRoute(route)) return false;
        long until = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < until) {
            if (route() == route) return true;
            try {
                Thread.sleep(60);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return route() == route;
    }

    public boolean playDtmf(String key, char digit) {
        try {
            Call c = callFor(key);
            if (c == null || !DialString.isDtmf(digit)) return false;
            c.playDtmfTone(digit);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean stopDtmf(String key) {
        try {
            Call c = callFor(key);
            if (c == null) return false;
            c.stopDtmfTone();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Dual SIM: the call is waiting for a SIM to be chosen. */
    public boolean chooseSim(String key, android.telecom.PhoneAccountHandle handle) {
        try {
            Call c = callFor(key);
            if (c == null || handle == null) return false;
            c.phoneAccountSelected(handle, false);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public List<String> keys() {
        List<String> out = new ArrayList<>();
        for (CallInfo i : book.all()) out.add(i.key);
        return out;
    }
}
