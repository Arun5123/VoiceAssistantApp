package com.example.voiceassistant.features.safety;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Texts a list of emergency contacts and waits (briefly) for the phone to confirm each text left,
 * so Jarvis never says "sent" when there was no signal. A contact whose text fails is retried once
 * on each other SIM. Long texts go as multipart SMS. Start and report on the main thread.
 */
final class SmsDelivery {
    enum Status { SENT, UNCONFIRMED, NO_SIGNAL, FAILED }

    /** Who got the text. {@code UNCONFIRMED} (no answer from the radio in time) counts as sent. */
    static final class Outcome {
        final List<SafetyStore.EmergencyContact> sent = new ArrayList<>();
        final List<SafetyStore.EmergencyContact> noSignal = new ArrayList<>();
        final List<SafetyStore.EmergencyContact> failed = new ArrayList<>();

        /** Nobody got it and at least one failure was "no service / radio off". */
        boolean noSignalOnly() {
            return sent.isEmpty() && !noSignal.isEmpty();
        }

        List<SafetyStore.EmergencyContact> notSent() {
            List<SafetyStore.EmergencyContact> all = new ArrayList<>(noSignal);
            all.addAll(failed);
            return all;
        }
    }

    interface Done {
        void on(Outcome outcome);
    }

    private static final String TAG = "SmsDelivery";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static int nonce;

    /** The final word on one contact's text from the per-part results (Activity.RESULT_OK = -1). */
    static Status statusOf(List<Integer> codes, int expectedParts) {
        boolean failed = false;
        for (int code : codes) {
            if (code == SmsManager.RESULT_ERROR_NO_SERVICE || code == SmsManager.RESULT_ERROR_RADIO_OFF) return Status.NO_SIGNAL;
            if (code != Activity.RESULT_OK) failed = true;
        }
        if (failed) return Status.FAILED;
        if (expectedParts <= 0 || codes.size() < expectedParts) return Status.UNCONFIRMED;
        return Status.SENT;
    }

    private final Context ctx;
    private final List<SafetyStore.EmergencyContact> to;
    private final String text;
    private final Done done;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String action;
    private final int[] attempt;
    private final int[] expected;
    private final List<List<Integer>> codes = new ArrayList<>();
    private final Status[] status;
    private final boolean[] sawNoSignal;
    private List<SmsManager> sims = new ArrayList<>();
    private BroadcastReceiver receiver;
    private boolean finished;

    private SmsDelivery(Context ctx, List<SafetyStore.EmergencyContact> to, String text, Done done) {
        this.ctx = ctx.getApplicationContext();
        this.to = new ArrayList<>(to);
        this.text = text;
        this.done = done;
        this.action = this.ctx.getPackageName() + ".SOS_SMS_SENT." + System.currentTimeMillis() + "." + (++nonce);
        this.attempt = new int[to.size()];
        this.expected = new int[to.size()];
        this.status = new Status[to.size()];
        this.sawNoSignal = new boolean[to.size()];
        for (int i = 0; i < to.size(); i++) codes.add(new ArrayList<>());
    }

    /** Main thread. Reports once, after every text is confirmed or after {@code waitMs}. */
    static void send(Context ctx, List<SafetyStore.EmergencyContact> to, String text, long waitMs, Done done) {
        new SmsDelivery(ctx, to, text, done).start(waitMs);
    }

    private void start(long waitMs) {
        if (to.isEmpty()) {
            finish();
            return;
        }
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                onPartResult(intent.getData(), getResultCode());
            }
        };
        IntentFilter filter = new IntentFilter(action);
        filter.addDataScheme("sos");
        try {
            ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (RuntimeException e) {
            receiver = null; // Still send; results just stay unconfirmed.
        }
        main.postDelayed(this::finish, waitMs);
        IO.execute(() -> {
            List<SmsManager> s = SafetyDevice.smsManagers(ctx);
            main.post(() -> {
                sims = s;
                for (int i = 0; i < to.size(); i++) sendTo(i);
            });
        });
    }

    /** Main thread: queues contact {@code i}'s text on SIM number {@code attempt[i]}. */
    private void sendTo(int i) {
        if (finished) return;
        if (sims.isEmpty()) {
            resolve(i, Status.FAILED);
            return;
        }
        SmsManager sms = sims.get(attempt[i]);
        int a = attempt[i];
        String number = to.get(i).number;
        codes.get(i).clear();
        status[i] = null;
        IO.execute(() -> {
            int parts = 0;
            boolean ok;
            try {
                ArrayList<String> split = sms.divideMessage(text);
                ArrayList<PendingIntent> sent = new ArrayList<>();
                for (int j = 0; j < split.size(); j++) {
                    Intent in = new Intent(action).setPackage(ctx.getPackageName())
                            .setData(Uri.parse("sos://" + i + "/" + a + "/" + j));
                    sent.add(PendingIntent.getBroadcast(ctx, 0, in, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
                }
                parts = split.size();
                if (split.size() == 1) sms.sendTextMessage(number, null, split.get(0), sent.get(0), null);
                else sms.sendMultipartTextMessage(number, null, split, sent, null);
                ok = true;
            } catch (RuntimeException e) {
                Log.e(TAG, "SMS failed: " + e.getMessage());
                ok = false;
            }
            int p = parts;
            boolean queued = ok;
            main.post(() -> {
                if (finished || attempt[i] != a) return;
                if (!queued) {
                    retryOrResolve(i, Status.FAILED);
                    return;
                }
                expected[i] = p;
                if (receiver == null) resolve(i, Status.UNCONFIRMED);
                else check(i);
            });
        });
    }

    private void onPartResult(Uri data, int code) {
        if (finished || data == null) return;
        List<String> seg = data.getPathSegments();
        try {
            int i = Integer.parseInt(data.getHost());
            int a = Integer.parseInt(seg.get(0));
            if (i < 0 || i >= to.size() || attempt[i] != a || status[i] != null) return;
            codes.get(i).add(code);
            check(i);
        } catch (RuntimeException ignored) {
        }
    }

    private void check(int i) {
        if (expected[i] <= 0) return; // Results arrived before the send call returned; wait for it.
        Status s = statusOf(codes.get(i), expected[i]);
        if (s == Status.UNCONFIRMED) return;
        if (s == Status.SENT) resolve(i, s);
        else retryOrResolve(i, s);
    }

    private void retryOrResolve(int i, Status s) {
        if (s == Status.NO_SIGNAL) sawNoSignal[i] = true;
        if (attempt[i] + 1 < sims.size()) {
            Log.w(TAG, "Contact " + i + " failed (" + s + ") on SIM " + attempt[i] + ", trying the other SIM");
            attempt[i]++;
            expected[i] = 0;
            sendTo(i);
            return;
        }
        resolve(i, sawNoSignal[i] ? Status.NO_SIGNAL : s);
    }

    private void resolve(int i, Status s) {
        status[i] = s;
        for (Status x : status) if (x == null) return;
        finish();
    }

    private void finish() {
        if (finished) return;
        finished = true;
        main.removeCallbacksAndMessages(null);
        if (receiver != null) {
            try {
                ctx.unregisterReceiver(receiver);
            } catch (RuntimeException ignored) {
            }
        }
        Outcome o = new Outcome();
        for (int i = 0; i < to.size(); i++) {
            Status s = status[i] != null ? status[i] : Status.UNCONFIRMED;
            if (s == Status.SENT || s == Status.UNCONFIRMED) o.sent.add(to.get(i));
            else if (s == Status.NO_SIGNAL) o.noSignal.add(to.get(i));
            else o.failed.add(to.get(i));
        }
        done.on(o);
    }
}
