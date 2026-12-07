package com.example.voiceassistant.features.photos;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Show photos from last Sunday", "photos of the beach", "pictures of my dog from last month":
 * finds them on the phone (by date, and by on-phone image labels) and shows them in a grid.
 */
public class PhotoSearchFeature implements Feature {
    private static final Pattern PHOTOS = Pattern.compile(
            "^(?:show|find|open|search|display|get)?\\s*(?:me\\s+)?(?:my\\s+|the\\s+|all\\s+)?(?:photos?|pictures?|pics|images)\\b(.*)$");
    private static final Pattern SUBJECT = Pattern.compile(
            "\\b(?:of|with|showing|containing)\\s+(?:my\\s+|the\\s+|a\\s+|an\\s+)?(.+?)(?=\\s+(?:from|on|taken|in|during|last|this|yesterday|today)\\b|$)");

    @Override
    public String id() {
        return "photos";
    }

    @Override
    public boolean matches(String command) {
        Matcher m = PHOTOS.matcher(command);
        if (!m.matches()) return false;
        String rest = m.group(1);
        return PastDates.range(rest, System.currentTimeMillis()) != null || SUBJECT.matcher(rest).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "open photos from yesterday" is not "open the Photos app"
    }

    @Override
    public void handle(Conversation c, String command) {
        Matcher m = PHOTOS.matcher(command);
        String rest = m.matches() ? m.group(1) : command;
        long[] range = PastDates.range(rest, System.currentTimeMillis());
        Matcher s = SUBJECT.matcher(rest);
        String subject = s.find() ? s.group(1).trim() : null;
        Context ctx = c.context().getApplicationContext();
        if (!PhotoLibrary.hasPermission(ctx)) {
            c.reply(c.t("புகைப்படங்களைப் பார்க்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to see your photos first. In Settings, tap Allow feature permissions."));
            return;
        }
        if (subject != null) {
            c.progress(c.t("உங்கள் புகைப்படங்களைப் பார்க்கிறேன், சில வினாடிகள் ஆகலாம்...",
                    "Looking through your photos. The first search can take a little while..."), null);
        }
        new Thread(() -> {
            List<Long> ids = PhotoLibrary.photos(ctx, range, subject == null ? 500 : PhotoLibrary.SEARCH_DEPTH);
            if (subject != null) ids = PhotoLibrary.matching(ctx, ids, subject);
            List<Long> found = ids;
            MainThread.get().post(() -> show(c, found, subject, range != null));
        }, "photo-search").start();
    }

    private static void show(Conversation c, List<Long> ids, String subject, boolean dated) {
        if (ids.isEmpty()) {
            c.reply(c.t("அப்படிப்பட்ட புகைப்படங்கள் எதுவும் கிடைக்கவில்லை.", subject != null && !dated
                    ? "I couldn't find photos of " + subject + " among your latest " + PhotoLibrary.SEARCH_DEPTH + "."
                    : "I couldn't find any photos for that."));
            return;
        }
        long[] arr = new long[ids.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = ids.get(i);
        boolean opened = PhotoGridActivity.open(c.context(), arr, subject != null ? "Photos of " + subject : "Photos");
        int n = arr.length;
        c.launchAndEnd(opened, c.t(n + " புகைப்படங்கள் கிடைத்தன.", "Found " + n + " photo" + (n == 1 ? "" : "s") + ". Here they are."));
    }
}
