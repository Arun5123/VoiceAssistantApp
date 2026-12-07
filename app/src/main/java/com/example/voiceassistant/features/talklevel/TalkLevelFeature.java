package com.example.voiceassistant.features.talklevel;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.voicetone.VoiceToneActivity;
import com.example.voiceassistant.utils.Conversation;

/**
 * "talk less", "be more chatty", "normal talk level", "what's your talk level", "open talk level settings". One setting
 * (quiet, normal, chatty) for how much Jarvis says; see {@link TalkLevel}. Normal pass: none of these phrases is a
 * built-in, and the stop words ("be quiet", "shut up") and "talk normally" (built-in speed reset) are left alone.
 */
public class TalkLevelFeature implements Feature {
    private static final String TAG = "TalkLevelFeature";

    @Override
    public String id() {
        return "talklevel";
    }

    @Override
    public boolean matches(String command) {
        return TalkLevelCommands.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        try {
            TalkLevelCommands.Parsed p = TalkLevelCommands.parse(command);
            Context ctx = ApplicationClass.getAppContext();
            if (p == null) {
                c.reply(c.t("மன்னிக்கவும், அதை புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
                return;
            }
            TalkLevel now = TalkLevels.get(ctx);
            switch (p.kind) {
                case STATUS:
                    c.reply(c.t(now.statusReply(true), now.statusReply(false)));
                    return;
                case OPEN_SETTINGS:
                    open(c, ctx);
                    return;
                case SET:
                default:
                    if (p.level == now) {
                        c.reply(c.t(now.alreadyReply(true), now.alreadyReply(false)));
                        return;
                    }
                    TalkLevels.set(ctx, p.level);
                    c.reply(c.t(p.level.setReply(true), p.level.setReply(false)));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "handle failed: " + e.getMessage());
            c.reply(c.t("மன்னிக்கவும், பேச்சு நிலையை மாற்ற முடியவில்லை.", "Sorry, I couldn't change how much I talk."));
        }
    }

    private void open(Conversation c, Context ctx) {
        try {
            ctx.startActivity(new Intent(ctx, VoiceToneActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            c.launchAndEnd(true, c.t("பேச்சு நிலை அமைப்பைத் திறக்கிறேன்.", "Opening the talk level settings."));
        } catch (RuntimeException e) {
            Log.w(TAG, "settings not opened: " + e.getMessage());
            c.launchAndEnd(false, "");
        }
    }
}
