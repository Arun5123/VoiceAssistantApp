package com.example.voiceassistant.features.delivery;

import android.content.Context;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Source;
import com.example.voiceassistant.features.sms.SmsInsights;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TimeZone;

/**
 * Reads the phone's messages that may be about orders: the SMS inbox (last 10 days) and the saved WhatsApp, Gmail, other mail and
 * notification texts from the companion store. Nothing leaves the phone. Background thread only (SMS query, Keystore).
 */
final class DeliverySource {
    private DeliverySource() {}

    /** Every candidate message, newest first. Each part is guarded, so one failing source doesn't hide the other. */
    static List<DeliveryMessage> gather(Context ctx, long now) {
        List<DeliveryMessage> out = new ArrayList<>();
        try {
            for (SmsInsights.Message m : SmsInsights.inbox(ctx, (int) (DeliveryRules.WINDOW_MS / 86_400_000L))) {
                if (DeliveryParser.smsCandidate(m.sender, m.body, m.at)) out.add(new DeliveryMessage(m.sender, m.body, "SMS", m.at));
            }
        } catch (RuntimeException e) {
            // no SMS permission or a provider error: the saved messages still count
        }
        try {
            for (MsgRecord r : MsgStore.recent(ctx, now - DeliveryRules.WINDOW_MS)) {
                if (r.source == Source.SMS) continue; // the SMS inbox above has these
                String body = r.thread.isEmpty() ? r.text : r.thread + ". " + r.text;
                out.add(new DeliveryMessage(r.who(), body, label(r.source), r.timeMillis));
            }
        } catch (RuntimeException e) {
            // the saved messages are unreadable (key lost): the SMS part stands
        }
        Collections.sort(out, Comparator.comparingLong((DeliveryMessage m) -> m.at).reversed());
        return out;
    }

    /** Parsed orders, newest first, merged to one state per order. */
    static List<DeliveryItem> orders(List<DeliveryMessage> messages, long now, TimeZone tz) {
        List<DeliveryItem> parsed = new ArrayList<>();
        for (DeliveryMessage m : messages) {
            DeliveryItem d = DeliveryParser.parse(m, tz);
            if (d != null) parsed.add(d);
        }
        return DeliveryRules.merge(parsed, now);
    }

    static String label(Source s) {
        switch (s) {
            case WHATSAPP:
            case WHATSAPP_BUSINESS: return "WhatsApp";
            case GMAIL:
            case OTHER_MAIL: return "Mail";
            default: return "Notification";
        }
    }
}
