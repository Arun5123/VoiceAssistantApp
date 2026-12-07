package com.example.voiceassistant.features.music;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.media.RadioPlayer;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Random;

/**
 * Songs on the phone by mood, title or artist, with next / pause / stop / what's playing; YouTube and
 * YouTube Music searches when asked or when nothing on the phone matches. Early pass, so its
 * "play a happy song" beats the media feature's "play ... song" rule. Radio always wins.
 */
public class MusicFeature implements Feature {
    static final String PKG_YOUTUBE = "com.google.android.youtube";
    static final String PKG_YT_MUSIC = "com.google.android.apps.youtube.music";

    private final Random random = new Random();

    public MusicFeature() {
        MusicLibrary.warm(ApplicationClass.getAppContext());
    }

    @Override
    public String id() {
        return "music";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        if (RadioPlayer.isActive()) return false;
        if (FxCommands.parse(command, MusicPlayer.isActive()) != null) return true;
        MusicCommands.Parsed p = MusicCommands.parse(command, MusicPlayer.isActive());
        if (p == null) return false;
        if (!isPlayRequest(p.kind)) return true;
        Context ctx = ApplicationClass.getAppContext();
        MusicLibrary.warm(ctx);
        MusicPlan plan = MusicPlan.decide(p, MusicLibrary.snapshot(), MusicTagStore.load(ctx));
        return plan.mode != MusicPlan.Mode.DEFER;
    }

    private static boolean isPlayRequest(MusicCommands.Kind k) {
        return k == MusicCommands.Kind.PLAY_MOOD || k == MusicCommands.Kind.PLAY_TRACK || k == MusicCommands.Kind.PLAY_YOUTUBE
                || k == MusicCommands.Kind.PLAY_ALL;
    }

    @Override
    public void handle(Conversation c, String command) {
        FxCommands.Parsed fxCmd = FxCommands.parse(command, MusicPlayer.isActive());
        if (fxCmd != null) {
            handleFx(c, fxCmd);
            return;
        }
        MusicCommands.Parsed p = MusicCommands.parse(command, MusicPlayer.isActive());
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (p.kind) {
            case NOW_PLAYING:
                nowPlaying(c);
                return;
            case PAUSE:
                pause(c);
                return;
            case RESUME:
                resume(c);
                return;
            case STOP:
                stop(c);
                return;
            case NEXT:
            case PREVIOUS:
                step(c, p.kind == MusicCommands.Kind.NEXT);
                return;
            case TAG:
                tag(c, p);
                return;
            default:
                play(c, p);
        }
    }

    // ------------------------------------------------------------------ play

    private void play(Conversation c, MusicCommands.Parsed p) {
        Context ctx = c.context();
        if (MusicLibrary.firstScanPending(ctx)) {
            // Right after Jarvis starts the song list is still loading: wait for it instead of saying "no songs".
            MusicLibrary.afterFirstScan(ctx, () -> playNow(c, p));
            return;
        }
        playNow(c, p);
    }

    private void playNow(Conversation c, MusicCommands.Parsed p) {
        Context ctx = c.context();
        MusicLibrary.warm(ctx);
        MusicPlan plan = MusicPlan.decide(p, MusicLibrary.snapshot(), MusicTagStore.load(ctx));
        switch (plan.mode) {
            case YOUTUBE:
                youtube(c, plan);
                return;
            case LOCAL_ALL:
            case LOCAL_MOOD:
            case LOCAL_TITLE:
            case LOCAL_ARTIST:
                List<MusicTrack> queue = MusicPlan.queue(plan, random);
                if (queue.isEmpty() && plan.mode == MusicPlan.Mode.LOCAL_ALL) {
                    if (!MusicLibrary.hasPermission(ctx)) {
                        c.reply(c.t("உங்கள் பாடல்களைப் பார்க்க ஆடியோ அனுமதி தேவை. Jarvis அமைப்புகளில் அனுமதிக்கலாம்.",
                                "I need audio access to see the songs on your phone. You can allow it in Jarvis's settings, under Grant permissions."));
                    } else {
                        c.reply(c.t("உங்கள் போனில் பாடல்கள் எதுவும் இல்லை.",
                                "I didn't find any songs stored on your phone. Ask me to play a song on YouTube instead."));
                    }
                    return;
                }
                if (queue.isEmpty()) {
                    c.reply(c.t("அதை என் பாடல்களில் காணவில்லை.", "I couldn't find that in your songs."));
                    return;
                }
                String msg = localMessage(c, plan, queue.get(0));
                // Speak first: the music would otherwise talk over the reply.
                c.say(msg, false, () -> MusicPlayer.get().play(ctx, queue, plan.query));
                return;
            default:
                c.reply(c.t("அதை என் பாடல்களில் காணவில்லை.", "I couldn't find that in your songs."));
        }
    }

    private static String localMessage(Conversation c, MusicPlan plan, MusicTrack first) {
        switch (plan.mode) {
            case LOCAL_ALL:
                return c.t("உங்கள் போனில் உள்ள பாடல்களை கலந்து போடுகிறேன்.", "Shuffling the songs on your phone.");
            case LOCAL_MOOD:
                return c.t(MusicMoods.label(plan.mood, true) + " பாடல்களை உங்கள் போனிலிருந்து போடுகிறேன்.",
                        "Playing " + MusicMoods.label(plan.mood, false) + " songs from your phone.");
            case LOCAL_TITLE:
                return c.t(first.title + " போடுகிறேன்.", "Playing " + first.title
                        + (first.artist.isEmpty() ? "." : " by " + first.artist + "."));
            default:
                return c.t(first.artist + " பாடல்களை போடுகிறேன்.",
                        "Playing songs by " + (first.artist.isEmpty() ? plan.query : first.artist) + " from your phone.");
        }
    }

    private void youtube(Conversation c, MusicPlan plan) {
        Context ctx = c.context();
        String shown = plan.youtubeQuery;
        String note = "";
        if (plan.fallback && !MusicLibrary.hasPermission(ctx)) {
            note = c.t(" உங்கள் பாடல்களைப் பார்க்க ஆடியோ அனுமதி தேவை.",
                    " I can't see your songs without audio access; you can allow it in Jarvis's settings.");
        }
        String target = plan.youtubeMusic ? "YouTube Music" : "YouTube";
        String msg = c.t(target + "-இல் " + shown + " தேடுகிறேன். அது அந்த ஆப்பில் ஒலிக்கும், அதனால் அதை முன்னால் வைத்திருங்கள்.",
                "Opening " + target + " for " + shown + ". It plays in that app, so keep it in front.") + note;
        final String url = plan.url();
        final boolean music = plan.youtubeMusic;
        c.say(msg, false, () -> {
            if (!openYoutube(ctx, url, music)) {
                VoiceAssistantService.announce(c.t("மன்னிக்கவும், அதைத் திறக்க முடியவில்லை.",
                        "Sorry, I couldn't open that."));
            }
        });
    }

    /** Opens the search page in the YouTube app when installed, else in the browser. */
    static boolean openYoutube(Context ctx, String url, boolean youtubeMusic) {
        if (ctx == null) return false;
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String pkg = youtubeMusic ? PKG_YT_MUSIC : PKG_YOUTUBE;
        try {
            if (ctx.getPackageManager().getLaunchIntentForPackage(pkg) != null) view.setPackage(pkg);
        } catch (RuntimeException ignored) {
            // No package manager answer: the browser opens the page.
        }
        try {
            ctx.startActivity(view);
            return true;
        } catch (ActivityNotFoundException e) {
            view.setPackage(null);
            try {
                ctx.startActivity(view);
                return true;
            } catch (RuntimeException e2) {
                return false;
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ controls

    private void nowPlaying(Conversation c) {
        MusicTrack t = MusicPlayer.get().current();
        if (t == null) {
            c.reply(c.t("இப்போது எதுவும் ஒலிக்கவில்லை.", "Nothing is playing right now."));
            return;
        }
        String by = t.artist.isEmpty() ? "" : " by " + t.artist;
        boolean paused = MusicPlayer.get().status() == MusicPlayer.Status.PAUSED;
        c.reply(paused
                ? c.t(t.title + " நிறுத்தி வைக்கப்பட்டுள்ளது.", t.title + by + " is paused.")
                : c.t("இது " + t.title + ".", "This is " + t.title + by + "."));
    }

    private void pause(Conversation c) {
        if (MusicPlayer.get().status() != MusicPlayer.Status.PLAYING) {
            c.reply(c.t("பாடல் ஏற்கனவே நிறுத்தி வைக்கப்பட்டுள்ளது.", "Nothing is playing to pause."));
            return;
        }
        MusicPlayer.get().pause();
        c.say(c.t("பாடலை நிறுத்தி வைத்தேன்.", "Paused."), false, null);
    }

    private void resume(Conversation c) {
        if (MusicPlayer.get().resume()) {
            c.say(c.t("சரி, தொடர்கிறேன்.", "Resuming."), false, null);
        } else {
            c.reply(c.t("பாடல் ஏற்கனவே ஒலிக்கிறது.", "It's already playing."));
        }
    }

    private void stop(Conversation c) {
        MusicPlayer.get().stop();
        c.say(c.t("இசையை நிறுத்தினேன்.", "Music stopped."), false, null);
    }

    private void step(Conversation c, boolean forward) {
        c.say(forward ? c.t("அடுத்த பாடல்.", "Next song.") : c.t("முந்தைய பாடல்.", "Previous song."), false,
                () -> MusicPlayer.get().next(forward));
    }

    // ------------------------------------------------------------------ sound effects and transport extras

    private void handleFx(Conversation c, FxCommands.Parsed p) {
        Context ctx = c.context();
        FxState fx = MusicApi.fx(ctx);
        switch (p.kind) {
            case BASS_ON:
                setFx(c, fx.withBass(700), "பாஸ் பூஸ்ட் ஆன்.", "Bass boost on.");
                return;
            case BASS_OFF:
                setFx(c, fx.withBass(0), "பாஸ் பூஸ்ட் ஆஃப்.", "Bass boost off.");
                return;
            case EQ_SET: {
                int[] range = MusicApi.eqRangeMb();
                int[] bands = FxPresets.levels(p.preset, MusicApi.eqBandsHz(), range[0], range[1], false);
                setFx(c, fx.withPreset(p.preset, bands), "ஈக்வலைசர் " + p.preset + " ஆக மாற்றினேன்.",
                        "Equalizer set to " + p.preset + ".");
                return;
            }
            case VOCAL_BOOST_ON:
                setFx(c, fx.withVocalBoost(true), "குரல் பூஸ்ட் ஆன்.", "Vocal boost on.");
                return;
            case VOCAL_BOOST_OFF:
                setFx(c, fx.withVocalBoost(false), "குரல் பூஸ்ட் ஆஃப்.", "Vocal boost off.");
                return;
            case PITCH_UP:
            case PITCH_DOWN: {
                float next = fx.pitchSemitones + (p.kind == FxCommands.Kind.PITCH_UP ? 1f : -1f);
                FxState n = fx.withPitch(next);
                if (n.pitchSemitones == fx.pitchSemitones) {
                    c.reply(c.t("பிட்ச் ஏற்கனவே எல்லையில் உள்ளது.", "The pitch is already at its limit."));
                    return;
                }
                String sign = n.pitchSemitones > 0 ? "+" : "";
                setFx(c, n, "பிட்ச் " + sign + Math.round(n.pitchSemitones) + ".", "Pitch " + sign + Math.round(n.pitchSemitones) + ".");
                return;
            }
            case PITCH_RESET:
                setFx(c, fx.withPitch(0f), "பிட்ச் சரியாக்கினேன்.", "Pitch back to normal.");
                return;
            case FASTER:
            case SLOWER: {
                float step = p.kind == FxCommands.Kind.FASTER ? 0.1f : -0.1f;
                FxState n = fx.withSpeed(Math.round((fx.speed + step) * 20f) / 20f);
                if (n.speed == fx.speed) {
                    c.reply(c.t("வேகம் ஏற்கனவே எல்லையில் உள்ளது.", "The speed is already at its limit."));
                    return;
                }
                int pct = Math.round(n.speed * 100);
                setFx(c, n, "வேகம் " + pct + " சதவீதம்.", "Speed " + pct + " percent.");
                return;
            }
            case NORMAL_SPEED:
                setFx(c, fx.withSpeed(1f), "சாதாரண வேகம்.", "Normal speed.");
                return;
            case SURROUND_ON:
                setFx(c, fx.withVirtualizer(800), "சரவுண்ட் ஆன்.", "Surround on.");
                return;
            case SURROUND_OFF:
                setFx(c, fx.withVirtualizer(0), "சரவுண்ட் ஆஃப்.", "Surround off.");
                return;
            case RESET_FX:
                setFx(c, FxState.defaults().withVocalMode(fx.vocalMode), "ஒலி விளைவுகளை மீட்டமைத்தேன்.", "Sound effects reset.");
                return;
            case WHAT_EFFECTS: {
                String d = FxCommands.describe(fx);
                c.reply(c.t("ஒலி விளைவுகள்: " + d, d));
                return;
            }
            case REPEAT_ONE:
                MusicApi.setRepeat(FxState.REPEAT_ONE);
                c.say(c.t("இந்தப் பாடலை திரும்ப இயக்குகிறேன்.", "Repeating this song."), false, null);
                return;
            case REPEAT_ALL:
                MusicApi.setRepeat(FxState.REPEAT_ALL);
                c.say(c.t("எல்லாவற்றையும் திரும்ப இயக்குகிறேன்.", "Repeating everything."), false, null);
                return;
            case REPEAT_OFF:
                MusicApi.setRepeat(FxState.REPEAT_OFF);
                c.say(c.t("ரிப்பீட் ஆஃப்.", "Repeat off."), false, null);
                return;
            case SHUFFLE_ON:
                MusicApi.setShuffle(true);
                c.say(c.t("ஷஃபிள் ஆன்.", "Shuffle on."), false, null);
                return;
            case SHUFFLE_OFF:
                MusicApi.setShuffle(false);
                c.say(c.t("ஷஃபிள் ஆஃப்.", "Shuffle off."), false, null);
                return;
            case SEEK_FORWARD:
            case SEEK_BACK: {
                long delta = p.seconds * 1000L * (p.kind == FxCommands.Kind.SEEK_FORWARD ? 1 : -1);
                MusicApi.seekTo(Math.max(0, MusicApi.positionMs() + delta));
                String en = (delta > 0 ? "Forward " : "Back ") + p.seconds + " seconds.";
                c.say(c.t((delta > 0 ? "முன்னே " : "பின்னே ") + p.seconds + " வினாடி.", en), false, null);
                return;
            }
            case KARAOKE_QUICK:
            case KARAOKE_AI: {
                if (!MusicApi.hasSourceResolver()) {
                    c.reply(c.t("கரோக்கி இன்னும் தயாராகவில்லை.", "Karaoke isn't ready yet."));
                    return;
                }
                boolean ai = p.kind == FxCommands.Kind.KARAOKE_AI;
                setFx(c, fx.withVocalMode(ai ? FxState.VOCAL_AI_KARAOKE : FxState.VOCAL_QUICK_KARAOKE),
                        ai ? "AI கரோக்கி ஆன்." : "கரோக்கி ஆன்.", ai ? "AI karaoke on." : "Karaoke mode on.");
                return;
            }
            case KARAOKE_OFF:
                setFx(c, fx.withVocalMode(FxState.VOCAL_NORMAL), "கரோக்கி ஆஃப்.", "Karaoke mode off.");
                return;
            default:
                c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    private static void setFx(Conversation c, FxState next, String tamil, String english) {
        MusicApi.setFx(c.context(), next);
        c.say(c.t(tamil, english), false, null);
    }

    // ------------------------------------------------------------------ tags

    private void tag(Conversation c, MusicCommands.Parsed p) {
        Context ctx = c.context();
        String mood = p.mood;
        MusicTrack target;
        if (p.query.isEmpty()) {
            target = MusicPlayer.get().current();
            if (target == null) {
                c.reply(c.t("முதலில் ஒரு பாடலை போடுங்கள்.", "Play a song first, then tag it."));
                return;
            }
        } else {
            target = MusicPlan.findTitle(MusicLibrary.snapshot(), p.query);
            if (target == null) {
                c.reply(c.t("அந்தப் பாடலை உங்கள் போனில் காணவில்லை.", "I couldn't find that song on your phone."));
                return;
            }
        }
        boolean saved = MusicTagStore.save(ctx, target.key(), mood);
        c.reply(saved
                ? c.t(target.title + " பாடலை " + MusicMoods.label(mood, true) + " என்று குறித்தேன்.",
                        "Tagged " + target.title + " as " + MusicMoods.label(mood, false) + ".")
                : c.t("அந்தக் குறியை சேமிக்க முடியவில்லை.", "Sorry, I couldn't save that tag."));
    }
}
