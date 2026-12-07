package com.example.voiceassistant.features.inbox;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Sorts an app's list into what to go through: people who are waiting for a reply (newest first),
 * groups with new messages (newest first; muted ones only counted), promotions (counted and listed
 * on request) and a few chats the owner wrote last where a warm follow-up may help. Pure.
 */
final class InboxDigest {
    /** A read chat with no reply still counts as waiting for this long. */
    static final long WAITING_MINUTES = 2 * 24 * 60;
    /** Follow-ups: the owner's last message is between these ages. */
    static final long FOLLOW_UP_MIN = 3 * 60;
    static final long FOLLOW_UP_MAX = 4 * 24 * 60;
    static final int MAX_FOLLOW_UPS = 3;
    static final int MAX_WALK = 15;

    private static final Pattern SELF = Pattern.compile("(?i).*\\((?:you|me)\\)$|^(?:message yourself|you|me|saved messages|note to self)$");

    final InboxApp app;
    final List<InboxItem> people;
    final List<InboxItem> groups;
    final List<ListRow> promos;
    final List<InboxItem> followUps;
    /** Muted groups with unread messages (not walked). */
    final int mutedGroups;

    private InboxDigest(InboxApp app, List<InboxItem> people, List<InboxItem> groups, List<ListRow> promos,
                        List<InboxItem> followUps, int mutedGroups) {
        this.app = app;
        this.people = Collections.unmodifiableList(people);
        this.groups = Collections.unmodifiableList(groups);
        this.promos = Collections.unmodifiableList(promos);
        this.followUps = Collections.unmodifiableList(followUps);
        this.mutedGroups = mutedGroups;
    }

    static InboxDigest of(InboxApp app, List<ListRow> rows, LocalDateTime now) {
        List<InboxItem> people = new ArrayList<>();
        List<InboxItem> groups = new ArrayList<>();
        List<ListRow> promos = new ArrayList<>();
        List<InboxItem> followUps = new ArrayList<>();
        int muted = 0;
        int index = 0;
        for (ListRow row : rows) {
            int i = index++;
            if (SELF.matcher(row.title).matches()) continue;
            long age = TimeAge.minutesAgo(row.time, now);
            SenderClassifier.Kind kind = SenderClassifier.classify(app, row, null);
            boolean recent = age >= 0 && age <= WAITING_MINUTES || age < 0 && i < 12;
            if (kind == SenderClassifier.Kind.PROMO) {
                if (row.isUnread() || !row.fromMe && recent) promos.add(row);
                continue;
            }
            if (row.fromMe) {
                if (kind == SenderClassifier.Kind.PERSON && age >= FOLLOW_UP_MIN && age <= FOLLOW_UP_MAX
                        && FollowUpWriter.worthFollowingUp(row.preview)) {
                    followUps.add(new InboxItem(row, kind, InboxItem.Role.FOLLOW_UP, age, i));
                }
                continue;
            }
            if (kind == SenderClassifier.Kind.GROUP) {
                if (!row.isUnread() && !(app.email && recent)) continue;
                if (row.muted) {
                    muted++;
                    continue;
                }
                groups.add(new InboxItem(row, kind, InboxItem.Role.UNREPLIED, age, i));
                continue;
            }
            if (row.isUnread() || recent) people.add(new InboxItem(row, kind, InboxItem.Role.UNREPLIED, age, i));
        }
        Comparator<InboxItem> newest = Comparator.comparingLong(InboxDigest::sortKey);
        people.sort(newest);
        groups.sort(newest);
        followUps.sort(newest);
        while (followUps.size() > MAX_FOLLOW_UPS) followUps.remove(followUps.size() - 1);
        return new InboxDigest(app, people, groups, promos, followUps, muted);
    }

    /** Known ages first, newest first; unknown ones after, in list order. */
    private static long sortKey(InboxItem item) {
        return item.age >= 0 ? item.age : Long.MAX_VALUE / 2 + item.index;
    }

    /** People, then groups, then follow-ups: the order the walk takes (at most {@link #MAX_WALK}). */
    List<InboxItem> walk() {
        List<InboxItem> out = new ArrayList<>(people);
        out.addAll(groups);
        out.addAll(followUps);
        return out.size() > MAX_WALK ? new ArrayList<>(out.subList(0, MAX_WALK)) : out;
    }

    boolean isEmpty() {
        return people.isEmpty() && groups.isEmpty() && promos.isEmpty() && followUps.isEmpty() && mutedGroups == 0;
    }
}
