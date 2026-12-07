package com.example.voiceassistant.features.music;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Framework MediaSession so lock-screen, headset and Bluetooth buttons reach the player and show the song. Main thread. */
final class MusicSession {
    private static final String TAG = "MusicSession";
    private MediaSession session;

    /** Updates (and creates on first use) the session for the current state; null track = release it. */
    void update(Context ctx, MusicPlayer.Status status, MusicTrack track, long positionMs, float speed) {
        if (ctx == null) return;
        if (status == MusicPlayer.Status.IDLE || track == null) {
            release();
            return;
        }
        try {
            if (session == null) {
                session = new MediaSession(ctx, "JarvisMusic");
                session.setCallback(new MediaSession.Callback() {
                    @Override
                    public void onPlay() {
                        MusicPlayer.get().resume();
                    }

                    @Override
                    public void onPause() {
                        MusicPlayer.get().pause();
                    }

                    @Override
                    public void onSkipToNext() {
                        MusicPlayer.get().next(true);
                    }

                    @Override
                    public void onSkipToPrevious() {
                        MusicPlayer.get().next(false);
                    }

                    @Override
                    public void onStop() {
                        MusicPlayer.get().stop();
                    }

                    @Override
                    public void onSeekTo(long pos) {
                        MusicPlayer.get().seekTo(pos);
                    }
                }, new Handler(Looper.getMainLooper()));
                session.setActive(true);
            }
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, track.durationMs)
                    .build());
            boolean playing = status == MusicPlayer.Status.PLAYING;
            long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                    | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SEEK_TO;
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, positionMs,
                            playing ? speed : 0f)
                    .build());
        } catch (RuntimeException e) {
            Log.w(TAG, "MediaSession update failed", e);
        }
    }

    void release() {
        if (session == null) return;
        try {
            session.setActive(false);
            session.release();
        } catch (RuntimeException ignored) {
            // Already released.
        }
        session = null;
    }
}
