package com.example.voiceassistant.features.persona;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.easy.EasyStore;
import com.example.voiceassistant.features.easy.SimpleHomeActivity;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Who you are, what Jarvis can do, and how to ask: "I'm a developer", "I'm a trader", "keep it simple", "give me a tour",
 * "what can you do", "what can you do for trading", "show me something new", "tip of the day", "how do I ask you to log my work".
 * Replaces the one-line built-in "what can you do" answer with a catalogue grouped by area and persona.
 */
public class PersonaFeature implements Feature {
    private static final String TAG = "PersonaFeature";
    private static final String STORE = "persona";

    @Override
    public String id() {
        return "persona";
    }

    @Override
    public boolean matches(String command) {
        return PersonaIntent.parse(command) != null;
    }

    /** Before the built-in help line, and before profile/memory ("I'm a developer" is not a fact to remember). */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        PersonaIntent i = PersonaIntent.parse(command);
        if (i == null) return;
        Context ctx = c.context();
        boolean ta = c.tamil();
        switch (i.type) {
            case SET:
                set(c, i);
                return;
            case SHOW:
                c.reply(PersonaText.show(Persona.mask(ctx), EasyStore.isSimple(ctx) || Persona.has(ctx, Persona.SIMPLE), ta));
                return;
            case TOUR:
                tour(c);
                return;
            case HELP_ALL: {
                boolean first = !Persona.toured(ctx) && !Persona.tourOffered(ctx);
                if (first) Persona.setTourOffered(ctx);
                String opened = openList(c);
                c.reply(PersonaText.overview(Persona.mask(ctx), first, ta) + opened);
                return;
            }
            case HELP_TOPIC: {
                Catalogue.Area area = Catalogue.areaFor(i.text);
                if (area == null) {
                    c.reply(PersonaText.unknownTopic(i.text, Persona.mask(ctx), ta));
                    return;
                }
                topic(c, area, 0);
                return;
            }
            case NEW:
                something(c);
                return;
            case TIP:
                c.reply(todayTip(ctx, ta));
                return;
            default:
                c.reply(PersonaText.howTo(Catalogue.search(i.text, 2), ta));
        }
    }

    /** Opens the "What I can do" screen when the phone is unlocked; returns a short spoken note, or "" (locked or could not open). */
    private static String openList(Conversation c) {
        try {
            if (com.example.voiceassistant.features.lockscreen.LockGate.isLocked(c.context())) return "";
            Intent intent = com.example.voiceassistant.features.help.CapabilitiesActivity.intent(c.context());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.context().startActivity(intent);
            return c.t(" பட்டியலைத் திறந்துள்ளேன்.", " I've opened the list.");
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open the capabilities list", e);
            return "";
        }
    }

    /** One tip per day (the same one if asked again); other features (the morning check-in) may call this too. */
    public static String todayTip(Context ctx, boolean tamil) {
        Catalogue.Entry e = Picks.tipForDay(Persona.mask(ctx), LocalDate.now().toEpochDay());
        return PersonaText.tip(e, tamil);
    }

    private static void set(Conversation c, PersonaIntent i) {
        Context ctx = c.context();
        Persona.set(ctx, i.persona, i.on);
        // Batch 17 (P16b): simple mode on/off changes the reply language (EasyStore); this turn's c.tamil() is from before.
        boolean ta = (i.persona & Persona.SIMPLE) != 0 ? com.example.voiceassistant.utils.ConfigManager.isTamilReplies(ctx) : c.tamil();
        if (!i.on) {
            c.reply(PersonaText.personaOff(i.persona, ta));
            return;
        }
        if (i.persona != Persona.SIMPLE) {
            c.reply(PersonaText.personaOn(i.persona, ta));
            return;
        }
        c.ask(PersonaText.personaOn(Persona.SIMPLE, ta), reply -> {
            if (c.isYes(reply)) {
                openHome(c);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. தேவைப்பட்டால் \"show big buttons\" என்று சொல்லுங்கள். ", "Okay. Say show big buttons any time. ") + PersonaText.simpleOffHint(ta));
                return true;
            }
            return false;
        });
    }

    private static void openHome(Conversation c) {
        boolean ok;
        try {
            Intent intent = SimpleHomeActivity.intent(c.context());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.context().startActivity(intent);
            ok = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open the simple home screen", e);
            ok = false;
        }
        c.launchAndEnd(ok, c.t("பெரிய பொத்தான்களைத் திறக்கிறேன்.", "Opening the big buttons."));
    }

    // ------------------------------------------------------------------ help pages

    private static void topic(Conversation c, Catalogue.Area area, int page) {
        boolean ta = c.tamil();
        String text = PersonaText.topic(area, page, ta);
        if (!PersonaText.hasMore(area, page)) {
            c.reply(text);
            return;
        }
        c.ask(text, reply -> {
            if (c.isYes(reply) || PersonaIntent.tourStep(reply) == 1) {
                topic(c, area, page + 1);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private static void something(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        JsonStore store = JsonStore.of(ctx, STORE);
        Set<Integer> seen = readSeen(store.string("seen", ""));
        int mask = Persona.mask(ctx);
        int idx = Picks.nextNew(mask, seen, (int) (LocalDate.now().toEpochDay() % 1000));
        String prefix = "";
        if (idx < 0) {
            seen.clear();
            idx = Picks.nextNew(mask, seen, 0);
            prefix = PersonaText.allSeen(ta) + " ";
        }
        if (idx < 0) {
            c.reply(PersonaText.overview(mask, false, ta));
            return;
        }
        seen.add(idx);
        store.put("seen", writeSeen(seen));
        c.reply(prefix + PersonaText.something(Catalogue.ALL.get(idx), ta));
    }

    static Set<Integer> readSeen(String text) {
        Set<Integer> out = new HashSet<>();
        if (text == null) return out;
        for (String p : text.split(",")) {
            try {
                if (!p.isEmpty()) out.add(Integer.parseInt(p.trim()));
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return out;
    }

    static String writeSeen(Set<Integer> seen) {
        StringBuilder sb = new StringBuilder();
        for (int s : seen) sb.append(sb.length() == 0 ? "" : ",").append(s);
        return sb.toString();
    }

    // ------------------------------------------------------------------ the tour

    /**
     * The first-run tour, also callable by the lead on first launch ({@link Persona#toured}, {@link Persona#tourOffered} say whether it
     * was done or offered). Each step waits for "next" or "stop"; anything else runs as a normal command.
     */
    public static void tour(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        Persona.setTourOffered(ctx);
        c.ask(PersonaText.tourStart(ta), reply -> {
            int mask = PersonaIntent.tourMask(reply);
            if (mask < 0) return false;
            Persona.setAll(ctx, mask);
            ask(c, PersonaText.tourEveryone(ta), () -> ask(c, PersonaText.tourFriend(mask, ta), () -> {
                Persona.setToured(ctx);
                c.reply(PersonaText.tourEnd(ta));
            }));
            return true;
        });
    }

    /**
     * Offers the tour once, ever ("Would you like a one-minute tour?"), for the lead to call on the first start, for example
     * {@code Jarvis.converse(PersonaFeature::offerTour)}. Does nothing when the tour was done or offered before.
     */
    public static void offerTour(Conversation c) {
        Context ctx = c.context();
        if (Persona.toured(ctx) || Persona.tourOffered(ctx)) return;
        Persona.setTourOffered(ctx);
        c.ask(PersonaText.tourOffer(c.tamil()), reply -> {
            if (c.isYes(reply)) {
                tour(c);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. \"give me a tour\" என்று சொன்னால் எப்போது வேண்டுமானாலும் தொடங்கும்.", "Okay. Say give me a tour any time."));
                return true;
            }
            return false;
        });
    }

    private static void ask(Conversation c, String text, Runnable next) {
        boolean ta = c.tamil();
        c.ask(text, reply -> {
            int step = PersonaIntent.tourStep(reply);
            if (step < 0) return false;
            if (step == 0) {
                Persona.setToured(c.context());
                c.reply(PersonaText.tourStopped(ta));
            } else {
                next.run();
            }
            return true;
        });
    }

    /** For tests and the lead: the catalogue entries as a list. */
    static List<Catalogue.Entry> entries() {
        return Catalogue.ALL;
    }
}
