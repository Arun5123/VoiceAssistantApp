package com.example.voiceassistant.features.geo;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Place reminders. The user can say:
 * <ul>
 *   <li>"remind me to buy milk when I reach home", "remind me to call amma when I leave the office",
 *       "when I get to the office remind me to submit the report", "on reaching Chennai remind me to call Ravi";</li>
 *   <li>"what are my place reminders", "any reminders for home";</li>
 *   <li>"cancel the milk reminder", "delete all place reminders" (always asks first);</li>
 *   <li>"save this place as office", "this is my office", "my office is in Guindy".</li>
 * </ul>
 * Home and office are asked once ("Where is home? Say 'here'…") and saved. On arrival Jarvis asks
 * "You've reached home. Reminder: buy milk. Done, or remind me again?" ("in 10 minutes" works too).
 */
public class GeoFeature implements Feature {
    @Override
    public String id() {
        return "geo";
    }

    @Override
    public boolean matches(String command) {
        return PlaceCommand.parse(command, TaskCache.places(), TaskCache.reminders()).kind != PlaceCommand.Kind.NONE;
    }

    /** Before the timed reminders, which would otherwise read "when I reach home" as a time. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        GeoStore.places(ctx);
        GeoStore.reminders(ctx);
        PlaceCommand p = PlaceCommand.parse(command, TaskCache.places(), TaskCache.reminders());
        AndroidGeoBackend b = new AndroidGeoBackend(ctx);
        switch (p.kind) {
            case ADD: GeoFlows.add(c, b, p.task, p.place, p.arrive); break;
            case LIST: GeoFlows.list(c, b, p.place); break;
            case CANCEL: GeoFlows.cancel(c, b, p.text); break;
            case CANCEL_ALL: GeoFlows.cancelAll(c, b); break;
            case SAVE_PLACE: GeoFlows.savePlace(c, b, p.place, p.text); break;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that. Try: remind me to buy milk when I reach home."));
        }
    }

    // ------------------------------------------------------------------ lifecycle hooks

    /** Application start: fills the matcher cache and books any alert lost to a force-stop (keeps live ones). */
    public static void onAppStart(Context context) {
        Context app = context.getApplicationContext();
        GeoStore.places(app);
        Fences.rescheduleAll(app, false);
        AndroidGeoBackend.rescheduleSnoozes(app); // a force-stop drops alarms too
    }

    /** BOOT_COMPLETED / MY_PACKAGE_REPLACED: every alert and snooze alarm is gone, book them all again. */
    public static void onBoot(Context context) {
        Context app = context.getApplicationContext();
        Fences.rescheduleAll(app, true);
        AndroidGeoBackend.rescheduleSnoozes(app);
    }
}
