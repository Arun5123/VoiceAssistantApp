package com.example.voiceassistant.features.briefing;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.assist.MessageFlow;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** "Whose birthday is today", "any birthdays this week", "when is Ravi's birthday", "send Ravi a birthday wish". */
public class BirthdayFeature implements Feature {
    static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();

    @Override
    public String id() {
        return "birthdays";
    }

    /** "What is the meaning of X", "define X", "translate X to Tamil": word questions for the dictionary. */
    static final java.util.regex.Pattern WORD_QUESTION = java.util.regex.Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    @Override
    public boolean matches(String command) {
        return !WORD_QUESTION.matcher(command).find() && BriefingCommands.birthdayQuery(command) != null;
    }

    /**
     * Before built-ins: "what day is Ravi's birthday" would otherwise go to the date built-in. matches() already
     * leaves reminders, notes, alarms, calendar, messages and calls alone.
     */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        BriefingCommands.BirthdayQuery q = BriefingCommands.birthdayQuery(command);
        if (q == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context ctx = c.context();
        if (!ContactHelper.hasPermission(ctx)) {
            if (q.type == BriefingCommands.BirthdayType.PERSON) {
                webAnswer(c, command, q.name);
                return;
            }
            c.reply(c.t("பிறந்தநாட்களைப் பார்க்க தொடர்புகள் அனுமதி தேவை. ஆப்பில் Settings-ஐத் தட்டி அனுமதி கொடுங்கள்.",
                    "I need contacts permission to check birthdays. Please tap Settings in the app and allow Contacts."));
            return;
        }
        switch (q.type) {
            case LIST: list(c, q); break;
            case PERSON: person(c, command, q); break;
            default: wish(c, q); break;
        }
    }

    // ------------------------------------------------------------------ list

    private void list(Conversation c, BriefingCommands.BirthdayQuery q) {
        Context ctx = c.context();
        boolean tamil = c.tamil();
        EXECUTOR.execute(() -> {
            LocalDate today = LocalDate.now();
            List<ContactDates.Upcoming> found = ContactDates.within(ContactEvents.load(ctx), today, q.fromDay, q.toDay, q.kind);
            String text = ContactDates.listReply(found, q.kind, BriefingCommands.rangeLabel(q.range, tamil), tamil, 6);
            List<Contact> wishable = q.kind == ContactDates.BIRTHDAY && q.fromDay == 0 ? wishableToday(ctx, found) : new ArrayList<>();
            MAIN.post(() -> {
                if (wishable.isEmpty()) c.reply(text);
                else offerWish(c, text, wishable, ContactDates.BIRTHDAY);
            });
        });
    }

    /** Contacts celebrating today that have a phone number (so a wish can be sent). Background thread. */
    static List<Contact> wishableToday(Context ctx, List<ContactDates.Upcoming> found) {
        List<Contact> out = new ArrayList<>();
        Map<String, Contact> phones = null;
        for (ContactDates.Upcoming u : found) {
            if (u.days != 0 || u.entry.kind != ContactDates.BIRTHDAY) continue;
            if (phones == null) phones = ContactEvents.phonesById(ctx);
            Contact contact = phones.get(u.entry.contactId);
            if (contact != null) out.add(contact);
        }
        return out;
    }

    // ------------------------------------------------------------------ one person

    private void person(Conversation c, String command, BriefingCommands.BirthdayQuery q) {
        Context ctx = c.context();
        boolean tamil = c.tamil();
        EXECUTOR.execute(() -> {
            List<ContactDates.Entry> entries = ContactEvents.load(ctx);
            List<Contact> matches = ContactHelper.findMatches(ctx, q.name, ConfigManager.getMinSimilarity(ctx));
            Set<String> ids = new LinkedHashSet<>();
            for (int i = 0; i < Math.min(3, matches.size()); i++) ids.add(matches.get(i).getId());
            List<ContactDates.Entry> hits = new ArrayList<>();
            // Matched by the phone-contact search, or a contact without a number whose name contains the query.
            for (String id : ids) {
                for (ContactDates.Entry e : entries) if (e.kind == q.kind && e.contactId.equals(id)) hits.add(e);
            }
            String needle = q.name.toLowerCase(Locale.ROOT);
            for (ContactDates.Entry e : entries) {
                if (e.kind == q.kind && !hits.contains(e) && e.name.toLowerCase(Locale.ROOT).contains(needle)) hits.add(e);
            }
            boolean knownContact = !matches.isEmpty() || !hits.isEmpty();
            LocalDate today = LocalDate.now();
            List<String> lines = new ArrayList<>();
            List<ContactDates.Upcoming> todays = new ArrayList<>();
            for (int i = 0; i < Math.min(2, hits.size()); i++) {
                ContactDates.Upcoming u = ContactDates.upcoming(hits.get(i), today);
                lines.add(ContactDates.personReply(u, tamil));
                if (u.days == 0) todays.add(u);
            }
            List<Contact> wishable = q.kind == ContactDates.BIRTHDAY ? wishableToday(ctx, todays) : new ArrayList<>();
            MAIN.post(() -> {
                if (!lines.isEmpty()) {
                    String text = String.join(" ", lines);
                    if (wishable.isEmpty()) c.reply(text);
                    else offerWish(c, text, wishable, ContactDates.BIRTHDAY);
                    return;
                }
                if (!knownContact) {
                    // Not in contacts: probably a public figure, so answer from the web.
                    webAnswer(c, command, q.name);
                    return;
                }
                String who = matches.isEmpty() ? q.name : matches.get(0).getName();
                boolean anniv = q.kind == ContactDates.ANNIVERSARY;
                c.ask(c.t(who + " அவர்களின் " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " தொடர்புகளில் சேமிக்கப்படவில்லை. இணையத்தில் தேடட்டுமா?",
                                "I couldn't find " + (anniv ? "an anniversary" : "a birthday") + " saved for " + who
                                        + " in your contacts. Shall I look it up on the web?"),
                        reply -> {
                            if (c.isYes(reply)) {
                                webAnswer(c, command, q.name);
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

    /** Answers the original (English) question from the web; always ends in one reply. */
    static void webAnswer(Conversation c, String question, String name) {
        boolean tamil = c.tamil();
        String notFound = c.t((name == null ? "அந்த" : name) + " பிறந்தநாளைக் கண்டுபிடிக்க முடியவில்லை.",
                "Sorry, I couldn't find " + (name == null ? "that birthday" : name + "'s birthday") + ".");
        AnswerEngine engine = new AnswerEngine(c.context());
        engine.answer(question, tamil, new AnswerEngine.Callback() {
            @Override
            public void onAnswer(String answer, boolean inReplyLanguage) {
                engine.shutdown();
                if (answer == null) {
                    c.reply(notFound);
                } else if (inReplyLanguage) {
                    c.reply(answer);
                } else {
                    LanguageTools.translate(answer, true, (text, ok) -> c.reply(text));
                }
            }

            @Override
            public void onOffline() {
                engine.shutdown();
                c.reply(c.t("இணைய இணைப்பு இல்லை. " + notFound, "I'm offline right now. " + notFound));
            }
        });
    }

    // ------------------------------------------------------------------ wishes

    private void wish(Conversation c, BriefingCommands.BirthdayQuery q) {
        Context ctx = c.context();
        EXECUTOR.execute(() -> {
            if (q.name != null) {
                List<Contact> matches = ContactHelper.findMatches(ctx, q.name, ConfigManager.getMinSimilarity(ctx));
                MAIN.post(() -> {
                    if (matches.isEmpty()) {
                        c.reply(c.t(q.name + " என்ற பெயரில் தொடர்பு எதுவும் இல்லை.",
                                "I couldn't find " + q.name + " in your contacts."));
                        return;
                    }
                    if (ContactHelper.isAmbiguous(ctx, q.name, matches)) {
                        offerWish(c, "", matches.subList(0, Math.min(3, matches.size())), q.kind);
                        return;
                    }
                    Contact contact = matches.get(0);
                    MessageFlow.start(c, contact, ContactDates.wishText(contact.getName(), q.kind), null);
                });
                return;
            }
            List<ContactDates.Upcoming> today = ContactDates.within(ContactEvents.load(ctx), LocalDate.now(), 0, 0, q.kind);
            List<Contact> people = new ArrayList<>();
            Map<String, Contact> phones = ContactEvents.phonesById(ctx);
            for (ContactDates.Upcoming u : today) {
                Contact contact = phones.get(u.entry.contactId);
                if (contact != null) people.add(contact);
            }
            MAIN.post(() -> {
                if (people.isEmpty()) {
                    c.reply(c.t("இன்று உங்கள் தொடர்புகளில் யாருக்கும் " + (q.kind == ContactDates.ANNIVERSARY ? "திருமண நாள்" : "பிறந்தநாள்")
                                    + " இல்லை. யாருக்கு அனுப்ப வேண்டும் என்று பெயருடன் சொல்லுங்கள்.",
                            "Nobody in your contacts has " + (q.kind == ContactDates.ANNIVERSARY ? "an anniversary" : "a birthday")
                                    + " today. Tell me the name, for example: send a birthday wish to Ravi."));
                } else {
                    offerWish(c, "", people, q.kind);
                }
            });
        });
    }

    /**
     * Speaks {@code prefix} and offers to send a wish (one person: yes/no; several: pick a name).
     * The message flow asks for the app, the language and a final confirmation itself. Main thread.
     */
    static void offerWish(Conversation c, String prefix, List<Contact> people, int kind) {
        String lead = prefix == null || prefix.isEmpty() ? "" : prefix + " ";
        boolean anniv = kind == ContactDates.ANNIVERSARY;
        if (people.size() == 1) {
            Contact contact = people.get(0);
            String first = ContactDates.firstName(contact.getName());
            c.ask(lead + c.t(first + " அவர்களுக்கு " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " வாழ்த்து அனுப்பட்டுமா?",
                            "Shall I send " + first + " " + (anniv ? "an anniversary" : "a birthday") + " wish?"),
                    reply -> {
                        if (c.isYes(reply)) {
                            MessageFlow.start(c, contact, ContactDates.wishText(contact.getName(), kind), null);
                            return true;
                        }
                        if (c.isNo(reply)) {
                            c.reply(c.t("சரி.", "Okay."));
                            return true;
                        }
                        return false;
                    });
            return;
        }
        List<String> names = new ArrayList<>();
        for (Contact p : people) names.add(p.getName());
        String options = String.join(c.tamil() ? " அல்லது " : " or ", names);
        c.ask(lead + c.t("யாருக்கு வாழ்த்து அனுப்ப வேண்டும்: " + options + "? வேண்டாம் என்றால் இல்லை என்று சொல்லுங்கள்.",
                        "Shall I send a wish? Tell me to whom: " + options + ". Or say no."),
                reply -> {
                    int pick = BriefingCommands.pickName(reply, names);
                    if (pick >= 0) {
                        Contact contact = people.get(pick);
                        MessageFlow.start(c, contact, ContactDates.wishText(contact.getName(), kind), null);
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    if (c.isYes(reply)) {
                        offerWish(c, c.t("யாருக்கு?", "Which one?"), people, kind);
                        return true;
                    }
                    return false;
                });
    }
}
