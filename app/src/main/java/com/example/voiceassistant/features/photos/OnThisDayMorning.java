package com.example.voiceassistant.features.photos;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.diary.EveningCheckIn;

import java.util.Calendar;
import java.util.List;

/**
 * The gentle morning mention: at 8:25, when there are photos from this date 1, 2 or 5 years ago,
 * Jarvis says so once (only while it's idle; otherwise a quiet notification) and offers to show
 * them. Uses the diary's already-declared alarm receiver ({@link EveningCheckIn.Receiver}) with an
 * extra, so no new manifest entry is needed. "Stop the on this day mentions" turns it off.
 */
public final class OnThisDayMorning {
    private OnThisDayMorning() {}

    private static final int REQUEST = 0xD1A8;
    private static final int NOTIFICATION = 0xD1A8;
    private static final int HOUR = 8;
    private static final int MINUTE = 25;

    private static JsonStore store(Context context) {
        return JsonStore.of(context, "onthisday");
    }

    static void setOn(Context context, boolean on) {
        store(context).put("morning", on);
        if (on) schedule(context);
        else Jarvis.cancel(context, EveningCheckIn.Receiver.class, REQUEST);
    }

    /** Books the next 8:25 (from the diary's schedule: app start, boot, and after each one). */
    public static void schedule(Context context) {
        if (!store(context).flag("morning", true)) return;
        Calendar at = Calendar.getInstance();
        at.set(Calendar.HOUR_OF_DAY, HOUR);
        at.set(Calendar.MINUTE, MINUTE);
        at.set(Calendar.SECOND, 0);
        if (at.getTimeInMillis() <= System.currentTimeMillis()) at.add(Calendar.DAY_OF_MONTH, 1);
        Jarvis.scheduleAt(context, EveningCheckIn.Receiver.class, REQUEST, at.getTimeInMillis(),
                new Intent().putExtra(EveningCheckIn.EXTRA_ON_THIS_DAY, true));
    }

    /** The alarm went off: look for photos from 1/2/5 years ago in the background and mention them once. */
    public static void fire(Context app) {
        schedule(app);
        JsonStore s = store(app);
        if (!s.flag("morning", true) || !PhotoLibrary.hasPermission(app)) return;
        long today = OnThisDay.dayRange(System.currentTimeMillis(), 0)[0];
        if (s.number("last_day", 0) == today) return;
        new Thread(() -> {
            List<OnThisDay.Year> found = OnThisDay.gather(app, System.currentTimeMillis(), OnThisDay.MORNING_YEARS, false);
            boolean tamil = Jarvis.tamil(app);
            String line = OnThisDay.morningLine(found, tamil);
            if (line == null) return;
            s.put("last_day", today);
            long[] ids = OnThisDay.photoIds(found);
            MainThread.get().post(() -> {
                boolean spoke = Jarvis.converse(c -> c.ask(line, reply -> {
                    if (c.isYes(reply) || reply.matches(".*\\b(show|see|open)\\b.*")) {
                        ScreenGate.whenUnlocked(c, c.t("புகைப்படங்கள்", "your photos"), () -> c.launchAndEnd(
                                PhotoGridActivity.open(c.context(), ids, c.t("இதே நாளில்", "On this day")),
                                c.t("இதோ.", "Here they are.")));
                        return true;
                    }
                    if (c.isNo(reply) || reply.contains("later")) {
                        c.say(c.t("சரி. 'இதே நாளில்' என்று கேட்டால் பிறகு காட்டுகிறேன்.",
                                "Okay. Just say 'on this day' later if you'd like to see them."), false, null);
                        return true;
                    }
                    return false;
                }));
                if (!spoke) {
                    Jarvis.notify(app, NOTIFICATION, tamil ? "இதே நாளில்" : "On this day",
                            line.replaceFirst("\\?$", "").replace(tamil ? " பார்க்கிறீர்களா" : " Want to see them", "")
                                    + (tamil ? " 'இதே நாளில்' என்று கேளுங்கள்." : " Say 'on this day' to see them."));
                }
            });
        }, "on-this-day-morning").start();
    }
}
