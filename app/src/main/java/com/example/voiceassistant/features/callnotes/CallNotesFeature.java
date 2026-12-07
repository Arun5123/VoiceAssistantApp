package com.example.voiceassistant.features.callnotes;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.TimeZone;

/**
 * Notes from phone calls. After a call Jarvis asks on its own (see {@link CallNotes}); these are the
 * things the user can say:
 * <ul>
 *   <li>"What did Ravi say on the call?", "call notes for Amma", "notes from my call with Ravi"</li>
 *   <li>"What did I note from my last call?", "read my call notes"</li>
 *   <li>"Add a note from my last call", "add a call note for Ravi"</li>
 *   <li>"Stop asking after calls" / "ask me after calls again"</li>
 * </ul>
 */
public final class CallNotesFeature implements Feature {
    @Override
    public String id() {
        return "callnotes";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return CallNoteCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        CallNoteCommand cmd = CallNoteCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context ctx = c.context();
        switch (cmd.kind) {
            case STOP_ASKING:
                CallNotes.setAsking(ctx, false);
                c.reply(c.t("சரி, இனி அழைப்புகளுக்குப் பிறகு கேட்க மாட்டேன்.",
                        "Okay, I won't ask after calls any more. Say \"ask me after calls\" if you change your mind."));
                return;
            case START_ASKING:
                CallNotes.setAsking(ctx, true);
                c.reply(c.t("சரி, 20 வினாடிக்கு மேலான அழைப்புகளுக்குப் பிறகு நினைவில் வைக்க ஏதாவது இருக்கிறதா என்று கேட்பேன்.",
                        "Sure. After calls longer than 20 seconds, I'll ask if there's anything to remember."));
                return;
            case ADD:
                add(c, cmd.person);
                return;
            case SEARCH:
            case LIST:
            case LAST:
                read(c, cmd);
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    private void add(Conversation c, String person) {
        Context app = c.context().getApplicationContext();
        CallNotes.WORK.execute(() -> {
            CallNoteFlow.Call last = CallNotes.lastCall(app);
            CallNoteFlow.Call call;
            if (person.isEmpty()) {
                call = last;
            } else if (last != null && (CallNoteBook.matches(new CallNote(last.name, last.number, 0, 0, ""), person)
                    || CallNoteBook.matches(new CallNote(last.name, last.number, 0, 0, ""), aliasOf(app, person)))) {
                call = last;
            } else {
                String full = aliasOf(app, person);
                call = new CallNoteFlow.Call(full != null ? full : capitalize(person), "", System.currentTimeMillis(), 0);
            }
            MainThread.get().post(() -> {
                if (call == null) {
                    c.reply(c.t("சமீபத்திய அழைப்பு எதுவும் எனக்குத் தெரியவில்லை. 'ரவிக்கு அழைப்புக் குறிப்பு சேர்' என்று சொல்லுங்கள்.",
                            "I don't know of a recent call. Say \"add a call note for Ravi\" and I'll note it."));
                    return;
                }
                CallNoteFlow.start(c, call, false);
            });
        });
    }

    private void read(Conversation c, CallNoteCommand cmd) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        CallNotes.WORK.execute(() -> {
            List<CallNote> notes = CallNotes.notes(app);
            long now = System.currentTimeMillis();
            TimeZone tz = TimeZone.getDefault();
            String text;
            if (cmd.kind == CallNoteCommand.Kind.SEARCH) {
                List<CallNote> found = CallNoteBook.find(notes, cmd.person, aliasOf(app, cmd.person));
                text = CallNoteBook.sayFor(capitalize(cmd.person), found, now, tz, tamil);
            } else {
                text = CallNoteBook.sayRecent(CallNoteBook.newest(notes, cmd.kind == CallNoteCommand.Kind.LAST ? 1 : CallNoteBook.READ_MAX),
                        now, tz, tamil);
            }
            MainThread.get().post(() -> c.reply(text));
        });
    }

    /** "amma" -> the contact the user called Amma, or null. */
    private static String aliasOf(Context app, String spoken) {
        try {
            return ContactAliases.resolve(app, spoken);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String capitalize(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
