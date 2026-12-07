package com.example.voiceassistant.features.cards;

/** Lets other packages close the Card pop-up (used by payguard before a payment app opens). */
public final class CardDismiss {
    private CardDismiss() {}

    /** Closes any open Card pop-up. True when one was open. */
    public static boolean dismissForPayments() {
        return CardWindow.dismiss();
    }
}
