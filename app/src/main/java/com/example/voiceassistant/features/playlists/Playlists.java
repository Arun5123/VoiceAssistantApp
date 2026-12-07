package com.example.voiceassistant.features.playlists;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.PlaylistModel.Group;
import com.example.voiceassistant.features.playlists.PlaylistModel.Song;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Play groups (the owner's word for playlists), batch 18 contract. The player UI calls only this.
 * Names are matched without case; songs are kept by {@link MusicTrack#key()} plus title and artist, so a rescan keeps the group.
 * Never throws. Group names are cached in memory after the first read, so the voice router can ask cheaply.
 */
public final class Playlists {
    private static final String TAG = "Playlists";
    private static final Object LOCK = new Object();
    private static volatile List<String> cachedNames;

    private Playlists() {
    }

    /** Group names in the owner's order (newest last). Reads the store once, then answers from memory. */
    public static List<String> names(Context ctx) {
        List<String> c = cachedNames;
        if (c != null) return c;
        if (ctx == null) return Collections.emptyList();
        synchronized (LOCK) {
            if (cachedNames == null) {
                cachedNames = Collections.unmodifiableList(PlaylistModel.names(PlaylistStore.load(ctx)));
            }
            return cachedNames;
        }
    }

    /** Creates an empty group; false when the name is blank or already used. */
    public static boolean create(Context ctx, String name) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                if (!PlaylistModel.create(gs, name)) return false;
                return saveAndCache(ctx, gs);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "create failed", e);
            return false;
        }
    }

    public static boolean rename(Context ctx, String from, String to) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                String stored = storedName(gs, from);
                return stored != null && PlaylistModel.rename(gs, stored, to) && saveAndCache(ctx, gs);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "rename failed", e);
            return false;
        }
    }

    public static boolean delete(Context ctx, String name) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                String stored = storedName(gs, name);
                return stored != null && PlaylistModel.delete(gs, stored) && saveAndCache(ctx, gs);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "delete failed", e);
            return false;
        }
    }

    /** Adds songs (skips ones already in it); creates the group when missing. Returns how many were added. */
    public static int add(Context ctx, String name, List<MusicTrack> tracks) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                String stored = storedName(gs, name);
                List<Song> songs = new ArrayList<>();
                for (MusicTrack t : tracks) songs.add(Song.of(t));
                int added = PlaylistModel.add(gs, stored == null ? name : stored, songs);
                if (added > 0 || stored == null) saveAndCache(ctx, gs);
                return added;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "add failed", e);
            return 0;
        }
    }

    public static int remove(Context ctx, String name, List<MusicTrack> tracks) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                String stored = storedName(gs, name);
                if (stored == null) return 0;
                Set<String> keys = new HashSet<>();
                for (MusicTrack t : tracks) keys.add(t.key());
                int removed = PlaylistModel.remove(gs, stored, keys);
                if (removed > 0) saveAndCache(ctx, gs);
                return removed;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "remove failed", e);
            return 0;
        }
    }

    /** Moves one song inside the group (drag to reorder). */
    public static void move(Context ctx, String name, int from, int to) {
        try {
            synchronized (LOCK) {
                List<Group> gs = PlaylistStore.load(ctx);
                String stored = storedName(gs, name);
                if (stored != null && PlaylistModel.move(gs, stored, from, to)) saveAndCache(ctx, gs);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "move failed", e);
        }
    }

    /** The group's songs that are still on the phone, in order. */
    public static List<MusicTrack> tracks(Context ctx, String name) {
        try {
            List<Group> gs;
            String stored;
            synchronized (LOCK) {
                gs = PlaylistStore.load(ctx);
                stored = storedName(gs, name);
            }
            if (stored == null) return Collections.emptyList();
            return PlaylistModel.playable(gs, stored, MusicApi.library(ctx));
        } catch (RuntimeException e) {
            Log.w(TAG, "tracks failed", e);
            return Collections.emptyList();
        }
    }

    /** The stored name for a spoken one ("work out" finds "Workout"), or null. */
    public static String find(Context ctx, String spoken) {
        return PlaylistNames.find(spoken, names(ctx));
    }

    /** Loads the group names into memory now (called at app start, off the voice path). */
    public static void warm(Context ctx) {
        names(ctx);
    }

    /** The stored group for a spoken name: exact first, then the tolerant match. */
    private static String storedName(List<Group> gs, String spoken) {
        List<String> names = PlaylistModel.names(gs);
        return PlaylistNames.find(spoken, names);
    }

    private static boolean saveAndCache(Context ctx, List<Group> gs) {
        boolean ok = PlaylistStore.save(ctx, gs);
        cachedNames = Collections.unmodifiableList(PlaylistModel.names(gs));
        return ok;
    }
}
