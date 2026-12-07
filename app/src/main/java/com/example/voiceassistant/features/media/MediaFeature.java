package com.example.voiceassistant.features.media;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Music and radio. Two registrations share this code:
 * {@link MediaControlFeature} (early pass: pause/stop/next/previous/resume/now playing, which the
 * built-in "stop" and "open app" rules would otherwise take) and {@link MediaPlayFeature} (normal
 * pass: "play Anirudh songs on Spotify", "play Tamil FM").
 */
public abstract class MediaFeature implements Feature {
    private static final long RADIO_SEARCH_TIMEOUT_MS = 20000;
    /** A media noun makes a control unambiguous; without one ("next", "skip this", "resume") it may be an answer. */
    private static final java.util.regex.Pattern MEDIA_NOUN = java.util.regex.Pattern.compile(
            "\\b(?:music|song|songs|track|playback|audio|player|video|tune|radio|fm|station|channel)\\b");

    private final boolean early;

    protected MediaFeature(boolean early) {
        this.early = early;
    }

    @Override
    public boolean overridesBuiltIns() {
        return early;
    }

    @Override
    public boolean matches(String command) {
        boolean radio = RadioPlayer.isActive();
        MediaCommands.Parsed p = MediaCommands.parse(command, radio);
        if (p == null || isControl(p) != early) return false;
        // A bare "next", "skip this", "pause" or "resume" only means music when something is playing;
        // otherwise it's probably an answer to something else (a quiz, a stopwatch, a story).
        if (!radio && p.target == MediaCommands.Target.ANY && p.kind != MediaCommands.Kind.NOW_PLAYING
                && !MEDIA_NOUN.matcher(MediaCommands.clean(command)).find()) {
            Context ctx = ApplicationClass.getAppContext();
            return ctx != null && MediaActions.musicAround(ctx);
        }
        return true;
    }

    /** Controls run before the built-ins; new play requests run in the normal pass. */
    static boolean isControl(MediaCommands.Parsed p) {
        switch (p.kind) {
            case PLAY_SEARCH:
                return p.explicit; // "play ring ring song" must not reach the built-in "ring" (call) rule
            case RADIO_PLAY:
                return p.query.isEmpty(); // "resume the radio"
            default:
                return true;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        RadioPlayer radio = RadioPlayer.get();
        MediaCommands.Parsed p = MediaCommands.parse(command, RadioPlayer.isActive());
        if (p == null) {
            c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        boolean radioOn = RadioPlayer.isActive();
        boolean forRadio = p.target == MediaCommands.Target.RADIO
                || (p.target == MediaCommands.Target.ANY && radioOn);
        switch (p.kind) {
            case NOW_PLAYING:
                nowPlaying(c, radio);
                return;
            case PAUSE:
            case STOP:
                if (forRadio) {
                    stopRadio(c, radio, p.kind == MediaCommands.Kind.PAUSE);
                } else if (!MediaActions.musicPlaying(c.context())) {
                    c.reply(c.t("இப்போது எந்த இசையும் ஒலிக்கவில்லை.", "Nothing is playing right now."));
                } else {
                    // MEDIA_PAUSE rather than MEDIA_STOP: several apps drop the whole queue on STOP.
                    MediaActions.mediaKey(c.context(), KeyEvent.KEYCODE_MEDIA_PAUSE);
                    c.say(p.kind == MediaCommands.Kind.PAUSE
                            ? c.t("பாடலை நிறுத்தி வைத்தேன்.", "Paused.")
                            : c.t("இசையை நிறுத்தினேன்.", "Music stopped."), false, null);
                }
                return;
            case RESUME:
                if (radio.status() == RadioPlayer.Status.PAUSED) {
                    resumeRadio(c, radio);
                } else {
                    // Speak first: the music would otherwise talk over the reply.
                    c.say(c.t("சரி, இசையைத் தொடர்கிறேன்.", "Sure, playing your music."), false,
                            () -> MediaActions.mediaKey(c.context(), KeyEvent.KEYCODE_MEDIA_PLAY));
                }
                return;
            case NEXT:
            case PREVIOUS:
                boolean forward = p.kind == MediaCommands.Kind.NEXT;
                if (forRadio) {
                    stepRadio(c, radio, forward);
                } else {
                    c.say(forward ? c.t("அடுத்த பாடல்.", "Next song.")
                                    : c.t("முந்தைய பாடல்.", "Previous song."), false,
                            () -> MediaActions.mediaKey(c.context(),
                                    forward ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS));
                }
                return;
            case RADIO_PLAY:
                if (p.query.isEmpty() && radio.status() == RadioPlayer.Status.PAUSED) {
                    resumeRadio(c, radio);
                } else {
                    playRadio(c, p.query);
                }
                return;
            case PLAY_SEARCH:
            default:
                playSearch(c, p);
        }
    }

    // ------------------------------------------------------------------ music apps

    private void playSearch(Conversation c, MediaCommands.Parsed p) {
        Context ctx = c.context();
        Set<String> installed = MediaActions.installedMusicApps(ctx);
        PlayPlan plan = PlayPlan.choose(p.app, p.query, installed);
        String what = p.query.isEmpty() ? null : PlayPlan.spokenQuery(p.query);
        String msg;
        if (plan.fellBack) {
            msg = c.t(plan.requestedName + " இந்த போனில் இல்லை, அதனால் " + plan.appName + "-இல் "
                            + (what == null ? "பாடல்களை" : what) + " போடுகிறேன்.",
                    plan.requestedName + " isn't installed, so I'll play "
                            + (what == null ? "music" : what) + " on " + plan.appName + ".");
        } else if (plan.mode == PlayPlan.Mode.YOUTUBE_SEARCH) {
            msg = c.t("YouTube-இல் " + (what == null ? "பாடல்களை" : what) + " தேடுகிறேன்.",
                    "Searching YouTube for " + (what == null ? "songs" : what) + ".");
        } else {
            msg = c.t(plan.appName + "-இல் " + (what == null ? "இசை" : what) + " போடுகிறேன்.",
                    "Playing " + (what == null ? "music" : what) + " on " + plan.appName + ".");
        }
        // The radio would fight the music app for the speaker.
        if (RadioPlayer.isActive()) RadioPlayer.get().stop();
        c.say(msg, false, () -> {
            if (!MediaActions.launch(ctx, plan)) {
                com.example.voiceassistant.services.VoiceAssistantService.announce(c.t(
                        "மன்னிக்கவும், அதைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open that."));
            }
        });
    }

    // ------------------------------------------------------------------ now playing

    private void nowPlaying(Conversation c, RadioPlayer radio) {
        RadioQuery.Station st = radio.current();
        if (st != null) {
            String name = RadioQuery.label(st);
            c.reply(radio.status() == RadioPlayer.Status.PAUSED
                    ? c.t(name + " ரேடியோ நிறுத்தி வைக்கப்பட்டுள்ளது.", "The radio is paused on " + name + ".")
                    : c.t("இது " + name + " நேரலை ரேடியோ. பாடலின் பெயரை அந்த நிலையம் அனுப்புவதில்லை.",
                            "That's " + name + " live radio. The station doesn't tell me the song name."));
            return;
        }
        Context ctx = c.context();
        if (!MediaActions.canReadSessions(ctx)) {
            c.ask(c.t("பாடல் பெயரைப் பார்க்க எனக்கு நோட்டிஃபிகேஷன் அனுமதி தேவை. அமைப்பைத் திறக்கட்டுமா?",
                            "To see what's playing I need notification access. Shall I open that setting?"),
                    reply -> {
                        if (c.isYes(reply)) {
                            boolean opened = MediaActions.openNotificationAccess(ctx);
                            c.launchAndEnd(opened, c.t("Jarvis-ஐ இயக்கி விட்டு மீண்டும் கேளுங்கள்.",
                                    "Turn on Jarvis there and ask me again."));
                            return true;
                        }
                        if (c.isNo(reply)) {
                            c.reply(c.t("சரி.", "Okay."));
                            return true;
                        }
                        return false;
                    });
            return;
        }
        MediaActions.NowPlaying np = MediaActions.nowPlaying(ctx);
        if (np == null) {
            c.reply(c.t("இப்போது எதுவும் ஒலிக்கவில்லை போல.", "Nothing seems to be playing right now."));
            return;
        }
        String by = np.artist == null ? "" : " by " + np.artist;
        String on = np.app == null ? "" : " on " + np.app;
        String tamilBy = np.artist == null ? "" : np.artist + " பாடிய ";
        String tamilOn = np.app == null ? "" : np.app + "-இல் ";
        c.reply(np.playing
                ? c.t("இது " + tamilOn + tamilBy + np.title + ".",
                        "This is " + np.title + by + on + ".")
                : c.t(tamilOn + tamilBy + np.title + " நிறுத்தி வைக்கப்பட்டுள்ளது.",
                        np.title + by + " is paused" + on + "."));
    }

    // ------------------------------------------------------------------ radio

    private void playRadio(Conversation c, String request) {
        Context ctx = c.context();
        Handler main = new Handler(Looper.getMainLooper());
        RadioQuery.Plan plan = RadioQuery.plan(request);
        AtomicBoolean answered = new AtomicBoolean(false);
        main.postDelayed(() -> {
            if (answered.compareAndSet(false, true)) {
                c.reply(c.t("ரேடியோ பட்டியல் இப்போது பதிலளிக்கவில்லை. சிறிது நேரம் கழித்து முயற்சிக்கவும்.",
                        "The radio directory isn't answering right now. Please try again in a little while."));
            }
        }, RADIO_SEARCH_TIMEOUT_MS);
        new Thread(() -> {
            List<RadioQuery.Station> found = MediaActions.findStations(plan, RadioPlayer::cleartextAllowed);
            main.post(() -> {
                if (!answered.compareAndSet(false, true)) return;
                if (found == null) {
                    c.reply(c.t("இணையம் கிடைக்கவில்லை, அதனால் ரேடியோவை இயக்க முடியவில்லை.",
                            "I can't reach the internet, so I can't play the radio."));
                    return;
                }
                if (found.isEmpty()) {
                    c.reply(c.t(plan.label + " நிலையம் எதுவும் கிடைக்கவில்லை. வேறு பெயரைச் சொல்லுங்கள்.",
                            "I couldn't find a working " + plan.label + " station. Try another name, like Tamil FM."));
                    return;
                }
                RadioQuery.Station first = found.get(0);
                String name = RadioQuery.label(first);
                // Speak before playing so the stream doesn't drown the reply.
                // The wake word is off while the radio plays, so say how to stop it.
                String how = notificationsAllowed(ctx)
                        ? c.t(" நிறுத்த நோட்டிஃபிகேஷனில் Stop அழுத்துங்கள்.", " Tap Stop in the notification to end it.")
                        : c.t(" நிறுத்த, மைக்கைத் தட்டி \"stop the radio\" என்று சொல்லுங்கள்.",
                                " To end it, tap the mic and say \"stop the radio\".");
                c.say(c.t(name + " ஒலிபரப்பைத் தொடங்குகிறேன்.", "Tuning in to " + name + ".") + how, false,
                        () -> {
                            RadioPlayer.get().play(ctx, found, 0);
                            MediaActions.countClick(first);
                        });
            });
        }, "radio-search").start();
    }

    private static boolean notificationsAllowed(Context ctx) {
        return android.os.Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(ctx,
                android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void stopRadio(Conversation c, RadioPlayer radio, boolean pause) {
        if (!RadioPlayer.isActive()) {
            c.reply(c.t("ரேடியோ இப்போது ஒலிக்கவில்லை.", "The radio isn't playing."));
            return;
        }
        if (pause && radio.status() == RadioPlayer.Status.PAUSED) {
            c.reply(c.t("ரேடியோ ஏற்கனவே நிறுத்தி வைக்கப்பட்டுள்ளது. தொடர \"resume the radio\" என்று சொல்லுங்கள்.",
                    "The radio is already paused. Say \"resume the radio\" to continue."));
            return;
        }
        if (pause && radio.status() == RadioPlayer.Status.PLAYING) {
            radio.pause();
            c.say(c.t("ரேடியோவை நிறுத்தி வைத்தேன். தொடர \"resume the radio\" என்று சொல்லுங்கள்.",
                    "Radio paused. Say \"resume the radio\" to continue."), false, null);
            return;
        }
        radio.stop();
        c.say(c.t("ரேடியோவை நிறுத்தினேன்.", "Radio stopped."), false, null);
    }

    private void resumeRadio(Conversation c, RadioPlayer radio) {
        RadioQuery.Station st = radio.current();
        String name = st == null ? "the radio" : RadioQuery.label(st);
        c.say(c.t(name + " மீண்டும் தொடங்குகிறது.", "Back to " + name + "."), false, radio::resume);
    }

    private void stepRadio(Conversation c, RadioPlayer radio, boolean forward) {
        if (!RadioPlayer.isActive()) {
            c.reply(c.t("ரேடியோ இப்போது ஒலிக்கவில்லை. \"play Tamil FM\" என்று சொல்லிப் பாருங்கள்.",
                    "The radio isn't playing. Try saying \"play Tamil FM\"."));
            return;
        }
        RadioQuery.Station next = radio.peek(forward);
        if (next == null) {
            c.reply(c.t("இந்தத் தேடலில் வேறு நிலையம் இல்லை.", "That was the only station I found."));
            return;
        }
        String name = RadioQuery.label(next);
        c.say(c.t(name + " நிலையத்துக்கு மாற்றுகிறேன்.", "Switching to " + name + "."), false,
                () -> {
                    radio.step(forward);
                    MediaActions.countClick(next);
                });
    }
}
