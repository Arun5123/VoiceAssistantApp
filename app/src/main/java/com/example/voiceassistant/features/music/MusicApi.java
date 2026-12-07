package com.example.voiceassistant.features.music;

import android.content.Context;

import java.util.List;

/**
 * The one door other packages use to drive Jarvis's own music player (batch 18 contract).
 * The player UI (features/musicui), play groups (features/playlists) and karaoke (features/karaoke) call only this.
 * Owner: the "engine" agent fills in the bodies; signatures are fixed by the lead. All calls are main-thread safe
 * and never throw; listeners are called on the main thread.
 */
public final class MusicApi {
    private MusicApi() {
    }

    /** Called on the main thread whenever the song, queue, play state, position jump or effects change. */
    public interface Listener {
        void onMusicChanged();
    }

    /**
     * Gives a different file to play for a song (karaoke: the voice-free copy), or null to play the original.
     * Called on the main thread just before a song starts; must be quick (no decoding here).
     */
    public interface SourceResolver {
        String uriFor(Context ctx, MusicTrack track, int vocalMode);
    }

    /** Plays the list starting at {@code index}; {@code label} is a spoken/visible name ("Workout group", "All songs"). */
    public static void playAt(Context ctx, List<MusicTrack> queue, int index, boolean shuffle, String label) {
        MusicPlayer.get().playAt(ctx, queue, index, shuffle, label);
    }

    public static void pause() {
        MusicPlayer.get().pause();
    }

    public static void resume(Context ctx) {
        MusicPlayer.get().resume();
    }

    /** Next ({@code true}) or previous ({@code false}) song. */
    public static void skip(Context ctx, boolean forward) {
        MusicPlayer.get().next(forward);
    }

    public static void stop(Context ctx) {
        MusicPlayer.get().stop();
    }

    public static void seekTo(long ms) {
        MusicPlayer.get().seekTo(ms);
    }

    public static boolean isPlaying() {
        return MusicPlayer.get().status() == MusicPlayer.Status.PLAYING;
    }

    /** The song playing or paused now, or null. */
    public static MusicTrack current() {
        return MusicPlayer.get().current();
    }

    public static List<MusicTrack> queue() {
        return MusicPlayer.get().queue();
    }

    public static int queueIndex() {
        return MusicPlayer.get().queueIndex();
    }

    public static String label() {
        return MusicPlayer.get().label();
    }

    public static long positionMs() {
        return MusicPlayer.get().position();
    }

    public static long durationMs() {
        return MusicPlayer.get().duration();
    }

    /** Audio session of the playing song, for a Visualizer; 0 when nothing plays. */
    public static int audioSessionId() {
        return MusicPlayer.get().audioSessionId();
    }

    public static boolean shuffle() {
        return MusicPlayer.get().shuffle();
    }

    public static void setShuffle(boolean on) {
        MusicPlayer.get().setShuffle(on);
    }

    /** {@link FxState#REPEAT_OFF}, {@link FxState#REPEAT_ALL} or {@link FxState#REPEAT_ONE}. */
    public static int repeat() {
        return MusicPlayer.get().repeat();
    }

    public static void setRepeat(int mode) {
        MusicPlayer.get().setRepeat(mode);
    }

    /** Current effect settings (saved across restarts). */
    public static FxState fx(Context ctx) {
        return MusicPlayer.get().fx(ctx);
    }

    /** Saves and applies effect settings to the playing song at once (a vocal-mode change restarts the song at the same spot). */
    public static void setFx(Context ctx, FxState fx) {
        MusicPlayer.get().setFx(ctx, fx);
    }

    /** Centre frequencies (Hz) of the phone's equalizer bands; empty when the phone has no equalizer. */
    public static int[] eqBandsHz() {
        return MusicFx.bandsHz();
    }

    /** Lowest and highest band level in millibels, e.g. {-1500, 1500}. */
    public static int[] eqRangeMb() {
        return MusicFx.rangeMb();
    }

    public static void addListener(Listener l) {
        MusicPlayer.get().addListener(l);
    }

    public static void removeListener(Listener l) {
        MusicPlayer.get().removeListener(l);
    }

    /** Karaoke installs one resolver at app start; null removes it. */
    public static void setSourceResolver(SourceResolver r) {
        MusicPlayer.get().setResolver(r);
    }

    /** True once karaoke has installed its resolver. */
    public static boolean hasSourceResolver() {
        return MusicPlayer.get().hasResolver();
    }

    /** All songs on the phone (cached MediaStore scan; may be empty before the first scan finishes). */
    public static List<MusicTrack> library(Context ctx) {
        return MusicLibrary.snapshot();
    }
}
