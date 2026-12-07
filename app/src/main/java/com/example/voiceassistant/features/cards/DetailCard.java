package com.example.voiceassistant.features.cards;

import android.content.Context;

/**
 * The public entry points of the detail pop-up. Safe from any thread and any context; never throws.
 * Implementation: {@link CardWindow} (overlay window) with {@link CardNotice} (notification) as the fallback.
 */
public final class DetailCard {
    private DetailCard() {}

    /** Shows the card over whatever is on screen (or as a notification when that is not possible). */
    public static void show(Context context, Card card) {
        if (context == null || card == null) return;
        CardWindow.display(context.getApplicationContext(), card);
    }

    /** Shows plain text as a card titled {@code title}. */
    public static void showText(Context context, String title, String text) {
        if (context == null || text == null || text.trim().isEmpty()) return;
        Context app = context.getApplicationContext();
        show(app, CardText.fromText(title, text, com.example.voiceassistant.features.api.Jarvis.tamil(app)));
    }

    /** Replaces the content of the pop-up that is open (a card filling section by section). Never opens one: a closed pop-up stays closed. */
    public static void update(Context context, Card card) {
        if (context == null || card == null) return;
        CardWindow.update(context.getApplicationContext(), card);
    }

    /** Closes the pop-up if one is showing; true when there was one. */
    public static boolean close(Context context) {
        return CardWindow.dismiss();
    }

    /** Shows the last card again; false when there is none. */
    public static boolean showLast(Context context) {
        return CardWindow.again(context.getApplicationContext());
    }
}
