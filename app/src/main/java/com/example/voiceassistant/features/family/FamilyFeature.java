package com.example.voiceassistant.features.family;

import android.Manifest;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Family check-ins: Jarvis keeps an eye on the call log and nudges in the evening when it's been
 * too long. What the user can say:
 * <ul>
 *   <li>"Remind me if I haven't called Amma in 3 days", "message Amma if I haven't called her in a week"</li>
 *   <li>"Check in with Appa every week", "make sure I call Paati every 2 days"</li>
 *   <li>"Who haven't I called lately?", "who should I call?"</li>
 *   <li>"Who am I checking in with?", "stop checking in with Ravi"</li>
 * </ul>
 * When it's time: "You haven't called Amma in 3 days. Shall I call her, or send her a message?"
 * Nothing is sent or dialled without the user's answer.
 */
public final class FamilyFeature implements Feature {
    @Override
    public String id() {
        return "family";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "remind me if ... in 3 days" must not become a timed reminder
    }

    @Override
    public boolean matches(String command) {
        return CheckInCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        CheckInCommand cmd = CheckInCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.kind) {
            case ADD:
                add(c, cmd);
                return;
            case REMOVE:
                remove(c, cmd.person);
                return;
            case LIST:
                list(c);
                return;
            case LATELY:
                lately(c);
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    // ------------------------------------------------------------------ add

    private void add(Conversation c, CheckInCommand cmd) {
        Context app = c.context().getApplicationContext();
        if (!FamilyPhone.granted(app, Manifest.permission.READ_CALL_LOG)) {
            c.reply(c.t("இதற்கு அழைப்பு பதிவைப் படிக்க அனுமதி வேண்டும். Settings, Apps, Jarvis, Permissions-இல் Call logs அனுமதியை கொடுங்கள்.",
                    "For that I need to read your call log. Please allow Call logs for Jarvis under Settings, Apps, Jarvis, Permissions."));
            return;
        }
        FamilyCheck.WORK.execute(() -> {
            List<Contact> found = FamilyPhone.find(app, cmd.person);
            MainThread.get().post(() -> {
                if (found.isEmpty()) {
                    c.reply(c.t(cap(cmd.person) + " என்ற பெயரில் தொடர்பு கிடைக்கவில்லை.",
                            "I couldn't find " + cap(cmd.person) + " in your contacts. Try the name as it's saved."));
                    return;
                }
                if (found.size() == 1) {
                    save(c, cmd, found.get(0));
                    return;
                }
                List<String> names = new ArrayList<>();
                for (Contact k : found) names.add(k.getName());
                c.ask(c.t("எந்த " + cap(cmd.person) + ": " + String.join(" அல்லது ", names) + "?",
                        "Which " + cap(cmd.person) + ": " + String.join(" or ", names) + "?"), reply -> {
                    int pick = pick(reply, names);
                    if (pick >= 0) {
                        save(c, cmd, found.get(pick));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    return false;
                });
            });
        });
    }

    private void save(Conversation c, CheckInCommand cmd, Contact contact) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        CheckInRule rule = new CheckInRule(cap(cmd.person), contact.getName(), contact.getId(), contact.getPhoneNumber(), cmd.days,
                cmd.callsOnly, System.currentTimeMillis());
        FamilyCheck.WORK.execute(() -> {
            boolean replaced = FamilyCheck.put(app, rule);
            FamilyCheck.schedule(app);
            long now = System.currentTimeMillis();
            long last = CheckInLogic.lastContact(rule, FamilyPhone.calls(app, now - FamilyCheck.HISTORY_MS),
                    FamilyPhone.sent(app, now - FamilyCheck.HISTORY_MS));
            String text = CheckInWriter.added(rule, replaced, tamil);
            String spoke = CheckInWriter.lastSpoke(CheckInLogic.daysSince(last, now, TimeZone.getDefault()), tamil);
            String answer = spoke.isEmpty() ? text : text + " " + spoke;
            MainThread.get().post(() -> c.reply(answer));
        });
    }

    // ------------------------------------------------------------------ remove / list / lately

    private void remove(Conversation c, String person) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        FamilyCheck.WORK.execute(() -> {
            CheckInRule r = CheckInRule.find(FamilyCheck.rules(app), person);
            boolean removed = r != null && FamilyCheck.remove(app, r.key());
            if (removed) FamilyCheck.schedule(app);
            String text = removed
                    ? (tamil ? "சரி, " + r.alias + " பற்றிய செக்-இன் நீக்கப்பட்டது." : "Okay, I've stopped the check-ins for " + r.alias + ".")
                    : (tamil ? cap(person) + " க்கு செக்-இன் எதுவும் இல்லை." : "There's no check-in for " + cap(person) + ".");
            MainThread.get().post(() -> c.reply(text));
        });
    }

    private void list(Conversation c) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        FamilyCheck.WORK.execute(() -> {
            String text = CheckInWriter.list(FamilyCheck.rules(app), tamil);
            MainThread.get().post(() -> c.reply(text));
        });
    }

    private void lately(Conversation c) {
        Context app = c.context().getApplicationContext();
        if (!FamilyPhone.granted(app, Manifest.permission.READ_CALL_LOG)) {
            c.reply(c.t("அழைப்பு பதிவைப் படிக்க அனுமதி வேண்டும்.",
                    "I need permission to read your call log. Please allow Call logs for Jarvis in Settings."));
            return;
        }
        boolean tamil = c.tamil();
        FamilyCheck.WORK.execute(() -> {
            long now = System.currentTimeMillis();
            TimeZone tz = TimeZone.getDefault();
            List<CheckInRule> rules = FamilyCheck.rules(app);
            List<CheckInLogic.Quiet> quiet = CheckInLogic.lately(rules, FamilyPhone.calls(app, now - FamilyCheck.HISTORY_MS),
                    FamilyPhone.sent(app, now - FamilyCheck.HISTORY_MS), now, tz);
            String text = CheckInWriter.lately(quiet, tamil);
            CheckInLogic.Quiet first = quiet.isEmpty() ? null : quiet.get(0);
            MainThread.get().post(() -> {
                if (first != null && first.rule != null) {
                    // Overdue check-in: offer the call or message right away.
                    c.ask(text + " " + (tamil ? first.name + " அவர்களை அழைக்கட்டுமா, அல்லது மெசேஜ் அனுப்பட்டுமா?"
                                    : "Shall I call " + first.name + ", or send a message?"),
                            reply -> FamilyFlow.choose(c, first.rule, reply));
                } else {
                    c.reply(text);
                }
            });
        });
    }

    // ------------------------------------------------------------------ helpers

    /** Which of {@code names} the reply picked: a full name, a word only one has, or "the second one". */
    static int pick(String reply, List<String> names) {
        if (reply == null) return -1;
        String r = " " + CheckInCommand.norm(reply) + " ";
        for (int i = 0; i < names.size(); i++) {
            String full = CheckInCommand.norm(names.get(i));
            if (!full.isEmpty() && r.contains(" " + full + " ")) return i;
        }
        int found = -1;
        for (int i = 0; i < names.size(); i++) {
            for (String w : CheckInCommand.norm(names.get(i)).split(" ")) {
                if (w.length() < 2 || !r.contains(" " + w + " ")) continue;
                boolean unique = true;
                for (int j = 0; j < names.size(); j++) {
                    if (j != i && (" " + CheckInCommand.norm(names.get(j)) + " ").contains(" " + w + " ")) unique = false;
                }
                if (unique) {
                    if (found >= 0 && found != i) return -1;
                    found = i;
                }
            }
        }
        if (found >= 0) return found;
        String[][] ordinals = {{"first", "1st", "one"}, {"second", "2nd", "two"}, {"third", "3rd", "three"}};
        for (int i = 0; i < Math.min(ordinals.length, names.size()); i++) {
            for (String o : ordinals[i]) if (r.contains(" " + o + " ")) return i;
        }
        return -1;
    }

    static String cap(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return sb.toString();
    }
}
