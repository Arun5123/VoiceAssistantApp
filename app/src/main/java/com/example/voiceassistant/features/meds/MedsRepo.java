package com.example.voiceassistant.features.meds;

/**
 * Where the medicine tracker keeps its book and books its alarms. {@link MedsStore} is the phone's;
 * tests use an in-memory one.
 */
interface MedsRepo {
    MedsBook load();

    void save(MedsBook book);

    /** Books the dose's daily question. */
    void booked(Dose dose);

    /** Removes the dose's daily question and any pending re-ask. */
    void cancelled(Dose dose);

    /** The dose was answered for today: drop a pending re-ask or "not taken" notification. */
    void settled(Dose dose);
}
