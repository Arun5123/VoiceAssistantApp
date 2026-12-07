package com.example.voiceassistant.features.family;

import android.content.Context;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The check-in conversation: "You haven't called Amma in 3 days. Shall I call her, or send her a
 * message?" -> "call her" places the call; "message" reads a warm draft back ("another one", "in
 * Tamil", "say ...") and sends it only after a clear yes; "later" / "no" waits until tomorrow;
 * "stop reminding me about Amma" removes the check-in.
 */
final class FamilyFlow {
    private FamilyFlow() {}

    /** What the flow needs from the phone; replaced in tests. */
    interface Env {
        List<MessagingApps.App> apps(Context context);

        /** Opens the chat with the text and presses Send. Only after a yes to this exact text. */
        void send(Conversation c, MessagingApps.App app, Contact contact, String text);

        /** Calls (or opens the dialer) and ends the conversation. Only after the user asked for it. */
        void call(Conversation c, String name, String number);

        /** Jarvis sent this person a check-in message now. */
        void messaged(Context context, CheckInRule rule);

        void remove(Context context, CheckInRule rule);
    }

    static Env env;

    private static Env env() {
        if (env == null) env = new FamilyPhone();
        return env;
    }

    private static final Pattern CALL = TextMatcher.keywords("call", "ring", "phone", "dial", "அழை", "கால்", "கூப்பிடு");
    private static final Pattern MESSAGE = TextMatcher.keywords("message", "text", "msg", "whatsapp", "telegram", "sms", "write",
            "மெசேஜ்", "செய்தி", "வாட்ஸ்அப்");
    private static final Pattern LATER = TextMatcher.keywords("later", "tomorrow", "not now", "after some time", "busy", "remind me later",
            "in a bit", "skip", "அப்புறம்", "பிறகு", "நாளை");
    private static final Pattern STOP = Pattern.compile("(?i)\\b(?:stop|dont|don't|do not|no more)\\b.*\\b(?:remind|reminding|check|checking|asking|ask)\\b");
    private static final Pattern ANOTHER = TextMatcher.keywords("another", "another one", "different", "something else", "next one",
            "one more", "try again", "other one", "வேறு", "இன்னொன்று", "மாற்றி");
    private static final Pattern TAMIL = TextMatcher.keywords("tamil", "தமிழ்");
    private static final Pattern ENGLISH = TextMatcher.keywords("english", "ஆங்கிலம்", "இங்கிலீஷ்");
    private static final Pattern SEND = TextMatcher.keywords("send", "send it", "send now", "அனுப்பு", "அனுப்புங்க");
    private static final Pattern SAY = Pattern.compile("(?i)^(?:no,? )?(?:say|write|make it say|change it to|instead say|just say)\\s+(.{4,})$");

    /** Starts with the nudge; {@code days} -1 when the call log doesn't reach back. Main thread. */
    static void offer(Conversation c, CheckInRule rule, int days) {
        c.ask(CheckInWriter.nudge(rule, days, c.tamil()), reply -> choose(c, rule, reply));
    }

    static boolean choose(Conversation c, CheckInRule rule, String reply) {
        String who = CheckInWriter.address(rule);
        if (STOP.matcher(reply).find()) {
            env().remove(c.context(), rule);
            c.say(c.t("சரி, " + who + " பற்றி இனி நினைவூட்ட மாட்டேன்.", "Okay, I'll stop reminding you about " + who + "."), false, null);
            return true;
        }
        boolean message = TextMatcher.contains(reply, MESSAGE);
        boolean call = TextMatcher.contains(reply, CALL) && !reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:dont|don't|do not|not) call\\b.*");
        if (message) {
            new Draft(c, rule, MessagingApps.match(reply, env().apps(c.context())), c.tamil()).readBack();
            return true;
        }
        if (call && !c.isNo(reply)) {
            env().call(c, who, rule.number);
            return true;
        }
        if (TextMatcher.contains(reply, LATER) || c.isNo(reply)) {
            c.say(c.t("சரி, நாளை மீண்டும் நினைவூட்டுகிறேன்.", "Okay, I'll remind you again tomorrow."), false, null);
            return true;
        }
        if (c.isYes(reply)) {
            c.ask(c.t("அழைக்கட்டுமா, மெசேஜ் அனுப்பட்டுமா?", "Call, or a message?"), r -> choose(c, rule, r));
            return true;
        }
        return false;
    }

    private static final class Draft {
        final Conversation c;
        final CheckInRule rule;
        MessagingApps.App app;
        boolean tamil;
        List<String> variants;
        int index;
        boolean hinted;

        Draft(Conversation c, CheckInRule rule, MessagingApps.App app, boolean tamil) {
            this.c = c;
            this.rule = rule;
            this.app = app;
            this.tamil = tamil;
            this.variants = new ArrayList<>(CheckInWriter.drafts(rule, tamil));
        }

        String text() {
            return variants.get(index % variants.size());
        }

        void readBack() {
            String who = CheckInWriter.address(rule);
            String where = app == null ? "" : c.t(" " + app.label(true) + " இல்", " on " + app.english);
            String hint = hinted ? "" : c.t(" வேறு வேண்டுமானால் 'இன்னொன்று' அல்லது 'தமிழில்' என்று சொல்லுங்கள்.",
                    " You can say another one, in Tamil, or tell me what to say.");
            hinted = true;
            c.ask(c.t(who + " அவர்களுக்கான மெசேஜ்: \"" + text() + "\"." + where + " அனுப்பட்டுமா?" + hint,
                    "Here's a message for " + who + ": \"" + text() + "\". Shall I send it" + where + "?" + hint), this::onReply);
        }

        boolean onReply(String reply) {
            String spoken = c.original() == null || c.original().isEmpty() ? reply : c.original();
            Matcher say = SAY.matcher(spoken.trim());
            if (say.find()) {
                variants = new ArrayList<>(Collections.singletonList(say.group(1).trim()));
                index = 0;
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, TAMIL) != TextMatcher.contains(reply, ENGLISH)) {
                boolean want = TextMatcher.contains(reply, TAMIL);
                if (want != tamil) {
                    tamil = want;
                    variants = new ArrayList<>(CheckInWriter.drafts(rule, tamil));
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
            boolean send = c.isYes(reply) || TextMatcher.contains(reply, SEND);
            MessagingApps.App named = MessagingApps.match(reply, env().apps(c.context()));
            if (named != null && !c.isNo(reply)) {
                app = named;
                if (send) deliver();
                else readBack();
                return true;
            }
            if (c.isNo(reply)) {
                c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."), false, null);
                return true;
            }
            if (send) {
                chooseAppThenSend();
                return true;
            }
            return false;
        }

        void chooseAppThenSend() {
            if (app != null) {
                deliver();
                return;
            }
            List<MessagingApps.App> apps = env().apps(c.context());
            if (apps.isEmpty()) {
                c.reply(c.t("மெசேஜ் அனுப்ப ஆப் எதுவும் கிடைக்கவில்லை.", "I couldn't find a messaging app to send it with."));
                return;
            }
            if (apps.size() == 1) {
                app = apps.get(0);
                deliver();
                return;
            }
            List<String> labels = new ArrayList<>();
            for (MessagingApps.App a : apps) labels.add(a.label(c.tamil()));
            c.ask(c.t("எந்த ஆப்பில்: " + String.join(", ", labels) + "?", "Which app: " + CheckInWriter.join(labels).replace(" and ", " or ") + "?"),
                    reply -> {
                        MessagingApps.App chosen = MessagingApps.match(reply, apps);
                        if (chosen != null) {
                            app = chosen;
                            deliver();
                            return true;
                        }
                        if (c.isNo(reply)) {
                            c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."), false, null);
                            return true;
                        }
                        return false;
                    });
        }

        void deliver() {
            env().messaged(c.context(), rule);
            env().send(c, app, new Contact(rule.contactId, rule.contactName, rule.number), text());
        }
    }
}
