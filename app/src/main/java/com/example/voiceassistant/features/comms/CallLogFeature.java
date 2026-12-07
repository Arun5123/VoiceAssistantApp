package com.example.voiceassistant.features.comms;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.IntentClassifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Call log questions: "who called me today", "any missed calls", "read my call log",
 * "call back the last missed call", "when did I last talk to Ravi", "how many times did Amma call today".
 * Runs before the built-ins because the built-in call command grabs anything containing "call".
 */
public class CallLogFeature implements Feature {
    @Override
    public String id() {
        return "comms.calllog";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        if (cmd == null) return false;
        switch (cmd.kind) {
            case WHO_CALLED: case MISSED_CALLS: case CALL_LOG: case CALL_BACK_MISSED: case LAST_TALK: case CALL_COUNT:
                return true;
            default:
                return false;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context ctx = c.context();
        if (!CallLogReader.hasPermission(ctx)) {
            c.reply(c.t("உங்கள் அழைப்பு பதிவைப் படிக்க அனுமதி வேண்டும். Settings, Apps, Jarvis, Permissions-இல் Call logs அனுமதியை கொடுங்கள்.",
                    "I need permission to read your call log. Please allow Call logs for Jarvis under Settings, Apps, Jarvis, Permissions."));
            return;
        }
        boolean tamil = c.tamil();
        CommsActions.background(() -> answer(ctx, cmd, tamil), result -> {
            if (result.callBack != null) {
                CallLogText.Entry e = result.callBack;
                String who = CallLogText.who(e, tamil);
                CommsActions.confirmCall(c, who, e.number,
                        c.t("கடைசி தவறிய அழைப்பு " + who + "-இடமிருந்து வந்தது. திரும்ப அழைக்கட்டுமா?",
                                "Your last missed call was from " + who + ". Shall I call them back?"));
            } else {
                c.reply(result.text);
            }
        }, () -> c.reply(c.t("மன்னிக்கவும், அழைப்பு பதிவைப் படிக்க முடியவில்லை.", "Sorry, I couldn't read your call log.")));
    }

    private static final class Result {
        String text;
        CallLogText.Entry callBack;
    }

    private static Result answer(Context ctx, CommsCommand cmd, boolean tamil) {
        List<CallLogText.Entry> log = CallLogReader.read(ctx);
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        Result r = new Result();
        switch (cmd.kind) {
            case WHO_CALLED:
                r.text = CallLogText.whoCalledToday(log, now, tz, tamil);
                break;
            case MISSED_CALLS:
                r.text = CallLogText.missedCalls(log, now, tz, tamil);
                break;
            case CALL_LOG:
                r.text = CallLogText.recent(log, 5, now, tz, tamil);
                break;
            case CALL_BACK_MISSED: {
                CallLogText.Entry e = CallLogText.lastMissed(log);
                if (e == null) {
                    r.text = tamil ? "தவறிய அழைப்புகள் எதுவும் இல்லை." : "You don't have any missed calls.";
                } else if (PhoneDigits.digitsOnly(e.number).length() < 3) {
                    r.text = tamil ? "கடைசி தவறிய அழைப்பு தனிப்பட்ட எண்ணிலிருந்து வந்தது, அதனால் திரும்ப அழைக்க முடியாது."
                            : "Your last missed call was from a private number, so I can't call it back.";
                } else {
                    r.callBack = e;
                }
                break;
            }
            case LAST_TALK:
            case CALL_COUNT: {
                Person p = resolve(ctx, cmd.name, log);
                List<CallLogText.Entry> mine = CallLogText.forPerson(log, p.numbers, p.contactName);
                r.text = cmd.kind == CommsCommand.Kind.LAST_TALK
                        ? CallLogText.lastTalk(p.display, mine, now, tz, tamil)
                        : CallLogText.countToday(p.display, mine, now, tz, tamil);
                break;
            }
            default:
                r.text = tamil ? "மன்னிக்கவும், புரியவில்லை." : "Sorry, I didn't catch that.";
        }
        return r;
    }

    private static final class Person {
        String display;
        String contactName = "";
        final List<String> numbers = new ArrayList<>();
    }

    /** Finds who the user means: a nickname or contact, else the closest name saved in the call log. */
    private static Person resolve(Context ctx, String spoken, List<CallLogText.Entry> log) {
        Person p = new Person();
        String alias = ContactAliases.resolve(ctx, spoken);
        List<Contact> contacts = CommsActions.findContacts(ctx, spoken);
        if (!contacts.isEmpty()) {
            Contact best = contacts.get(0);
            p.contactName = best.getName();
            if (best.getPhoneNumber() != null) p.numbers.add(best.getPhoneNumber());
            p.display = alias != null ? Names.titleCase(spoken.replaceAll("^(?i)my ", "")) : best.getName();
            return p;
        }
        // No contacts permission or no match: compare with the names the call log cached.
        String query = (alias != null ? alias : spoken).toLowerCase(Locale.ROOT);
        String bestName = null;
        float bestScore = 0.8f;
        for (CallLogText.Entry e : log) {
            if (e.name.isEmpty()) continue;
            String n = e.name.toLowerCase(Locale.ROOT);
            float s = n.equals(query) ? 1f : IntentClassifier.stringSimilarity(query, n);
            for (String token : n.split("\\s+")) s = Math.max(s, IntentClassifier.stringSimilarity(query, token) * 0.97f);
            if (s > bestScore) {
                bestScore = s;
                bestName = e.name;
            }
        }
        p.contactName = bestName == null ? "" : bestName;
        p.display = bestName != null ? bestName : Names.titleCase(spoken.replaceAll("^(?i)my ", ""));
        return p;
    }
}
