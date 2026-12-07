package com.example.voiceassistant.features.meds;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * Medicine time. ASK: books tomorrow, books a re-ask in 15 minutes, then (if Jarvis is idle) asks
 * "Time for your BP tablet. Have you taken it?". REASK: asks once more and books the notification
 * 10 minutes later; if Jarvis is busy, notifies straight away. NOTIFY: "BP tablet not marked as
 * taken". A dose already marked for the day is never asked about again. STOCK (11:15 daily, while
 * tablets are counted): "You have about 5 days of Metformin left. Shall I message the pharmacy?",
 * or a notification when Jarvis can't talk now. A "yes, taken" answer can lead to the same question.
 */
public class MedsReceiver extends BroadcastReceiver {
    private static final long NOTIFY_AFTER = 10 * MedsTime.MINUTE;

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        int id = intent.getIntExtra(MedsAlarms.EXTRA_ID, -1);
        int step = intent.getIntExtra(MedsAlarms.EXTRA_STEP, MedsAlarms.STEP_ASK);
        long now = System.currentTimeMillis();
        if (step == MedsAlarms.STEP_STOCK) {
            stockCheck(app, now);
            return;
        }
        MedsStore store = new MedsStore(app);
        MedsBook book = store.load();
        Dose d = book.byId(id);
        if (d == null) return; // removed meanwhile
        int day = step == MedsAlarms.STEP_ASK ? MedsTime.doseDay(now, d.hour, d.minute)
                : intent.getIntExtra(MedsAlarms.EXTRA_DAY, MedsTime.doseDay(now, d.hour, d.minute));
        if (step == MedsAlarms.STEP_ASK) MedsAlarms.schedule(app, d, now + MedsTime.MINUTE);
        if (book.mark(d, day) != null) return;
        String name = d.display();
        switch (step) {
            case MedsAlarms.STEP_ASK:
                MedsAlarms.followUp(app, d, day, MedsAlarms.STEP_REASK, now + MedsPrompt.AGAIN_MINUTES * MedsTime.MINUTE);
                Jarvis.converse(c -> MedsPrompt.ask(c, name, false, actions(app, d, day)));
                break;
            case MedsAlarms.STEP_REASK:
                MedsAlarms.followUp(app, d, day, MedsAlarms.STEP_NOTIFY, now + NOTIFY_AFTER);
                if (!Jarvis.converse(c -> MedsPrompt.ask(c, name, true, actions(app, d, day)))) {
                    MedsAlarms.cancelFollowUp(app, d);
                    notMarked(app, d);
                }
                break;
            default:
                notMarked(app, d);
        }
    }

    private static MedsPrompt.Actions actions(Context app, Dose d, int day) {
        return new MedsPrompt.Actions() {
            @Override
            public void taken() {
                mark(app, d, day, MedsBook.Mark.TAKEN);
            }

            @Override
            public void later(int minutes) {
                MedsAlarms.followUp(app, d, day, MedsAlarms.STEP_REASK, System.currentTimeMillis() + minutes * MedsTime.MINUTE);
            }

            @Override
            public void skip() {
                mark(app, d, day, MedsBook.Mark.SKIPPED);
            }

            @Override
            public void giveUp() {
                MedsAlarms.cancelFollowUp(app, d);
                notMarked(app, d);
            }

            @Override
            public boolean afterTaken(com.example.voiceassistant.utils.Conversation c, String said) {
                return refill(app).offerIfLow(c, said);
            }
        };
    }

    private static MedsRefill refill(Context app) {
        return new MedsRefill(new MedsStore(app), new RefillStore(app), new PhoneRefillSender(app), System::currentTimeMillis, null);
    }

    /** The daily running-low check: asks if Jarvis can talk, otherwise leaves a notification. */
    private static void stockCheck(Context app, long now) {
        MedsRefill r = refill(app);
        RefillStore stock = new RefillStore(app);
        if (stock.load().entries.isEmpty()) return; // nothing counted any more: let the daily check lapse
        MedsAlarms.scheduleStock(app, now + MedsTime.MINUTE);
        java.util.List<MedsStock.Entry> low = r.pending();
        if (low.isEmpty()) return;
        if (Jarvis.converse(c -> r.offer(c, "", low))) return;
        r.warned(low);
        boolean ta = Jarvis.tamil(app);
        Jarvis.notify(app, MedsAlarms.STOCK_NOTIFICATION, ta ? "மாத்திரைகள் குறைகின்றன" : "Medicine running low",
                r.lowLine(low, ta) + (ta ? " ஆர்டர் செய்ய \"message the pharmacy\" என்று சொல்லுங்கள்."
                        : " Say \"message the pharmacy\" and I'll draft the order."));
    }

    private static void mark(Context app, Dose d, int day, MedsBook.Mark m) {
        MedsStore store = new MedsStore(app);
        MedsBook book = store.load();
        Dose now = book.byId(d.id);
        if (now != null) {
            book.mark(now, day, m);
            store.save(book);
        }
        MedsAlarms.cancelFollowUp(app, d);
    }

    private static void notMarked(Context app, Dose d) {
        boolean ta = Jarvis.tamil(app);
        String name = d.display();
        Jarvis.notify(app, MedsAlarms.NOTIFICATION + d.id,
                ta ? name + " எடுத்ததாக குறிக்கப்படவில்லை" : name + " not marked as taken",
                ta ? d.speak(true) + " " + name + ". எடுத்துக்கொண்டால் \"I took my " + name + "\" என்று சொல்லுங்கள்."
                        : "Due at " + d.speak(false) + ". Took it? Just tell Jarvis \"I took my " + name + "\".");
    }
}
