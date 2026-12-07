package com.example.voiceassistant.features.companion;

import com.example.voiceassistant.features.companion.store.MsgRecord;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What "delete the promotional messages" does: a one-to-one WhatsApp chat whose every saved message is promotional is deleted as a
 * chat; otherwise only the promotional messages in that chat or group go ("delete for me"). SMS, Gmail and other apps are only
 * hidden from Jarvis's list: the message stays in its own app. Pure.
 */
public final class DeletePlan {
    public static final int MAX_PER_CALL = 20;

    public static final class ChatUnit {
        public final String title;
        public final boolean business;
        public final List<MsgRecord> records = new ArrayList<>();

        ChatUnit(String title, boolean business) {
            this.title = title;
            this.business = business;
        }
    }

    public static final class MessageUnit {
        public final String title;
        public final boolean business;
        public final List<MsgRecord> records = new ArrayList<>();

        MessageUnit(String title, boolean business) {
            this.title = title;
            this.business = business;
        }

        public List<String> texts() {
            List<String> out = new ArrayList<>();
            for (MsgRecord r : records) if (!out.contains(r.text)) out.add(r.text);
            return out;
        }
    }

    public final List<ChatUnit> chats = new ArrayList<>();
    public final List<MessageUnit> messages = new ArrayList<>();
    /** SMS, mail and other apps: hidden from Jarvis's list only. */
    public final List<MsgRecord> hideOnly = new ArrayList<>();

    private DeletePlan() {}

    /**
     * @param promos every promotional message to remove
     * @param all    every saved, not-deleted message (to tell a chat that is wholly promotional)
     */
    public static DeletePlan build(List<MsgRecord> promos, List<MsgRecord> all, PromoRules rules) {
        DeletePlan plan = new DeletePlan();
        Map<String, List<MsgRecord>> byChat = new LinkedHashMap<>();
        for (MsgRecord r : promos) {
            if (!r.source.isWhatsApp()) {
                plan.hideOnly.add(r);
                continue;
            }
            byChat.computeIfAbsent(r.source.name() + "|" + r.chatName().toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(r);
        }
        for (List<MsgRecord> group : byChat.values()) {
            MsgRecord first = group.get(0);
            boolean business = first.source == com.example.voiceassistant.features.companion.store.Source.WHATSAPP_BUSINESS;
            String title = first.chatName();
            if (title.isEmpty()) continue;
            boolean oneToOne = first.thread.isEmpty() || first.thread.equalsIgnoreCase(first.sender);
            boolean whole = oneToOne && everyMessageIsPromo(all, first, rules);
            if (whole) {
                ChatUnit u = new ChatUnit(title, business);
                u.records.addAll(group);
                plan.chats.add(u);
            } else {
                MessageUnit u = new MessageUnit(title, business);
                u.records.addAll(group);
                plan.messages.add(u);
            }
        }
        return plan;
    }

    private static boolean everyMessageIsPromo(List<MsgRecord> all, MsgRecord first, PromoRules rules) {
        for (MsgRecord r : all) {
            if (r.source != first.source || r.has(MsgRecord.DELETED) || !r.chatName().equalsIgnoreCase(first.chatName())) continue;
            if (!rules.isPromo(r)) return false;
        }
        return true;
    }

    public static <T> List<List<T>> chunk(List<T> items, int size) {
        List<List<T>> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) out.add(new ArrayList<>(items.subList(i, Math.min(items.size(), i + size))));
        return out;
    }

    public boolean isEmpty() {
        return chats.isEmpty() && messages.isEmpty() && hideOnly.isEmpty();
    }

    /** The same plan without its WhatsApp part (WhatsApp delete is switched off): only the list-only hides remain. */
    public DeletePlan withoutWhatsApp() {
        DeletePlan p = new DeletePlan();
        p.hideOnly.addAll(hideOnly);
        return p;
    }

    public boolean touchesWhatsApp() {
        return !chats.isEmpty() || !messages.isEmpty();
    }
}
