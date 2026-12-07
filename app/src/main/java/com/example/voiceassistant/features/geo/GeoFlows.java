package com.example.voiceassistant.features.geo;

import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The place-reminder conversations: setting one (asking what, where, and where that place is),
 * listing, cancelling with a yes, saving "this place as office", and the "You've reached home.
 * Reminder: buy milk. Done, or remind me again?" moment. Android-free: everything goes through
 * {@link GeoBackend}.
 */
final class GeoFlows {
    private GeoFlows() {}

    private static final Pattern NEVER_MIND = Pattern.compile("^(?:cancel|cancel it|never mind|nevermind|forget it|leave it|"
            + "no|nope|don't|dont|stop|no thanks|not now|skip|வேண்டாம்|விடு|விடுங்க)$");
    /** A question, not a task ("what's the time"): an answer to "What should I remind you about?" that runs as a command. */
    private static final Pattern QUESTION = Pattern.compile("^(?:what|who|why|how|which|where|when|is it|are you|do you|can you"
            + "|could you|will it|tell me|search|navigate|take me|open|play|stop|pause|volume)\\b");
    /** "No", "don't", "that's not right": checked before any yes words, so "don't delete it" never deletes. */
    private static final Pattern NEGATED = Pattern.compile("\\b(?:no|not|nope|don't|dont|do not|never|wrong|isn't|isnt|nah)\\b");
    private static final Pattern COMMAND = Pattern.compile("^(?:what|who|when|why|how|which|call|open|play|send|set|remind|tell me|"
            + "show|turn|switch|search|text|message|read|take me|navigate|start|stop the|pause|resume|volume|increase|decrease)\\b");

    // ------------------------------------------------------------------ adding

    /** "Remind me to buy milk when I reach home": asks for whatever is missing, then saves it. */
    static void add(Conversation c, GeoBackend b, String task, String placeKey, boolean arrive) {
        if (!b.hasFineLocation()) {
            needPermission(c, b);
            return;
        }
        if (task == null || task.isEmpty()) {
            c.ask(c.t(GeoText.whenTamil(placeKey, arrive) + " எதை நினைவூட்ட வேண்டும்?",
                    "Sure. What should I remind you about " + GeoText.when(placeKey, arrive) + "?"), reply -> {
                if (neverMind(reply)) return dropped(c);
                // "call amma" or "send the report" IS the task here: never run it as a call or a message.
                String r = PlaceCommand.normalise(reply);
                if (QUESTION.matcher(r).find() || r.split("\\s+").length > 12) return false;
                String t = PlaceCommand.cleanTask(reply);
                if (t.isEmpty()) return false;
                add(c, b, t, placeKey, arrive);
                return true;
            });
            return;
        }
        if (placeKey == null) {
            c.ask(c.t("எங்கிருந்து கிளம்பும்போது? வீடா, அலுவலகமா?", "When you leave where: home or the office?"), reply -> {
                if (neverMind(reply)) return dropped(c);
                String key = PlaceNames.key(reply);
                if (key.isEmpty() || key.split(" ").length > 4 || looksLikeCommand(reply)) return false;
                add(c, b, task, key, arrive);
                return true;
            });
            return;
        }
        SavedPlace place = b.place(placeKey);
        if (place != null) {
            create(c, b, task, place, arrive);
        } else {
            resolve(c, b, placeKey, saved -> create(c, b, task, saved, arrive, GeoText.precisionNote(saved, c.tamil())));
        }
    }

    private static void create(Conversation c, GeoBackend b, String task, SavedPlace place, boolean arrive) {
        create(c, b, task, place, arrive, "");
    }

    /** {@code note}: said after the confirmation when the place was just found ("…anywhere within about 3 km"). */
    private static void create(Conversation c, GeoBackend b, String task, SavedPlace place, boolean arrive, String note) {
        for (PlaceReminder r : b.reminders()) {
            if (r.placeKey.equals(place.key) && r.arrive == arrive && r.task.equalsIgnoreCase(task)) {
                c.reply(c.t("அது ஏற்கனவே இருக்கிறது: " + GeoText.whenTamil(place.key, arrive) + ", " + GeoText.second(task) + ".",
                        "You already have that one: " + GeoText.when(place.key, arrive) + ", " + GeoText.second(task) + "."));
                return;
            }
        }
        b.addReminder(new PlaceReminder(b.newId(), task, place.key, PlaceNames.label(place.key), arrive, b.now(), 0));
        String done = c.t("சரி, " + GeoText.whenTamil(place.key, arrive) + " " + GeoText.second(task) + " என்று நினைவூட்டுகிறேன்.",
                "Okay, I'll remind you to " + GeoText.second(task) + " " + GeoText.when(place.key, arrive) + ".") + note;
        if (b.hasBackgroundLocation()) {
            c.reply(done);
            return;
        }
        offerSettings(c, b, done + c.t(" ஒரு விஷயம்: Jarvis பின்னணியில் இருக்கும்போதும் அறிய, இருப்பிட அனுமதியை 'எப்போதும் அனுமதி' என மாற்ற வேண்டும். அமைப்புகளைத் திறக்கட்டுமா?",
                " One thing: so I notice even when Jarvis is in the background, location has to be set to 'Allow all the time'. Shall I open the settings page?"));
    }

    // ------------------------------------------------------------------ where is that place?

    /** Finds out where an unsaved place is ("here", or an address looked up and confirmed), saves it, then continues. */
    static void resolve(Conversation c, GeoBackend b, String key, Consumer<SavedPlace> then) {
        if (!PlaceNames.isGeneric(key)) {
            // A town or area by name ("Chennai", "Anna Nagar"): look it up straight away.
            lookUp(c, b, key, key, 1, then);
            return;
        }
        askWhere(c, b, key, 0, then);
    }

    private static void askWhere(Conversation c, GeoBackend b, String key, int attempt, Consumer<SavedPlace> then) {
        String label = PlaceNames.label(key);
        String question = attempt > 0
                ? c.t("சரி, பகுதி மற்றும் ஊரின் பெயரை மீண்டும் சொல்லுங்கள்.", "Okay, tell me the area and city again.")
                : PlaceNames.HOME.equals(key)
                ? c.t("உங்கள் வீடு எங்கே? இப்போது வீட்டில் இருந்தால் 'இங்கே' என்று சொல்லுங்கள், இல்லையென்றால் பகுதி மற்றும் ஊரின் பெயரைச் சொல்லுங்கள்.",
                "Where is home? Say 'here' if you're at home now, or tell me the area and city.")
                : PlaceNames.OFFICE.equals(key)
                ? c.t("உங்கள் அலுவலகம் எங்கே? இப்போது அங்கே இருந்தால் 'இங்கே' என்று சொல்லுங்கள், இல்லையென்றால் பகுதி மற்றும் ஊரின் பெயரைச் சொல்லுங்கள்.",
                "Where is your office? Say 'here' if you're there now, or tell me the area and city.")
                : c.t(label + " எங்கே இருக்கிறது? இப்போது அங்கே இருந்தால் 'இங்கே' என்று சொல்லுங்கள்.",
                "Where is " + label + "? Say 'here' if you're there now, or tell me the area and city.");
        c.ask(question, reply -> {
            if (neverMind(reply)) return dropped(c);
            if (PlaceCommand.isHere(reply)) {
                fromHere(c, b, key, then);
                return true;
            }
            if (looksLikeCommand(reply)) return false;
            lookUp(c, b, key, reply, attempt, then);
            return true;
        });
    }

    /** Uses the phone's position for the place. */
    static void fromHere(Conversation c, GeoBackend b, String key, Consumer<SavedPlace> then) {
        c.progress(c.t("உங்கள் இருப்பிடத்தைப் பார்க்கிறேன்...", "Getting your location..."), null);
        b.currentLocation(loc -> {
            if (loc == null) {
                c.reply(c.t("இப்போது உங்கள் இருப்பிடம் கிடைக்கவில்லை. இருப்பிடம் இயக்கத்தில் உள்ளதா எனப் பார்த்து மீண்டும் முயலுங்கள்.",
                        "I couldn't get your location right now. Please check that location is on and try again."));
                return;
            }
            SavedPlace p = new SavedPlace(key, PlaceNames.label(key), loc[0], loc[1], loc.length > 2 ? (float) loc[2] : 0f);
            b.savePlace(p);
            then.accept(p);
        });
    }

    private static void lookUp(Conversation c, GeoBackend b, String key, String query, int attempt, Consumer<SavedPlace> then) {
        String q = query.trim();
        c.progress(c.t(q + " தேடுகிறேன்...", "Looking up " + q + "..."), null);
        b.geocode(q, found -> {
            if (found == null) {
                if (attempt == 0) {
                    c.ask(c.t("அதைக் கண்டுபிடிக்க முடியவில்லை. பகுதி மற்றும் ஊரின் பெயரை மீண்டும் சொல்ல முடியுமா?",
                            "I couldn't find that. Could you say the area and city again?"), reply -> {
                        if (neverMind(reply)) return dropped(c);
                        if (PlaceCommand.isHere(reply)) {
                            fromHere(c, b, key, then);
                            return true;
                        }
                        if (looksLikeCommand(reply)) return false;
                        lookUp(c, b, key, reply, 1, then);
                        return true;
                    });
                } else {
                    c.reply(c.t("மன்னிக்கவும், அந்த இடத்தைக் கண்டுபிடிக்க முடியவில்லை (இணையம் தேவை). அங்கே இருக்கும்போது 'இந்த இடத்தை "
                                    + PlaceNames.label(key) + " ஆகச் சேமி' என்று சொல்லுங்கள்.",
                            "Sorry, I couldn't find that place (I need the internet for this). When you're there, just say: save this place as "
                                    + spokenName(key) + "."));
                }
                return;
            }
            confirm(c, b, key, found, attempt, then);
        });
    }

    private static void confirm(Conversation c, GeoBackend b, String key, SavedPlace found, int attempt, Consumer<SavedPlace> then) {
        String which = PlaceNames.HOME.equals(key) ? c.t("உங்கள் வீடு", "your home")
                : PlaceNames.OFFICE.equals(key) ? c.t("உங்கள் அலுவலகம்", "your office") : PlaceNames.label(key);
        c.ask(c.t(found.label + " கிடைத்தது. அதுதான் " + which + "வா?", "I found " + found.label + ". Is that " + which + "?"), reply -> {
            if (!refuses(c, reply) && (c.isYes(reply) || reply.matches("(?i).*\\b(?:correct|right|that's it|that is it|exactly)\\b.*"))) {
                SavedPlace p = found.withKey(key, PlaceNames.label(key));
                b.savePlace(p);
                then.accept(p);
                return true;
            }
            if (refuses(c, reply)) {
                if (attempt == 0) {
                    askWhere(c, b, key, 1, then);
                } else {
                    c.reply(c.t("சரி. அங்கே இருக்கும்போது 'இந்த இடத்தைச் சேமி' என்று சொல்லுங்கள், அதைப் பயன்படுத்துகிறேன்.",
                            "Okay. When you're there, just say: save this place as " + spokenName(key) + ", and I'll use that."));
                }
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ saving a place

    /** "Save this place as office" (address null) or "my office is in Guindy". */
    static void savePlace(Conversation c, GeoBackend b, String key, String address) {
        if (!b.hasFineLocation()) {
            needPermission(c, b);
            return;
        }
        Consumer<SavedPlace> saved = p -> c.reply(c.t(p.label + " சேமித்தேன். இனி '" + spokenName(key) + " சென்றதும் நினைவூட்டு' என்று சொல்லலாம்.",
                "Saved. That's " + (PlaceNames.OFFICE.equals(key) ? "your office" : PlaceNames.label(key))
                        + " now. You can say things like: remind me to call amma when I leave " + PlaceNames.label(key) + ".")
                + GeoText.precisionNote(p, c.tamil()));
        if (address != null) {
            lookUp(c, b, key, address, 1, saved);
            return;
        }
        if (b.place(key) == null) {
            fromHere(c, b, key, saved);
            return;
        }
        c.ask(c.t(PlaceNames.label(key) + " ஏற்கனவே சேமிக்கப்பட்டுள்ளது. இந்த இடத்தால் மாற்றட்டுமா?",
                "You've already saved " + PlaceNames.label(key) + ". Shall I replace it with where you are now?"), reply -> {
            if (refuses(c, reply) || shortReply(reply, "keep")) {
                c.say(c.t("சரி, பழையதையே வைத்திருக்கிறேன்.", "Okay, I'll keep the one I have."), false, null);
                return true;
            }
            if (c.isYes(reply) || shortReply(reply, "replace") || shortReply(reply, "change")) {
                fromHere(c, b, key, saved);
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ listing and cancelling

    static void list(Conversation c, GeoBackend b, String placeKey) {
        List<PlaceReminder> items = new ArrayList<>();
        for (PlaceReminder r : b.reminders()) if (placeKey == null || r.placeKey.equals(placeKey)) items.add(r);
        if (items.isEmpty()) {
            c.reply(placeKey == null
                    ? c.t("இடம் சார்ந்த நினைவூட்டல்கள் எதுவும் இல்லை. உதாரணமாக, 'வீட்டுக்குப் போனதும் பால் வாங்க நினைவூட்டு' என்று சொல்லுங்கள்.",
                    "You don't have any place reminders. Try saying: remind me to buy milk when I reach home.")
                    : c.t(PlaceNames.label(placeKey) + " க்கு நினைவூட்டல் எதுவும் இல்லை.",
                    "Nothing is waiting for " + PlaceNames.label(placeKey) + "."));
            return;
        }
        String head = items.size() == 1 ? c.t("ஒரு இட நினைவூட்டல் உள்ளது: ", "You have one place reminder: ")
                : c.t(items.size() + " இட நினைவூட்டல்கள் உள்ளன: ", "You have " + items.size() + " place reminders: ");
        c.reply(head + GeoText.list(items, c.tamil()));
    }

    /** "Cancel the milk reminder": finds it and asks before deleting. */
    static void cancel(Conversation c, GeoBackend b, String query) {
        List<PlaceReminder> all = b.reminders();
        if (all.isEmpty()) {
            c.reply(c.t("இடம் சார்ந்த நினைவூட்டல்கள் எதுவும் இல்லை.", "You don't have any place reminders."));
            return;
        }
        List<PlaceReminder> hits = matching(all, query);
        if (hits.isEmpty()) {
            if (all.size() == 1) {
                hits = all;
            } else {
                c.reply(c.t("அந்த நினைவூட்டல் கிடைக்கவில்லை. உங்களிடம் உள்ளவை: ", "I couldn't find that one. You have: ")
                        + GeoText.list(all, c.tamil()));
                return;
            }
        }
        if (hits.size() > 1) {
            c.reply(c.t("அது பல நினைவூட்டல்களுடன் பொருந்துகிறது: ", "That matches more than one: ") + GeoText.list(hits, c.tamil())
                    + c.t(" எதை என்று இன்னும் தெளிவாகச் சொல்லுங்கள்.", " Say a bit more, like: cancel the reminder to " + GeoText.second(hits.get(0).task) + "."));
            return;
        }
        PlaceReminder r = hits.get(0);
        c.ask(c.t(GeoText.whenTamil(r.placeKey, r.arrive) + " " + GeoText.second(r.task) + " நினைவூட்டலை ரத்து செய்யட்டுமா?",
                "Cancel the reminder to " + GeoText.second(r.task) + " " + GeoText.when(r.placeKey, r.arrive) + "?"), reply -> {
            if (refuses(c, reply) || shortReply(reply, "keep")) {
                c.say(c.t("சரி, அதை வைத்திருக்கிறேன்.", "Okay, I'll keep it."), false, null);
                return true;
            }
            if (c.isYes(reply) || reply.matches("(?i).*\\b(?:cancel it|delete it|remove it)\\b.*")) {
                b.removeReminder(r.id);
                c.say(c.t("ரத்து செய்தேன்.", "Done, it's cancelled."), false, null);
                return true;
            }
            return false;
        });
    }

    static void cancelAll(Conversation c, GeoBackend b) {
        List<PlaceReminder> all = b.reminders();
        if (all.isEmpty()) {
            c.reply(c.t("இடம் சார்ந்த நினைவூட்டல்கள் எதுவும் இல்லை.", "You don't have any place reminders."));
            return;
        }
        c.ask(all.size() == 1 ? c.t("உங்கள் ஒரே இட நினைவூட்டலை ரத்து செய்யட்டுமா?", "Cancel your one place reminder?")
                : c.t(all.size() + " இட நினைவூட்டல்களையும் ரத்து செய்யட்டுமா?", "Cancel all " + all.size() + " place reminders?"), reply -> {
            if (refuses(c, reply) || shortReply(reply, "keep")) {
                c.say(c.t("சரி, அவற்றை வைத்திருக்கிறேன்.", "Okay, I'll keep them."), false, null);
                return true;
            }
            if (c.isYes(reply) || reply.matches("(?i).*\\b(?:cancel them|delete them|remove them|cancel all|delete all)\\b.*")) {
                for (PlaceReminder r : all) b.removeReminder(r.id);
                c.say(c.t("எல்லாம் ரத்து செய்தேன்.", "Done, they're all cancelled."), false, null);
                return true;
            }
            return false;
        });
    }

    static List<PlaceReminder> matching(List<PlaceReminder> all, String query) {
        int best = 0;
        List<PlaceReminder> out = new ArrayList<>();
        for (PlaceReminder r : all) {
            int s = PlaceCommand.score(query, r.task, r.placeKey);
            if (s == 0 || s < best) continue;
            if (s > best) {
                best = s;
                out.clear();
            }
            out.add(r);
        }
        return out;
    }

    // ------------------------------------------------------------------ the moment it fires

    /** "You've reached home. Reminder: buy milk. Done, or remind me again?" ({@code snoozed}: no place line). */
    static void trigger(Conversation c, GeoBackend b, List<PlaceReminder> due, boolean snoozed) {
        if (due.isEmpty()) return;
        PlaceReminder first = due.get(0);
        String event = snoozed ? "" : c.t(GeoText.eventTamil(first.placeKey, first.placeLabel, first.arrive) + " ",
                GeoText.event(first.placeKey, first.placeLabel, first.arrive) + " ");
        c.ask(event + c.t(GeoText.tasksTamil(due) + " முடிந்ததா, அல்லது மீண்டும் நினைவூட்டட்டுமா?",
                GeoText.tasks(due) + " Done, or remind me again?"), reply -> answer(c, b, due, reply, false));
    }

    static boolean answer(Conversation c, GeoBackend b, List<PlaceReminder> due, String reply, boolean askedTwice) {
        TriggerRules.Reply r = TriggerRules.parse(reply);
        PlaceReminder first = due.get(0);
        switch (r.answer) {
            case DONE:
                for (PlaceReminder p : due) b.removeReminder(p.id);
                c.say(c.t("அருமை, முடிந்ததாகக் குறித்தேன்!", "Great, ticked off!"), false, null);
                return true;
            case SNOOZE:
                for (PlaceReminder p : due) b.snooze(p, r.minutes);
                c.say(c.t(r.minutes + " நிமிடத்தில் மீண்டும் நினைவூட்டுகிறேன்.", "Okay, I'll remind you again in " + spokenMinutes(r.minutes) + "."),
                        false, null);
                return true;
            case AGAIN:
                c.say(c.t("சரி, அடுத்த முறை " + GeoText.whenTamil(first.placeKey, first.arrive) + " மீண்டும் நினைவூட்டுகிறேன்.",
                        "Okay, I'll remind you again next time " + GeoText.when(first.placeKey, first.arrive).substring(5) + "."), false, null);
                return true;
            default:
                if (c.isYes(reply)) return answer(c, b, due, "done", askedTwice);
                if (c.isNo(reply)) return answer(c, b, due, "again", askedTwice);
                if (looksLikeCommand(reply) || reply.trim().split("\\s+").length > 5) return false;
                if (askedTwice) return answer(c, b, due, "again", true);
                c.ask(c.t("மன்னிக்கவும், புரியவில்லை. முடிந்ததா, அல்லது மீண்டும் நினைவூட்டட்டுமா?",
                        "Sorry, I didn't get that. Is it done, or shall I remind you again?"), again -> answer(c, b, due, again, true));
                return true;
        }
    }

    // ------------------------------------------------------------------ permission

    /** No precise location: explain, and offer to open the settings page. */
    /**
     * A short answer containing the word ("keep it", "yes replace", "open it"). Before, any reply containing the letters
     * counted, so "open youtube" opened location settings and "keep a note" kept the old place.
     */
    static boolean shortReply(String reply, String word) {
        if (reply == null) return false;
        boolean hit = false;
        for (String w : reply.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z' ]", " ").trim().split("\\s+")) {
            if (w.equals(word)) hit = true;
            else if (!SHORT_FILLER.contains(w)) return false;
        }
        return hit;
    }

    private static final java.util.Set<String> SHORT_FILLER = new java.util.HashSet<>(java.util.Arrays.asList(
            "yes", "yeah", "ok", "okay", "sure", "please", "it", "that", "this", "the", "one", "old", "new", "just",
            "go", "ahead", "settings", "setting", "page", "jarvis", "no", "i'll", "will", "let's", "lets", "do"));

    static void needPermission(Conversation c, GeoBackend b) {
        offerSettings(c, b, c.t("இடம் சார்ந்த நினைவூட்டல்களுக்கு துல்லியமான இருப்பிட அனுமதி 'எப்போதும் அனுமதி' என வேண்டும். அமைப்புகளைத் திறக்கட்டுமா?",
                "For place reminders I need your precise location, set to 'Allow all the time'. Shall I open the settings page so you can allow it?"));
    }

    private static void offerSettings(Conversation c, GeoBackend b, String question) {
        c.ask(question, reply -> {
            if (!refuses(c, reply) && (c.isYes(reply) || shortReply(reply, "open"))) {
                c.launchAndEnd(b.openLocationSettings(), c.t("அமைப்புகளைத் திறக்கிறேன். அனுமதிகள், இருப்பிடம், பிறகு 'எப்போதும் அனுமதி' என்பதைத் தொடுங்கள்.",
                        "Opening settings. Tap Permissions, then Location, and choose Allow all the time."));
                return true;
            }
            if (refuses(c, reply) || neverMind(reply)) {
                c.say(c.t("சரி. பிறகு Jarvis அமைப்புகளில் இருப்பிட அனுமதியை மாற்றலாம்.",
                        "Okay. You can allow it later in Settings, Apps, Jarvis, Permissions, Location."), false, null);
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ helpers

    /** A no, checked before any yes: "don't delete it", "that's not right", "no, keep it". */
    static boolean refuses(Conversation c, String reply) {
        return c.isNo(reply) || NEGATED.matcher(PlaceCommand.normalise(reply)).find();
    }

    static boolean neverMind(String reply) {
        return NEVER_MIND.matcher(PlaceCommand.normalise(reply)).matches();
    }

    /** An answer that is really a new request ("what's the time", "call amma"): handed back to the router. */
    static boolean looksLikeCommand(String reply) {
        String r = PlaceCommand.normalise(reply);
        return COMMAND.matcher(r).find() || r.split("\\s+").length > 9;
    }

    private static boolean dropped(Conversation c) {
        c.say(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I won't set it."), false, null);
        return true;
    }

    private static String spokenName(String key) {
        return PlaceNames.OFFICE.equals(key) ? "office" : key;
    }

    static String spokenMinutes(int minutes) {
        if (minutes % 60 == 0) {
            int h = minutes / 60;
            return h == 1 ? "an hour" : h + " hours";
        }
        return minutes == 1 ? "1 minute" : minutes + " minutes";
    }
}
