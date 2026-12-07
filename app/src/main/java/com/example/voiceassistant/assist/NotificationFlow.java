package com.example.voiceassistant.assist;

import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * "What are my notifications?": lists how many each app has and asks which app to read (or all),
 * then reads that app's notifications one at a time with "next/skip", "reply", "repeat", "open"
 * or "stop" after each. WhatsApp voice messages are offered for playback. Replies offer
 * suggestions and go through the notification's own reply action, after confirmation.
 */
public final class NotificationFlow {
    private static final Pattern NEXT = TextMatcher.keywords("next", "skip", "go on", "continue", "அடுத்து", "அடுத்தது", "ஸ்கிப்", "தவிர்");
    private static final Pattern REPLY = TextMatcher.keywords("reply", "respond", "answer", "பதில்", "ரிப்ளை");
    private static final Pattern REPEAT = TextMatcher.keywords("repeat", "again", "read again", "மீண்டும்", "திரும்ப");
    private static final Pattern OPEN = TextMatcher.keywords("open", "show", "திற", "ஓபன்");
    private static final Pattern STOP = TextMatcher.keywords("stop", "enough", "that's all", "cancel", "போதும்", "நிறுத்து");
    private static final Pattern POLITE = TextMatcher.keywords("polite", "formal", "மரியாதையாக");
    private static final Pattern ALL = TextMatcher.keywords("all", "everything", "all of them", "every", "எல்லாம்", "எல்லாவற்றையும்", "அனைத்தும்");
    private static final Pattern PLAY = TextMatcher.keywords("play", "listen", "ப்ளே", "கேட்க", "போடு");
    /** Spoken nicknames for app names: "insta" is Instagram, "texts" are the Messages app. */
    private static final String[][] APP_ALIASES = {{"insta", "instagram"}, {"whats app", "whatsapp"},
            {"watsapp", "whatsapp"}, {"fb", "facebook"}, {"mail", "gmail"}, {"email", "gmail"}, {"sms", "messages"},
            {"text", "messages"}, {"texts", "messages"}, {"message app", "messages"}, {"tele gram", "telegram"},
            {"linked in", "linkedin"}, {"you tube", "youtube"}, {"phone pe", "phonepe"}, {"g pay", "google pay"}};

    private final Conversation c;
    private final List<NotificationReaderService.Item> items;
    /** The app being read when the user picked one, so the others can be offered afterwards. */
    private final String appName;

    private NotificationFlow(Conversation c, List<NotificationReaderService.Item> items, String appName) {
        this.c = c;
        this.items = items;
        this.appName = appName;
    }

    /** "read my notifications", "any WhatsApp messages?": lists them by app first. */
    public static void start(Conversation c, String appFilter) {
        if (!NotificationReaderService.isEnabled(c.context())) {
            c.reply(c.t("அறிவிப்புகளைப் படிக்க அனுமதி இல்லை. ஆப்பின் அமைப்புகளில் 'அறிவிப்பு அணுகல்' இயக்குங்கள்.",
                    "I don't have notification access yet. Turn it on from the app's Settings."));
            return;
        }
        List<NotificationReaderService.Item> all = NotificationReaderService.unread();
        if (appFilter != null) {
            List<NotificationReaderService.Item> items = filter(all, appFilter);
            if (items.isEmpty()) {
                c.reply(c.t(appFilter + " இல் புதிய அறிவிப்புகள் இல்லை.", "Nothing new on " + appFilter + "."));
                return;
            }
            offerApp(c, items, items.get(0).appName, "");
            return;
        }
        if (all.isEmpty()) {
            c.reply(c.t("புதிய அறிவிப்புகள் இல்லை.", "You have no new notifications."));
            return;
        }
        Map<String, List<NotificationReaderService.Item>> byApp = byApp(all);
        if (byApp.size() == 1) {
            offerApp(c, all, byApp.keySet().iterator().next(), "");
            return;
        }
        c.ask(summary(c, all) + c.t(" எந்த ஆப்பின் அறிவிப்புகளைப் படிக்கட்டும்? எல்லாம் என்றும் சொல்லலாம்.",
                " Which app shall I read? Or say all."), reply -> chooseApp(c, reply, all));
    }

    /** Reads one new notification right away (the user already said yes to it). */
    public static void readSingle(Conversation c, NotificationReaderService.Item item) {
        List<NotificationReaderService.Item> one = new ArrayList<>();
        one.add(item);
        new NotificationFlow(c, one, null).read(0, true);
    }

    /** "3 new notifications from WhatsApp. Shall I read them?" */
    private static void offerApp(Conversation c, List<NotificationReaderService.Item> items, String app, String lead) {
        int n = items.size();
        c.ask(lead + c.t(app + " இல் " + n + " புதிய அறிவிப்பு" + (n == 1 ? "" : "கள்") + ". படிக்கட்டுமா?",
                "You have " + n + " new notification" + (n == 1 ? "" : "s") + " from " + app + ". Shall I read "
                        + (n == 1 ? "it" : "them") + "?"), reply -> {
            if (c.isYes(reply) || TextMatcher.contains(reply, NEXT) || TextMatcher.contains(reply, ALL)) {
                new NotificationFlow(c, items, app).read(0, true);
                return true;
            }
            if (c.isNo(reply) || TextMatcher.contains(reply, STOP)) {
                c.reply(c.t("சரி.", "Alright."));
                return true;
            }
            return false;
        });
    }

    private static boolean chooseApp(Conversation c, String reply, List<NotificationReaderService.Item> all) {
        if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) {
            c.reply(c.t("சரி.", "Alright."));
            return true;
        }
        Map<String, List<NotificationReaderService.Item>> byApp = byApp(all);
        String app = matchApp(reply, c.original(), new ArrayList<>(byApp.keySet()));
        if (app != null) {
            new NotificationFlow(c, byApp.get(app), app).read(0, true);
            return true;
        }
        if (TextMatcher.contains(reply, ALL) || c.isYes(reply) || TextMatcher.contains(reply, NEXT)) {
            new NotificationFlow(c, all, null).read(0, true);
            return true;
        }
        return false;
    }

    static List<NotificationReaderService.Item> filter(List<NotificationReaderService.Item> all, String appFilter) {
        if (appFilter == null) return all;
        String f = appFilter.toLowerCase(Locale.ROOT);
        List<NotificationReaderService.Item> out = new ArrayList<>();
        for (NotificationReaderService.Item i : all) {
            if (i.appName.toLowerCase(Locale.ROOT).contains(f) || i.packageName.contains(f)) out.add(i);
        }
        return out;
    }

    private static Map<String, List<NotificationReaderService.Item>> byApp(List<NotificationReaderService.Item> items) {
        Map<String, List<NotificationReaderService.Item>> out = new LinkedHashMap<>();
        for (NotificationReaderService.Item i : items) out.computeIfAbsent(i.appName, k -> new ArrayList<>()).add(i);
        return out;
    }

    /**
     * The app the user named: "WhatsApp", "insta", "the second one". Spaces are ignored so
     * "whats app" matches; null when no app was named.
     */
    static String matchApp(String reply, String original, List<String> apps) {
        String r = " " + (reply + " " + (original == null ? "" : original)).toLowerCase(Locale.ROOT) + " ";
        for (String[] alias : APP_ALIASES) {
            if (r.contains(" " + alias[0] + " ")) r += " " + alias[1] + " ";
        }
        String squeezed = r.replaceAll("[^\\p{L}\\p{N}]", "");
        String best = null;
        for (String app : apps) {
            String key = app.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
            if (key.length() >= 2 && squeezed.contains(key) && (best == null || key.length() > best.length())) best = app;
        }
        if (best != null) return best;
        // "Google Messages" said as "messages": any word of four letters or more of the app's name.
        for (String app : apps) {
            for (String word : app.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (word.length() >= 4 && r.contains(" " + word + " ")) return app;
            }
        }
        // "the second one": ordinal words first, so its "one" isn't read as number one.
        String[][] ordinals = {{"first", "முதல்"}, {"second", "இரண்டாவது"}, {"third", "மூன்றாவது"}, {"fourth"}};
        String[][] numbers = {{"one", "1"}, {"two", "2"}, {"three", "3"}, {"four", "4"}};
        if (TextMatcher.wordCount(reply) <= 4) {
            for (String[][] words : new String[][][]{ordinals, numbers}) {
                for (int i = 0; i < Math.min(words.length, apps.size()); i++) {
                    if (TextMatcher.contains(r, TextMatcher.keywords(words[i]))) return apps.get(i);
                }
            }
        }
        return null;
    }

    /** "You have 6 new notifications: 3 from WhatsApp, 2 from Instagram and 1 from Gmail." */
    private static String summary(Conversation c, List<NotificationReaderService.Item> items) {
        Map<String, List<NotificationReaderService.Item>> perApp = byApp(items);
        StringBuilder sb = new StringBuilder(c.t(items.size() + " புதிய அறிவிப்புகள்: ",
                "You have " + items.size() + " new notification" + (items.size() == 1 ? "" : "s") + ": "));
        int n = 0;
        for (Map.Entry<String, List<NotificationReaderService.Item>> e : perApp.entrySet()) {
            if (n > 0) sb.append(n == perApp.size() - 1 ? c.t(", ", " and ") : ", ");
            n++;
            int count = e.getValue().size();
            sb.append(c.t(e.getKey() + " இல் " + count, count + " from " + e.getKey()));
        }
        return sb.append(".").toString();
    }

    private void read(int index, boolean firstTime) {
        if (index >= items.size()) {
            finish();
            return;
        }
        NotificationReaderService.Item item = items.get(index);
        NotificationReaderService.markRead(item);
        if (WhatsAppVoice.isVoiceNote(item)) {
            offerVoiceNote(item, index);
            return;
        }
        String body = item.text.isEmpty() ? "" : ": " + item.text;
        // Reading one app's notifications, the app name is said once, not before each one.
        String from = appName != null ? "" : item.appName + ", ";
        String spoken = from + c.t(item.title + body, (item.title.isEmpty() ? "" : "from " + item.title) + body);
        if (!spoken.isEmpty()) spoken = Character.toUpperCase(spoken.charAt(0)) + spoken.substring(1);
        String hint = firstTime
                ? c.t(" அடுத்து, பதில், அல்லது போதும் என்று சொல்லுங்கள்.", " Say next, reply, or stop.")
                : "";
        c.ask(spoken + "." + hint, reply -> {
            if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) {
                c.say(c.t("சரி.", "Okay."), false, null);
            } else if (TextMatcher.contains(reply, REPLY)) {
                replyTo(item, () -> read(index + 1, false));
            } else if (TextMatcher.contains(reply, REPEAT)) {
                read(index, false);
            } else if (TextMatcher.contains(reply, OPEN)) {
                c.launchAndEnd(NotificationReaderService.open(item), c.t("திறக்கிறேன்.", "Opening it."));
            } else if (TextMatcher.contains(reply, NEXT) || c.isYes(reply)) {
                read(index + 1, false);
            } else {
                return false;
            }
            return true;
        });
    }

    /** "Ravi sent a voice message, 12 seconds long. Shall I play it?" */
    private void offerVoiceNote(NotificationReaderService.Item item, int index) {
        String who = item.title.isEmpty() ? item.appName : item.title;
        int secs = WhatsAppVoice.seconds(item.text);
        String length = secs > 0 ? c.t(", " + secs + " வினாடி", ", " + secs + " second" + (secs == 1 ? "" : "s") + " long") : "";
        c.ask(c.t(who + " ஒரு குரல் செய்தி அனுப்பியுள்ளார்" + length + ". இயக்கட்டுமா? அல்லது அடுத்து என்று சொல்லுங்கள்.",
                who + " sent you a voice message" + length + ". Shall I play it? Or say next."), reply -> {
            if (c.isYes(reply) || TextMatcher.contains(reply, PLAY)) {
                WhatsAppVoice.playReceived(c, item, secs, () -> afterVoiceNote(item, index, secs));
            } else if (TextMatcher.contains(reply, STOP)) {
                c.say(c.t("சரி.", "Okay."), false, null);
            } else if (TextMatcher.contains(reply, REPLY)) {
                replyTo(item, () -> read(index + 1, false));
            } else if (TextMatcher.contains(reply, NEXT) || c.isNo(reply)) {
                read(index + 1, false);
            } else {
                return false;
            }
            return true;
        });
    }

    private void afterVoiceNote(NotificationReaderService.Item item, int index, int secs) {
        String who = item.title.isEmpty() ? item.appName : item.title;
        c.ask(c.t(who + " அனுப்பிய குரல் செய்தி இது. பதில், அடுத்து, அல்லது போதும் என்று சொல்லுங்கள்.",
                "That was " + who + "'s voice message. Say reply, next, or stop."), reply -> {
            if (TextMatcher.contains(reply, REPLY)) {
                replyTo(item, () -> read(index + 1, false));
            } else if (TextMatcher.contains(reply, REPEAT) || TextMatcher.contains(reply, PLAY)) {
                WhatsAppVoice.playReceived(c, item, secs, () -> afterVoiceNote(item, index, secs));
            } else if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) {
                c.say(c.t("சரி.", "Okay."), false, null);
            } else if (TextMatcher.contains(reply, NEXT) || c.isYes(reply)) {
                read(index + 1, false);
            } else {
                return false;
            }
            return true;
        });
    }

    /** After one app's notifications, offers the apps that still have unread ones. */
    private void finish() {
        if (appName == null) {
            c.reply(c.t("அவ்வளவுதான்.", "That's all your notifications."));
            return;
        }
        List<NotificationReaderService.Item> rest = NotificationReaderService.unread();
        if (rest.isEmpty()) {
            c.reply(c.t(appName + " அறிவிப்புகள் அவ்வளவுதான்.", "That's all from " + appName + "."));
            return;
        }
        Map<String, List<NotificationReaderService.Item>> byApp = byApp(rest);
        String lead = c.t(appName + " அறிவிப்புகள் அவ்வளவுதான். ", "That's all from " + appName + ". ");
        if (byApp.size() == 1) {
            offerApp(c, rest, byApp.keySet().iterator().next(), lead);
            return;
        }
        c.ask(lead + summary(c, rest).replaceFirst("^You have ", "You also have ")
                + c.t(" எதைப் படிக்கட்டும்?", " Which one shall I read next?"), reply -> chooseApp(c, reply, rest));
    }

    /**
     * Two or three full replies from {@link ReplyWriter#suggest} (the on-device AI when installed,
     * else the rules), read out as numbers; the user picks one or says their own.
     */
    private void replyTo(NotificationReaderService.Item item, Runnable afterwards) {
        if (ReplyWriter.usesAi(c.context())) {
            c.progress(c.t("ஒரு நிமிடம், பதில்களை யோசிக்கிறேன்.", "One moment, let me think of some replies."), null);
        }
        ReplyWriter.suggest(c.context(), item.text, item.title, c.tamil(), replies -> offer(item, replies, afterwards));
    }

    private void offer(NotificationReaderService.Item item, List<String> replies, Runnable afterwards) {
        List<String> suggestions = replies == null ? new ArrayList<>()
                : new ArrayList<>(replies.subList(0, Math.min(3, replies.size())));
        StringBuilder q = new StringBuilder();
        if (suggestions.isEmpty()) {
            q.append(c.t("என்ன பதில் அனுப்பட்டும்?", "What would you like to reply?"));
        } else {
            q.append(c.t("பரிந்துரைகள்: ", "Suggested replies: "));
            String[] numbers = {c.t("ஒன்று", "one"), c.t("இரண்டு", "two"), c.t("மூன்று", "three")};
            for (int i = 0; i < suggestions.size(); i++) q.append(numbers[i]).append(", ").append(suggestions.get(i)).append(" ");
            q.append(c.t("எண்ணைச் சொல்லுங்கள், அல்லது உங்கள் பதிலைச் சொல்லுங்கள்.", "Say a number, or say your own reply."));
        }
        c.ask(q.toString(), reply -> {
            String r = reply.toLowerCase(Locale.ROOT);
            String chosen = null;
            String[][] picks = {{"one", "1", "first", "ஒன்று", "முதல்"}, {"two", "2", "second", "இரண்டு", "ரெண்டு"},
                    {"three", "3", "third", "மூன்று", "மூணு"}};
            for (int i = 0; i < Math.min(picks.length, suggestions.size()) && chosen == null; i++) {
                if (TextMatcher.wordCount(r) <= 3 && TextMatcher.contains(r, TextMatcher.keywords(picks[i]))) chosen = suggestions.get(i);
            }
            if (chosen == null && TextMatcher.contains(r, STOP)) {
                c.reply(c.t("சரி, பதில் அனுப்பவில்லை.", "Okay, no reply."));
                return true;
            }
            // "next", "skip", "no": no reply to this one, carry on reading (never sent as the reply text).
            if (chosen == null && TextMatcher.wordCount(r) <= 2 && (TextMatcher.contains(r, NEXT) || c.isNo(reply))) {
                c.say(c.t("சரி, பதில் அனுப்பவில்லை.", "Okay, no reply."), true, afterwards);
                return true;
            }
            // BUG-B14-1: "is call answering on" here is a command, not the reply: ask which it is first.
            if (chosen == null && com.example.voiceassistant.utils.Confirm.commandOrDraft(c, reply, reply,
                    t -> confirmReply(item, TextPolisher.correct(t), afterwards))) return true;
            confirmReply(item, TextPolisher.correct(chosen != null ? chosen : reply), afterwards);
            return true;
        });
    }

    /** Permit owner of the notification reply send (N4): only a fresh, live, spoken yes to the read-back sends. */
    static final String OWNER = "notify.reply";

    /** The one reply send; a seam so tests never touch a real notification. */
    interface Sender {
        boolean send(android.content.Context context, NotificationReaderService.Item item, String text);
    }

    static Sender sender = NotificationReaderService::reply;

    /** Tests: straight to "Your reply to ... Shall I send it?" for {@code text}. */
    static void confirmReplyForTests(Conversation c, NotificationReaderService.Item item, String text, Runnable afterwards) {
        List<NotificationReaderService.Item> one = new ArrayList<>();
        one.add(item);
        new NotificationFlow(c, one, null).confirmReply(item, text, afterwards);
    }

    private void confirmReply(NotificationReaderService.Item item, String text, Runnable afterwards) {
        String to = item.title.isEmpty() ? item.appName : item.title;
        c.ask(c.t(to + " அவர்களுக்கு பதில்: " + text + ". அனுப்பட்டுமா?",
                "Your reply to " + to + " says: " + text + " Shall I send it? You can also say polite."), reply -> {
            if (TextMatcher.contains(reply, POLITE)) {
                confirmReply(item, TextPolisher.polite(text), afterwards);
            } else if (c.isYes(reply)) {
                // N4: the send needs the single-use permit of a fresh, live yes (not replayed, queued, resumed or expired).
                ConversationState.Permit permit = ConversationState.get().permit(OWNER);
                if (permit == null || !permit.use()) {
                    c.reply(ConversationState.noPermitLine().in(c.tamil()));
                    return true;
                }
                if (sender.send(c.context(), item, text)) {
                    c.say(c.t("பதில் அனுப்பப்பட்டது.", "Reply sent."), true, afterwards);
                } else {
                    // No inline reply on this notification: open the conversation instead.
                    c.launchAndEnd(NotificationReaderService.open(item),
                            c.t("இந்த அறிவிப்பிலிருந்து பதில் அனுப்ப முடியாது, ஆப்பைத் திறக்கிறேன்.",
                                    "That app doesn't allow replies from notifications, so I'm opening it."));
                }
            } else if (c.isNo(reply)) {
                c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, not sent."), true, afterwards);
            } else {
                return false;
            }
            return true;
        }, ConversationState.Spec.confirm(OWNER).onStop("சரி, அனுப்பவில்லை.", "Okay, not sent."));
    }
}
