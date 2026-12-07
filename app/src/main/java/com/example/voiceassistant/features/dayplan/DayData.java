package com.example.voiceassistant.features.dayplan;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.devkit.DevStore;
import com.example.voiceassistant.features.devkit.Tasks;
import com.example.voiceassistant.features.sms.SmsInsights;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gathers the day from the phone's own sources (calendar, reminders, medicine tracker, developer tasks, bill SMS), each in its
 * own try/catch so one missing permission never spoils the plan. Background thread only (it reads the SMS inbox).
 */
final class DayData {
    private DayData() {}

    static DayFacts gather(Context ctx, long now) {
        DayFacts f = new DayFacts();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        long start = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long mid = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long end = today.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli();
        try {
            if (CalendarHelper.hasPermission(ctx)) {
                for (CalendarHelper.Event e : CalendarHelper.events(ctx, start, end)) {
                    if (e.title == null || e.title.trim().isEmpty()) continue;
                    boolean isToday = e.allDay ? e.start < mid : e.start < mid;
                    Slot s = new Slot(Slot.Kind.EVENT, e.allDay ? -1 : minuteOf(e.start), e.title, e.title, false, false);
                    (isToday ? f.today : f.tomorrow).add(s);
                }
            } else {
                f.unavailable.add("calendar");
            }
        } catch (RuntimeException e) {
            f.unavailable.add("calendar");
        }
        try {
            SharedPreferences prefs = ctx.getSharedPreferences("Reminders", Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                try {
                    JSONObject o = new JSONObject(String.valueOf(entry.getValue()));
                    long at = o.getLong("at");
                    String text = o.optString("text", "").trim();
                    if (text.isEmpty() || at < start || at >= end) continue;
                    (at < mid ? f.today : f.tomorrow).add(Slot.at(Slot.Kind.REMINDER, minuteOf(at), text));
                } catch (Exception ignored) {
                    // not one of ours
                }
            }
        } catch (RuntimeException ignored) {
            // reminders are optional
        }
        try {
            medicines(ctx, f, now);
        } catch (RuntimeException ignored) {
            // no tracker data
        }
        try {
            tasks(ctx, f, today, zone);
        } catch (RuntimeException | LinkageError ignored) {
            // no developer tasks
        }
        try {
            bills(ctx, f, today, zone);
        } catch (RuntimeException ignored) {
            // no inbox permission: bills are simply left out
        }
        return f;
    }

    private static int minuteOf(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** The meds feature keeps doses (id, name, h, m) and "id@yyyymmdd" marks in JsonStore "meds". */
    private static void medicines(Context ctx, DayFacts f, long now) {
        JsonStore s = JsonStore.of(ctx, "meds");
        JSONArray doses = s.array("doses");
        JSONObject marks = s.object("marks");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        int day = c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
        Set<String> keys = new HashSet<>();
        for (Iterator<String> it = marks.keys(); it.hasNext(); ) keys.add(it.next());
        for (int i = 0; i < doses.length(); i++) {
            JSONObject o = doses.optJSONObject(i);
            if (o == null || o.optString("name").isEmpty()) continue;
            boolean done = keys.contains(o.optInt("id") + "@" + day);
            String name = o.optString("name");
            f.today.add(new Slot(Slot.Kind.MED, o.optInt("h") * 60 + o.optInt("m"), name, name, done, false));
        }
    }

    /** The developer tasks (devkit's own store): open ones by due date, and how many were finished today. */
    private static void tasks(Context ctx, DayFacts f, LocalDate today, ZoneId zone) {
        List<Tasks.Task> all = DevStore.tasks(ctx);
        long todayEpoch = today.toEpochDay();
        long dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli();
        for (Tasks.Task t : all) {
            if (t.blocker) continue;
            if (!t.open()) {
                if (t.doneAt >= dayStart) f.tasksDoneToday++;
                continue;
            }
            boolean urgent = t.priority == Tasks.HIGH || (t.due != 0 && t.due <= todayEpoch);
            Slot s = Slot.anytime(Slot.Kind.TASK, t.text, t.text, urgent);
            if (t.due != 0 && t.due <= todayEpoch) f.today.add(s);
            else if (t.due == todayEpoch + 1) f.tomorrow.add(s);
            else f.anytime.add(s);
        }
    }

    private static void bills(Context ctx, DayFacts f, LocalDate today, ZoneId zone) {
        if (!SmsInsights.canReadInbox(ctx)) return;
        List<SmsInsights.Message> inbox = SmsInsights.inbox(ctx, BillScan.DAYS);
        Set<String> paid = new HashSet<>();
        JSONArray a = JsonStore.of(ctx, "billdue").array("paid");
        for (int i = 0; i < a.length(); i++) paid.add(a.optString(i));
        List<DueBill> bills = BillScan.withUserPaid(BillScan.scan(inbox, zone), paid);
        for (DueBill b : BillScan.unpaidBetween(bills, today, today.plusDays(1))) {
            String amount = b.amount > 0 ? " " + Bi.rupees(b.amount, false) : "";
            String amountTa = b.amount > 0 ? " " + Bi.rupees(b.amount, true) : "";
            Slot s = new Slot(Slot.Kind.BILL, -1, b.name + " bill" + amount, b.name + " பில்" + amountTa, false, true);
            (b.due != null && b.due.isAfter(today) ? f.tomorrow : f.today).add(s);
        }
    }
}
