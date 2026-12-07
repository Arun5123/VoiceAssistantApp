package com.example.voiceassistant.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Log;

import com.example.voiceassistant.features.ledger.LedgerSmsReceiver;
import com.example.voiceassistant.features.safety.FindPhoneSmsReceiver;
import com.example.voiceassistant.features.sms.SmsInsightsReceiver;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The one receiver for incoming SMS (review O2). It parses the message once and hands the same sender, text and time to each
 * handler in a fixed order, each in its own try/catch:
 * <ol>
 * <li>find my phone ("&lt;code&gt; locate / ring"; time-critical, replies within about 10 s),</li>
 * <li>call-assistant replies (texts from callers Jarvis texted back),</li>
 * <li>the money book and companion (ledger),</li>
 * <li>bank payments into the expense tracker (sms insights).</li>
 * </ol>
 * One goAsync covers every handler that needs background time; the broadcast is finished after the last of them.
 * A find-my-phone command goes to find-my-phone only ({@link #handlersFor}).
 */
public class SmsInbox extends BroadcastReceiver {
    private static final String TAG = "SmsInbox";

    /** One incoming SMS, parsed once. */
    static final class Sms {
        final String from;
        final String body;
        final long timeMs;

        Sms(String from, String body, long timeMs) {
            this.from = from;
            this.body = body;
            this.timeMs = timeMs;
        }
    }

    /** The fixed order. Each handler keeps its own checks (settings, sender) and its own background thread. */
    static final List<SmsFanout.Entry<Context, Sms>> HANDLERS = Collections.unmodifiableList(Arrays.asList(
            new SmsFanout.Entry<>("findphone", (c, s, hold) -> FindPhoneSmsReceiver.onSms(c, s.from, s.body, hold)),
            new SmsFanout.Entry<>("callreply", (c, s, hold) -> SmsReplyReceiver.onSms(c, s.from, s.body)),
            new SmsFanout.Entry<>("ledger", (c, s, hold) -> LedgerSmsReceiver.onSms(c, s.from, s.body, hold)),
            new SmsFanout.Entry<>("insights", (c, s, hold) -> SmsInsightsReceiver.onSms(c, s.from, s.body, s.timeMs, hold))));

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        Sms sms = parse(intent);
        if (sms == null) return;
        Context app = context.getApplicationContext();
        SmsFanout.dispatch(app, sms, handlersFor(sms.body), () -> {
            PendingResult pending = goAsync();
            return pending::finish; // always released, or the system ANRs the broadcast
        }, (name, e) -> Log.w(TAG, name + " couldn't handle an SMS: " + e.getClass().getSimpleName()));
    }

    /**
     * Batch 16 (S10): a find-my-phone command ("&lt;code&gt; locate / ring", right or wrong code) goes to find-my-phone ONLY, so the
     * code is never saved by companion mode, the money book or the expense tracker, and never read back in a message report.
     */
    static List<SmsFanout.Entry<Context, Sms>> handlersFor(String body) {
        return com.example.voiceassistant.features.safety.SmsCommandParser.looksLikeCommand(body) ? HANDLERS.subList(0, 1) : HANDLERS;
    }

    /** The sender, the text of all parts and the time, or null for a malformed or empty message. */
    static Sms parse(Intent intent) {
        SmsMessage[] parts;
        try {
            parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        } catch (RuntimeException e) {
            return null; // malformed PDU: nothing to hand on
        }
        if (parts == null || parts.length == 0 || parts[0] == null) return null;
        StringBuilder body = new StringBuilder();
        for (SmsMessage p : parts) if (p != null && p.getMessageBody() != null) body.append(p.getMessageBody());
        return new Sms(parts[0].getOriginatingAddress(), body.toString(), parts[0].getTimestampMillis());
    }
}
