package com.example.voiceassistant.features.triggers;

import android.content.Context;

import com.example.voiceassistant.features.geo.GeoFeature;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The spoken conversations of {@link TriggersFeature}. */
final class TriggerFlows {
    private TriggerFlows() {}

    // ------------------------------------------------------------------ permission

    /** False (and asks to open settings) when Android 12+ hasn't allowed "Nearby devices" yet. */
    private static boolean needPermission(Conversation c, String why) {
        Context ctx = c.context();
        if (BtDevices.hasPermission(ctx)) return false;
        c.ask(why + c.t(" அதற்கு 'Nearby devices' அனுமதி வேண்டும். Jarvis அமைப்புகளைத் திறக்கட்டுமா? Permissions-ல் அதை அனுமதியுங்கள்.",
                " For that I need the 'Nearby devices' permission. Shall I open Jarvis's settings? Allow it under Permissions."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay, no problem."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            c.launchAndEnd(BtDevices.openAppSettings(ctx), c.t("அமைப்புகளைத் திறக்கிறேன்.", "Opening Jarvis's settings."));
            return true;
        });
        return true;
    }

    // ------------------------------------------------------------------ devices

    static void devices(Conversation c, boolean connectedOnly) {
        Context ctx = c.context();
        if (needPermission(c, c.t("உங்கள் ப்ளூடூத் சாதனங்களைப் பார்க்க முடியும்.", "I can check your Bluetooth devices."))) return;
        if (!BtDevices.isOn(ctx)) {
            c.reply(c.t("ப்ளூடூத் ஆஃப்பில் உள்ளது. அதை ஆன் செய்தால் சாதனங்களைச் சொல்கிறேன்.",
                    "Bluetooth is off right now. Turn it on and I'll tell you what's paired."));
            return;
        }
        List<BtDevices.Paired> paired = BtDevices.paired(ctx);
        String car = BtStore.carName(ctx);
        BtDevices.connectedNow(ctx, connected -> {
            if (connectedOnly) {
                c.reply(connected.isEmpty()
                        ? c.t("இப்போது எதுவும் இணைக்கப்படவில்லை.", "Nothing is connected over Bluetooth right now.")
                        : c.t("இப்போது இணைந்திருப்பது: " + join(connected, true) + ".", "Connected now: " + join(connected, false) + "."));
                return;
            }
            if (paired.isEmpty()) {
                c.reply(c.t("இணைக்கப்பட்ட (paired) ப்ளூடூத் சாதனங்கள் எதுவும் இல்லை.", "You don't have any Bluetooth devices paired."));
                return;
            }
            List<String> names = new ArrayList<>();
            for (BtDevices.Paired p : paired) {
                boolean isCar = !car.isEmpty() && BtRules.sameDevice(car, p.name);
                names.add(p.name + (isCar ? c.t(" (உங்கள் கார்)", " (your car)") : ""));
            }
            String head = paired.size() == 1
                    ? c.t("ஒரு சாதனம் paired: ", "You have one Bluetooth device paired: ")
                    : c.t(paired.size() + " சாதனங்கள் paired: ", "You have " + paired.size() + " Bluetooth devices paired: ");
            String now = connected.isEmpty() ? "" : c.t(" இப்போது இணைந்திருப்பது: " + join(connected, true) + ".",
                    " Connected now: " + join(connected, false) + ".");
            c.reply(head + join(names, c.tamil()) + "." + now);
        });
    }

    // ------------------------------------------------------------------ reminders

    static void add(Conversation c, String task, String device, boolean connect) {
        if (task == null || task.isEmpty()) {
            String when = connect ? c.t("இணைந்ததும்", "when you connect") : c.t("துண்டிக்கப்பட்டதும்", "when you disconnect");
            c.ask(c.t(when + " எதை நினைவூட்ட வேண்டும்?", "Sure. What should I remind you about " + when + "?"), reply -> {
                String t = TriggerCommand.task(TriggerCommand.normalise(reply));
                if (t.isEmpty() || t.split("\\s+").length > 12 || t.matches("(?:what|why|how|who|when)\\b.*")) return false;
                if (t.matches("(?:never ?mind|cancel|nothing|forget it|stop)")) {
                    c.reply(c.t("சரி.", "Okay, dropped it."));
                    return true;
                }
                add(c, t, device, connect);
                return true;
            });
            return;
        }
        DeviceKind kind = DeviceKind.spoken(device);
        if (kind != null) {
            create(c, task, kind.name(), connect);
            return;
        }
        // A particular device ("JBL Flip"): use its exact name when it's paired.
        Context ctx = c.context();
        List<String> matches = new ArrayList<>();
        for (BtDevices.Paired p : BtDevices.paired(ctx)) if (DeviceKind.nameMatches(device, p.name)) matches.add(p.name);
        if (matches.size() > 1) {
            c.ask(c.t("எது: " + join(matches, true) + "?", "Which one: " + join(matches, false) + "?"), reply -> {
                for (String m : matches) {
                    if (DeviceKind.nameMatches(reply, m) || DeviceKind.normalise(m).contains(DeviceKind.normalise(reply))) {
                        create(c, task, BtReminder.NAME_PREFIX + m, connect);
                        return true;
                    }
                }
                return false;
            });
            return;
        }
        create(c, task, BtReminder.NAME_PREFIX + (matches.size() == 1 ? matches.get(0) : titleCase(device)), connect);
    }

    private static void create(Conversation c, String task, String target, boolean connect) {
        Context ctx = c.context();
        BtReminder r = new BtReminder(BtStore.newId(), task, target, connect, System.currentTimeMillis(), 0);
        for (BtReminder old : BtStore.reminders(ctx)) {
            if (old.target.equals(target) && old.connect == connect && old.task.equalsIgnoreCase(task)) {
                c.reply(c.t("அது ஏற்கனவே இருக்கிறது.", "You already have that one: " + task + ", " + BtRules.when(old) + "."));
                return;
            }
        }
        BtStore.add(ctx, r);
        String done = c.t("சரி, " + BtRules.whenTamil(r) + " " + task + " என்று நினைவூட்டுகிறேன்.",
                "Okay, I'll remind you to " + task + " " + BtRules.when(r) + ".");
        if (DeviceKind.CAR.name().equals(target) && BtStore.carName(ctx).isEmpty()) {
            done += c.t(" காரில் இணைந்ததும் 'இது என் கார் ப்ளூடூத்' என்று சொன்னால் இன்னும் சரியாக இருக்கும்.",
                    " Tip: once you're connected in the car, say \"this is my car Bluetooth\" so I know exactly which one it is.");
        }
        if (!BtDevices.hasPermission(ctx)) {
            needPermission(c, done + c.t(" ஒரு விஷயம்: ப்ளூடூத் இணைப்பைக் கவனிக்க", " One thing: to notice the connection,"));
            return;
        }
        c.reply(done);
    }

    static void listAll(Conversation c) {
        // Place reminders are features/geo's: let it answer, then add the Bluetooth ones.
        String bt = btList(c, true);
        new GeoFeature().handle(new Conversations.Chain(c, geoText -> {
            c.reply(geoText + " " + bt);
            return true;
        }), "what are my place reminders");
    }

    static void listBt(Conversation c) {
        c.reply(btList(c, false));
    }

    private static String btList(Conversation c, boolean short_) {
        List<BtReminder> all = BtStore.reminders(c.context());
        if (all.isEmpty()) {
            return short_ ? c.t("ப்ளூடூத் நினைவூட்டல்கள் இல்லை.", "No Bluetooth reminders.")
                    : c.t("ப்ளூடூத் நினைவூட்டல்கள் எதுவும் இல்லை. உதாரணமாக 'காரில் இணைந்ததும் பால் வாங்க நினைவூட்டு' என்று சொல்லுங்கள்.",
                    "You don't have any Bluetooth reminders. Try: remind me to buy milk when I connect to the car.");
        }
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        for (BtReminder r : all) {
            en.add(r.task + " " + BtRules.when(r));
            ta.add(BtRules.whenTamil(r) + " " + r.task);
        }
        return c.t("ப்ளூடூத் நினைவூட்டல்கள்: " + join(ta, true) + ".",
                (all.size() == 1 ? "One Bluetooth reminder: " : all.size() + " Bluetooth reminders: ") + join(en, false) + ".");
    }

    static void cancel(Conversation c, String words) {
        Context ctx = c.context();
        List<BtReminder> found = BtRules.find(BtStore.reminders(ctx), words);
        if (found.isEmpty()) {
            c.reply(c.t("அந்த ப்ளூடூத் நினைவூட்டல் கிடைக்கவில்லை.", "I couldn't find that Bluetooth reminder."));
            return;
        }
        String en = found.size() == 1 ? "Delete the reminder to " + found.get(0).task + " " + BtRules.when(found.get(0)) + "?"
                : "Delete these " + found.size() + " reminders?";
        String ta = found.size() == 1 ? BtRules.whenTamil(found.get(0)) + " " + found.get(0).task + " நினைவூட்டலை நீக்கட்டுமா?"
                : found.size() + " நினைவூட்டல்களையும் நீக்கட்டுமா?";
        c.ask(c.t(ta, en), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            List<String> ids = new ArrayList<>();
            for (BtReminder r : found) ids.add(r.id);
            BtStore.remove(ctx, ids);
            c.reply(c.t("நீக்கிவிட்டேன்.", "Done, it's deleted."));
            return true;
        });
    }

    static void cancelAll(Conversation c) {
        Context ctx = c.context();
        List<BtReminder> all = BtStore.reminders(ctx);
        if (all.isEmpty()) {
            c.reply(c.t("ப்ளூடூத் நினைவூட்டல்கள் எதுவும் இல்லை.", "You don't have any Bluetooth reminders."));
            return;
        }
        c.ask(c.t(all.size() + " ப்ளூடூத் நினைவூட்டல்களையும் நீக்கட்டுமா?",
                "Delete all " + all.size() + " Bluetooth reminder" + (all.size() == 1 ? "" : "s") + "?"), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep them."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            List<String> ids = new ArrayList<>();
            for (BtReminder r : all) ids.add(r.id);
            BtStore.remove(ctx, ids);
            c.reply(c.t("எல்லாவற்றையும் நீக்கிவிட்டேன்.", "Done, they're all deleted."));
            return true;
        });
    }

    /** "Remind me when I leave here": place reminders need a named place, so name this spot first, then hand over to features/geo. */
    static void leaveHere(Conversation c, String task, boolean arrive) {
        c.ask(c.t("இந்த இடத்துக்கு என்ன பெயர் வைக்கலாம்? உதாரணமாக 'ஜிம்' அல்லது 'ரவியின் வீடு'.",
                "Sure. What should I call this place? Something like \"the gym\" or \"Ravi's house\"."), reply -> {
            String name = placeName(reply);
            if (name == null) return false;
            String verb = arrive ? "reach " : "leave ";
            if (name.matches("(?:my |the )?(?:home|house)")) {
                // Home is saved by features/geo itself ("Where is home? Say 'here'…").
                new GeoFeature().handle(c, task == null || task.isEmpty() ? "remind me when I " + verb + "home"
                        : "remind me to " + task + " when I " + verb + "home");
                return true;
            }
            new GeoFeature().handle(new Conversations.Chain(c, text -> {
                // features/geo answers "Saved. That's the gym now…" when the spot is stored; anything else (no location) is passed on.
                if (!(text.startsWith("Saved") || text.contains("சேமித்தேன்"))) return false;
                String next = task == null || task.isEmpty() ? "remind me when I " + verb + name
                        : "remind me to " + task + " when I " + verb + name;
                new GeoFeature().handle(c, next);
                return true;
            }), "save this place as " + name);
            return true;
        });
    }

    /** A short place name from the reply ("call it the gym" → "the gym"), or null. */
    static String placeName(String reply) {
        String r = TriggerCommand.normalise(reply)
                .replaceFirst("^(?:call it|name it|save it as|it is|it's|its|just call it|let's call it|call this)\\s+", "")
                .replaceFirst("\\s+(?:please|only)$", "").trim();
        if (r.isEmpty() || r.split("\\s+").length > 4 || r.matches("(?:yes|no|okay|ok|cancel|stop|never ?mind|what|why|here|this place)")) return null;
        if (r.matches("(?:anything|you choose|whatever|no name|doesn't matter|does not matter|any name)")) return "the saved spot";
        return r;
    }

    // ------------------------------------------------------------------ car mode

    static void carSet(Conversation c, String spoken) {
        Context ctx = c.context();
        if (needPermission(c, c.t("உங்கள் காரின் ப்ளூடூத்தை நினைவில் வைக்க முடியும்.", "I can remember your car's Bluetooth."))) return;
        if (spoken != null && !spoken.isEmpty()) {
            List<String> matches = new ArrayList<>();
            for (BtDevices.Paired p : BtDevices.paired(ctx)) if (DeviceKind.nameMatches(spoken, p.name)) matches.add(p.name);
            if (matches.size() == 1) {
                saveCar(c, matches.get(0));
            } else if (matches.isEmpty()) {
                c.reply(c.t("\"" + spoken + "\" என்ற paired சாதனம் கிடைக்கவில்லை. காரில் இணைந்ததும் 'இது என் கார் ப்ளூடூத்' என்று சொல்லுங்கள்.",
                        "I can't find \"" + spoken + "\" among your paired devices. When you're connected in the car, just say \"this is my car Bluetooth\"."));
            } else {
                pickCar(c, matches);
            }
            return;
        }
        c.progress(c.t("பார்க்கிறேன்...", "Checking what's connected..."), null);
        BtDevices.connectedNow(ctx, connected -> {
            if (connected.isEmpty()) {
                c.reply(c.t("இப்போது எதுவும் இணைக்கப்படவில்லை. காரின் ப்ளூடூத்துடன் இணைந்ததும் மீண்டும் சொல்லுங்கள்.",
                        "I don't see anything connected right now. Connect to the car's Bluetooth, then say it again."));
                return;
            }
            if (connected.size() == 1) {
                saveCar(c, connected.get(0));
                return;
            }
            List<String> cars = new ArrayList<>();
            for (String n : connected) if (DeviceKind.classify(n, -1) == DeviceKind.CAR) cars.add(n);
            if (cars.size() == 1) saveCar(c, cars.get(0));
            else pickCar(c, connected);
        });
    }

    private static void pickCar(Conversation c, List<String> names) {
        c.ask(c.t("எது உங்கள் கார்: " + join(names, true) + "?", "Which one is the car: " + join(names, false) + "?"), reply -> {
            for (String n : names) {
                if (DeviceKind.nameMatches(reply, n)) {
                    saveCar(c, n);
                    return true;
                }
            }
            return false;
        });
    }

    private static void saveCar(Conversation c, String name) {
        Context ctx = c.context();
        BtStore.setCarName(ctx, name);
        if (BtStore.autoDriving(ctx)) {
            c.reply(c.t("சரி, " + name + " உங்கள் கார். அதில் இணைந்ததும் டிரைவிங் மோட் ஆன் ஆகும்.",
                    "Got it, " + name + " is your car. Driving mode will come on when you connect to it."));
            return;
        }
        offerAuto(c, c.t("சரி, " + name + " உங்கள் கார். ", "Got it, " + name + " is your car. "), name);
    }

    /** Asks the one-time consent for automatic driving mode (it auto-replies to people while driving). */
    private static void offerAuto(Conversation c, String lead, String carLabel) {
        Context ctx = c.context();
        c.ask(lead + c.t("ஒவ்வொரு முறை " + carLabel + " இணையும்போதும் டிரைவிங் மோட் ஆன் செய்யட்டுமா? புதிய மெசேஜ்களைப் படித்துச் சொல்வேன், குரலில் பதில் சொல்லலாம், மெசேஜ் அனுப்புபவர்களுக்கு 'டிரைவ் செய்கிறேன்' என்று ஒருமுறை தானாக பதில் போகும் (குழுக்களுக்கு இல்லை).",
                "Every time you connect to " + carLabel + ", shall I turn on driving mode? I'll read new messages so you can reply by voice, "
                        + "and people who message you get one automatic \"I'm driving\" reply (never groups). It goes off when you disconnect."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, தானாக ஆன் செய்ய மாட்டேன்.", "Okay, I won't turn it on by itself."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            BtStore.setAutoDriving(ctx, true);
            c.reply(c.t("சரி! காரில் இணைந்ததும் டிரைவிங் மோட் ஆன் ஆகும்.", "Done. Driving mode will come on by itself in the car."));
            return true;
        });
    }

    static void autoOn(Conversation c, String spoken) {
        Context ctx = c.context();
        String dev = spoken == null ? "" : DeviceKind.cleanSpoken(spoken);
        if (!dev.isEmpty() && DeviceKind.spoken(dev) != DeviceKind.CAR) {
            // "when I connect to Swift, start driving mode": that device is the car.
            if (needPermission(c, c.t("அதை உங்கள் காராக நினைவில் வைக்க முடியும்.", "I can set that up."))) return;
            List<String> matches = new ArrayList<>();
            for (BtDevices.Paired p : BtDevices.paired(ctx)) if (DeviceKind.nameMatches(dev, p.name)) matches.add(p.name);
            String name = matches.size() == 1 ? matches.get(0) : titleCase(dev);
            BtStore.setCarName(ctx, name);
            offerAuto(c, "", name);
            return;
        }
        String car = BtStore.carName(ctx);
        if (car.isEmpty() && BtDevices.hasPermission(ctx)) {
            List<String> cars = new ArrayList<>();
            for (BtDevices.Paired p : BtDevices.paired(ctx)) if (p.kind() == DeviceKind.CAR) cars.add(p.name);
            if (cars.size() == 1) {
                car = cars.get(0);
                BtStore.setCarName(ctx, car);
            }
        }
        if (car.isEmpty()) {
            offerAuto(c, c.t("எந்த சாதனம் கார் என்று இன்னும் தெரியாது; காரில் இணைந்ததும் 'இது என் கார் ப்ளூடூத்' என்று சொல்லுங்கள். ",
                    "I don't know which Bluetooth is the car yet, so I'll go by car-like names; for a sure match, say \"this is my car Bluetooth\" once you're connected. "),
                    c.t("காரின் ப்ளூடூத்", "the car"));
            return;
        }
        if (!BtDevices.hasPermission(ctx)) {
            needPermission(c, c.t("காரைக் கவனிக்க முடியும்.", "I can watch for the car."));
            return;
        }
        offerAuto(c, "", car);
    }

    static void autoOff(Conversation c, boolean forgetCar) {
        Context ctx = c.context();
        BtStore.setAutoDriving(ctx, false);
        if (forgetCar) BtStore.setCarName(ctx, "");
        c.reply(forgetCar
                ? c.t("சரி, காரின் ப்ளூடூத்தை மறந்துவிட்டேன்; டிரைவிங் மோட் தானாக ஆன் ஆகாது.",
                "Okay, I've forgotten the car's Bluetooth, and driving mode won't come on by itself.")
                : c.t("சரி, டிரைவிங் மோட் இனி தானாக ஆன் ஆகாது. 'நான் டிரைவ் செய்கிறேன்' என்று சொன்னால் போதும்.",
                "Okay, driving mode won't come on by itself any more. Just say \"I'm driving\" when you want it."));
    }

    static void carStatus(Conversation c) {
        Context ctx = c.context();
        String car = BtStore.carName(ctx);
        boolean auto = BtStore.autoDriving(ctx);
        if (car.isEmpty()) {
            c.reply(c.t("காரின் ப்ளூடூத் இன்னும் சேமிக்கப்படவில்லை. காரில் இணைந்ததும் 'இது என் கார் ப்ளூடூத்' என்று சொல்லுங்கள்.",
                    "I haven't saved your car's Bluetooth yet. When you're connected in the car, say \"this is my car Bluetooth\".")
                    + (auto ? c.t(" தானியங்கி டிரைவிங் மோட் ஆனில் உள்ளது.", " Automatic driving mode is on for car-like devices.") : ""));
            return;
        }
        c.reply(c.t("உங்கள் கார் ப்ளூடூத்: " + car + ". தானியங்கி டிரைவிங் மோட் " + (auto ? "ஆன்." : "ஆஃப்."),
                "Your car's Bluetooth is " + car + ". Automatic driving mode is " + (auto ? "on." : "off.")));
    }

    // ------------------------------------------------------------------ text

    static String join(List<String> items, boolean tamil) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        List<String> copy = new ArrayList<>(items);
        String last = copy.remove(copy.size() - 1);
        return String.join(", ", copy) + (tamil ? ", " : " and ") + last;
    }

    static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.length() <= 3 && !w.matches("(?:my|the|car)") ? w.toUpperCase(Locale.ROOT) : Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        return sb.toString();
    }
}
