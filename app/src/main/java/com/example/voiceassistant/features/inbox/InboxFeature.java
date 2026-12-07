package com.example.voiceassistant.features.inbox;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.assist.ReplyWriter;
import com.example.voiceassistant.assist.TextPolisher;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * "Go through my messages" in an app, by opening it and reading its screen. The user can say:
 * "go through my Telegram messages", "go through my Gmail", "sort out my Outlook inbox", "go through
 * my Instagram DMs", "go through my Teams chats", "go through my text messages", "open WhatsApp and go
 * through my chats", "check my WhatsApp chats I haven't replied to", "go through my unreplied Gmail
 * emails and suggest replies", or "go through all my messages" (Jarvis asks which app).
 *
 * <p>Jarvis opens the app, reads its chat or email list, sets promotions aside (brands, offers, OTPs,
 * newsletters, unknown businesses, no-reply senders), then says how many people and groups are
 * waiting, who said what newest first, and "You also have 14 promotional messages, want me to list
 * them?". Chat by chat it opens the chat, reads what came in after the owner's last message and offers
 * two or three human replies (and warm follow-ups for chats where the owner is still waiting). In the
 * walk: "two", "say I'll call you tonight", "skip" / "next", "read it again", "change it", "stop".
 * A reply is typed into the chat and sent only after it was read back and the user said yes.
 * Needs Jarvis's accessibility service; nothing leaves the phone.
 */
public class InboxFeature implements Feature {
    /** Mail apps: how many inbox rows are read. */
    static final int MAX_EMAILS = 25;

    @Override
    public String id() {
        return "inbox";
    }

    @Override
    public boolean matches(String command) {
        return InboxCommand.matches(command);
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "go through my text messages" would otherwise reach the message reader / sender
    }

    @Override
    public void handle(Conversation c, String command) {
        String said = c.original() != null && !c.original().trim().isEmpty() ? c.original() + " " + command : command;
        InboxCommand.Request request = InboxCommand.parse(command);
        InboxApp app = request != null && request.app != null ? request.app : InboxApp.find(said);
        if (app == null) {
            askWhichApp(c);
            return;
        }
        start(c, app);
    }

    private static void askWhichApp(Conversation c) {
        c.ask(c.t("எந்த ஆப்? வாட்ஸ்அப், டெலிகிராம், ஜிமெயில், மெசேஜஸ், அவுட்லுக், இன்ஸ்டாகிராம் அல்லது டீம்ஸ்?",
                "Which app should I go through? WhatsApp, Telegram, Gmail, Messages, Outlook, Instagram or Teams?"), reply -> {
            InboxApp app = InboxApp.find(reply);
            if (app == null && c.original() != null) app = InboxApp.find(c.original());
            if (app != null) {
                start(c, app);
                return true;
            }
            if (c.isNo(reply) || InboxAnswers.isStop(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    static void start(Conversation c, InboxApp app) {
        Context context = c.context();
        if (!AssistantAccessibilityService.isEnabled(context) || !AssistantAccessibilityService.isRunning()) {
            askForAccess(c, app);
            return;
        }
        String pkg = ScreenDriver.installedPackage(context, app);
        if (pkg == null) {
            c.reply(c.t(app.tamil + " இந்த போனில் இல்லை.", app.english + " isn't installed on this phone."));
            return;
        }
        if (!ScreenDriver.launch(context, app, pkg)) {
            c.reply(c.t(app.tamil + " திறக்க முடியவில்லை.", "I couldn't open " + app.english + "."));
            return;
        }
        String what = app.email ? c.t("மின்னஞ்சல்களைப் பார்க்கிறேன்.", "Going through your emails.")
                : c.t(app.tamil + " அரட்டைகளைப் பார்க்கிறேன்.", "Going through your " + app.english + " " + app.unit(true) + ".");
        c.progress(what, null);
        MainThread.get().postDelayed(() -> scan(c, app, pkg), ScreenDriver.OPEN_WAIT_MS);
    }

    private static void scan(Conversation c, InboxApp app, String pkg) {
        Consumer<List<ListRow>> listed = rows -> {
            if (rows == null || rows.isEmpty()) {
                c.reply(c.t(app.tamil + " பட்டியலைப் படிக்க முடியவில்லை. அதைத் திறந்து வைத்துவிட்டு மீண்டும் கேளுங்கள்.",
                        "I couldn't read " + app.english + "'s list. Open it on its main screen and ask me again."));
                return;
            }
            InboxDigest digest = InboxDigest.of(app, rows, LocalDateTime.now());
            InboxFlow.start(c, digest, new AndroidPhone(c.context().getApplicationContext(), app, pkg));
        };
        if (app.email) {
            if (AssistantAccessibilityService.showsOpenEmail(pkg)) {
                // The app came up inside an email: back to the inbox list first.
                ScreenDriver.back();
                MainThread.get().postDelayed(() -> readEmails(pkg, listed), 1200);
                return;
            }
            readEmails(pkg, listed);
            return;
        }
        ScreenDriver.scanList(app, pkg, raw -> listed.accept(raw == null ? null : ChatListAdapter.of(app).parseAll(raw)));
    }

    private static void readEmails(String pkg, Consumer<List<ListRow>> listed) {
        boolean started = AssistantAccessibilityService.readInbox(pkg, MAX_EMAILS, oldest -> true, emails ->
                MainThread.get().post(() -> listed.accept(emailRows(emails))));
        if (!started) listed.accept(null);
    }

    private static List<ListRow> emailRows(List<AssistantAccessibilityService.EmailRow> emails) {
        if (emails == null) return Collections.emptyList();
        List<ListRow> out = new ArrayList<>();
        for (AssistantAccessibilityService.EmailRow e : emails) {
            ListRow row = EmailRows.of(e.sender, e.date, e.subject, e.snippet);
            if (row != null) out.add(row);
        }
        return out;
    }

    private static void askForAccess(Conversation c, InboxApp app) {
        c.ask(c.t(app.tamil + " திரையைப் படிக்க அணுகல் சேவை தேவை, அது ஆஃப் ஆக உள்ளது. அமைப்புகளைத் திறக்கட்டுமா?",
                "To go through " + app.english + " I need Jarvis's accessibility service, and it's off. Shall I open the settings?"), reply -> {
            if (c.isYes(reply)) {
                boolean opened;
                try {
                    c.context().startActivity(AssistantAccessibilityService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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

    /** The real phone: the app's screen through the accessibility service, replies from assist.ReplyWriter. */
    static final class AndroidPhone implements InboxFlow.Phone {
        private final Context context;
        private final InboxApp app;
        private final String pkg;

        AndroidPhone(Context context, InboxApp app, String pkg) {
            this.context = context;
            this.app = app;
            this.pkg = pkg;
        }

        @Override
        public void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready) {
            ReplyWriter.suggest(context, message, sender, tamil, ready::accept);
        }

        @Override
        public void open(InboxItem item, Consumer<ChatReader.Result> read) {
            if (app.email) {
                openEmail(item, read);
                return;
            }
            ScreenDriver.openChat(app, pkg, item.name(), ok -> {
                if (!Boolean.TRUE.equals(ok) || !ScreenDriver.showsChat(pkg, item.name())) {
                    read.accept(null);
                    return;
                }
                List<RawRow> bubbles = ScreenDriver.readChat(pkg);
                read.accept(bubbles == null ? null : ChatReader.read(bubbles, item.group()));
            });
        }

        private void openEmail(InboxItem item, Consumer<ChatReader.Result> read) {
            String subject = item.row.subject;
            if (item.role == InboxItem.Role.FOLLOW_UP) {
                // The list already says the owner wrote last; opening it is only needed to reply.
                boolean started = subject != null && AssistantAccessibilityService.readEmail(subject,
                        body -> MainThread.get().post(() -> read.accept(new ChatReader.Result(new ArrayList<>(), true, item.row.preview))));
                if (!started) read.accept(null);
                return;
            }
            boolean started = subject != null && !subject.isEmpty() && AssistantAccessibilityService.readEmail(subject,
                    body -> MainThread.get().post(() -> {
                        List<ChatReader.Message> msgs = new ArrayList<>();
                        String text = body == null || body.trim().isEmpty() ? item.row.preview : body.trim();
                        msgs.add(new ChatReader.Message(null, InboxSpeech.shorten(text)));
                        read.accept(new ChatReader.Result(msgs, false, null));
                    }));
            if (!started) read.accept(null);
        }

        @Override
        public void send(InboxItem item, String text, Consumer<Boolean> done) {
            if (app.email) {
                if (!AssistantAccessibilityService.showsOpenEmail(pkg)) {
                    done.accept(false);
                    return;
                }
                ScreenDriver.replyToEmail(pkg, text, done);
                return;
            }
            ScreenDriver.typeAndSend(pkg, item.name(), text, done);
        }

        @Override
        public void close(InboxItem item) {
            // Back to the list only from an open chat or email of this app (never out of the list, Jarvis or another app).
            if (!pkg.equals(AssistantAccessibilityService.foregroundPackage())) return;
            boolean open = app.email ? AssistantAccessibilityService.showsOpenEmail(pkg) : ScreenDriver.inChat(pkg);
            if (open) ScreenDriver.back();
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
