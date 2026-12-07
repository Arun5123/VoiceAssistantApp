package com.example.voiceassistant.features.wishes;

import android.content.Context;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The wish conversation: offer -> a personal draft read back ("Here's a wish for Amma: ...") ->
 * "another one" / "in Tamil" / "say ..." / "as a voice note" -> a clear yes -> the right app
 * (asked when there are several) -> sent. Nothing is ever sent without that yes.
 */
public final class WishFlow {
    private WishFlow() {}

    /** Someone celebrating, from contacts or the calendar. */
    public static final class Person {
        /** Null for a calendar-only entry (looked up by name when wishing). */
        public final Contact contact;
        public final String name;
        public final int kind;
        public final int years;

        public Person(Contact contact, String name, int kind, int years) {
            this.contact = contact;
            this.name = name;
            this.kind = kind;
            this.years = years;
        }
    }

    /** What the flow needs from the phone; replaced in tests. */
    public interface Env {
        List<MessagingApps.App> apps(Context context);

        boolean aiReady(Context context);

        /** A draft from the on-device model, on the main thread (null when it couldn't). */
        void aiDraft(Context context, Occasion occasion, Target target, boolean tamil, Consumer<String> done);

        /** Opens the chat with the text and presses Send. Only after a yes to this exact text. */
        void send(Conversation c, MessagingApps.App app, Contact contact, String text);

        /** Turns this text into a voice note in Jarvis's voice (the voice-note feature). */
        void voiceNote(Conversation c, Target target, String text, boolean tamil, MessagingApps.App app);
    }

    public static Env env = new WishEnv();

    private static final Pattern ANOTHER = TextMatcher.keywords("another", "another one", "different", "something else",
            "next one", "one more", "try again", "other one", "வேறு", "இன்னொன்று", "மாற்றி");
    private static final Pattern VOICE = TextMatcher.keywords("voice note", "voice message", "audio", "in your voice",
            "as a voice", "voice", "குரல்", "வாய்ஸ்");
    private static final Pattern TAMIL = TextMatcher.keywords("tamil", "தமிழ்");
    private static final Pattern ENGLISH = TextMatcher.keywords("english", "ஆங்கிலம்", "இங்கிலீஷ்");
    private static final Pattern OWN_WORDS = TextMatcher.keywords("change it", "change the message", "my own words",
            "i'll tell you", "let me say", "i will say", "write my own", "own message", "நானே சொல்கிறேன்");
    private static final Pattern SEND = TextMatcher.keywords("send", "send it", "send now", "அனுப்பு", "அனுப்புங்க");
    private static final Pattern SAY = Pattern.compile("(?i)^(?:no,? )?(?:say|write|make it say|change it to|instead say|just say)\\s+(.{4,})$");

    // ------------------------------------------------------------------ entry points

    /** "send Ravi a birthday wish": finds Ravi (asking which one when unclear), then drafts. */
    public static void forName(Conversation c, String spoken, Occasion occasion, int years, MessagingApps.App app, Boolean tamil) {
        People.finder.find(c.context(), spoken, matches -> {
            if (matches.isEmpty()) {
                c.reply(c.t(spoken + " என்ற பெயரில் தொடர்பு கிடைக்கவில்லை. பெயரை மீண்டும் சொல்லுங்கள்.",
                        "I couldn't find " + spoken + " in your contacts. Try the name as it's saved."));
                return;
            }
            if (matches.size() == 1) {
                draft(c, target(c, matches.get(0), years), occasion, app, tamil);
                return;
            }
            List<String> names = new ArrayList<>();
            for (Contact m : matches) names.add(m.getName());
            c.ask(c.t("எந்த " + spoken + ": " + String.join(" அல்லது ", names) + "?",
                    "Which " + spoken + ": " + String.join(" or ", names) + "?"), reply -> {
                int pick = People.pick(reply, names);
                if (pick >= 0) {
                    draft(c, target(c, matches.get(pick), years), occasion, app, tamil);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                return false;
            });
        });
    }

    /**
     * Says {@code lead} ("It's Ravi's birthday today.") and offers a wish: one person yes/no, several
     * "who first?". Main thread.
     */
    public static void offer(Conversation c, String lead, List<Person> people) {
        String prefix = lead == null || lead.isEmpty() ? "" : lead + " ";
        if (people.isEmpty()) {
            c.reply(prefix.trim());
            return;
        }
        if (people.size() == 1) {
            Person p = people.get(0);
            String first = ContactDates.firstName(p.name);
            boolean anniv = p.kind == ContactDates.ANNIVERSARY;
            c.ask(prefix + c.t(first + " அவர்களுக்கு " + (anniv ? "திருமண நாள்" : "பிறந்தநாள்") + " வாழ்த்து எழுதட்டுமா?",
                    "Shall I write " + first + " a little " + (anniv ? "anniversary" : "birthday") + " wish?"), reply -> {
                if (c.isYes(reply) || TextMatcher.contains(reply, SEND)) {
                    wish(c, p, null, null);
                    return true;
                }
                if (TextMatcher.contains(reply, VOICE) || TextMatcher.contains(reply, TAMIL) || TextMatcher.contains(reply, ENGLISH)) {
                    wish(c, p, null, TextMatcher.contains(reply, TAMIL) ? Boolean.TRUE
                            : TextMatcher.contains(reply, ENGLISH) ? Boolean.FALSE : null);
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
        for (Person p : people) names.add(p.name);
        c.ask(prefix + c.t("யாருக்கு முதலில் வாழ்த்து எழுதட்டும்: " + String.join(" அல்லது ", names) + "?",
                "Shall I write a wish? Tell me who first: " + String.join(" or ", names) + ". Or say no."), reply -> {
            int pick = People.pick(reply, names);
            if (pick >= 0) {
                wish(c, people.get(pick), null, null);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            if (c.isYes(reply)) {
                offer(c, c.t("யாருக்கு?", "Who first?"), people);
                return true;
            }
            return false;
        });
    }

    private static void wish(Conversation c, Person p, MessagingApps.App app, Boolean tamil) {
        Occasion o = p.kind == ContactDates.ANNIVERSARY ? Occasion.ANNIVERSARY : Occasion.BIRTHDAY;
        if (p.contact != null) {
            draft(c, target(c, p.contact, p.years), o, app, tamil);
        } else {
            forName(c, p.name, o, p.years, app, tamil);
        }
    }

    static Target target(Conversation c, Contact contact, int years) {
        List<String> aliases;
        try {
            aliases = People.finder.aliases(c.context(), contact.getName());
        } catch (RuntimeException e) {
            aliases = Collections.emptyList();
        }
        return Target.of(contact, aliases, years);
    }

    // ------------------------------------------------------------------ the draft

    /** Writes the wish (the on-device AI first when installed, English only) and reads it back. */
    public static void draft(Conversation c, Target t, Occasion occasion, MessagingApps.App app, Boolean tamil) {
        Draft d = new Draft(c, t, occasion == null ? Occasion.BIRTHDAY : occasion, app,
                tamil != null ? tamil : c.tamil());
        d.write();
    }

    private static final class Draft {
        final Conversation c;
        final Target t;
        final Occasion occasion;
        MessagingApps.App app;
        boolean tamil;
        List<String> variants = new ArrayList<>();
        int index;
        boolean hinted;
        boolean aiTried;

        Draft(Conversation c, Target t, Occasion occasion, MessagingApps.App app, boolean tamil) {
            this.c = c;
            this.t = t;
            this.occasion = occasion;
            this.app = app;
            this.tamil = tamil;
        }

        void write() {
            variants = new ArrayList<>(WishWriter.drafts(occasion, t.recipient(tamil), tamil));
            index = 0;
            if (!tamil && !aiTried && env.aiReady(c.context())) {
                aiTried = true;
                c.progress(c.t(t.address(true) + " அவர்களுக்கு நல்ல வாழ்த்து எழுதுகிறேன்...",
                        "Let me write something nice for " + t.address + "..."), null);
                env.aiDraft(c.context(), occasion, t, false, text -> {
                    String clean = WishWriter.cleanAi(text, t.address);
                    if (clean != null) variants.add(0, clean);
                    readBack();
                });
                return;
            }
            readBack();
        }

        String text() {
            return variants.get(index % variants.size());
        }

        void readBack() {
            String where = app == null ? "" : c.t(" " + app.label(true) + " இல்", " on " + app.english);
            String hint = hinted ? "" : c.t(" வேறு வேண்டுமானால் 'இன்னொன்று', தமிழ்/ஆங்கிலம், அல்லது 'குரல் செய்தியாக' என்று சொல்லுங்கள்.",
                    " You can say another one, in Tamil, or send it as a voice note.");
            hinted = true;
            c.ask(c.t(t.address(true) + " அவர்களுக்கான வாழ்த்து: \"" + text() + "\"." + where + " அனுப்பட்டுமா?" + hint,
                    "Here's a wish for " + t.address + ": \"" + text() + "\". Shall I send it" + where + "?" + hint), this::onReply);
        }

        boolean onReply(String reply) {
            String spoken = c.original() == null || c.original().isEmpty() ? reply : c.original();
            Matcher say = SAY.matcher(spoken.trim());
            if (say.find()) {
                custom(say.group(1).trim());
                return true;
            }
            if (TextMatcher.contains(reply, VOICE)) {
                env.voiceNote(c, t, text(), tamil, app);
                return true;
            }
            if (TextMatcher.contains(reply, TAMIL) != TextMatcher.contains(reply, ENGLISH)) {
                boolean want = TextMatcher.contains(reply, TAMIL);
                if (want != tamil) {
                    tamil = want;
                    variants = new ArrayList<>(WishWriter.drafts(occasion, t.recipient(tamil), tamil));
                    index = 0;
                }
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, ANOTHER)) {
                index++;
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, OWN_WORDS)) {
                c.ask(c.t(t.address(true) + " அவர்களுக்கு என்ன சொல்ல வேண்டும்?", "What would you like to say to " + t.address + "?"), r -> {
                    if (c.isNo(r) && TextMatcher.wordCount(r) <= 3) {
                        cancelled();
                        return true;
                    }
                    String words = c.original() == null || c.original().isEmpty() ? r : c.original();
                    if (words.trim().isEmpty()) return false;
                    custom(words.trim());
                    return true;
                });
                return true;
            }
            MessagingApps.App named = MessagingApps.match(reply, env.apps(c.context()));
            boolean send = c.isYes(reply) || TextMatcher.contains(reply, SEND);
            if (named != null && !c.isNo(reply)) {
                app = named;
                if (send) {
                    deliver();
                } else {
                    readBack();
                }
                return true;
            }
            if (c.isNo(reply)) {
                cancelled();
                return true;
            }
            if (send) {
                chooseAppThenSend();
                return true;
            }
            return false;
        }

        void custom(String words) {
            variants = new ArrayList<>(Collections.singletonList(words));
            index = 0;
            readBack();
        }

        void cancelled() {
            c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
        }

        void chooseAppThenSend() {
            if (app != null) {
                deliver();
                return;
            }
            List<MessagingApps.App> apps = env.apps(c.context());
            if (apps.size() == 1) {
                app = apps.get(0);
                deliver();
                return;
            }
            List<String> labels = new ArrayList<>();
            for (MessagingApps.App a : apps) labels.add(a.label(c.tamil()));
            c.ask(c.t("எந்த ஆப்பில்: " + String.join(", ", labels) + "?", "Which app: " + joinOr(labels) + "?"), reply -> {
                MessagingApps.App chosen = MessagingApps.match(reply, apps);
                if (chosen != null) {
                    app = chosen;
                    deliver();
                    return true;
                }
                if (c.isNo(reply)) {
                    cancelled();
                    return true;
                }
                return false;
            });
        }

        void deliver() {
            env.send(c, app, t.contact, text());
        }
    }

    static String joinOr(List<String> items) {
        if (items.size() <= 1) return items.isEmpty() ? "" : items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " or " + items.get(items.size() - 1);
    }
}
