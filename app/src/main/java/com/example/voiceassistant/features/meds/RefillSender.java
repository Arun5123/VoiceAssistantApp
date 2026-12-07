package com.example.voiceassistant.features.meds;

import java.util.function.Consumer;

/** Sends the pharmacy order the user said yes to ({@link PhoneRefillSender} on the phone, a recorder in tests). */
interface RefillSender {
    /** The owner's name for "this is Arun", or "". */
    String owner();

    /** The number of a saved contact with this name, or null. */
    String lookupNumber(String name);

    /** Sends {@code text}; {@code done} gets null when sent, else why not ("no_sms_permission", "locked", ...). Main thread. */
    void send(String name, String number, boolean whatsapp, String text, Consumer<String> done);

    /** Sends nothing (MedsFeature built with an in-memory medicine book). */
    static RefillSender none() {
        return new RefillSender() {
            @Override
            public String owner() {
                return "";
            }

            @Override
            public String lookupNumber(String name) {
                return null;
            }

            @Override
            public void send(String name, String number, boolean whatsapp, String text, Consumer<String> done) {
                done.accept("unavailable");
            }
        };
    }
}
