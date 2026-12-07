package com.example.voiceassistant.features.invest;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The daily dividend check for the shares on the watchlist and in the holdings (8:40 AM): a newly
 * declared dividend, or an ex-date within three days, gives one notification, each once. The
 * upcoming events are also kept for the morning briefing ({@link #briefingLine}). "Stop dividend
 * alerts" turns it off. Nothing happens while both lists are empty.
 */
public final class DividendAlerts {
    private DividendAlerts() {}

    private static final String TAG = "DividendAlerts";
    private static final int REQUEST = 0xD1F1;
    private static final int NOTIFY_ID = 0xD1F2;
    static final int HOUR = 8, MINUTE = 40;
    /** An ex-date this many days away or nearer is "soon". */
    public static final int SOON_DAYS = 3;

    /** One thing to tell the user. */
    public static final class Alert {
        public final DividendEvent event;
        public final Stock stock;
        /** The ex-date is within {@link #SOON_DAYS} days (else: newly declared, further away). */
        public final boolean soon;

        Alert(DividendEvent event, Stock stock, boolean soon) {
            this.event = event;
            this.stock = stock;
            this.soon = soon;
        }
    }

    /** App-start hook (boot starts the app too): books the next daily check while alerts are on. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        MarketData.WORK.execute(() -> {
            if (InvestStore.alertsOn(app)) Jarvis.scheduleDaily(app, Receiver.class, REQUEST, HOUR, MINUTE);
            else Jarvis.cancel(app, Receiver.class, REQUEST);
        });
    }

    static void setOn(Context context, boolean on) {
        InvestStore.setAlertsOn(context, on);
        schedule(context);
    }

    /**
     * What to announce today. A notice not seen before is announced as new; when its ex-date comes
     * within {@link #SOON_DAYS} days it is announced (once) as soon. A notice that is both is only "soon".
     */
    public static List<Alert> plan(List<DividendEvent> events, List<Stock> stocks, LocalDate today,
                                   Collection<String> announced, Collection<String> soonDone) {
        List<Alert> out = new ArrayList<>();
        for (DividendEvent e : events) {
            if (e.exDate.isBefore(today)) continue;
            Stock mine = null;
            for (Stock s : stocks) {
                if (e.isFor(s)) {
                    mine = s;
                    break;
                }
            }
            if (mine == null) continue;
            boolean soon = !e.exDate.isAfter(today.plusDays(SOON_DAYS));
            if (soon && !soonDone.contains(e.key())) out.add(new Alert(e, mine, true));
            else if (!soon && !announced.contains(e.key())) out.add(new Alert(e, mine, false));
        }
        return out;
    }

    /** The notification text for {@link #plan}'s result. */
    public static String text(List<Alert> alerts, List<Portfolio.Holding> holdings, LocalDate today, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (Alert a : alerts) {
            if (parts.size() >= 4) break;
            Portfolio.Holding h = Portfolio.find(holdings, a.stock);
            parts.add(a.soon ? Ideas.soonClause(a.stock.name, a.event, h == null ? 0 : h.quantity, today, ta)
                    : (ta ? "புதிய அறிவிப்பு: " : "newly declared: ") + InvestText.eventClause(a.stock.name, a.event, today, ta));
        }
        String more = alerts.size() > parts.size() ? (ta ? "; இன்னும் " + (alerts.size() - parts.size()) : "; and " + (alerts.size() - parts.size()) + " more") : "";
        String body = String.join("; ", parts) + more + ".";
        return Character.toUpperCase(body.charAt(0)) + body.substring(1);
    }

    /** Keeps the "told already" lists short: ex-dates more than a week ago go. */
    static Set<String> prune(Collection<String> keys, LocalDate today) {
        Set<String> out = new LinkedHashSet<>();
        for (String k : keys) {
            int bar = k.lastIndexOf('|');
            try {
                if (bar > 0 && !LocalDate.parse(k.substring(bar + 1)).isBefore(today.minusDays(7))) out.add(k);
            } catch (RuntimeException ignored) {
                // drop malformed entries
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ kept events (for the briefing)

    static String encode(List<DividendEvent> events) {
        StringBuilder sb = new StringBuilder();
        for (DividendEvent e : events) {
            sb.append(e.code).append('\t').append(e.company.replace('\t', ' ')).append('\t').append(e.exDate).append('\t')
                    .append(e.amount).append('\t').append(e.kind).append('\n');
        }
        return sb.toString();
    }

    static List<DividendEvent> decode(String text) {
        List<DividendEvent> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 5) continue;
            try {
                out.add(new DividendEvent(p[0], p[1], LocalDate.parse(p[2]), Double.parseDouble(p[3]), p[4]));
            } catch (RuntimeException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    /** The briefing sentence from kept events: "Dividend watch: ITC goes ex-dividend tomorrow, ₹6.50 a share." or "". */
    public static String briefingLine(List<DividendEvent> kept, List<Stock> stocks, List<Portfolio.Holding> holdings, LocalDate today, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (DividendEvent e : DividendEvent.forStocks(kept, stocks, today, today.plusDays(SOON_DAYS))) {
            if (parts.size() >= 3) break;
            Stock mine = null;
            for (Stock s : stocks) if (e.isFor(s)) mine = s;
            if (mine == null) continue;
            Portfolio.Holding h = Portfolio.find(holdings, mine);
            parts.add(Ideas.soonClause(mine.name, e, h == null ? 0 : h.quantity, today, ta));
        }
        if (parts.isEmpty()) return "";
        return (ta ? "டிவிடெண்ட் தகவல்: " : "Dividend watch: ") + String.join("; ", parts) + ".";
    }

    /**
     * For the morning briefing: today's dividend sentence for the user's shares, or "". Reads only
     * what the last daily check kept, so it is instant and safe on any thread.
     */
    public static String briefingLine(Context context, boolean tamil) {
        try {
            Context app = context.getApplicationContext();
            if (!InvestStore.alertsOn(app)) return "";
            return briefingLine(decode(InvestStore.events(app)), InvestStore.followed(app), InvestStore.holdings(app), JarvisClock.today(), tamil);
        } catch (RuntimeException e) {
            Log.w(TAG, "No dividend line", e);
            return "";
        }
    }

    // ------------------------------------------------------------------ the daily check

    /** Network: {@link MarketData#WORK} only. */
    static void check(Context c) {
        if (!InvestStore.alertsOn(c)) return;
        List<Stock> stocks = InvestStore.followed(c);
        if (stocks.isEmpty()) return;
        LocalDate today = JarvisClock.today();
        List<DividendEvent> all = MarketData.dividends(today);
        if (all == null) return; // offline: tomorrow's check catches up
        List<DividendEvent> mine = DividendEvent.forStocks(all, stocks, today, today.plusDays(MarketData.DIVIDEND_DAYS));
        InvestStore.setEvents(c, encode(mine));
        Set<String> announced = InvestStore.announced(c);
        Set<String> soon = InvestStore.soon(c);
        List<Alert> alerts = plan(mine, stocks, today, announced, soon);
        if (alerts.isEmpty()) return;
        for (Alert a : alerts) {
            announced.add(a.event.key());
            if (a.soon) soon.add(a.event.key());
        }
        InvestStore.setAlerted(c, prune(announced, today), prune(soon, today));
        boolean ta = Jarvis.tamil(c);
        Jarvis.notify(c, NOTIFY_ID, ta ? "டிவிடெண்ட் தகவல்" : "Dividend watch", text(alerts, InvestStore.holdings(c), today, ta));
    }

    /** Fires at 8:40 every day; books the next one first. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            schedule(app);
            PendingResult pending = goAsync();
            MarketData.WORK.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Dividend check failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }
}
