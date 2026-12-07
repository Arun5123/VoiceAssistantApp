package com.example.voiceassistant.features.widget;

import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/**
 * The spoken side of the widget: adding it ("add the Jarvis widget to my home screen"), refreshing
 * it and how to remove it. The phone is behind {@link Home} so the talk is unit tested.
 */
final class WidgetFlow {
    /** The home screen, as far as Jarvis can see and change it. */
    interface Home {
        /** Whether the launcher lets apps ask to place a widget (most do on Android 8+). */
        boolean canPin();

        /** How many Jarvis widgets are on the home screen. */
        int count();

        /** Asks the launcher to place one; the phone then shows its own Add dialog. */
        boolean pin();

        /** Redraws the widgets now. */
        void refresh();
    }

    enum Kind { ADD, REFRESH, REMOVE }

    /** "add it", "add another one": a yes to "Shall I add…?" that isn't a new command. */
    private static final Pattern ADD_IT = Pattern.compile(
            "^(?:yes |ok |okay )?(?:add|put|place|pin)(?: it| one| another(?: one)?)?(?: please)?$");

    private WidgetFlow() {}

    static void start(Conversation c, Home home, Kind kind) {
        switch (kind) {
            case REMOVE:
                c.reply(c.t("விட்ஜெட்டை நான் நீக்க முடியாது. ஜார்விஸ் விட்ஜெட்டை நீண்ட நேரம் அழுத்தி, நீக்கு என்பதைத் தட்டுங்கள்.",
                        "I can't remove widgets myself. Long-press the Jarvis widget and tap Remove."));
                return;
            case REFRESH:
                if (home.count() > 0) {
                    home.refresh();
                    c.reply(c.t("விட்ஜெட்டைப் புதுப்பித்தேன்.", "Done, the widget is up to date."));
                    return;
                }
                c.ask(c.t("முகப்புத் திரையில் ஜார்விஸ் விட்ஜெட் இன்னும் இல்லை. சேர்க்கட்டுமா?",
                        "There's no Jarvis widget on your home screen yet. Shall I add one?"), reply -> answer(c, home, reply));
                return;
            default:
                add(c, home);
        }
    }

    private static void add(Conversation c, Home home) {
        if (home.count() > 0) {
            c.ask(c.t("ஜார்விஸ் விட்ஜெட் ஏற்கனவே முகப்புத் திரையில் உள்ளது. இன்னொன்று சேர்க்கட்டுமா?",
                    "The Jarvis widget is already on your home screen. Shall I add another one?"), reply -> {
                if (c.isNo(reply)) {
                    home.refresh();
                    c.reply(c.t("சரி, இருப்பதையே புதுப்பித்து வைக்கிறேன்.", "Okay, I'll keep the one you have up to date."));
                    return true;
                }
                return answer(c, home, reply);
            });
            return;
        }
        pin(c, home);
    }

    /**
     * Yes places a widget, no lets it be; anything else runs as a new command. Saying the add
     * command again ("add the Jarvis widget") is a yes too, so it can't come back to the same question.
     */
    private static boolean answer(Conversation c, Home home, String reply) {
        String r = reply == null ? "" : reply.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.isYes(r) || ADD_IT.matcher(r).matches() || WidgetFeature.kind(r) == Kind.ADD) {
            pin(c, home);
            return true;
        }
        if (c.isNo(r)) {
            c.reply(c.t("சரி.", "Okay."));
            return true;
        }
        return false;
    }

    private static void pin(Conversation c, Home home) {
        if (home.canPin() && home.pin()) {
            c.reply(c.t("சரி! உங்கள் போன் இப்போது விட்ஜெட்டைக் காட்டும். சேர் என்பதைத் தட்டுங்கள், அல்லது விரும்பிய இடத்துக்கு இழுத்து விடுங்கள்.",
                    "Okay! Your phone will show the widget now. Tap Add, or drag it where you want it."));
            return;
        }
        c.reply(manual(c));
    }

    /** Said (only while Jarvis is idle) once the launcher has placed the widget the user asked for. */
    static void pinned(Conversation c) {
        c.reply(c.t("முடிந்தது! ஜார்விஸ் விட்ஜெட் முகப்புத் திரையில் உள்ளது. பேச, அதில் உள்ள பேசு பொத்தானைத் தட்டுங்கள்.",
                "Done! The Jarvis widget is on your home screen. Tap Talk on it any time."));
    }

    static String manual(Conversation c) {
        return c.t("உங்கள் முகப்புத் திரை என்னை நேரடியாகச் சேர்க்க விடவில்லை. திரையில் காலியான இடத்தை நீண்ட நேரம் அழுத்தி, விட்ஜெட்டுகள் என்பதைத் தட்டி, ஜார்விஸைத் தேடி இழுத்து விடுங்கள்.",
                "Your home screen doesn't let me add it directly. Long-press an empty spot on the home screen, tap Widgets, "
                        + "find Jarvis and drag it onto the screen.");
    }
}
