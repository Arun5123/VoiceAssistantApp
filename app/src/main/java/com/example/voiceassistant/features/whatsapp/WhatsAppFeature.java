package com.example.voiceassistant.features.whatsapp;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.assist.ReplyWriter;
import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Map;

/**
 * "Analyse my WhatsApp messages": a sorted, human round-up of unread WhatsApp chats from their
 * notifications. The user can say "analyse / summarise / sort / group / organise / go through my
 * WhatsApp messages", "what's on WhatsApp", "any important WhatsApp messages", "who messaged me on
 * WhatsApp", "WhatsApp summary", each also for WhatsApp Business ("summarise my WhatsApp Business
 * messages"). Jarvis says who sent what, people first, then groups (with what a busy group is
 * mostly about, from the on-device AI when it is installed), then how many promotions it is
 * skipping. Then, chat by chat: "Shall I suggest a reply to Ravi?" -> numbered replies -> "two" or
 * the user's own words -> the exact text read back -> sent only after a clear yes. "Skip", "next",
 * "stop" and "read the promotions" work at any point. "Read my WhatsApp notifications" stays with
 * the notification reader. Needs notification access; nothing leaves the phone.
 */
public class WhatsAppFeature implements Feature {
    /** How long the on-device AI may take for the groups' topics before the summary is spoken without them. */
    static final long GIST_BUDGET_MS = 8000;

    @Override
    public String id() {
        return "whatsapp";
    }

    @Override
    public boolean matches(String command) {
        return WhatsAppCommand.matches(command);
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "go through my WhatsApp messages" would otherwise start a new message
    }

    @Override
    public void handle(Conversation c, String command) {
        Context context = c.context();
        if (!NotificationReaderService.isEnabled(context)) {
            askForAccess(c);
            return;
        }
        WhatsAppCommand.Apps apps = WhatsAppCommand.apps(c.original() != null && !c.original().isEmpty() ? c.original() + " " + command : command);
        Digest digest = Digest.of(ChatBuilder.build(NotificationReaderService.unread(), apps), apps == WhatsAppCommand.Apps.BUSINESS);
        if (digest.isEmpty()) {
            String app = apps == WhatsAppCommand.Apps.BUSINESS ? "WhatsApp Business" : "WhatsApp";
            c.reply(c.t(app + "-இல் படிக்காத செய்திகள் எதுவும் இல்லை.", "You have no unread " + app + " messages."));
            return;
        }
        WhatsAppFlow.Phone phone = new AndroidPhone(context.getApplicationContext());
        List<Chat> busy = digest.groupsToSummarise();
        if (busy.isEmpty()) {
            WhatsAppFlow.start(c, digest, phone);
            return;
        }
        Context app = context.getApplicationContext();
        c.progress(c.t("உங்கள் WhatsApp செய்திகளைப் பார்க்கிறேன்.", "Going through your WhatsApp messages."), null);
        new Thread(() -> {
            Map<Chat, String> topics;
            try {
                topics = GroupGist.compute(busy, (system, prompt) -> Jarvis.ai(app, system, prompt), GIST_BUDGET_MS);
            } catch (RuntimeException e) {
                topics = null; // no topics: the latest lines are read instead
            }
            Digest withTopics = digest.withGists(topics);
            MainThread.get().post(() -> WhatsAppFlow.start(c, withTopics, phone));
        }, "whatsapp-digest").start();
    }

    private static void askForAccess(Conversation c) {
        c.ask(c.t("WhatsApp செய்திகளைப் படிக்க அறிவிப்பு அணுகல் தேவை. அமைப்புகளைத் திறக்கட்டுமா?",
                "To go through your WhatsApp messages I need notification access, and it's off. Shall I open the settings?"), reply -> {
            if (c.isYes(reply)) {
                boolean opened;
                try {
                    c.context().startActivity(NotificationReaderService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    opened = true;
                } catch (RuntimeException e) {
                    opened = false;
                }
                c.launchAndEnd(opened, c.t("அங்கே ஜார்விஸை இயக்குங்கள்.", "Turn on Jarvis there, then ask me again."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    /** The real phone: replies from assist.ReplyWriter, sending through the notification's reply action. */
    static final class AndroidPhone implements WhatsAppFlow.Phone {
        private final Context context;

        AndroidPhone(Context context) {
            this.context = context;
        }

        @Override
        public void suggest(String message, String sender, boolean tamil, java.util.function.Consumer<List<String>> ready) {
            ReplyWriter.suggest(context, message, sender, tamil, ready::accept);
        }

        @Override
        public boolean send(Chat chat, String text) {
            Object handle = chat.replyHandle;
            return handle instanceof NotificationReaderService.Item
                    && NotificationReaderService.reply(context, (NotificationReaderService.Item) handle, text);
        }

        @Override
        public void markRead(Chat chat) {
            for (Object h : chat.handles) {
                if (h instanceof NotificationReaderService.Item) NotificationReaderService.markRead((NotificationReaderService.Item) h);
            }
        }

        @Override
        public boolean open(Chat chat) {
            Object handle = chat.replyHandle != null ? chat.replyHandle : chat.handles.isEmpty() ? null : chat.handles.get(chat.handles.size() - 1);
            return handle instanceof NotificationReaderService.Item && NotificationReaderService.open((NotificationReaderService.Item) handle);
        }

        @Override
        public String polish(String text) {
            try {
                return TextPolisher.correct(text);
            } catch (RuntimeException e) {
                return text;
            }
        }
    }
}
