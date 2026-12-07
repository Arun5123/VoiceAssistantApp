package com.example.voiceassistant.features.karaoke;

import android.content.Context;
import android.net.Uri;

import com.example.voiceassistant.features.music.FxState;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;

import java.io.File;

/** Gives the player the voice-free copy when it exists; otherwise the original plays and the copy is started in the background. */
public final class KaraokeResolver implements MusicApi.SourceResolver {

    /** Installed from an app-start hook (see NEEDS-karaoke.md). */
    public static void install() {
        MusicApi.setSourceResolver(new KaraokeResolver());
    }

    @Override
    public String uriFor(Context ctx, MusicTrack track, int vocalMode) {
        if (track == null || (vocalMode != FxState.VOCAL_QUICK_KARAOKE && vocalMode != FxState.VOCAL_AI_KARAOKE)) return null;
        try {
            File f = new File(KaraokeStore.copies(ctx), KaraokeCache.fileName(track.key(), track.durationMs, vocalMode));
            if (f.isFile() && f.length() > 44) {
                f.setLastModified(System.currentTimeMillis());
                return Uri.fromFile(f).toString();
            }
            if (vocalMode == FxState.VOCAL_AI_KARAOKE && (KaraokeEngines.get() == null || !KaraokeStore.modelReady(ctx))) {
                return null;
            }
            KaraokeJobs.request(ctx, track, vocalMode);
        } catch (RuntimeException e) {
            // never break playback
        }
        return null;
    }
}
