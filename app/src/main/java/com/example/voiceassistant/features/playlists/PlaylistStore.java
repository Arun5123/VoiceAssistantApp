package com.example.voiceassistant.features.playlists;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.playlists.PlaylistModel.Group;

import java.util.ArrayList;
import java.util.List;

/** Reads and writes the play groups in the feature's own store (in backups). One text value, see {@link PlaylistCodec}. */
final class PlaylistStore {
    private static final String TAG = "PlaylistStore";
    private static final String FEATURE = "playlists";
    private static final String KEY = "groups";

    private PlaylistStore() {
    }

    static List<Group> load(Context ctx) {
        try {
            return PlaylistCodec.decode(JsonStore.of(ctx, FEATURE).string(KEY, ""));
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not read play groups", e);
            return new ArrayList<>();
        }
    }

    static boolean save(Context ctx, List<Group> groups) {
        try {
            JsonStore.of(ctx, FEATURE).put(KEY, PlaylistCodec.encode(groups));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not save play groups", e);
            return false;
        }
    }
}
