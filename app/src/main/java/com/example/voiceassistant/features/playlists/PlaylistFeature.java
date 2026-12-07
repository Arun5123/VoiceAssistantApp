package com.example.voiceassistant.features.playlists;

import android.content.Context;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.media.RadioPlayer;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicLibrary;
import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.PlaylistCommands.Kind;
import com.example.voiceassistant.features.playlists.PlaylistCommands.Plan;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Play groups by voice: create, rename, delete, add or remove songs, list, show, and play a group
 * (or one song from it). Early pass, so a group name wins over the music feature's song and mood
 * searches; a command is only taken when the group exists (see {@link PlaylistCommands#plan}).
 */
public class PlaylistFeature implements Feature {
    private static final String OWNER = "playlists";
    private static final int SHOW_LIMIT = 5;

    @Override
    public String id() {
        return "playlists";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        try {
            if (RadioPlayer.isActive()) return false;
            Context ctx = ApplicationClass.getAppContext();
            return PlaylistCommands.plan(command, Playlists.names(ctx)) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context();
        Plan p;
        try {
            p = PlaylistCommands.plan(command, Playlists.names(ctx));
        } catch (RuntimeException e) {
            p = null;
        }
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (p.kind) {
            case LIST:
                list(c, ctx);
                return;
            case CREATE:
                create(c, ctx, p.group);
                return;
            case RENAME:
                rename(c, ctx, p.group, p.to);
                return;
            case DELETE:
                delete(c, ctx, p.group);
                return;
            case ADD_CURRENT:
                addCurrent(c, ctx, p.group);
                return;
            case ADD_SONG:
                addSong(c, ctx, p.song, p.group);
                return;
            case REMOVE_CURRENT:
                removeCurrent(c, ctx, p.group);
                return;
            case REMOVE_SONG:
                removeSong(c, ctx, p.song, p.group);
                return;
            case PLAY:
                play(c, ctx, p.group, false);
                return;
            case SHUFFLE:
                play(c, ctx, p.group, true);
                return;
            case PLAY_FROM:
                playFrom(c, ctx, p.song, p.group);
                return;
            case SHOW:
                show(c, ctx, p.group);
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    // ------------------------------------------------------------------ actions

    private static void list(Conversation c, Context ctx) {
        List<String> names = Playlists.names(ctx);
        if (names.isEmpty()) {
            c.reply(c.t("உங்களுக்கு இன்னும் குழுக்கள் இல்லை. 'Workout குழுவை உருவாக்கு' என்று சொல்லலாம்.",
                    "You have no play groups yet. Say create a group called Workout."));
            return;
        }
        c.reply(c.t(names.size() + " குழுக்கள்: " + join(names) + ".",
                "You have " + names.size() + " play group" + (names.size() == 1 ? "" : "s") + ": " + join(names) + "."));
    }

    private static void create(Conversation c, Context ctx, String spoken) {
        String name = PlaylistNames.display(spoken);
        if (Playlists.create(ctx, name)) {
            c.reply(c.t(name + " குழுவை உருவாக்கினேன்.", "Created the " + name + " group. Say add this song to " + name + " to fill it."));
        } else {
            c.reply(c.t("அந்தப் பெயரில் ஏற்கனவே குழு உள்ளது.",
                    "There is already a group called " + name + ", or that name won't work."));
        }
    }

    private static void rename(Conversation c, Context ctx, String from, String spokenTo) {
        String to = PlaylistNames.display(spokenTo);
        if (Playlists.rename(ctx, from, to)) {
            c.reply(c.t(from + " குழுவின் பெயரை " + to + " என்று மாற்றினேன்.", "Renamed " + from + " to " + to + "."));
        } else {
            c.reply(c.t("அந்தப் பெயரை மாற்ற முடியவில்லை. அது ஏற்கனவே பயன்பாட்டில் இருக்கலாம்.",
                    "I couldn't rename that group. That name may already be taken."));
        }
    }

    private static void delete(Conversation c, Context ctx, String name) {
        Confirm.ask(c, OWNER, c.t(name + " குழுவை நீக்கட்டுமா? அதில் உள்ள பாடல்கள் உங்கள் போனிலேயே இருக்கும்.",
                "Delete the " + name + " group? Its songs stay on your phone."), true, permit -> {
            if (!permit.use()) {
                c.reply(ConversationState.noPermitLine().in(c.tamil()));
                return;
            }
            if (Playlists.delete(ctx, name)) {
                c.reply(c.t(name + " குழுவை நீக்கினேன்.", "Deleted the " + name + " group."));
            } else {
                c.reply(c.t("அந்தக் குழுவை நீக்க முடியவில்லை.", "I couldn't delete that group."));
            }
        }, new ConversationState.Line("சரி, நீக்கவில்லை.", "Okay, I'll keep it."));
    }

    private static void addCurrent(Conversation c, Context ctx, String name) {
        MusicTrack cur = MusicApi.current();
        if (cur == null) {
            c.reply(c.t("இப்போது எதுவும் ஒலிக்கவில்லை. முதலில் ஒரு பாடலை போடுங்கள்.",
                    "Nothing is playing. Play a song first, or say add a song name to " + name + "."));
            return;
        }
        int added = Playlists.add(ctx, name, Collections.singletonList(cur));
        c.reply(added > 0
                ? c.t(cur.title + " பாடலை " + name + " குழுவில் சேர்த்தேன்.", "Added " + cur.title + " to " + name + ".")
                : c.t(cur.title + " ஏற்கனவே " + name + " குழுவில் உள்ளது.", cur.title + " is already in " + name + "."));
    }

    private static void addSong(Conversation c, Context ctx, String song, String name) {
        MusicLibrary.warm(ctx);
        MusicTrack hit = PlaylistCommands.findSong(song, MusicApi.library(ctx));
        if (hit == null) {
            c.reply(c.t("அந்தப் பாடல் உங்கள் போனில் கிடைக்கவில்லை.", "I couldn't find " + song + " on your phone."));
            return;
        }
        int added = Playlists.add(ctx, name, Collections.singletonList(hit));
        c.reply(added > 0
                ? c.t(hit.title + " பாடலை " + name + " குழுவில் சேர்த்தேன்.", "Added " + hit.title + " to " + name + ".")
                : c.t(hit.title + " ஏற்கனவே " + name + " குழுவில் உள்ளது.", hit.title + " is already in " + name + "."));
    }

    private static void removeCurrent(Conversation c, Context ctx, String name) {
        MusicTrack cur = MusicApi.current();
        if (cur == null) {
            c.reply(c.t("இப்போது எதுவும் ஒலிக்கவில்லை.", "Nothing is playing right now."));
            return;
        }
        int removed = Playlists.remove(ctx, name, Collections.singletonList(cur));
        c.reply(removed > 0
                ? c.t(cur.title + " பாடலை " + name + " குழுவிலிருந்து நீக்கினேன்.", "Removed " + cur.title + " from " + name + ".")
                : c.t(cur.title + " " + name + " குழுவில் இல்லை.", cur.title + " isn't in " + name + "."));
    }

    private static void removeSong(Conversation c, Context ctx, String song, String name) {
        MusicTrack hit = PlaylistCommands.findSong(song, Playlists.tracks(ctx, name));
        if (hit == null) {
            c.reply(c.t(song + " " + name + " குழுவில் இல்லை.", song + " isn't in " + name + "."));
            return;
        }
        Playlists.remove(ctx, name, Collections.singletonList(hit));
        c.reply(c.t(hit.title + " பாடலை " + name + " குழுவிலிருந்து நீக்கினேன்.", "Removed " + hit.title + " from " + name + "."));
    }

    private static void play(Conversation c, Context ctx, String name, boolean shuffle) {
        whenSongsReady(ctx, () -> {
            List<MusicTrack> tracks = Playlists.tracks(ctx, name);
            if (tracks.isEmpty()) {
                c.reply(emptyMessage(c, ctx, name));
                return;
            }
            String msg = shuffle
                    ? c.t(name + " குழுவை கலந்து போடுகிறேன்.", "Shuffling the " + name + " group.")
                    : c.t(name + " குழுவை போடுகிறேன்.", "Playing the " + name + " group.");
            c.say(msg, false, () -> MusicApi.playAt(ctx, tracks, 0, shuffle, name + " group"));
        });
    }

    private static void playFrom(Conversation c, Context ctx, String song, String name) {
        whenSongsReady(ctx, () -> {
            List<MusicTrack> tracks = Playlists.tracks(ctx, name);
            MusicTrack hit = PlaylistCommands.findSong(song, tracks);
            if (hit == null) {
                c.reply(c.t(song + " " + name + " குழுவில் இல்லை.", song + " isn't in " + name + "."));
                return;
            }
            int index = PlaylistCommands.indexOf(tracks, hit);
            c.say(c.t(hit.title + " பாடலிலிருந்து போடுகிறேன்.", "Playing " + hit.title + " from the " + name + " group."), false,
                    () -> MusicApi.playAt(ctx, tracks, index, false, name + " group"));
        });
    }

    private static void show(Conversation c, Context ctx, String name) {
        whenSongsReady(ctx, () -> {
            List<MusicTrack> tracks = Playlists.tracks(ctx, name);
            if (tracks.isEmpty()) {
                c.reply(emptyMessage(c, ctx, name));
                return;
            }
            List<String> titles = new ArrayList<>();
            for (MusicTrack t : tracks.subList(0, Math.min(SHOW_LIMIT, tracks.size()))) titles.add(t.title);
            String more = tracks.size() > SHOW_LIMIT ? " and " + (tracks.size() - SHOW_LIMIT) + " more" : "";
            c.reply(c.t(name + " குழுவில் " + tracks.size() + " பாடல்கள் உள்ளன.",
                    name + " has " + tracks.size() + " song" + (tracks.size() == 1 ? "" : "s") + ". "
                            + "The first " + (tracks.size() == 1 ? "is " : "are ") + join(titles) + more + "."));
        });
    }

    // ------------------------------------------------------------------ helpers

    /** Runs {@code then} once the phone's song list has been read (it may still be loading right after start). */
    private static void whenSongsReady(Context ctx, Runnable then) {
        if (MusicLibrary.firstScanPending(ctx)) {
            MusicLibrary.afterFirstScan(ctx, then);
            return;
        }
        MusicLibrary.warm(ctx);
        then.run();
    }

    private static String emptyMessage(Conversation c, Context ctx, String name) {
        if (!MusicLibrary.hasPermission(ctx)) {
            return c.t("உங்கள் பாடல்களைப் பார்க்க ஆடியோ அனுமதி தேவை. Jarvis அமைப்புகளில் அனுமதிக்கலாம்.",
                    "I need audio access to see the songs on your phone. You can allow it in Jarvis's settings, under Grant permissions.");
        }
        return c.t(name + " குழுவில் போனில் உள்ள பாடல்கள் இல்லை.",
                name + " has no songs on your phone yet. Say add a song name to " + name + ".");
    }

    private static String join(List<String> items) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
    }
}
