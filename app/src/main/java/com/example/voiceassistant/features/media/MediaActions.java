package com.example.voiceassistant.features.media;

import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.view.KeyEvent;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.DeviceControlHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Android side of the media feature: media keys, the active media session, music apps, radio search. */
final class MediaActions {
    private static final String TAG = "MediaActions";
    /** Radio Browser mirrors; "all" resolves to whichever server is up. */
    private static final String[] RADIO_HOSTS = {
            "https://de1.api.radio-browser.info", "https://all.api.radio-browser.info"};

    private MediaActions() {}

    // ------------------------------------------------------------------ media keys

    /** Sends a media key (down + up) to whichever app owns the active media session. */
    static boolean mediaKey(Context ctx, int keyCode) {
        AudioManager am = ctx.getSystemService(AudioManager.class);
        if (am == null) return false;
        long now = SystemClock.uptimeMillis();
        // Jarvis's own headset-button session must not catch the key meant for the music app.
        com.example.voiceassistant.services.VoiceAssistantService.yieldMediaButtons();
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        return true;
    }

    /** Whether audio is coming out right now (so "pause the music" has something to pause). */
    static boolean musicPlaying(Context ctx) {
        AudioManager am = ctx.getSystemService(AudioManager.class);
        return am == null || am.isMusicActive();
    }

    /** Whether something is likely playing (or paused) in another app, for bare "next" / "pause". */
    static boolean musicAround(Context ctx) {
        AudioManager am = ctx.getSystemService(AudioManager.class);
        if (am != null && am.isMusicActive()) return true;
        return !sessions(ctx).isEmpty();
    }

    // ------------------------------------------------------------------ now playing

    static final class NowPlaying {
        final String title;
        final String artist;
        final String app;
        final boolean playing;

        NowPlaying(String title, String artist, String app, boolean playing) {
            this.title = title;
            this.artist = artist;
            this.app = app;
            this.playing = playing;
        }
    }

    static boolean canReadSessions(Context ctx) {
        return NotificationReaderService.isEnabled(ctx);
    }

    private static List<MediaController> sessions(Context ctx) {
        try {
            MediaSessionManager msm = ctx.getSystemService(MediaSessionManager.class);
            if (msm == null) return new ArrayList<>();
            List<MediaController> list = msm.getActiveSessions(new ComponentName(ctx, NotificationReaderService.class));
            List<MediaController> out = new ArrayList<>();
            if (list == null) return out;
            // Not Jarvis's own headset-button session: it plays no music.
            for (MediaController mc : list) if (!ctx.getPackageName().equals(mc.getPackageName())) out.add(mc);
            return out;
        } catch (SecurityException e) {
            // Notification access isn't granted.
            return new ArrayList<>();
        }
    }

    /** The playing (else the most recent) media session's song, or null when none has a title. */
    static NowPlaying nowPlaying(Context ctx) {
        MediaController best = null;
        for (MediaController mc : sessions(ctx)) {
            PlaybackState st = mc.getPlaybackState();
            boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
            if (mc.getMetadata() == null) continue;
            if (playing) {
                best = mc;
                break;
            }
            if (best == null) best = mc;
        }
        if (best == null) return null;
        MediaMetadata md = best.getMetadata();
        String title = first(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (title == null) return null;
        String artist = first(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        PlaybackState st = best.getPlaybackState();
        boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
        return new NowPlaying(title, artist, appLabel(ctx, best.getPackageName()), playing);
    }

    private static String first(MediaMetadata md, String... keys) {
        for (String k : keys) {
            CharSequence v = md.getText(k);
            if (v != null && v.toString().trim().length() > 0) return v.toString().trim();
        }
        return null;
    }

    private static String appLabel(Context ctx, String pkg) {
        if (pkg == null) return null;
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static boolean openNotificationAccess(Context ctx) {
        try {
            ctx.startActivity(NotificationReaderService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ music apps

    static Set<String> installedMusicApps(Context ctx) {
        Set<String> out = new HashSet<>();
        PackageManager pm = ctx.getPackageManager();
        for (String p : new String[]{PlayPlan.PKG_SPOTIFY, PlayPlan.PKG_YT_MUSIC, PlayPlan.PKG_YOUTUBE,
                PlayPlan.PKG_JIOSAAVN, PlayPlan.PKG_GAANA}) {
            if (pm.getLaunchIntentForPackage(p) != null) out.add(p);
        }
        // Keep only apps that really accept "play from search", else the fallback chain handles them.
        out.removeIf(p -> !p.equals(PlayPlan.PKG_YOUTUBE) && playIntent(p, "x").resolveActivity(pm) == null);
        return out;
    }

    private static Intent playIntent(String pkg, String query) {
        Intent i = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
        i.setPackage(pkg);
        i.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
        i.putExtra(SearchManager.QUERY, query);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** Carries out the plan; falls back to a YouTube page in the browser. */
    static boolean launch(Context ctx, PlayPlan plan) {
        try {
            if (plan.mode == PlayPlan.Mode.PLAY_FROM_SEARCH) {
                ctx.startActivity(playIntent(plan.pkg, plan.query));
                return true;
            }
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(plan.youtubeUrl()));
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (plan.pkg != null) {
                view.setPackage(plan.pkg);
                ctx.startActivity(view);
                return true;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Launch failed for " + plan.appName, e);
        }
        return DeviceControlHelper.browseUrl(ctx, plan.youtubeUrl());
    }

    // ------------------------------------------------------------------ radio directory

    /** Blocking: searches the free Radio Browser directory. Call off the main thread. */
    static List<RadioQuery.Station> findStations(RadioQuery.Plan plan, java.util.function.Predicate<String> cleartextHost) {
        List<RadioQuery.Station> raw = new ArrayList<>();
        int requests = 0;
        for (String q : plan.searches) {
            if (requests >= 3) break; // keep the wait short
            String json = null;
            for (String host : RADIO_HOSTS) {
                json = Http.get(host + "/json/stations/search?" + q + RadioQuery.SEARCH_SUFFIX);
                if (json != null) break;
            }
            requests++;
            if (json == null) {
                if (raw.isEmpty()) return null; // offline
                break;
            }
            raw.addAll(parse(json));
            if (RadioQuery.pick(raw, cleartextHost, 10).size() >= 5) break;
        }
        return RadioQuery.pick(raw, cleartextHost, 10);
    }

    static List<RadioQuery.Station> parse(String json) {
        List<RadioQuery.Station> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String url = o.optString("url_resolved", "");
                if (url.isEmpty()) url = o.optString("url", "");
                out.add(new RadioQuery.Station(o.optString("stationuuid"), o.optString("name"), url,
                        o.optString("codec"), o.optInt("hls", 0) == 1, o.optString("countrycode")));
            }
        } catch (Exception e) {
            Log.w(TAG, "Bad radio JSON", e);
        }
        return out;
    }

    /** Radio Browser asks apps to report plays so its popularity order stays useful. Off the main thread. */
    static void countClick(RadioQuery.Station st) {
        if (st == null || st.uuid.isEmpty()) return;
        new Thread(() -> Http.get(RADIO_HOSTS[0] + "/json/url/" + Http.enc(st.uuid)), "radio-click").start();
    }
}
