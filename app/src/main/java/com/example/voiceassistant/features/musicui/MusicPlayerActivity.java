package com.example.voiceassistant.features.musicui;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.voiceassistant.features.hudkit.HudBackdrop;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.ReactorRing;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicLibrary;

/**
 * Jarvis's own music player screen: Now Playing, Songs, Artists, Albums and Groups tabs plus the Sound panel. It uses only
 * {@link MusicApi} and the play groups; the seek bar and spectrum are polled about four times a second, only while the screen is shown.
 */
public class MusicPlayerActivity extends Activity {
    private static final String TAG = "MusicPlayerUi";
    static final String EXTRA_TAB = "tab";
    static final String EXTRA_SOUND = "sound";
    static final int TAB_NOW = 0;
    static final int TAB_SONGS = 1;
    static final int TAB_ARTISTS = 2;
    static final int TAB_ALBUMS = 3;
    static final int TAB_GROUPS = 4;
    private static final int REQ_AUDIO = 0x4D55;
    private static final long POLL_MS = 250;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final String[] tabNames = {"Now", "Songs", "Artists", "Albums", "Groups"};
    private final TextView[] tabViews = new TextView[5];
    private final View[] panes = new View[5];
    private NowPlayingPane now;
    private LibraryPane songs;
    private LibraryPane artists;
    private LibraryPane albums;
    private GroupsPane groups;
    private SoundPanel sound;
    private int tab = TAB_NOW;
    private boolean resumed;

    private final MusicApi.Listener listener = () -> refreshCurrent();
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            if (tab == TAB_NOW && now != null) now.tick();
            main.postDelayed(this, POLL_MS);
        }
    };

    /** An intent to open the screen on a tab, optionally with the Sound panel up. */
    public static Intent intent(Context c, int tab, boolean sound) {
        return new Intent(c, MusicPlayerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_TAB, tab).putExtra(EXTRA_SOUND, sound);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            setContentView(build());
            apply(getIntent());
        } catch (RuntimeException e) {
            Log.e(TAG, "music screen failed", e);
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        apply(i);
    }

    private void apply(Intent i) {
        int t = i == null ? TAB_NOW : i.getIntExtra(EXTRA_TAB, TAB_NOW);
        show(Math.max(0, Math.min(4, t)));
        if (i != null && i.getBooleanExtra(EXTRA_SOUND, false)) showSound(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        MusicLibrary.warm(this);
        MusicApi.addListener(listener);
        refreshCurrent();
        if (sound != null && sound.view().getVisibility() == View.VISIBLE) sound.refresh();
        main.post(poll);
    }

    @Override
    protected void onPause() {
        resumed = false;
        main.removeCallbacks(poll);
        MusicApi.removeListener(listener);
        if (now != null) now.release();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (sound != null && sound.view().getVisibility() == View.VISIBLE) showSound(false);
        else super.onBackPressed();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_AUDIO) return;
        MusicLibrary.warm(this);
        // The scan runs in the background: look again a few times so the lists fill without a tap.
        for (int i = 1; i <= 3; i++) main.postDelayed(this::refreshCurrent, 1200L * i);
        refreshCurrent();
    }

    private void askAudio() {
        try {
            String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
            requestPermissions(new String[] {p}, REQ_AUDIO);
        } catch (RuntimeException e) {
            Log.w(TAG, "permission ask: " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ building

    private View build() {
        Context c = this;
        float density = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new HudBackdrop(density));
        MusicUi.insets(root);

        LinearLayout col = MusicUi.column(c);
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = MusicUi.row(c);
        top.setPadding(MusicUi.dp(c, 14), MusicUi.dp(c, 8), MusicUi.dp(c, 14), MusicUi.dp(c, 4));
        ReactorRing mark = new ReactorRing(c);
        mark.setCore(true);
        top.addView(mark, new LinearLayout.LayoutParams(MusicUi.dp(c, 40), MusicUi.dp(c, 40)));
        TextView title = MusicUi.text(c, "MUSIC", 20, HudKit.TEXT);
        title.setLetterSpacing(0.2f);
        title.setPadding(MusicUi.dp(c, 10), 0, 0, 0);
        top.addView(title, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(top, MusicUi.wrap());

        LinearLayout tabs = MusicUi.row(c);
        tabs.setPadding(MusicUi.dp(c, 8), 0, MusicUi.dp(c, 8), MusicUi.dp(c, 4));
        for (int i = 0; i < tabViews.length; i++) {
            final int at = i;
            TextView t = MusicUi.button(c, tabNames[i], false);
            t.setTextSize(13);
            t.setPadding(MusicUi.dp(c, 2), 0, MusicUi.dp(c, 2), 0);
            t.setOnClickListener(v -> show(at));
            tabViews[i] = t;
            LinearLayout.LayoutParams p = MusicUi.lp(0, MusicUi.dp(c, 40), 1f);
            p.setMargins(MusicUi.dp(c, 2), 0, MusicUi.dp(c, 2), 0);
            tabs.addView(t, p);
        }
        col.addView(tabs, MusicUi.wrap());

        FrameLayout body = new FrameLayout(c);
        col.addView(body, MusicUi.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        now = new NowPlayingPane(c, () -> showSound(true));
        songs = new LibraryPane(c, LibraryPane.SONGS, this::askAudio);
        artists = new LibraryPane(c, LibraryPane.ARTISTS, this::askAudio);
        albums = new LibraryPane(c, LibraryPane.ALBUMS, this::askAudio);
        groups = new GroupsPane(c);
        panes[TAB_NOW] = now.view();
        panes[TAB_SONGS] = songs.view();
        panes[TAB_ARTISTS] = artists.view();
        panes[TAB_ALBUMS] = albums.view();
        panes[TAB_GROUPS] = groups.view();
        for (View p : panes) body.addView(p, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        sound = new SoundPanel(c, () -> showSound(false));
        sound.view().setVisibility(View.GONE);
        root.addView(sound.view(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.TOP));
        return root;
    }

    private void showSound(boolean on) {
        if (sound == null) return;
        if (on) sound.refresh();
        sound.view().setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void show(int t) {
        tab = t;
        for (int i = 0; i < panes.length; i++) {
            panes[i].setVisibility(i == t ? View.VISIBLE : View.GONE);
            MusicUi.setLit(tabViews[i], i == t);
        }
        refreshCurrent();
    }

    private void refreshCurrent() {
        try {
            switch (tab) {
                case TAB_NOW:
                    now.refresh();
                    break;
                case TAB_SONGS:
                    songs.refresh();
                    break;
                case TAB_ARTISTS:
                    artists.refresh();
                    break;
                case TAB_ALBUMS:
                    albums.refresh();
                    break;
                default:
                    groups.refresh();
                    break;
            }
            if (sound != null && sound.view().getVisibility() == View.VISIBLE) sound.refresh();
        } catch (RuntimeException e) {
            Log.w(TAG, "refresh failed", e);
        }
    }
}
