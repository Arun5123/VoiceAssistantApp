package com.example.voiceassistant.features.callfollow;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/** "turn off unknown caller questions" / "turn on unknown caller questions": the switch for the after-call save/block/skip question. */
public final class CallFollowFeature implements Feature {
    private static final String LEAD = "^(?:hey jarvis |jarvis |ok |okay |please |can you |could you )*";
    private static final String TAIL = "(?: please| jarvis)?$";
    private static final Pattern OFF = Pattern.compile(LEAD + "(?:turn off|switch off|stop|disable) (?:the )?unknown (?:caller|number|call) "
            + "(?:questions|prompts|follow ?ups?)" + TAIL
            + "|" + LEAD + "(?:stop|don'?t) asking me (?:what to do )?(?:about|with) unknown (?:callers|numbers)" + TAIL);
    private static final Pattern ON = Pattern.compile(LEAD + "(?:turn on|switch on|enable|start|resume) (?:the )?unknown (?:caller|number|call) "
            + "(?:questions|prompts|follow ?ups?)" + TAIL
            + "|" + LEAD + "(?:start|keep|resume) asking me (?:what to do )?(?:about|with) unknown (?:callers|numbers)" + TAIL);

    @Override
    public String id() {
        return "callfollow";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /** +1 on, -1 off, 0 not ours. */
    static int parse(String command) {
        if (command == null) return 0;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ");
        if (OFF.matcher(c).matches()) return -1;
        if (ON.matcher(c).matches()) return 1;
        return 0;
    }

    @Override
    public boolean matches(String command) {
        return parse(command) != 0;
    }

    @Override
    public void handle(Conversation c, String command) {
        int p = parse(command);
        if (p == 0) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        CallFollow.setOn(c.context(), p > 0);
        c.reply(p > 0 ? CallFollowRules.startedAsking(c.tamil()) : CallFollowRules.stoppedAsking(c.tamil()));
    }
}
