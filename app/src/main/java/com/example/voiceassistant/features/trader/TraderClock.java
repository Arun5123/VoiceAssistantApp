package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.utils.JarvisClock;
import com.example.voiceassistant.features.honesty.AlertWatch;
import com.example.voiceassistant.features.honesty.SelfTest;
import com.example.voiceassistant.features.honesty.Served;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.invest.InvestStore;
import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Stock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The background side of the trader features, in the pattern of DividendAlerts: one alarm that only
 * ever wakes the phone on a trading day inside market hours ({@link MarketSchedule}), and only while
 * there is a price alert or an opening / closing note switched on. Each wake-up checks the price
 * alerts (one request for all of them) and sends the notes that are due. Alerts speak (when Jarvis
 * is resting) and post a notification.
 */
public final class TraderClock {
    private TraderClock() {}

    private static final String TAG = "TraderClock";
    private static final int REQUEST = 0x7AD1;
    private static final int NOTIFY_ALERT = 0x7AD2, NOTIFY_OPEN = 0x7AD3, NOTIFY_CLOSE = 0x7AD4;
    private static final int NOTIFY_ALERTS_DOWN = 0x7AD5;

    /** App-start hook (boot starts the app too) and after any change: books the next wake-up, or cancels. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        try {
            SelfTest.maybeRunAsync(app); // the daily data self-test (Wi-Fi + charging only); a no-op the rest of the time
        } catch (RuntimeException ignored) {
            // never stops the market alarm from being booked
        }
        MarketData.WORK.execute(() -> {
            try {
                book(app);
            } catch (RuntimeException e) {
                try {
                    Log.w(TAG, "Could not book the market alarm", e);
                } catch (RuntimeException ignored) {
                    // android.util.Log is a stub on the plain JVM (tests): nothing to log to
                }
            }
        });
    }

    static void book(Context c) {
        LocalDateTime next = nextWake(c);
        if (next == null) {
            Jarvis.cancel(c, Receiver.class, REQUEST);
            return;
        }
        // AlarmManager runs on the real clock: under a debug fake time, book the real moment the fake clock reaches "next".
        Jarvis.scheduleAt(c, Receiver.class, REQUEST, JarvisClock.toReal(next.atZone(NseCalendar.IST).toInstant().toEpochMilli()), null);
    }

    /**
     * The next wake-up on {@link JarvisClock} from the stored switches (null: nothing is on). No network and no Android
     * call, so the JVM dialogue harness replays the trader day with it ("next trader" in dialogues/journeys.dlg).
     */
    public static LocalDateTime nextWake(Context c) {
        return MarketSchedule.next(JarvisClock.now(NseCalendar.IST), TraderData.calendar(c), !TraderStore.alerts(c).isEmpty(),
                TraderStore.openBriefOn(c), TraderStore.closeBriefOn(c));
    }

    /** What a wake-up at the clock's "now" does, with the stored (no network) calendar: the harness's "due trader". */
    public static MarketSchedule.Due dueNow(Context c) {
        return dueAt(c, JarvisClock.now(NseCalendar.IST), TraderData.calendar(c));
    }

    static MarketSchedule.Due dueAt(Context c, LocalDateTime now, NseCalendar cal) {
        return MarketSchedule.due(now, cal, !TraderStore.alerts(c).isEmpty(), TraderStore.openBriefOn(c),
                TraderStore.lastBrief(c, false), TraderStore.closeBriefOn(c), TraderStore.lastBrief(c, true));
    }

    /** Network: {@link MarketData#WORK} only. */
    static void run(Context c) {
        NseCalendar cal = TraderData.refreshedCalendar(c);
        com.example.voiceassistant.features.honesty.Freshness.useCalendar(cal);
        LocalDateTime now = JarvisClock.now(NseCalendar.IST);
        MarketSchedule.Due due = dueAt(c, now, cal);
        if (due.nothing()) return;
        boolean ta = Jarvis.tamil(c);
        if (due.alerts) checkAlerts(c, now.toLocalDate(), ta);
        if (due.openBrief) sendBrief(c, false, now.toLocalDate(), ta);
        if (due.closeBrief) sendBrief(c, true, now.toLocalDate(), ta);
    }

    /** Only today's prices that are fresh count, so a scrip that has not traded today or a delayed feed cannot set an alert off. */
    static Map<String, Tick> todays(Map<String, Tick> ticks, LocalDate today) {
        return AlertWatch.usable(ticks, today, JarvisClock.millis());
    }

    private static void checkAlerts(Context c, LocalDate today, boolean ta) {
        List<PriceAlert> alerts = TraderStore.alerts(c);
        if (alerts.isEmpty()) return;
        Served.begin();
        Map<String, Tick> ticks = todays(TraderData.ticks(PriceAlert.symbols(alerts), true), today);
        if (ticks.isEmpty()) {
            // offline, delayed or nothing traded: no alert can fire on that. After N polls in a row, say so once.
            Served.end();
            if (AlertWatch.pollFailed()) {
                String down = AlertWatch.notice(ta);
                Jarvis.notify(c, NOTIFY_ALERTS_DOWN, ta ? "விலை எச்சரிக்கை" : "Price alerts", down);
                speak(down);
            }
            return;
        }
        AlertWatch.pollOk();
        PriceAlert.Result r = PriceAlert.check(alerts, ticks);
        if (!r.changed) {
            Served.end();
            return;
        }
        TraderStore.applyCheck(c, r);
        if (r.fired.isEmpty()) {
            Served.end();
            return;
        }
        String text = testLabel(ta) + PriceAlert.firedText(r.fired, ticks, ta);
        text = (text + " " + Served.stamp(ta)).trim();
        Jarvis.notify(c, NOTIFY_ALERT, ta ? "விலை எச்சரிக்கை" : "Price alert", text);
        speak(text);
    }

    private static void sendBrief(Context c, boolean closing, LocalDate today, boolean ta) {
        List<Stock> followed = InvestStore.followed(c);
        Served.begin();
        Map<String, Tick> ticks = TraderData.ticks(Brief.symbols(followed), true);
        String text = Brief.text(closing, ticks, followed, InvestStore.holdings(c), ta);
        if (text == null) { // offline: the grace period may still catch it
            Served.end();
            return;
        }
        text = (testLabel(ta) + text + " " + Served.stamp(ta)).trim();
        TraderStore.setLastBrief(c, closing, today);
        Jarvis.notify(c, closing ? NOTIFY_CLOSE : NOTIFY_OPEN, closing ? (ta ? "சந்தை முடிவு" : "Market close") : (ta ? "சந்தை தொடக்கம்" : "Market open"), text);
        speak(InvestStore.disclaimerDue(c) ? text + " " + InvestText.disclaimer(ta) : text);
    }

    /**
     * Debug fake time only: a brief or alert given then is marked as a test, so the user never takes Friday's prices for
     * Monday's. (The "already sent today" marker it saves is put back by DebugQa when the fake time ends.)
     */
    static String testLabel(boolean ta) {
        return JarvisClock.isActive() ? (ta ? "சோதனை நேரம்: " : "Test time: ") : "";
    }

    private static void speak(String text) {
        try {
            Jarvis.converse(conv -> conv.say(text, false, null));
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not speak", e);
        }
    }

    /** Fires at the next wake-up; books the one after first. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult pending = goAsync();
            MarketData.WORK.execute(() -> {
                try {
                    book(app);
                    run(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Market check failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }
}
