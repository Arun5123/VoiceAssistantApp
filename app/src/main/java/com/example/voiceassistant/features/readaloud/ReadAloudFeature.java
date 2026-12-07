package com.example.voiceassistant.features.readaloud;

import android.content.Context;

import com.example.voiceassistant.assist.EmailFlow;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.chatread.ChatReadFeature;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-aloud of messages and emails, with a summary for long ones. The user can say:
 * <ul>
 *   <li>"read my last WhatsApp message from Ravi", "read Amma's last message", "read the message from Priya"</li>
 *   <li>"read that message", "read that email", "read it to me"</li>
 *   <li>"read it again", "read it all", "read the whole thing"</li>
 *   <li>"summarise it", "summarise that email", "give me the gist", "in short"</li>
 * </ul>
 * Long text (over 60 words) gets "It's long. Shall I summarise it or read it all?". Read-only:
 * nothing is sent, opened as read, or stored.
 */
public class ReadAloudFeature implements Feature {

    @Override
    public String id() {
        return "readaloud";
    }

    @Override
    public boolean matches(String command) {
        ReadCommand rc = ReadCommand.parse(command);
        if (rc == null) return false;
        // "summarise it" / "read it again" only mean something right after a read; otherwise the screen reader and others decide.
        if (!rc.needsEarlier()) return true;
        long window = rc.kind == ReadCommand.Kind.READ_ALL ? ReadMemory.READ_ALL_MS : ReadMemory.RECENT_MS;
        return ReadMemory.recent(System.currentTimeMillis(), window) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        // "read the message from Ravi" would otherwise start the send-a-message built-in.
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        ReadCommand rc = ReadCommand.parse(command);
        if (rc == null) {
            c.reply(c.t("மன்னிக்கவும், எதைப் படிக்க வேண்டும்?", "Sorry, what should I read?"));
            return;
        }
        switch (rc.kind) {
            case LAST_FROM: lastFrom(c, rc); return;
            case THAT: that(c, rc); return;
            case AGAIN:
            case READ_ALL: {
                ReadItem item = ReadMemory.recent();
                if (item == null) { nothingYet(c); return; }
                ReadAloudFlow.readAll(c, item, rc.kind == ReadCommand.Kind.AGAIN ? ReadAloudFlow.intro(c, item) : "");
                return;
            }
            case SUMMARISE: {
                ReadItem item = ReadMemory.recent();
                if (item == null) { nothingYet(c); return; }
                ReadAloudFlow.summarise(c, item);
                return;
            }
            default:
                nothingYet(c);
        }
    }

    private void lastFrom(Conversation c, ReadCommand rc) {
        Context ctx = c.context();
        List<String> names = new ArrayList<>();
        if (rc.name == null) {
            // "read my last WhatsApp message": the newest from anyone.
            ReadItem newest = MessageFinder.lastFrom(names, rc.app, ReadSources.messages(ctx));
            if (newest != null) ReadAloudFlow.present(c, newest);
            else c.reply(c.t("புதிய செய்தி எதுவும் அறிவிப்புகளில் இல்லை.",
                    "I don't see any recent " + (rc.app == null ? "" : appTitle(rc.app) + " ") + "message in your notifications."));
            return;
        }
        names.add(rc.name);
        try {
            String contact = ContactAliases.resolve(ctx, rc.name);
            if (contact != null && !contact.trim().isEmpty() && !contact.equalsIgnoreCase(rc.name)) names.add(contact);
        } catch (RuntimeException ignored) {
            // no aliases saved
        }
        ReadItem item = MessageFinder.lastFrom(names, rc.app, ReadSources.messages(ctx));
        if (item != null) {
            ReadAloudFlow.present(c, item);
            return;
        }
        String name = title(rc.name);
        boolean telegram = "telegram".equals(rc.app);
        boolean chatApp = rc.app == null || "whatsapp".equals(rc.app) || telegram;
        if (!NotificationReaderService.isEnabled(ctx) && !chatApp) {
            c.reply(c.t("செய்திகளைப் படிக்க அறிவிப்பு அணுகல் தேவை. ஆப்பின் அமைப்புகளில் அதை இயக்குங்கள்.",
                    "I need notification access to read your messages. Turn it on from the app's Settings."));
            return;
        }
        if (!chatApp) {
            c.reply(c.t(name + " இடமிருந்து சமீபத்திய செய்தி எதுவும் எனக்குத் தெரியவில்லை.",
                    "I don't see a recent message from " + name + "."));
            return;
        }
        String app = telegram ? "Telegram" : "WhatsApp";
        // Not among the notifications: the chat reader can open the chat and read it from the screen.
        c.ask(c.t(name + " இடமிருந்து புதிய செய்தி எதுவும் அறிவிப்புகளில் இல்லை. " + app + " அரட்டையைத் திறந்து படிக்கட்டுமா?",
                "I don't see a recent message from " + name + " in your notifications. Shall I open your " + app
                        + " chat with " + name + " and read it?"), reply -> {
            if (c.isYes(reply)) {
                new ChatReadFeature().handle(c, "read my " + app.toLowerCase(java.util.Locale.ROOT) + " chat with " + rc.name);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private void that(Conversation c, ReadCommand rc) {
        Context ctx = c.context();
        ReadItem recent = ReadMemory.recent();
        if (recent != null && (rc.source == ReadCommand.Source.ANY || matchesSource(recent, rc.source))) {
            ReadAloudFlow.present(c, recent);
            return;
        }
        if (rc.source == ReadCommand.Source.EMAIL) {
            ReadItem email = ReadSources.latestEmail(Jarvis.unreadNotifications(ctx));
            if (email != null) {
                ReadAloudFlow.present(c, email);
                return;
            }
            // Nothing in the notifications: the email reader opens the mail app and reads the newest one.
            EmailFlow.start(c, "read my latest email");
            return;
        }
        if (rc.source == ReadCommand.Source.MESSAGE) {
            ReadItem msg = ReadSources.latestMessage(ReadSources.messages(ctx));
            if (msg != null) {
                ReadAloudFlow.present(c, msg);
                return;
            }
            c.reply(c.t("படிக்க புதிய செய்தி எதுவும் இல்லை.", "There's no new message to read."));
            return;
        }
        nothingYet(c);
    }

    private static boolean matchesSource(ReadItem item, ReadCommand.Source source) {
        return source == ReadCommand.Source.EMAIL ? item.kind == ReadItem.Kind.EMAIL : item.kind == ReadItem.Kind.MESSAGE;
    }

    private static void nothingYet(Conversation c) {
        c.reply(c.t("நான் இப்போது எதையும் படிக்கவில்லை. யாருடைய செய்தியைப் படிக்கட்டும்?",
                "I haven't read anything just now. Whose message shall I read?"));
    }

    private static String title(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static String appTitle(String app) {
        switch (app) {
            case "whatsapp": return "WhatsApp";
            case "sms": return "text";
            default: return Character.toUpperCase(app.charAt(0)) + app.substring(1);
        }
    }
}
