package com.example.voiceassistant.features.whatsapp;

import com.example.voiceassistant.services.NotificationReaderService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns WhatsApp's notifications into chats: one per person or group (several notifications of
 * one chat are merged), with only the messages that arrived after the owner's last reply. WhatsApp's
 * own notices ("5 messages from 3 chats", "Checking for new messages") are left out.
 */
final class ChatBuilder {
    private ChatBuilder() {}

    static final String WHATSAPP = "com.whatsapp";
    static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";

    /** Direction marks WhatsApp wraps names and numbers in. */
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069\\ufeff]");
    private static final Pattern COUNT_SUFFIX = Pattern.compile("(?i)\\s*[(:]\\s*(\\d+)\\s+(?:new\\s+)?messages?\\s*\\)?\\s*$");
    private static final Pattern COUNT_ONLY = Pattern.compile("(?i)^(\\d+)\\s+(?:new|unread)\\s+messages?$");
    private static final Pattern NOTICE = Pattern.compile("(?i)^(?:\\d+ (?:new )?messages? from \\d+ chats?|\\d+ new messages?"
            + "|checking for new messages|you may have new messages|whatsapp web is currently active|backing up messages.*"
            + "|backup (?:paused|in progress|complete).*|restoring.*|downloading messages.*)$");
    /** Old notifications title a group message "Ravi @ Family" or "Family: Ravi". */
    private static final Pattern AT_GROUP = Pattern.compile("^(.+?) @ (.+)$");
    private static final Pattern GROUP_COLON = Pattern.compile("^(.+?): (.+)$");

    /** The chats in WhatsApp (and/or WhatsApp Business) notifications, in no particular order. */
    static List<Chat> build(List<NotificationReaderService.Item> items, WhatsAppCommand.Apps apps) {
        Map<String, Acc> chats = new LinkedHashMap<>();
        for (NotificationReaderService.Item item : items) {
            if (!wanted(item.packageName, apps) || isNotice(item)) continue;
            Parsed p = parse(item);
            if (p == null || p.lines.isEmpty()) continue;
            String key = item.packageName + "|" + p.group + "|" + p.name.toLowerCase(Locale.ROOT);
            Acc acc = chats.get(key);
            if (acc == null) chats.put(key, acc = new Acc(item.packageName, p.name, p.group));
            acc.add(p, item);
        }
        List<Chat> out = new ArrayList<>();
        for (Acc acc : chats.values()) out.add(acc.chat());
        return out;
    }

    static boolean wanted(String pkg, WhatsAppCommand.Apps apps) {
        if (WHATSAPP_BUSINESS.equals(pkg)) return true;
        return WHATSAPP.equals(pkg) && apps == WhatsAppCommand.Apps.ALL;
    }

    /** WhatsApp talking about itself: a roll-up of chats, "checking for new messages", backups. */
    static boolean isNotice(NotificationReaderService.Item item) {
        String title = clean(item.title);
        String text = clean(item.text);
        if (item.messages.isEmpty() && NOTICE.matcher(text).matches()) return true;
        boolean appTitle = title.isEmpty() || title.equalsIgnoreCase("whatsapp") || title.equalsIgnoreCase("whatsapp business")
                || title.equalsIgnoreCase(clean(item.appName));
        return appTitle && item.conversationTitle.trim().isEmpty();
    }

    /** What one notification says about its chat. */
    private static final class Parsed {
        String name;
        boolean group;
        final List<Line> lines = new ArrayList<>();
        int count;
    }

    private static Parsed parse(NotificationReaderService.Item item) {
        Parsed p = new Parsed();
        String title = clean(item.title);
        String conversation = clean(item.conversationTitle);
        p.count = Math.max(item.unreadCount, count(item.title, item.text));
        p.group = item.groupChat;
        p.name = withoutCount(conversation.isEmpty() ? title : conversation);
        String oldSender = null;
        if (conversation.isEmpty()) {
            Matcher at = AT_GROUP.matcher(p.name);
            Matcher colon = GROUP_COLON.matcher(p.name);
            if (at.matches()) {
                oldSender = at.group(1).trim();
                p.name = at.group(2).trim();
                p.group = true;
            } else if (colon.matches() && !looksLikeNumber(colon.group(1))) {
                p.name = colon.group(1).trim();
                oldSender = colon.group(2).trim();
                p.group = true;
            }
        }
        if (p.name.isEmpty()) return null;
        if (!item.messages.isEmpty()) {
            // Only what came after the owner's last message is new.
            int start = 0;
            for (int i = 0; i < item.messages.size(); i++) if (item.messages.get(i).fromMe) start = i + 1;
            for (int i = start; i < item.messages.size(); i++) {
                NotificationReaderService.Message m = item.messages.get(i);
                String text = clean(m.text);
                if (text.isEmpty()) continue;
                String sender = sender(m.sender, p.name);
                p.lines.add(new Line(sender.isEmpty() && !p.group ? p.name : sender, text, m.time > 0 ? m.time : item.time));
            }
            // A group whose messages name several people is a group even when the app didn't say.
            if (!p.group && distinctSenders(p.lines) > 1) p.group = true;
            if (p.lines.isEmpty()) return null;
            if (start > 0) p.count = p.lines.size(); // the app's count included messages already answered
            return p;
        }
        String text = clean(item.text);
        if (COUNT_ONLY.matcher(text).matches()) text = ""; // "3 new messages": no words to read
        p.lines.add(new Line(oldSender != null ? oldSender : p.group ? "" : p.name, text, item.time));
        return p;
    }

    /** Several notifications of one chat. */
    private static final class Acc {
        final String app;
        final String name;
        final boolean group;
        final List<Line> lines = new ArrayList<>();
        final List<Object> handles = new ArrayList<>();
        int count;
        Object replyHandle;
        long replyTime = Long.MIN_VALUE;

        Acc(String app, String name, boolean group) {
            this.app = app;
            this.name = name;
            this.group = group;
        }

        void add(Parsed p, NotificationReaderService.Item item) {
            for (Line l : p.lines) {
                boolean seen = false;
                for (Line have : lines) if (have.sameAs(l)) seen = true;
                if (!seen) lines.add(l);
            }
            count = Math.max(count, p.count);
            handles.add(item);
            if (item.canReply() && item.time >= replyTime) {
                replyHandle = item;
                replyTime = item.time;
            }
        }

        Chat chat() {
            lines.sort((a, b) -> Long.compare(a.time, b.time));
            int nonEmpty = 0;
            for (Line l : lines) if (!l.text.isEmpty()) nonEmpty++;
            return new Chat(app, name, group, lines, Math.max(count, nonEmpty), replyHandle != null, replyHandle, handles);
        }
    }

    /** "~ Ravi", "Ravi @ Family", "+91 98765 43210 ~Ravi": the name to say. */
    static String sender(String raw, String chatName) {
        String s = clean(raw);
        Matcher at = AT_GROUP.matcher(s);
        if (at.matches() && at.group(2).trim().equalsIgnoreCase(chatName)) s = at.group(1).trim();
        int tilde = s.indexOf('~');
        if (tilde >= 0) {
            String before = s.substring(0, tilde).trim();
            String after = s.substring(tilde + 1).trim();
            s = !after.isEmpty() ? after : before;
        }
        return s.trim();
    }

    /** The unread count WhatsApp shows in a title ("Ravi (12 messages)") or text ("12 new messages"), else 0. */
    static int count(String title, String text) {
        int n = 0;
        Matcher m = COUNT_SUFFIX.matcher(clean(title));
        if (m.find()) n = Integer.parseInt(m.group(1));
        Matcher t = COUNT_ONLY.matcher(clean(text));
        if (t.matches()) n = Math.max(n, Integer.parseInt(t.group(1)));
        return Math.min(n, 999);
    }

    static String withoutCount(String title) {
        return COUNT_SUFFIX.matcher(title).replaceFirst("").trim();
    }

    /** "+91 98765 43210", "98765-43210": a number WhatsApp shows for someone not in the contacts. */
    static boolean looksLikeNumber(String name) {
        String n = clean(name);
        String digits = n.replaceAll("[^0-9]", "");
        return digits.length() >= 7 && n.matches("[+0-9 ()\\-.]+");
    }

    static String clean(String s) {
        return s == null ? "" : INVISIBLE.matcher(s).replaceAll("").replaceAll("\\s+", " ").trim();
    }

    private static int distinctSenders(List<Line> lines) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Line l : lines) if (!l.sender.isEmpty()) names.add(l.sender.toLowerCase(Locale.ROOT));
        return names.size();
    }
}
