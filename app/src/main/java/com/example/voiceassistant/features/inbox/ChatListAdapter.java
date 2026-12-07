package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads one app's chat list. Each app shows unread counts, "You:" prefixes, muted icons, groups
 * and times its own way, so there is an adapter per app; they share the generic reading in
 * {@link #parseGeneric}. Pure: works on {@link RawRow}s, so it is unit-tested with sample screens.
 */
abstract class ChatListAdapter {

    /** The row as a chat, or null when it is a header, a tab, a banner or an ad. */
    abstract ListRow parse(RawRow row);

    /** Every chat in the rows, without repeats (the same chat seen twice while scrolling). */
    final List<ListRow> parseAll(List<RawRow> rows) {
        List<ListRow> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (rows == null) return out;
        for (RawRow r : rows) {
            ListRow row;
            try {
                row = parse(r);
            } catch (RuntimeException e) {
                row = null; // one odd row never spoils the list
            }
            if (row == null || row.title.isEmpty()) continue;
            if (seen.add(row.title.toLowerCase(Locale.ROOT) + "|" + (row.subject == null ? "" : row.subject))) out.add(row);
        }
        return out;
    }

    static ChatListAdapter of(InboxApp app) {
        switch (app) {
            case TELEGRAM: return new Telegram();
            case MESSAGES: return new Messages();
            case INSTAGRAM: return new Instagram();
            case TEAMS: return new Teams();
            case WHATSAPP:
            case WHATSAPP_BUSINESS:
            default: return new WhatsApp();
        }
    }

    // ------------------------------------------------------------------ shared reading

    /** Rows that are part of the app, not a chat. */
    private static final Pattern NOT_A_CHAT = Pattern.compile("(?i)^(?:archived|archived chats|chats|calls|updates|status|communities"
            + "|community|all|unread|favourites|favorites|groups|contacts|people|search|search\\.{0,3}|ask meta ai.*|meta ai"
            + "|new chat|new group|requests?|message requests?|hidden requests|primary|general|channels|stories|notes|your note"
            + "|chat|activity|teams|calendar|more|filter|recent|pinned|tap to (?:search|start).*|start chat|starred messages"
            + "|use whatsapp on.*|add (?:a )?status|you have \\d+ new.*|lists|spam|spam & blocked|inbox|sponsored|suggested"
            // WhatsApp's Calls tab buttons
            + "|call|schedule|keypad|new call|voice call|video call|call link|create call link|schedule call|scheduled calls?)$");
    private static final Pattern GROUP_HINT = Pattern.compile("(?i)^(?:group|group chat|community|channel|broadcast list)$");
    /** Previews apps put in place of a message. */
    private static final Pattern SYSTEM_PREVIEW = Pattern.compile("(?i)^(?:typing\\W*|.{1,40} is typing\\W*|recording audio\\W*"
            + "|waiting for this message.*|this message was deleted|you deleted this message|draft:.*)$");

    /**
     * The usual list row: a name first, a time, an optional sender prefix, the preview and a badge.
     * Texts in {@code descs} only add flags (muted, ticks, unread words).
     */
    static ListRow parseGeneric(List<String> texts, List<String> descs) {
        List<String> words = new ArrayList<>();
        for (String t : texts) {
            String c = ScreenWords.clean(t);
            if (!c.isEmpty()) words.add(c);
        }
        if (words.isEmpty() || NOT_A_CHAT.matcher(words.get(0)).matches() && words.size() <= 2) return null;
        String title = null;
        String time = "";
        String sender = null;
        String preview = null;
        int unread = 0;
        boolean fromMe = false;
        boolean group = false;
        boolean muted = false;
        boolean pinned = false;
        for (String d : descs) {
            String c = ScreenWords.clean(d);
            if (ScreenWords.isMuted(c)) muted = true;
            else if (ScreenWords.isPinned(c)) pinned = true;
            else if (ScreenWords.isOwnTick(c)) fromMe = true;
            else if (GROUP_HINT.matcher(c).matches()) group = true;
            else if (ScreenWords.unreadWords(c) != 0 && unread == 0) unread = ScreenWords.unreadWords(c);
            else if (ScreenWords.count(c) > 0 && unread == 0 && c.length() <= 4) unread = ScreenWords.count(c);
        }
        for (String w : words) {
            if (title == null) {
                if (NOT_A_CHAT.matcher(w).matches() || ScreenWords.isTime(w)) return null;
                title = w;
                continue;
            }
            if (time.isEmpty() && ScreenWords.isTime(w)) {
                time = w;
                continue;
            }
            int n = ScreenWords.count(w);
            if (n > 0 && preview != null) {
                unread = n;
                continue;
            }
            int u = ScreenWords.unreadWords(w);
            if (u != 0) {
                unread = u;
                continue;
            }
            if (ScreenWords.isMuted(w)) {
                muted = true;
                continue;
            }
            if (ScreenWords.isOwnTick(w)) {
                fromMe = true;
                continue;
            }
            if (GROUP_HINT.matcher(w).matches()) {
                group = true;
                continue;
            }
            // "Ravi:" on its own, then the message (WhatsApp shows a group's sender apart).
            if (preview == null && sender == null && w.endsWith(":") && w.length() <= 30 && !w.contains(" : ")) {
                String who = w.substring(0, w.length() - 1).replaceFirst("^~\\s?", "").trim();
                if (who.equalsIgnoreCase("you") || who.equalsIgnoreCase("me")) fromMe = true;
                else sender = who;
                group = true;
                continue;
            }
            if (preview == null) {
                preview = w;
            } else if (!w.equals(preview) && w.length() > preview.length() && preview.length() < 4) {
                preview = w; // a tiny label came first ("Photo" icons' text)
            }
        }
        if (title == null) return null;
        if (preview == null) preview = "";
        if (ScreenWords.startsWithYou(preview)) {
            fromMe = true;
            preview = preview.replaceFirst("(?i)^(?:you|me)\\s*:\\s*", "");
        } else if (sender == null) {
            String[] split = ScreenWords.senderPrefix(preview);
            if (split != null) {
                sender = split[0].replaceFirst("^~\\s?", "");
                preview = split[1];
                group = true;
            }
        }
        if (SYSTEM_PREVIEW.matcher(preview).matches()) preview = "";
        if (fromMe) unread = unread > 0 ? unread : 0;
        return new ListRow(title, preview, sender, time, unread, fromMe && unread == 0, group, muted, pinned, null, null);
    }

    // ------------------------------------------------------------------ the apps

    /** WhatsApp / WhatsApp Business: name, time, ["Ravi:"], preview, badge; ticks and "Muted" as icons. */
    static final class WhatsApp extends ChatListAdapter {
        @Override
        ListRow parse(RawRow row) {
            ListRow r = parseGeneric(row.texts, row.descs);
            if (r == null || r.group) return r;
            // A one-to-one chat never says "You:"; only groups do.
            for (String t : row.texts) {
                if (ScreenWords.startsWithYou(t) || ScreenWords.clean(t).matches("(?i)you\\s*:")) {
                    return new ListRow(r.title, r.preview, null, r.time, r.unread, r.fromMe, true, r.muted, r.pinned, null, null);
                }
            }
            return r;
        }
    }

    /**
     * Telegram draws each chat as one view whose description says it all:
     * "Group. Family. 5 new messages. Received yesterday at 9:02 PM. Amma. Dinner at 8". When the
     * texts are there instead, the generic reading is used.
     */
    static final class Telegram extends ChatListAdapter {
        private static final Pattern WHEN = Pattern.compile("(?i)^(received|sent)\\s+(.+)$");

        @Override
        ListRow parse(RawRow row) {
            String desc = null;
            for (String d : row.descs) if (WHEN.matcher(firstPartWithWhen(d)).find() || d.contains(". ")) { desc = d; break; }
            if (desc == null && row.texts.size() == 1 && row.texts.get(0).contains(". ")) desc = row.texts.get(0);
            if (desc == null) return parseGeneric(row.texts, row.descs);
            return parseDescription(ScreenWords.clean(desc));
        }

        private static String firstPartWithWhen(String d) {
            for (String p : d.split("\\.\\s+")) if (WHEN.matcher(p.trim()).find()) return p.trim();
            return "";
        }

        static ListRow parseDescription(String desc) {
            String[] parts = desc.split("\\.\\s+");
            int i = 0;
            boolean group = false;
            boolean channel = false;
            boolean muted = false;
            if (i < parts.length && parts[i].matches("(?i)secret chat|encrypted chat")) i++;
            if (i < parts.length && parts[i].matches("(?i)group|channel|chat")) {
                channel = parts[i].equalsIgnoreCase("channel");
                group = !channel;
                i++;
            }
            if (i >= parts.length) return null;
            String title = parts[i++].trim();
            if (title.matches("(?i)archived chats?|archive")) return null;
            if (i < parts.length && parts[i].matches("(?i)verified|muted")) {
                muted = parts[i].equalsIgnoreCase("muted");
                i++;
            }
            int unread = 0;
            String time = "";
            boolean fromMe = false;
            for (; i < parts.length; i++) {
                String p = parts[i].trim();
                int u = ScreenWords.unreadWords(p);
                if (u != 0) {
                    unread = u;
                    continue;
                }
                if (p.matches("(?i)\\d+ mentions?|muted|draft")) {
                    if (p.equalsIgnoreCase("muted")) muted = true;
                    continue;
                }
                java.util.regex.Matcher m = WHEN.matcher(p);
                if (m.matches()) {
                    fromMe = m.group(1).equalsIgnoreCase("sent");
                    time = m.group(2).replaceFirst("(?i)^on\\s+", "");
                    i++;
                    break;
                }
            }
            String sender = null;
            if (group && !fromMe && i < parts.length - 1 && parts[i].trim().length() <= 30) sender = parts[i++].trim();
            StringBuilder text = new StringBuilder();
            for (; i < parts.length; i++) {
                if (text.length() > 0) text.append(". ");
                text.append(parts[i].trim());
            }
            String preview = text.toString().replaceFirst("\\.$", "");
            if (channel) title = title + " (channel)";
            return new ListRow(title, preview, sender, time, unread, fromMe && unread == 0, group || channel, muted, false, null, null);
        }
    }

    /** Google and Samsung Messages: name, preview ("You: ..."), time, an unread badge or "Unread". */
    static final class Messages extends ChatListAdapter {
        @Override
        ListRow parse(RawRow row) {
            ListRow r = parseGeneric(row.texts, row.descs);
            if (r == null) return null;
            // Several people in one thread are named "Ravi, Kumar"; a sender prefix in a 1:1 SMS is just text.
            boolean group = r.title.contains(",") && !ScreenWords.looksLikeNumber(r.title);
            String preview = !group && r.lastSender != null ? r.lastSender + ": " + r.preview : r.preview;
            return new ListRow(r.title, preview, group ? r.lastSender : null, r.time, r.unread, r.fromMe, group, r.muted, r.pinned, null, null);
        }
    }

    /**
     * Instagram DMs: name, then "Are you free? · 2h", "2 new messages · 1h", "You: ok · 3h",
     * "Sent 3h ago" or "Seen"; "Active now" is presence, not a message.
     */
    static final class Instagram extends ChatListAdapter {
        private static final Pattern DOT = Pattern.compile("^(.*?)\\s*[·•]\\s*(\\S.*)$");
        private static final Pattern OWN = Pattern.compile("(?i)^(?:sent|seen|delivered)(?:\\s+(?:by .+|\\d+\\s*[smhdw]\\w*(?: ago)?|just now"
                + "|yesterday|on .+))?$");

        @Override
        ListRow parse(RawRow row) {
            List<String> texts = new ArrayList<>();
            boolean ownStatus = false;
            for (String t : row.texts) {
                String c = ScreenWords.clean(t);
                if (c.isEmpty() || c.matches("(?i)active (?:now|today|\\d+\\s*[mhd]\\w* ago|yesterday)")) continue;
                java.util.regex.Matcher m = DOT.matcher(c);
                if (m.matches() && ScreenWords.isTime(m.group(2))) {
                    String first = m.group(1);
                    if (OWN.matcher(first).matches()) ownStatus = true;
                    else texts.add(first);
                    texts.add(m.group(2));
                    continue;
                }
                if (OWN.matcher(c).matches()) {
                    ownStatus = true;
                    continue;
                }
                texts.add(c);
            }
            List<String> descs = new ArrayList<>(row.descs);
            if (ownStatus) descs.add("Sent");
            ListRow r = parseGeneric(texts, descs);
            if (r == null) return null;
            // "2 new messages" stood in for the text: it has to be opened to know what they said.
            return r;
        }
    }

    /** Teams chats: name, time, preview with "You:" or "Ravi:" (group chats); unread and muted in the description. */
    static final class Teams extends ChatListAdapter {
        @Override
        ListRow parse(RawRow row) {
            List<String> descs = new ArrayList<>();
            List<String> texts = new ArrayList<>(row.texts);
            for (String d : row.descs) {
                // "Ravi Kumar, Unread, Are you free?, 10:45 AM": split only the flags out.
                for (String part : d.split(",\\s*")) {
                    String c = part.trim();
                    if (c.matches("(?i)unread|muted|pinned|has unread messages|new messages?") || ScreenWords.isOwnTick(c)) {
                        descs.add(c.matches("(?i)has unread messages|new messages?") ? "Unread" : c);
                    }
                }
            }
            if (texts.isEmpty() && !row.descs.isEmpty()) {
                for (String part : row.descs.get(0).split(",\\s*")) {
                    if (!part.trim().matches("(?i)unread|muted|pinned|has unread messages|chat|group chat")) texts.add(part.trim());
                }
            }
            return parseGeneric(texts, descs);
        }
    }
}
