package com.example.voiceassistant.features.whatsapp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unread WhatsApp chats sorted the way a person would go through them: people first (busy and
 * recent chats first), then groups, then promotions and businesses (newest first).
 */
final class Digest {
    /** People and groups the spoken summary describes; the rest are named in a short list. */
    static final int PEOPLE_IN_SUMMARY = 3;
    static final int GROUPS_IN_SUMMARY = 2;
    /** Groups this busy get a one-line "mostly about ..." from the on-device AI. */
    static final int GIST_MIN_LINES = 3;

    private static final Comparator<Chat> BY_RANK = (a, b) -> {
        int c = Long.compare(b.rank(), a.rank());
        if (c != 0) return c;
        c = Long.compare(b.latestTime(), a.latestTime());
        return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
    };
    private static final Comparator<Chat> NEWEST = (a, b) -> {
        int c = Long.compare(b.latestTime(), a.latestTime());
        return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
    };

    final List<Chat> people;
    final List<Chat> groups;
    final List<Chat> promos;
    /** Only WhatsApp Business was asked about. */
    final boolean business;
    /** "Sunday's lunch" for a group, from the on-device AI; missing when it isn't installed or was too slow. */
    private final Map<Chat, String> gists;

    private Digest(List<Chat> people, List<Chat> groups, List<Chat> promos, boolean business, Map<Chat, String> gists) {
        this.people = Collections.unmodifiableList(people);
        this.groups = Collections.unmodifiableList(groups);
        this.promos = Collections.unmodifiableList(promos);
        this.business = business;
        this.gists = gists;
    }

    /** Classifies and sorts the chats. */
    static Digest of(List<Chat> chats, boolean business) {
        List<Chat> people = new ArrayList<>();
        List<Chat> groups = new ArrayList<>();
        List<Chat> promos = new ArrayList<>();
        for (Chat c : chats) {
            c.kind = PromoDetector.classify(c);
            (c.kind == Chat.Kind.PROMO ? promos : c.kind == Chat.Kind.GROUP ? groups : people).add(c);
        }
        people.sort(BY_RANK);
        groups.sort(BY_RANK);
        promos.sort(NEWEST);
        return new Digest(people, groups, promos, business, new IdentityHashMap<>());
    }

    /** The same digest with groups' topics added. */
    Digest withGists(Map<Chat, String> topics) {
        Map<Chat, String> g = new IdentityHashMap<>(gists);
        if (topics != null) g.putAll(topics);
        return new Digest(new ArrayList<>(people), new ArrayList<>(groups), new ArrayList<>(promos), business, g);
    }

    String gist(Chat group) {
        return gists.get(group);
    }

    /** The groups the summary describes that are busy enough to need a topic. */
    List<Chat> groupsToSummarise() {
        List<Chat> out = new ArrayList<>();
        for (Chat g : groups.subList(0, Math.min(GROUPS_IN_SUMMARY, groups.size()))) {
            if (g.lines.size() >= GIST_MIN_LINES) out.add(g);
        }
        return out;
    }

    /** People then groups that can be answered from the notification: the chats offered a reply. */
    List<Chat> replyable() {
        List<Chat> out = new ArrayList<>();
        for (Chat c : people) if (c.canReply) out.add(c);
        for (Chat c : groups) if (c.canReply) out.add(c);
        return out;
    }

    /** Whether the summary itself describes this chat (so the walk doesn't repeat it). */
    boolean describedInSummary(Chat c) {
        int p = people.indexOf(c);
        if (p >= 0) return p < PEOPLE_IN_SUMMARY;
        int g = groups.indexOf(c);
        return g >= 0 && g < GROUPS_IN_SUMMARY;
    }

    int chatCount() {
        return people.size() + groups.size() + promos.size();
    }

    int messageCount() {
        int n = 0;
        for (List<Chat> list : List.of(people, groups, promos)) for (Chat c : list) n += c.unread;
        return n;
    }

    /** Messages from WhatsApp Business when both apps had some (0 otherwise). */
    int businessAppMessages() {
        int business = 0;
        boolean other = false;
        for (List<Chat> list : List.of(people, groups, promos)) {
            for (Chat c : list) {
                if (c.fromWhatsAppBusiness()) business += c.unread;
                else other = true;
            }
        }
        return other ? business : 0;
    }

    boolean isEmpty() {
        return chatCount() == 0;
    }
}
