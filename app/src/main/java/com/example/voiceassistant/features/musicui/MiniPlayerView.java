package com.example.voiceassistant.features.musicui;

import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.voiceassistant.features.hudkit.HudFrame;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;

/**
 * A slim player bar for the main screen: song and artist, play/pause and next. Tapping it opens the full player. It is hidden
 * while nothing is queued, and listens to {@link MusicApi} only while it is attached to a window.
 */
public final class MiniPlayerView extends LinearLayout {
    private final TextView song;
    private final TextView play;
    private final MusicApi.Listener listener = this::update;

    public MiniPlayerView(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackground(MusicUi.frame(c, HudFrame.Shape.PANEL, HudKit.CYAN, HudFrame.Style.OUTLINE));
        setPadding(MusicUi.dp(c, 12), MusicUi.dp(c, 4), MusicUi.dp(c, 6), MusicUi.dp(c, 4));
        setClickable(true);
        setContentDescription("Open music player");
        song = MusicUi.text(c, "", 14, HudKit.TEXT);
        song.setSingleLine(true);
        song.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        song.setSelected(true);
        addView(song, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        play = MusicUi.button(c, "Play", false);
        play.setTextSize(13);
        play.setOnClickListener(v -> {
            if (MusicApi.isPlaying()) MusicApi.pause();
            else MusicApi.resume(getContext());
        });
        TextView next = MusicUi.button(c, "Next", false);
        next.setTextSize(13);
        next.setOnClickListener(v -> MusicApi.skip(getContext(), true));
        addView(play, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MusicUi.dp(c, 40)));
        addView(next, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MusicUi.dp(c, 40)));
        setOnClickListener(v -> {
            try {
                getContext().startActivity(MusicPlayerActivity.intent(getContext(), MusicPlayerActivity.TAB_NOW, false));
            } catch (RuntimeException ignored) {
                // no screen to open: the bar just does nothing
            }
        });
        setVisibility(GONE);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        MusicApi.addListener(listener);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        MusicApi.removeListener(listener);
        super.onDetachedFromWindow();
    }

    /** Refreshes the text and visibility; also callable by the host when the screen comes back. */
    public void update() {
        MusicTrack t = MusicApi.current();
        setVisibility(t == null ? GONE : VISIBLE);
        if (t == null) return;
        song.setText(MusicUiLogic.songLine(t));
        play.setText(MusicApi.isPlaying() ? "Pause" : "Play");
    }
}
