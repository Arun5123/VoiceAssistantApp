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
import com.example.voiceassistant.features.music.FxPresets;
import com.example.voiceassistant.features.music.FxState;
import com.example.voiceassistant.features.music.MusicApi;

/** The Sound panel: presets, equalizer, bass, surround, loudness, vocal boost, pitch, speed and vocal mode (karaoke). */
final class SoundPanel {
    private interface Apply {
        FxState to(FxState fx, int progress);
    }

    private interface Show {
        int progress(FxState fx);

        String label(FxState fx, int progress);
    }

    private final Context ctx;
    private final ScrollView view;
    private final LinearLayout col;
    private final TextView[] presetChips = new TextView[MusicUiLogic.PRESETS.length];
    private final TextView[] vocalChips = new TextView[3];
    private final LinearLayout eqBox;
    private final TextView boost;
    private final TextView karaokeNote;
    private final Slider bass;
    private final Slider surround;
    private final Slider loud;
    private final Slider pitch;
    private final Slider speed;
    private Slider[] bands = new Slider[0];
    private int builtBands = -1;
    private boolean binding;

    SoundPanel(Context c, Runnable close) {
        ctx = c;
        view = new ScrollView(c);
        view.setBackgroundColor(HudKit.withAlpha(HudKit.BG_BOTTOM, 255));
        col = MusicUi.column(c);
        col.setPadding(MusicUi.dp(c, 16), MusicUi.dp(c, 12), MusicUi.dp(c, 16), MusicUi.dp(c, 24));
        view.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.setClickable(true);

        LinearLayout head = MusicUi.row(c);
        TextView h = MusicUi.text(c, "SOUND", 18, HudKit.CYAN);
        h.setLetterSpacing(0.15f);
        head.addView(h, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView done = MusicUi.button(c, "Done", true);
        done.setOnClickListener(v -> close.run());
        head.addView(done, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MusicUi.dp(c, 44)));
        col.addView(head, MusicUi.wrap());

        section("Preset");
        LinearLayout r1 = MusicUi.row(c);
        LinearLayout r2 = MusicUi.row(c);
        for (int i = 0; i < presetChips.length; i++) {
            final String name = MusicUiLogic.PRESETS[i];
            TextView chip = MusicUi.button(c, name.substring(0, 1).toUpperCase() + name.substring(1), false);
            chip.setTextSize(13);
            chip.setOnClickListener(v -> choosePreset(name));
            presetChips[i] = chip;
            (i < 4 ? r1 : r2).addView(chip, chipParams());
        }
        col.addView(r1, MusicUi.wrap());
        col.addView(r2, MusicUi.wrap());

        section("Equalizer");
        eqBox = MusicUi.column(c);
        col.addView(eqBox, MusicUi.wrap());

        section("Effects");
        bass = slider("Bass", 0, 1000, 50, (fx, p) -> fx.withBass(p * 50), fx -> fx.bass / 50, (fx, p) -> (p * 50 / 10) + "%");
        surround = slider("Surround", 0, 1000, 50, (fx, p) -> fx.withVirtualizer(p * 50), fx -> fx.virtualizer / 50,
                (fx, p) -> (p * 50 / 10) + "%");
        loud = slider("Loudness", 0, 1500, 100, (fx, p) -> fx.withLoudness(p * 100), fx -> fx.loudnessMb / 100,
                (fx, p) -> "+" + p + " dB");
        boost = MusicUi.button(c, "Vocal boost: off", false);
        boost.setOnClickListener(v -> change((fx, p) -> fx.withVocalBoost(!fx.vocalBoost), 0));
        LinearLayout.LayoutParams bp = MusicUi.wrap();
        bp.topMargin = MusicUi.dp(c, 8);
        col.addView(boost, bp);

        section("Key and speed");
        pitch = slider("Pitch", MusicUiLogic.PITCH_LO, MusicUiLogic.PITCH_HI, MusicUiLogic.PITCH_STEP,
                (fx, p) -> fx.withPitch(MusicUiLogic.fromProgress(p, MusicUiLogic.PITCH_LO, MusicUiLogic.PITCH_HI, MusicUiLogic.PITCH_STEP)),
                fx -> MusicUiLogic.toProgress(fx.pitchSemitones, MusicUiLogic.PITCH_LO, MusicUiLogic.PITCH_HI, MusicUiLogic.PITCH_STEP),
                (fx, p) -> MusicUiLogic.pitchLabel(MusicUiLogic.fromProgress(p, MusicUiLogic.PITCH_LO, MusicUiLogic.PITCH_HI,
                        MusicUiLogic.PITCH_STEP)));
        speed = slider("Speed", MusicUiLogic.SPEED_LO, MusicUiLogic.SPEED_HI, MusicUiLogic.SPEED_STEP,
                (fx, p) -> fx.withSpeed(MusicUiLogic.fromProgress(p, MusicUiLogic.SPEED_LO, MusicUiLogic.SPEED_HI, MusicUiLogic.SPEED_STEP)),
                fx -> MusicUiLogic.toProgress(fx.speed, MusicUiLogic.SPEED_LO, MusicUiLogic.SPEED_HI, MusicUiLogic.SPEED_STEP),
                (fx, p) -> MusicUiLogic.speedLabel(MusicUiLogic.fromProgress(p, MusicUiLogic.SPEED_LO, MusicUiLogic.SPEED_HI,
                        MusicUiLogic.SPEED_STEP)));
        TextView reset = MusicUi.button(c, "Reset pitch and speed", false);
        reset.setOnClickListener(v -> change((fx, p) -> fx.withPitch(0f).withSpeed(1.0f), 0));
        col.addView(reset, bp);

        section("Vocal");
        LinearLayout vr = MusicUi.row(c);
        String[] vn = {"Normal", "Quick karaoke", "AI karaoke"};
        for (int i = 0; i < vocalChips.length; i++) {
            final int mode = i;
            TextView chip = MusicUi.button(c, vn[i], false);
            chip.setTextSize(13);
            chip.setOnClickListener(v -> change((fx, p) -> fx.withVocalMode(mode), 0));
            vocalChips[i] = chip;
            vr.addView(chip, chipParams());
        }
        col.addView(vr, MusicUi.wrap());
        karaokeNote = MusicUi.text(c, "", 12, HudKit.AMBER);
        karaokeNote.setPadding(0, MusicUi.dp(c, 6), 0, 0);
        col.addView(karaokeNote, MusicUi.wrap());
    }

    View view() {
        return view;
    }

    private LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams p = MusicUi.lp(0, MusicUi.dp(ctx, 44), 1f);
        p.setMargins(MusicUi.dp(ctx, 2), MusicUi.dp(ctx, 2), MusicUi.dp(ctx, 2), MusicUi.dp(ctx, 2));
        return p;
    }

    private void section(String name) {
        TextView t = MusicUi.text(ctx, name.toUpperCase(), 12, HudKit.CYAN);
        t.setLetterSpacing(0.15f);
        t.setPadding(0, MusicUi.dp(ctx, 16), 0, MusicUi.dp(ctx, 4));
        col.addView(t, MusicUi.wrap());
    }

    // ------------------------------------------------------------------ sliders

    private final class Slider {
        final TextView label;
        final SeekBar bar;
        final String name;
        Apply apply;
        Show show;

        Slider(String name, int max) {
            this.name = name;
            label = MusicUi.text(ctx, name, 14, HudKit.TEXT);
            bar = MusicUi.seek(ctx, max);
        }

        void bind(FxState fx) {
            int p = show.progress(fx);
            bar.setProgress(p);
            label.setText(name + ": " + show.label(fx, p));
        }
    }

    private interface Prog {
        int of(FxState fx);
    }

    private interface Lab {
        String of(FxState fx, int progress);
    }

    private static Show show(Prog p, Lab l) {
        return new Show() {
            @Override
            public int progress(FxState fx) {
                return p.of(fx);
            }

            @Override
            public String label(FxState fx, int progress) {
                return l.of(fx, progress);
            }
        };
    }

    private Slider slider(String name, float lo, float hi, float step, Apply apply, Prog prog, Lab lab) {
        return addSlider(col, new Slider(name, MusicUiLogic.steps(lo, hi, step)), apply, show(prog, lab));
    }

    private Slider slider(String name, int lo, int hi, int step, Apply apply, Prog prog, Lab lab) {
        return addSlider(col, new Slider(name, (hi - lo) / step), apply, show(prog, lab));
    }

    private Slider addSlider(LinearLayout into, final Slider s, Apply apply, Show show) {
        s.apply = apply;
        s.show = show;
        s.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int p, boolean fromUser) {
                if (fromUser && !binding) s.label.setText(s.name + ": " + s.show.label(MusicApi.fx(ctx), p));
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
                if (!binding) change(s.apply, b.getProgress());
            }
        });
        into.addView(s.label, MusicUi.wrap());
        into.addView(s.bar, MusicUi.wrap());
        return s;
    }

    private void change(Apply a, int progress) {
        try {
            MusicApi.setFx(ctx, a.to(MusicApi.fx(ctx), progress));
        } catch (RuntimeException ignored) {
            // the engine never throws; this only guards a bad slider value
        }
        refresh();
    }

    private void choosePreset(String name) {
        FxState fx = MusicApi.fx(ctx);
        int[] hz = MusicApi.eqBandsHz();
        int[] range = MusicApi.eqRangeMb();
        // Same table the voice commands use (engine's FxPresets), so a preset sounds the same by tap or by voice.
        int[] b = "custom".equals(name) ? MusicUiLogic.fitBands(fx.bandsMb, hz.length)
                : FxPresets.levels(name, hz, range[0], range[1], false);
        MusicApi.setFx(ctx, fx.withPreset(name, b));
        refresh();
    }

    private void buildBands() {
        int[] hz = MusicApi.eqBandsHz();
        if (hz.length == builtBands) return;
        builtBands = hz.length;
        eqBox.removeAllViews();
        bands = new Slider[hz.length];
        final int[] range = MusicApi.eqRangeMb();
        final int steps = Math.max(1, Math.round((range[1] - range[0]) / MusicUiLogic.BAND_STEP_MB));
        for (int i = 0; i < hz.length; i++) {
            final int band = i;
            final String name = MusicUiLogic.hzLabel(hz[i]);
            Slider s = new Slider(name, steps);
            addSlider(eqBox, s, (fx, p) -> {
                int[] now = MusicUiLogic.fitBands(fx.bandsMb, MusicApi.eqBandsHz().length);
                now[band] = range[0] + Math.round(p * MusicUiLogic.BAND_STEP_MB);
                return fx.withPreset("custom", now);
            }, new Show() {
                @Override
                public int progress(FxState fx) {
                    int[] now = MusicUiLogic.fitBands(fx.bandsMb, MusicApi.eqBandsHz().length);
                    return Math.max(0, Math.min(steps, Math.round((now[band] - range[0]) / MusicUiLogic.BAND_STEP_MB)));
                }

                @Override
                public String label(FxState fx, int p) {
                    return MusicUiLogic.dbLabel(range[0] + Math.round(p * MusicUiLogic.BAND_STEP_MB));
                }
            });
            bands[i] = s;
        }
        eqBox.setVisibility(hz.length == 0 ? View.GONE : View.VISIBLE);
    }

    /** Shows the current settings in every control. */
    void refresh() {
        binding = true;
        try {
            buildBands();
            FxState fx = MusicApi.fx(ctx);
            for (int i = 0; i < presetChips.length; i++) MusicUi.setLit(presetChips[i], MusicUiLogic.PRESETS[i].equals(fx.preset));
            for (Slider s : bands) s.bind(fx);
            bass.bind(fx);
            surround.bind(fx);
            loud.bind(fx);
            pitch.bind(fx);
            speed.bind(fx);
            boost.setText(fx.vocalBoost ? "Vocal boost: on" : "Vocal boost: off");
            MusicUi.setLit(boost, fx.vocalBoost);
            for (int i = 0; i < vocalChips.length; i++) MusicUi.setLit(vocalChips[i], fx.vocalMode == i);
            karaokeNote.setText(fx.vocalMode == FxState.VOCAL_AI_KARAOKE
                    ? "AI karaoke: the first time for each song takes a minute or two. Later plays are instant."
                    : fx.vocalMode == FxState.VOCAL_QUICK_KARAOKE ? "Quick karaoke: removes the centre voice. Rough but instant." : "");
            karaokeNote.setGravity(Gravity.START);
        } finally {
            binding = false;
        }
    }
}
