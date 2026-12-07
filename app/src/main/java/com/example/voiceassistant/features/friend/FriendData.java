package com.example.voiceassistant.features.friend;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Batch 12 (decision 17): the public read and delete view of what the friend feature keeps (life events, the nickname, the
 * work anniversary) for the owner data review. A NEW file: FriendStore / LifeBook are not changed, only called.
 */
public final class FriendData {
    private FriendData() {}

    /** One kept thing: a key to delete it by, the words to show, when it was kept (epoch millis, 0 when unknown). */
    public static final class Entry {
        public final String key;
        public final String text;
        public final long at;

        Entry(String key, String text, long at) {
            this.key = key;
            this.text = text;
            this.at = at;
        }
    }

    static final String NICK = "nick", ANNIVERSARY = "anniversary";

    private static String key(LifeEvent e) {
        return "event:" + e.kind.name() + ":" + e.person + ":" + e.date + ":" + e.created;
    }

    /** Life events first (in the order kept), then the nickname and the work anniversary when set. */
    public static synchronized List<Entry> entries(Context c) {
        List<Entry> out = new ArrayList<>();
        for (LifeEvent e : FriendStore.book(c).all()) {
            String what = LifeEvents.cap(e.en);
            out.add(new Entry(key(e), e.date.isEmpty() ? what : what + " (" + e.date + ")", e.created));
        }
        String nick = FriendStore.nick(c);
        if (!nick.isEmpty()) out.add(new Entry(NICK, "You asked me to call you " + nick, 0));
        String ann = FriendStore.anniversary(c);
        if (!ann.isEmpty()) out.add(new Entry(ANNIVERSARY, "Your work anniversary: " + ann, 0));
        return out;
    }

    /** Deletes the entries with these keys; returns how many went. */
    public static synchronized int forget(Context c, Collection<String> keys) {
        int n = 0;
        LifeBook b = FriendStore.book(c);
        List<LifeEvent> all = b.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (keys.contains(key(all.get(i)))) {
                all.remove(i);
                n++;
            }
        }
        if (n > 0) FriendStore.save(c, b);
        if (keys.contains(NICK) && !FriendStore.nick(c).isEmpty()) {
            FriendStore.setNick(c, "");
            n++;
        }
        if (keys.contains(ANNIVERSARY) && !FriendStore.anniversary(c).isEmpty()) {
            FriendStore.setAnniversary(c, "");
            n++;
        }
        return n;
    }

    /** Deletes every life event, the nickname and the anniversary; returns how many went. */
    public static synchronized int forgetAll(Context c) {
        List<String> keys = new ArrayList<>();
        for (Entry e : entries(c)) keys.add(e.key);
        return forget(c, keys);
    }
}
