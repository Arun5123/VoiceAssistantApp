package com.example.voiceassistant.features.triggers;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What happens when a Bluetooth device connects or disconnects: due reminders are asked about
 * ("You've connected to the car. Reminder: buy milk. Done, or keep it for next time?") and, for the car
 * with car mode on, driving mode goes on or (a minute after the car is gone, so a short drop doesn't
 * count) off with "Driving mode is off. Ravi messaged you. Want to hear what else you missed?".
 * When Jarvis can't talk right now, a notification says it instead.
 */
final class BtEvents {
    private BtEvents() {}

    static final String EXTRA_CAR_GONE = "triggers_car_gone";
    private static final int CAR_GONE_CODE = 0x7B100001;
    private static final long CAR_GONE_DELAY_MS = 60_000L;
    private static final int NOTIFY_REMINDER = 0x7B100010;
    private static final int NOTIFY_CAR = 0x7B100011;

    static void onLink(Context app, String name, int deviceClass, boolean connected, long now) {
        BtStore.setConnected(app, name, connected);
        DeviceKind kind = DeviceKind.classify(name, deviceClass);
        String carName = BtStore.carName(app);
        boolean car = BtStore.autoDriving(app) && BtRules.isCar(name, kind, carName);

        String carLine = null;
        if (car && connected) {
            Jarvis.cancel(app, BtReceiver.class, CAR_GONE_CODE); // back within the minute: driving mode just stays on
            carLine = CarMode.start(app);
        } else if (car) {
            Intent extras = new Intent().putExtra(EXTRA_CAR_GONE, name);
            Jarvis.scheduleAt(app, BtReceiver.class, CAR_GONE_CODE, now + CAR_GONE_DELAY_MS, extras);
        }

        List<BtReminder> due = BtRules.due(BtStore.reminders(app), name, kind, connected, carName, now);
        if (!due.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (BtReminder r : due) ids.add(r.id);
            BtStore.markFired(app, ids, now);
            deliver(app, due, connected, carLine);
            return;
        }
        if (carLine != null) speak(app, carLine);
    }

    /** The delayed check after the car disconnected: still gone, so driving mode goes off. */
    static void onCarGoneCheck(Context app, String name) {
        if (name != null && BtStore.connected(app).contains(name)) return;
        String line = CarMode.stop(app);
        if (line != null) offerMissed(app, line);
    }

    private static void deliver(Context app, List<BtReminder> due, boolean connected, String prefix) {
        boolean tamil = Jarvis.tamil(app);
        BtReminder first = due.get(0);
        String event = tamil
                ? first.label(true) + (connected ? " இணைந்தது." : " துண்டிக்கப்பட்டது.")
                : (connected ? "You've connected to " : "You've disconnected from ") + first.label(false) + ".";
        String tasks = BtRules.tasks(due);
        String lead = prefix == null ? "" : prefix + " ";
        boolean talked = Jarvis.converse(c -> c.ask(lead + c.t(event + " நினைவூட்டல்: " + tasks + " முடிந்ததா, அல்லது அடுத்த முறையும் நினைவூட்டவா?",
                event + " Reminder: " + tasks + " Done, or keep it for next time?"), reply -> answer(c, app, due, reply)));
        if (talked) return;
        Jarvis.notify(app, NOTIFY_REMINDER, tamil ? "நினைவூட்டல்" : "Reminder", lead + event + " " + tasks);
        List<String> ids = new ArrayList<>();
        for (BtReminder r : due) ids.add(r.id);
        BtStore.remove(app, ids); // the notification is the reminder, like a timed one
    }

    private static boolean answer(Conversation c, Context app, List<BtReminder> due, String reply) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT);
        List<String> ids = new ArrayList<>();
        for (BtReminder b : due) ids.add(b.id);
        if (r.matches(".*\\b(?:keep|next time|again|later|not yet|not done)\\b.*") || c.isNo(reply)) {
            c.say(c.t("சரி, அடுத்த முறை நினைவூட்டுகிறேன்.", "Okay, I'll remind you next time."), false, null);
            return true;
        }
        if (c.isYes(reply) || r.matches(".*\\b(?:done|did it|finished|got it|okay|ok|thanks|thank you|remove it|delete it)\\b.*")) {
            BtStore.remove(app, ids);
            c.say(c.t("சரி, நீக்கிவிட்டேன்.", "Great, I've cleared it."), false, null);
            return true;
        }
        return false;
    }

    private static void speak(Context app, String line) {
        if (Jarvis.converse(c -> c.say(line, false, null))) return;
        Jarvis.notify(app, NOTIFY_CAR, Jarvis.tamil(app) ? "டிரைவிங் மோட்" : "Driving mode", line);
    }

    /** "Driving mode is off. Ravi messaged you. Want to hear what else you missed?" */
    static void offerMissed(Context app, String line) {
        boolean talked = Jarvis.converse(c -> c.ask(line + " " + c.t("வேறு என்ன தவறவிட்டீர்கள் என்று சொல்லட்டுமா?",
                "Want to hear what else you missed?"), reply -> {
            if (c.isNo(reply)) {
                c.say(c.t("சரி.", "Okay."), false, null);
                return true;
            }
            if (!c.isYes(reply)) return false;
            // The "what did I miss" round-up belongs to another feature; route to it like a spoken command.
            if (!FeatureRegistry.dispatch(c, "what did i miss", true) && !FeatureRegistry.dispatch(c, "what did i miss", false)) {
                c.reply(c.t("அவ்வளவுதான் என்னிடம் இருக்கிறது.", "That's everything I have."));
            }
            return true;
        }));
        if (!talked) Jarvis.notify(app, NOTIFY_CAR, Jarvis.tamil(app) ? "டிரைவிங் மோட்" : "Driving mode", line);
    }
}
