package com.example.voiceassistant.features.musicui;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/**
 * "Open music player", "show my music", "open my songs", "open play groups", "open equalizer", "show sound settings":
 * opens Jarvis's own player screen. Never takes "play ..." phrases, other music apps or YouTube.
 */
public class MusicScreenFeature implements Feature {
    private static final Pattern OPEN = Pattern.compile("^(?:please )?(?:open|show|launch|start|go to)\\b");
    private static final Pattern OTHER_APP = Pattern.compile("\\b(?:spotify|youtube|yt|gaana|wynk|jiosaavn|saavn|apple music|amazon music|"
            + "radio|settings|volume|setting)\\b");
    private static final Pattern PLAYER = Pattern.compile(
            "\\b(?:(?:my )?(?:music )?player|my music|my songs|jarvis music|music screen|music library|my library)\\b");
    private static final Pattern GROUPS = Pattern.compile("\\b(?:play groups?|my groups|my play groups?|music groups?|song groups?)\\b");
    private static final Pattern SOUND = Pattern.compile("\\b(?:equali[sz]er|sound settings|sound effects|music effects|audio effects)\\b");

    /** Which tab a command asks for: -1 none, else a {@link MusicPlayerActivity} tab (sound adds 100). */
    static int target(String command) {
        if (command == null) return -1;
        String s = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9 ]+", " ").replaceAll("\\s+", " ");
        if (!OPEN.matcher(s).find() || OTHER_APP.matcher(s.replaceAll("\\bsound settings\\b", "")).find()) return -1;
        if (SOUND.matcher(s).find()) return 100 + MusicPlayerActivity.TAB_NOW;
        if (GROUPS.matcher(s).find()) return MusicPlayerActivity.TAB_GROUPS;
        if (s.matches(".*\\b(?:my songs|song list|music library|my library)\\b.*")) return MusicPlayerActivity.TAB_SONGS;
        if (PLAYER.matcher(s).find()) return MusicPlayerActivity.TAB_NOW;
        return -1;
    }

    @Override
    public String id() {
        return "musicui";
    }

    @Override
    public boolean matches(String command) {
        return target(command) >= 0;
    }

    @Override
    public void handle(Conversation c, String command) {
        int t = target(command);
        Context ctx = c.context();
        boolean ok;
        try {
            boolean sound = t >= 100;
            ctx.startActivity(MusicPlayerActivity.intent(ctx, sound ? t - 100 : t, sound));
            ok = true;
        } catch (RuntimeException e) {
            ok = false;
        }
        c.launchAndEnd(ok, c.t("மியூசிக் பிளேயரைத் திறக்கிறேன்.", "Opening the music player."));
    }
}
