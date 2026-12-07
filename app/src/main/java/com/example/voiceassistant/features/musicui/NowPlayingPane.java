package com.example.voiceassistant.features.musicui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.music.FxState;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;

import java.util.List;

/** The Now Playing tab: ring with live spectrum, title, seek bar, controls and the queue. */
final class NowPlayingPane {
    private static final int SEEK_MAX = 1000;
    private static final int QUEUE_ROWS = 40;

    private final Context ctx;
    private final ScrollView view;
    private final VisualizerRing ring;
    private final TextView title;
    private final TextView artist;
    private final TextView label;
    private final SeekBar seek;
    private final TextView posText;
    private final TextView durText;
    private final TextView play;
    private final TextView shuffle;
    private final TextView repeat;
    private final LinearLayout queueBox;
    private boolean dragging;
    private List<MusicTrack> shownQueue;
    private int shownIndex = -2;

    NowPlayingPane(Context c, Runnable openSound) {
        ctx = c;
        view = new ScrollView(c);
        LinearLayout col = MusicUi.column(c);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(MusicUi.dp(c, 16), MusicUi.dp(c, 8), MusicUi.dp(c, 16), MusicUi.dp(c, 16));
        view.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ring = new VisualizerRing(c);
        ring.setAccent(HudKit.CYAN);
        col.addView(ring, new LinearLayout.LayoutParams(MusicUi.dp(c, 250), MusicUi.dp(c, 250)));

        title = MusicUi.text(c, "", 22, HudKit.TEXT);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        title.setSelected(true);
        artist = MusicUi.text(c, "", 15, HudKit.CYAN);
        artist.setGravity(Gravity.CENTER);
        artist.setSingleLine(true);
        label = MusicUi.text(c, "", 12, HudKit.TEXT_DIM);
        label.setGravity(Gravity.CENTER);
        col.addView(title, MusicUi.wrap());
        col.addView(artist, MusicUi.wrap());
        col.addView(label, MusicUi.wrap());

        seek = MusicUi.seek(c, SEEK_MAX);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) posText.setText(MusicUiLogic.time(MusicUiLogic.seekMs(p, SEEK_MAX, MusicApi.durationMs())));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                MusicApi.seekTo(MusicUiLogic.seekMs(s.getProgress(), SEEK_MAX, MusicApi.durationMs()));
            }
        });
        LinearLayout.LayoutParams sp = MusicUi.wrap();
        sp.topMargin = MusicUi.dp(c, 10);
        col.addView(seek, sp);
        LinearLayout times = MusicUi.row(c);
        posText = MusicUi.text(c, "0:00", 12, HudKit.TEXT_DIM);
        durText = MusicUi.text(c, "0:00", 12, HudKit.TEXT_DIM);
        durText.setGravity(Gravity.END);
        times.addView(posText, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        times.addView(durText, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(times, MusicUi.wrap());

        LinearLayout controls = MusicUi.row(c);
        controls.setGravity(Gravity.CENTER);
        shuffle = control("Shuffle", false);
        TextView prev = control("Prev", false);
        play = control("Play", true);
        TextView next = control("Next", false);
        repeat = control("Repeat", false);
        shuffle.setOnClickListener(v -> MusicApi.setShuffle(!MusicApi.shuffle()));
        prev.setOnClickListener(v -> MusicApi.skip(ctx, false));
        play.setOnClickListener(v -> {
            if (MusicApi.isPlaying()) MusicApi.pause();
            else MusicApi.resume(ctx);
        });
        next.setOnClickListener(v -> MusicApi.skip(ctx, true));
        repeat.setOnClickListener(v -> MusicApi.setRepeat(MusicUiLogic.nextRepeat(MusicApi.repeat())));
        for (TextView t : new TextView[] {shuffle, prev, play, next, repeat}) {
            LinearLayout.LayoutParams p = MusicUi.lp(0, MusicUi.dp(c, 48), 1f);
            p.leftMargin = MusicUi.dp(c, 3);
            p.rightMargin = MusicUi.dp(c, 3);
            controls.addView(t, p);
        }
        LinearLayout.LayoutParams cp = MusicUi.wrap();
        cp.topMargin = MusicUi.dp(c, 8);
        col.addView(controls, cp);

        TextView sound = MusicUi.button(c, "Sound", false);
        sound.setContentDescription("Sound settings");
        sound.setOnClickListener(v -> openSound.run());
        LinearLayout.LayoutParams sdp = MusicUi.wrap();
        sdp.topMargin = MusicUi.dp(c, 8);
        col.addView(sound, sdp);

        TextView qh = MusicUi.text(c, "UP NEXT", 12, HudKit.CYAN);
        qh.setLetterSpacing(0.15f);
        LinearLayout.LayoutParams qp = MusicUi.wrap();
        qp.topMargin = MusicUi.dp(c, 16);
        col.addView(qh, qp);
        queueBox = MusicUi.column(c);
        col.addView(queueBox, MusicUi.wrap());
    }

    private TextView control(String text, boolean lit) {
        TextView t = MusicUi.button(ctx, text, lit);
        t.setTextSize(13);
        t.setPadding(MusicUi.dp(ctx, 4), 0, MusicUi.dp(ctx, 4), 0);
        return t;
    }

    View view() {
        return view;
    }

    /** Light refresh (about 4 times a second): position, play state, spectrum. */
    void tick() {
        long dur = MusicApi.durationMs();
        long pos = MusicApi.positionMs();
        if (!dragging) {
            seek.setProgress(MusicUiLogic.seekProgress(pos, dur, SEEK_MAX));
            posText.setText(MusicUiLogic.time(pos));
        }
        durText.setText(MusicUiLogic.time(dur));
        ring.follow(MusicApi.audioSessionId(), MusicApi.isPlaying());
    }

    /** Full refresh when the song, queue or modes changed. */
    void refresh() {
        MusicTrack t = MusicApi.current();
        title.setText(t == null ? "Nothing playing" : t.title);
        artist.setText(t == null ? "Ask me to play something, or pick a song" : t.artist);
        List<MusicTrack> q = MusicApi.queue();
        int idx = MusicApi.queueIndex();
        label.setText(MusicUiLogic.queueLine(MusicApi.label(), idx, q.size()));
        boolean playing = MusicApi.isPlaying();
        play.setText(playing ? "Pause" : "Play");
        MusicUi.setLit(shuffle, MusicApi.shuffle());
        int rep = MusicApi.repeat();
        repeat.setText(rep == FxState.REPEAT_ONE ? "Repeat 1" : "Repeat");
        MusicUi.setLit(repeat, rep != FxState.REPEAT_OFF);
        tick();
        if (idx != shownIndex || !MusicUiLogic.sameKeys(q, shownQueue)) {
            shownIndex = idx;
            shownQueue = q;
            buildQueue(q, idx);
        }
    }

    private void buildQueue(List<MusicTrack> q, int idx) {
        queueBox.removeAllViews();
        int[] w = MusicUiLogic.queueWindow(q.size(), idx, QUEUE_ROWS);
        for (int i = w[0]; i < w[1]; i++) {
            final int at = i;
            MusicTrack t = q.get(i);
            TextView row = MusicUi.text(ctx, MusicUiLogic.songLine(t), 15, i == idx ? HudKit.CYAN : HudKit.TEXT);
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(MusicUi.dp(ctx, 44));
            row.setClickable(true);
            row.setOnClickListener(v -> MusicApi.playAt(ctx, MusicApi.queue(), at, MusicApi.shuffle(), MusicApi.label()));
            queueBox.addView(row, MusicUi.wrap());
        }
    }

    void release() {
        ring.release();
    }
}
