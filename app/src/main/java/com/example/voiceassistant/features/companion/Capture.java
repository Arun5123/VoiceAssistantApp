package com.example.voiceassistant.features.companion;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;
import com.example.voiceassistant.features.focusfilter.Importance;
import com.example.voiceassistant.services.NotificationReaderService;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Turns one notification into the messages to save: who, which chat or account, the text, and the automatic promo/important labels. */
public final class Capture {
    private Capture() {}

    /** What one notification gave. {@code exactTime}: the times are the messages' own (a chat's message list). */
    public static final class Result {
        public final List<MsgRecord> records;
        public final boolean exactTime;

        Result(List<MsgRecord> records, boolean exactTime) {
            this.records = records;
            this.exactTime = exactTime;
        }
    }

    /** "3 new messages", "Checking for new mail...", WhatsApp's "2 messages from 2 chats": no message of their own. */
    private static final Pattern ROLL_UP = Pattern.compile("(?i)^(?:\\d+ (?:new )?(?:messages?|e-?mails?|mails?|chats?)(?: from \\d+ (?:chats?|senders?))?"
            + "|checking for new (?:messages|mail|e-?mails?)\\.*|new messages?)$");
    static final String HIDDEN_CODE = "A one-time code (hidden)";
    private static final int MAX_TEXT = 600;

    public static Result fromItem(NotificationReaderService.Item item, String subText, Importance.Book book) {
        List<MsgRecord> out = new ArrayList<>();
        if (item == null) return new Result(out, false);
        Source source = Source.of(item.packageName);
        if (source == null) return new Result(out, false);
        boolean mail = source.isMail();
        String account = mail && subText != null ? subText.trim() : "";
        if (!mail) account = "";
        boolean exact = false;
        if (!item.messages.isEmpty()) {
            for (NotificationReaderService.Message m : item.messages) {
                if (m.fromMe || m.text.trim().isEmpty()) continue;
                String sender = m.sender.isEmpty() ? item.title : m.sender;
                String thread = item.groupChat && !item.conversationTitle.isEmpty() ? item.conversationTitle
                        : !item.title.isEmpty() ? item.title : sender;
                long when = m.time > 0 ? m.time : item.time;
                exact |= m.time > 0;
                add(out, source, account, sender, thread, m.text, when, item.key, item.groupChat, book);
            }
            return new Result(out, exact);
        }
        String text = item.text == null ? "" : item.text.trim();
        if (text.isEmpty() || ROLL_UP.matcher(text).matches()) return new Result(out, false);
        String sender = item.title == null ? "" : item.title;
        String thread = mail ? subject(text) : item.groupChat && !item.conversationTitle.isEmpty() ? item.conversationTitle : sender;
        add(out, source, account, sender, thread, text, item.time, item.key, item.groupChat, book);
        return new Result(out, false);
    }

    /** A mail notification's text starts with the subject. */
    static String subject(String text) {
        int nl = text.indexOf('\n');
        String s = nl > 0 ? text.substring(0, nl) : text;
        return s.length() > 120 ? s.substring(0, 120) : s;
    }

    private static void add(List<MsgRecord> out, Source source, String account, String sender, String thread, String text, long when,
                            String key, boolean group, Importance.Book book) {
        String body = text.trim();
        String shownSender = group && !thread.isEmpty() && !thread.equals(sender) ? thread + ": " + sender : sender;
        int labels = 0;
        if (Importance.isOtp(body)) {
            body = HIDDEN_CODE;
            labels |= MsgRecord.IMPORTANT;
        } else {
            Importance.Verdict v = Importance.classify(source.packageName(), shownSender, body, group, book);
            if (v.kind == Importance.Kind.PROMO) labels |= MsgRecord.PROMO;
            else if (v.level != Importance.Level.HOLD) labels |= MsgRecord.IMPORTANT;
        }
        if (body.length() > MAX_TEXT) body = body.substring(0, MAX_TEXT);
        out.add(new MsgRecord(UUID.randomUUID().toString().substring(0, 12), source, account, sender, thread, body, when, key, labels));
    }

    /** An SMS from the receiver: the same labels as a notification would get. */
    public static MsgRecord fromSms(String sender, String body, long when, Importance.Book book) {
        if (body == null || body.trim().isEmpty()) return null;
        List<MsgRecord> out = new ArrayList<>();
        String who = sender == null ? "" : sender.trim();
        add(out, Source.SMS, "", who, who, body, when, "sms:" + who + ":" + when, false, book);
        return out.get(0);
    }
}
