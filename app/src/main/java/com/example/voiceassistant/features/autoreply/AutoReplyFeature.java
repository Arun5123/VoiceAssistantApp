package com.example.voiceassistant.features.autoreply;

import android.content.Context;

import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.function.Consumer;

/**
 * Auto-reply to chosen people while driving or busy. What the user can say:
 * <ul>
 *   <li>"Auto reply to Amma and Ravi while I'm driving"</li>
 *   <li>"I'm busy for 2 hours, reply to my family" (asks who the family is the first time)</li>
 *   <li>"Turn on auto reply" (the people from last time), "auto reply to Ravi until 6 pm"</li>
 *   <li>"Stop auto reply", "who did you reply to?", "is auto reply on"</li>
 *   <li>"Change the auto reply message to I'm on the road, will call you soon", "auto reply in Tamil"</li>
 *   <li>"Who is on my auto reply list", "add Priya to auto reply", "remove Ravi from the auto reply list",
 *       "set my family to Amma, Appa and Priya"</li>
 * </ul>
 * Only allow-listed people get a reply, once each per session, never groups, e-mail or businesses;
 * the session starts only after the user says yes to the people, the text and the end time.
 * Early pass, before features.comms: "I'm busy for 2 hours, reply to my family" is not plain busy mode.
 */
public class AutoReplyFeature implements Feature {
    @Override
    public String id() {
        return "autoreply";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return AutoReplyCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        AutoReplyCommand cmd = AutoReplyCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.kind) {
            case START: start(c, cmd); break;
            case STOP: stop(c); break;
            case STATUS: status(c); break;
            case SET_TEXT: setText(c, cmd.text); break;
            case TAMIL: case ENGLISH: language(c, cmd.kind == AutoReplyCommand.Kind.TAMIL); break;
            case LIST_SHOW: showList(c); break;
            case LIST_ADD: case LIST_REMOVE: editList(c, cmd); break;
            case GROUP_SET: setGroup(c, cmd); break;
            default: c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    // ---------------------------------------------------------------- start

    private void start(Conversation c, AutoReplyCommand cmd) {
        Context ctx = c.context();
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        String state = cmd.state.isEmpty() ? "busy" : cmd.state;
        long end = AutoReplySession.resolveEnd(cmd.until, now, tz);
        boolean spoken = end > now;
        if (!cmd.until.isEmpty() && !spoken) {
            c.reply(c.t("எப்போது வரை என்று புரியவில்லை. உதாரணமாக \"2 மணி நேரத்திற்கு\" அல்லது \"6 மணி வரை\" என்று சொல்லுங்கள்.",
                    "I didn't get until when. Try \"for 2 hours\" or \"until 6 pm\"."));
            return;
        }
        if (!spoken) end = now + ("driving".equals(state) ? AutoReplySession.DRIVING_DEFAULT_MS : AutoReplySession.BUSY_DEFAULT_MS);
        long finalEnd = Math.min(end, now + AutoReplySession.MAX_MS);
        withPeople(c, cmd.people, people -> confirmStart(c, state, people, finalEnd, spoken));
    }

    /** Expands "my family", falls back to the saved list, asks when nobody is known, then resolves contacts. */
    private void withPeople(Conversation c, List<String> spoken, Consumer<List<AutoReplySession.Person>> then) {
        Context ctx = c.context();
        background(() -> {
            List<AutoReplySession.Person> fromGroups = new ArrayList<>();
            List<String> plain = new ArrayList<>();
            String missingGroup = null;
            for (String n : spoken) {
                String g = groupName(n);
                if (g == null) {
                    plain.add(n);
                    continue;
                }
                List<AutoReplySession.Person> members = AutoReply.group(ctx, g);
                if (members.isEmpty()) missingGroup = g;
                else fromGroups.addAll(members);
            }
            if (missingGroup != null) {
                String g = missingGroup;
                ui(() -> askGroup(c, g, () -> withPeople(c, spoken, then)));
                return;
            }
            List<AutoReplySession.Person> people = new ArrayList<>(fromGroups);
            people.addAll(AutoReply.resolve(ctx, plain));
            if (spoken.isEmpty()) people.addAll(AutoReply.savedList(ctx));
            List<AutoReplySession.Person> unique = dedupe(people);
            ui(() -> {
                if (unique.isEmpty()) {
                    askWho(c, names -> withPeople(c, names, then));
                } else {
                    then.accept(unique);
                }
            });
        });
    }

    private void askWho(Conversation c, Consumer<List<String>> then) {
        c.ask(c.t("யாருக்கு தானாக பதில் அனுப்ப வேண்டும்? பெயர்களைச் சொல்லுங்கள், உதாரணமாக அம்மா, ரவி.",
                "Who should get the auto-reply? Say their names, like Amma and Ravi."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
                return true;
            }
            List<String> names = AutoReplyCommand.splitPeople(AutoReplyCommand.clean(reply));
            if (names.isEmpty()) return false;
            then.accept(names);
            return true;
        });
    }

    private void askGroup(Conversation c, String group, Runnable then) {
        Context ctx = c.context();
        c.ask(c.t("உங்கள் " + groupTa(group) + " யார் யார்? பெயர்களைச் சொல்லுங்கள்.",
                "Who's in your " + group + "? Tell me their names, like Amma, Appa and Priya."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, I'll leave it."));
                return true;
            }
            List<String> names = AutoReplyCommand.splitPeople(AutoReplyCommand.clean(reply));
            if (names.isEmpty()) return false;
            background(() -> {
                AutoReply.saveGroup(ctx, group, AutoReply.resolve(ctx, names));
                ui(then);
            });
            return true;
        });
    }

    private void confirmStart(Conversation c, String state, List<AutoReplySession.Person> people, long end, boolean spoken) {
        Context ctx = c.context();
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        AutoReplySession preview = new AutoReplySession();
        preview.start(state, people, now, end, spoken);
        String text = AutoReply.replyText(ctx, preview);
        String who = preview.peopleWords(c.tamil());
        String whenTa = SpokenTime.when(end, now, tz, true);
        String whenEn = SpokenTime.when(end, now, tz, false);
        List<String> unknown = new ArrayList<>();
        for (AutoReplySession.Person p : people) if (p.contact.isEmpty()) unknown.add(p.label());
        String note = unknown.isEmpty() ? "" : c.t(" " + AutoReplySession.join(unknown, true) + " தொடர்புகளில் இல்லை; பெயரை வைத்துப் பொருத்துவேன்.",
                " I couldn't find " + AutoReplySession.join(unknown, false) + " in your contacts, so I'll go by the name in the chat.");
        c.ask(c.t(AutoReplyText.whileWords(state, true) + ", " + whenTa + " வரை, " + who + " மெசேஜ் அனுப்பினால், ஒவ்வொருவருக்கும் ஒரு முறை \""
                        + text + "\" என்று பதில் அனுப்புவேன். குழுக்களுக்கு அனுப்ப மாட்டேன்." + note + " தொடங்கட்டுமா?",
                "Until " + whenEn + ", " + AutoReplyText.whileWords(state, false) + ", I'll reply \"" + text + "\" to " + who
                        + ", once each, and never to groups." + note + " Shall I start?"),
                reply -> {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, தொடங்கவில்லை.", "Okay, I haven't turned it on."));
                        return true;
                    }
                    if (!c.isYes(reply)) return false;
                    AutoReply.start(ctx, state, people, end, spoken);
                    background(() -> AutoReply.saveList(ctx, people));
                    String done = "driving".equals(state)
                            ? c.t("தானியங்கி பதில் ஆன். பாதுகாப்பாக ஓட்டுங்கள்!", "Auto-reply is on. Drive safely!")
                            : c.t("தானியங்கி பதில் " + whenTa + " வரை ஆன்.", "Auto-reply is on until " + whenEn + ".");
                    if (!NotificationReaderService.isEnabled(ctx)) {
                        done += c.t(" ஆனால் மெசேஜ்களைப் பார்க்க Notification access வேண்டும்; அமைப்புகளில் Jarvis-க்கு அதை இயக்குங்கள்.",
                                " One thing: I need notification access to see the messages, so please switch it on for Jarvis in Settings.");
                    }
                    c.reply(done);
                    return true;
                });
    }

    // ---------------------------------------------------------------- stop and status

    private void stop(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        background(() -> {
            String summary = AutoReply.stop(ctx, ta);
            ui(() -> c.reply(summary == null
                    ? c.t("தானியங்கி பதில் ஆனில் இல்லை.", "Auto-reply wasn't on.")
                    : c.t("தானியங்கி பதில் ஆஃப். ", "Auto-reply is off. ") + summary));
        });
    }

    private void status(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        background(() -> {
            long now = System.currentTimeMillis();
            AutoReplySession s = AutoReply.session(ctx);
            String text;
            if (s.isActive(now)) {
                String when = SpokenTime.when(s.until, now, TimeZone.getDefault(), ta);
                text = (ta ? s.peopleWords(true) + " அவர்களுக்கு " + when + " வரை தானியங்கி பதில் ஆனில் உள்ளது. "
                        : "Auto-reply is on for " + s.peopleWords(false) + " until " + when + ". ") + s.summary(ta);
            } else {
                AutoReplySession last = AutoReply.lastSession(ctx);
                text = last.isOn() ? (ta ? "கடைசி முறை: " : "Last time: ") + last.summary(ta)
                        : (ta ? "சமீபத்தில் தானியங்கி பதில் பயன்படுத்தவில்லை." : "You haven't used auto-reply recently.");
            }
            String out = text;
            ui(() -> c.reply(out));
        });
    }

    // ---------------------------------------------------------------- the text

    private void setText(Conversation c, String spokenText) {
        Context ctx = c.context();
        if (spokenText.isEmpty()) {
            c.ask(c.t("தானியங்கி பதில் என்ன சொல்ல வேண்டும்?", "What should the auto-reply say?"), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I've left it as it is."));
                    return true;
                }
                saveText(c, chosenText(c, reply));
                return true;
            });
            return;
        }
        if (spokenText.matches("(?:the )?(?:default|normal|original|usual)(?: one| message| text)?")) {
            AutoReply.setCustomText(ctx, "");
            c.reply(c.t("சரி, வழக்கமான பதிலுக்கு மாற்றினேன்.", "Done, it's back to the usual message."));
            return;
        }
        saveText(c, chosenText(c, spokenText));
    }

    /** The user's words: Tamil as spoken when they spoke Tamil, else tidied English. */
    private static String chosenText(Conversation c, String english) {
        String original = c.original();
        if (original != null && original.matches("(?s).*[\\u0B80-\\u0BFF].*")) return original.trim();
        return TextPolisher.correct(english.trim());
    }

    private void saveText(Conversation c, String text) {
        if (text == null || text.trim().length() < 2) {
            c.reply(c.t("அதைப் பிடிக்க முடியவில்லை, மீண்டும் சொல்லுங்கள்.", "I didn't catch the message. Please say it again."));
            return;
        }
        AutoReply.setCustomText(c.context(), text);
        c.reply(c.t("சரி. இனி தானியங்கி பதில்: \"" + text + "\"", "Done. From now on the auto-reply will say: \"" + text + "\""));
    }

    private void language(Conversation c, boolean tamil) {
        Context ctx = c.context();
        AutoReply.setTamilText(ctx, tamil);
        AutoReply.setCustomText(ctx, "");
        String sample = AutoReplyText.text("", "driving", tamil, "");
        c.reply(c.t("சரி, தானியங்கி பதில்கள் இனி " + (tamil ? "தமிழில்" : "ஆங்கிலத்தில்") + ": \"" + sample + "\"",
                "Done. Auto-replies will be in " + (tamil ? "Tamil" : "English") + ", like \"" + sample + "\""));
    }

    // ---------------------------------------------------------------- the list and groups

    private void showList(Conversation c) {
        Context ctx = c.context();
        background(() -> {
            List<AutoReplySession.Person> list = AutoReply.savedList(ctx);
            AutoReplySession tmp = new AutoReplySession();
            tmp.people.addAll(list);
            ui(() -> c.reply(list.isEmpty()
                    ? c.t("தானியங்கி பதில் பட்டியல் காலியாக உள்ளது. \"அம்மாவுக்கு தானாக பதில் அனுப்பு\" என்று சொல்லுங்கள்.",
                    "Your auto-reply list is empty. Say something like \"auto reply to Amma while I'm driving\".")
                    : c.t("உங்கள் பட்டியலில்: " + tmp.peopleWords(true) + ".", "On your auto-reply list: " + tmp.peopleWords(false) + ".")));
        });
    }

    private void editList(Conversation c, AutoReplyCommand cmd) {
        Context ctx = c.context();
        boolean add = cmd.kind == AutoReplyCommand.Kind.LIST_ADD;
        background(() -> {
            List<AutoReplySession.Person> list = new ArrayList<>(AutoReply.savedList(ctx));
            List<String> changed = new ArrayList<>();
            if (add) {
                for (AutoReplySession.Person p : AutoReply.resolve(ctx, cmd.people)) {
                    list.add(p);
                    changed.add(p.label());
                }
                list = dedupe(list);
            } else {
                for (String name : cmd.people) {
                    AutoReplySession probe = new AutoReplySession();
                    probe.people.addAll(list);
                    AutoReplySession.Person p = probe.match(name);
                    if (p == null) continue;
                    list.remove(p);
                    changed.add(p.label());
                }
            }
            AutoReply.saveList(ctx, list);
            String who = AutoReplySession.join(changed, c.tamil());
            ui(() -> {
                if (changed.isEmpty()) {
                    c.reply(c.t("அவர்கள் பட்டியலில் இல்லை.", "They weren't on your auto-reply list."));
                } else if (add) {
                    c.reply(c.t(who + " பட்டியலில் சேர்க்கப்பட்டனர்.", "Added " + who + " to your auto-reply list."));
                } else {
                    c.reply(c.t(who + " பட்டியலிலிருந்து நீக்கப்பட்டனர்.", "Removed " + who + " from your auto-reply list."));
                }
            });
        });
    }

    private void setGroup(Conversation c, AutoReplyCommand cmd) {
        Context ctx = c.context();
        String group = cmd.text;
        background(() -> {
            List<AutoReplySession.Person> people = AutoReply.resolve(ctx, cmd.people);
            AutoReply.saveGroup(ctx, group, people);
            AutoReplySession tmp = new AutoReplySession();
            tmp.people.addAll(people);
            ui(() -> c.reply(c.t("சரி, உங்கள் " + groupTa(group) + ": " + tmp.peopleWords(true) + ".",
                    "Got it, your " + group + " is " + tmp.peopleWords(false) + ".")));
        });
    }

    // ---------------------------------------------------------------- helpers

    /** "my family" -> "family"; null when it's a person. */
    static String groupName(String spoken) {
        String s = spoken.trim().replaceAll("^(?:my|our) ", "");
        if (s.matches("family|family members|whole family")) return "family";
        if (s.matches("friends|close friends")) return s;
        if (s.matches("team|office team|work team")) return "team";
        return null;
    }

    private static String groupTa(String group) {
        switch (group) {
            case "family": return "குடும்பத்தில்";
            case "team": return "குழுவில்";
            default: return "நண்பர்களில்";
        }
    }

    static List<AutoReplySession.Person> dedupe(List<AutoReplySession.Person> people) {
        List<AutoReplySession.Person> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (AutoReplySession.Person p : people) {
            String k = AutoReplySession.norm(p.contact.isEmpty() ? p.spoken : p.contact);
            if (k.isEmpty() || seen.contains(k)) continue;
            seen.add(k);
            out.add(p);
        }
        return out;
    }

    private static void background(Runnable r) {
        new Thread(r, "autoreply-feature").start();
    }

    private static void ui(Runnable r) {
        MainThread.get().post(r);
    }
}
