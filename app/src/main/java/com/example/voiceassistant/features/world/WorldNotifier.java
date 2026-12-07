package com.example.voiceassistant.features.world;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** The two notifications of this feature: a breaking story, and the evening brief when Jarvis could not speak it. */
public final class WorldNotifier {
    private WorldNotifier() {}

    static final String CHANNEL = "world_news";
    static final int BREAKING_ID = 0x70B1;
    static final int BRIEF_ID = 0x70B2;
    /** At most this many breaking notifications per refresh. */
    static final int MAX_PER_REFRESH = 2;

    /** Quiet hours: 10 pm to 7 am. */
    public static boolean quiet(int hourOfDay) {
        return hourOfDay >= 22 || hourOfDay < 7;
    }

    /** Posts the new breaking stories (not already notified), unless the setting is off or it is quiet time. */
    static void breaking(Context ctx, List<WorldItem> all, long now) {
        try {
            if (!WorldStore.breakingOn(ctx)) return;
            Calendar cal = Calendar.getInstance();
            if (quiet(cal.get(Calendar.HOUR_OF_DAY))) return;
            List<String> done = WorldStore.notified(ctx);
            List<WorldItem> fresh = new ArrayList<>();
            for (WorldItem it : WorldLog.breaking(all, now, 6)) {
                if (!done.contains(it.clusterId) && fresh.size() < MAX_PER_REFRESH) fresh.add(it);
            }
            if (fresh.isEmpty()) return;
            boolean ta = Jarvis.tamil(ctx);
            List<String> ids = new ArrayList<>();
            for (WorldItem it : fresh) {
                String where = WorldFmt.t(ta, it.place.equals(WorldItem.TN) ? "தமிழ்நாடு" : it.place.equals(WorldItem.INDIA) ? "இந்தியா" : "உலகம்",
                        WorldPlaces.name(it.place).replace("the world", "World"));
                String detail = where + (it.sources >= 2 ? " · " + it.sources + WorldFmt.t(ta, " ஆதாரங்கள்", " sources") : "");
                if (post(ctx, BREAKING_ID + Math.abs(it.clusterId.hashCode() % 1000), WorldFmt.t(ta, "முக்கிய செய்தி", "Breaking news"),
                        it.title, detail)) {
                    ids.add(it.clusterId);
                }
            }
            if (!ids.isEmpty()) WorldStore.addNotified(ctx, ids);
        } catch (RuntimeException ignored) {
            // a notification is a nicety
        }
    }

    /** The brief as a notification (when Jarvis was busy or the owner is away). */
    static void brief(Context ctx, String text) {
        boolean ta = Jarvis.tamil(ctx);
        post(ctx, BRIEF_ID, WorldFmt.t(ta, "இன்றைய உலகம்", "Today in the world"), text, "");
    }

    private static boolean post(Context ctx, int id, String title, String text, String sub) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        try {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "World news", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("Breaking news and the evening world brief");
                nm.createNotificationChannel(ch);
            }
            PendingIntent open = PendingIntent.getActivity(ctx, id, WorldActivity.intent(ctx), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true);
            if (!sub.isEmpty()) b.setSubText(sub);
            NotificationManagerCompat.from(ctx).notify(id, b.build());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
