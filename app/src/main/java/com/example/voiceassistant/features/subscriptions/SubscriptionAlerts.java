package com.example.voiceassistant.features.subscriptions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.sms.SmsInsights;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The store of the subscription tracker (payees the user said to stop tracking, alerts on/off) and
 * the 10:25 AM check that warns two days before a predicted renewal ("Heads up: Netflix ₹649 renews
 * on Friday."), once per renewal. SIPs and EMIs are auto-debits the user expects, so they get no
 * warning. Needs READ_SMS; quietly does nothing without it.
 */
public final class SubscriptionAlerts {
    private SubscriptionAlerts() {}

    private static final String TAG = "SubscriptionAlerts";
    static final String STORE = "subscriptions";
    private static final String KEY_IGNORED = "ignored";
    private static final String KEY_ALERTS_ON = "alerts_on";
    private static final String KEY_ALERTED = "alerted";
    private static final int REQUEST = 0x5B71;
    private static final int NOTIFY_ID = 0x5B72;
    static final int HOUR = 10, MINUTE = 25;
    /** A year and a bit, so yearly plans are seen twice. */
    static final int DAYS = 400;
    /** Warn this many days before; a missed day (phone off) still warns the day before. */
    static final int WARN_DAYS = 2;

    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "subscriptions");
        t.setDaemon(true);
        return t;
    });

    /** App-start hook (boot starts the app too): books the next daily check while alerts are on. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            if (alertsOn(app)) Jarvis.scheduleDaily(app, Receiver.class, REQUEST, HOUR, MINUTE);
            else Jarvis.cancel(app, Receiver.class, REQUEST);
        });
    }

    // ------------------------------------------------------------------ store

    static boolean alertsOn(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_ALERTS_ON, true);
    }

    static void setAlerts(Context c, boolean on) {
        JsonStore.of(c, STORE).put(KEY_ALERTS_ON, on);
        schedule(c);
    }

    static synchronized Set<String> ignored(Context c) {
        return toSet(JsonStore.of(c, STORE).array(KEY_IGNORED));
    }

    static synchronized void setIgnored(Context c, String name, boolean ignore) {
        Set<String> s = ignored(c);
        if (ignore) s.add(Subscription.key(name));
        else s.remove(Subscription.key(name));
        JsonStore.of(c, STORE).put(KEY_IGNORED, new JSONArray(s));
    }

    private static Set<String> toSet(JSONArray a) {
        Set<String> out = new HashSet<>();
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    /** Recurring charges from the inbox (background thread). */
    static List<Subscription> scan(Context c, LocalDate today) {
        List<SmsInsights.Message> inbox = SmsInsights.inbox(c, DAYS);
        return SubscriptionDetector.detect(PaymentSms.fromMessages(inbox), today, ZoneId.systemDefault(), ignored(c));
    }

    // ------------------------------------------------------------------ the daily check

    /** Renewals to warn about today: in 1..{@link #WARN_DAYS} days, not SIP/EMI, not warned before. */
    public static List<Subscription> toAlert(List<Subscription> subs, LocalDate today, Collection<String> alerted) {
        List<Subscription> out = new ArrayList<>();
        for (Subscription s : SubscriptionDetector.renewingBetween(subs, today.plusDays(1), today.plusDays(WARN_DAYS))) {
            if (s.kind == Services.Kind.SIP || s.kind == Services.Kind.EMI) continue;
            if (!alerted.contains(alertKey(s))) out.add(s);
        }
        return out;
    }

    static String alertKey(Subscription s) {
        return s.key() + "|" + s.next;
    }

    /** Keeps the "warned" list short: entries for renewals more than 40 days ago go. */
    static List<String> prune(Collection<String> keys, LocalDate today) {
        List<String> out = new ArrayList<>();
        for (String k : keys) {
            int bar = k.lastIndexOf('|');
            try {
                if (bar > 0 && !LocalDate.parse(k.substring(bar + 1)).isBefore(today.minusDays(40))) out.add(k);
            } catch (RuntimeException ignored) {
                // drop malformed entries
            }
        }
        return out;
    }

    static void check(Context c) {
        if (!alertsOn(c) || !SmsInsights.canReadInbox(c)) return;
        LocalDate today = LocalDate.now();
        List<Subscription> due;
        Set<String> alerted;
        synchronized (SubscriptionAlerts.class) {
            alerted = toSet(JsonStore.of(c, STORE).array(KEY_ALERTED));
            due = toAlert(scan(c, today), today, alerted);
            if (due.isEmpty()) return;
            for (Subscription s : due) alerted.add(alertKey(s));
            JsonStore.of(c, STORE).put(KEY_ALERTED, new JSONArray(prune(alerted, today)));
        }
        boolean ta = Jarvis.tamil(c);
        String text = SubText.alert(due, today, ta);
        Jarvis.notify(c, NOTIFY_ID, ta ? "சப்ஸ்கிரிப்ஷன் புதுப்பிப்பு" : "Subscription renewing soon", text);
        Jarvis.announce(text);
    }

    /** Fires at 10:25 every day; books the next one first. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            schedule(app);
            PendingResult pending = goAsync();
            WORK.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Subscription check failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }
}
