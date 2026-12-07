package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.friend.FriendData;

import java.util.ArrayList;
import java.util.List;

/** Friend: life events ("my interview is on Friday"), the nickname and the work anniversary. */
public final class FriendEventsStore implements DataStore {
    @Override public String id() { return "friend_events"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "வாழ்க்கை நிகழ்வுகள்" : "life events";
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (FriendData.Entry e : FriendData.entries(c)) out.add(new DataItem(id(), e.key, e.text, e.at));
        } catch (RuntimeException ignored) {
            // unreadable store: nothing to show
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        return FriendData.forget(c, Stores.keys(id(), items));
    }

    @Override
    public int forgetAll(Context c) {
        return FriendData.forgetAll(c);
    }
}
