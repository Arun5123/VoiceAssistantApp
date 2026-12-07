package com.example.voiceassistant.features.readaloud;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.services.NotificationReaderService;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Where readable messages and emails come from: the notification reader's items and the messages seen lately. */
final class ReadSources {
    private ReadSources() {}

    static final String GMAIL = "com.google.android.gm";
    static final String OUTLOOK = "com.microsoft.office.outlook";

    static boolean isMail(String pkg) {
        return GMAIL.equals(pkg) || OUTLOOK.equals(pkg);
    }

    /** All chat messages Jarvis can see now: unread notifications plus those seen in the last day, without repeats. */
    static List<MessageFinder.Msg> messages(Context context) {
        List<MessageFinder.Msg> all = fromItems(Jarvis.unreadNotifications(context));
        all.addAll(ReadMemory.messages(System.currentTimeMillis()));
        return dedupe(all);
    }

    /** Chat messages in notification items (one per message of a chat notification). Pure. */
    static List<MessageFinder.Msg> fromItems(List<NotificationReaderService.Item> items) {
        List<MessageFinder.Msg> out = new ArrayList<>();
        if (items == null) return out;
        for (NotificationReaderService.Item i : items) {
            if (i == null || i.packageName == null || isMail(i.packageName)
                    || !NotificationReaderService.isMessagingApp(i.packageName)) continue;
            String chat = i.groupChat && !i.conversationTitle.isEmpty() ? i.conversationTitle : i.title;
            if (i.messages.isEmpty()) {
                out.add(new MessageFinder.Msg(i.title, chat, i.packageName, i.appName, i.text, i.time, i.groupChat));
                continue;
            }
            for (NotificationReaderService.Message m : i.messages) {
                if (m.fromMe) continue;
                String sender = m.sender.isEmpty() ? i.title : m.sender;
                out.add(new MessageFinder.Msg(sender, chat, i.packageName, i.appName, m.text, m.time > 0 ? m.time : i.time, i.groupChat));
            }
        }
        return out;
    }

    /** A message from PhoneEvents: group senders come as "Family: Ravi". Pure. */
    static MessageFinder.Msg fromEvent(String pkg, String sender, String text, boolean group, long time) {
        String s = sender == null ? "" : sender.trim();
        String chat = s;
        if (group) {
            int colon = s.indexOf(": ");
            if (colon > 0) {
                chat = s.substring(0, colon).trim();
                s = s.substring(colon + 2).trim();
            }
        }
        return new MessageFinder.Msg(s, chat, pkg, appName(pkg), text, time, group);
    }

    private static List<MessageFinder.Msg> dedupe(List<MessageFinder.Msg> all) {
        List<MessageFinder.Msg> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MessageFinder.Msg m : all) {
            // The same message seen twice (notification and event) may differ by a few ms.
            String key = m.pkg + "|" + m.sender.toLowerCase(Locale.ROOT) + "|" + m.text + "|" + (m.time / 60_000L);
            if (seen.add(key)) out.add(m);
        }
        return out;
    }

    /** The newest unread email notification as something to read, or null. */
    static ReadItem latestEmail(List<NotificationReaderService.Item> items) {
        NotificationReaderService.Item best = null;
        if (items != null) {
            for (NotificationReaderService.Item i : items) {
                if (i != null && isMail(i.packageName) && i.text != null && !i.text.trim().isEmpty()
                        && (best == null || i.time > best.time)) best = i;
            }
        }
        if (best == null) return null;
        // Gmail shows "Subject\nBody" in the expanded text; the first line is the subject.
        String text = best.text.trim();
        String subject = "";
        int nl = text.indexOf('\n');
        if (nl > 0 && nl < 160) {
            subject = text.substring(0, nl).trim();
            text = text.substring(nl + 1).trim();
        }
        return new ReadItem(ReadItem.Kind.EMAIL, best.title, best.appName, subject, text.isEmpty() ? subject : text, best.time);
    }

    /** The newest unread chat message as something to read, or null. */
    static ReadItem latestMessage(List<MessageFinder.Msg> msgs) {
        MessageFinder.Msg best = null;
        for (MessageFinder.Msg m : msgs) if (!m.text.isEmpty() && (best == null || m.time > best.time)) best = m;
        if (best == null) return null;
        return MessageFinder.lastFrom(best.sender, null, msgs);
    }

    static String appName(String pkg) {
        if (pkg == null) return "";
        if (pkg.startsWith("com.whatsapp")) return "WhatsApp";
        if (pkg.contains("telegram")) return "Telegram";
        if (pkg.contains("instagram")) return "Instagram";
        if (pkg.contains("teams")) return "Teams";
        if (pkg.contains("securesms")) return "Signal";
        if (pkg.contains("orca")) return "Messenger";
        if (pkg.contains("messaging")) return "Messages";
        if (GMAIL.equals(pkg)) return "Gmail";
        if (OUTLOOK.equals(pkg)) return "Outlook";
        return "";
    }
}
