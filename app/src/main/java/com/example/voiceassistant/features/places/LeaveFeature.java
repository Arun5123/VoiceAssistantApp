package com.example.voiceassistant.features.places;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.List;
import java.util.regex.Pattern;

/** "When should I leave for my meeting?" — the next calendar event with a place, and when to set off. */
public class LeaveFeature implements Feature {
    private static final Pattern LEAVE = TextMatcher.keywords("when should i leave", "when do i need to leave",
            "when do i have to leave", "what time should i leave", "when to leave", "should i leave now",
            "do i need to leave", "எப்போது கிளம்ப");

    @Override
    public String id() {
        return "leave";
    }

    /** What may follow "when should I leave": a trip, never "my job" or "a tip". */
    private static final Pattern TRIP_TAIL = Pattern.compile("^(?:"
            + "|(?:right )?now|today|this (?:morning|afternoon|evening)|tomorrow"
            + "|(?:for|to go to) (?:the |my |our |this )?(?:next )?(?:[\\p{L}' ]+ )?(?:meeting|appointment|event|office|work|airport"
            + "|station|flight|train|bus|class|interview|party|wedding|function|movie|show|dinner|lunch|match|exam|temple|hospital|doctor)s?"
            + "|(?:for|to) (?:reach|get there|get to|catch|be on time|make it)\\b.*"
            + "|from (?:home|office|work|here)\\b.*)(?: please| jarvis)?$");

    @Override
    public boolean matches(String command) {
        if (command == null) return false;
        java.util.regex.Matcher m = LEAVE.matcher(command);
        if (!m.find()) return false;
        if (!command.substring(0, m.start()).trim().matches("(?:(?:hey|ok|okay|so|jarvis|tell me|please)\\s*)*")) return false;
        String rest = command.substring(m.end()).trim().replaceAll("[?.!]+$", "");
        return TRIP_TAIL.matcher(rest).matches() || !m.group().matches("[\\x00-\\x7F]+");
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        c.progress(c.t("உங்கள் காலெண்டரைப் பார்க்கிறேன்...", "Checking your calendar and the roads..."), null);
        new Thread(() -> {
            long now = System.currentTimeMillis();
            List<LeaveAlerts.Trip> trips = LeaveAlerts.upcoming(ctx, now);
            LeaveAlerts.Trip next = trips.isEmpty() ? null : trips.get(0);
            if (next != null) next.travelMs = LeaveAlerts.travelTime(ctx, next.place);
            MainThread.get().post(() -> {
                if (next == null) {
                    c.reply(c.t("அடுத்த மூன்று மணி நேரத்தில் இடம் குறிப்பிட்ட நிகழ்வு எதுவும் இல்லை.",
                            "You have nothing with a place on your calendar in the next three hours."));
                } else {
                    c.reply(LeaveAlerts.text(next, now, c.tamil()));
                }
            });
        }, "leave-now").start();
    }
}
