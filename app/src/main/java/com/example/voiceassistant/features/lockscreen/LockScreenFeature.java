package com.example.voiceassistant.features.lockscreen;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/**
 * Lock-screen choices. The user can say:
 * <ul>
 *   <li>"read messages on the lock screen" / "turn on reading messages when locked" (asks first)</li>
 *   <li>"stop reading messages on the lock screen" / "turn off lock screen reading"</li>
 *   <li>"is lock screen reading on?"</li>
 *   <li>"what can you do on the lock screen?"</li>
 * </ul>
 */
public class LockScreenFeature implements Feature {
    private static final String LOCKED = "(?:on|from) (?:the |my )?lock ?screen|when (?:the phone is |my phone is |the screen is |it's |it is |i'm |)locked|while (?:the phone is |my phone is |it's |)locked";
    private static final Pattern OFF = Pattern.compile("^(?:turn off|stop|disable|don't|dont|do not|no more|switch off)\\b.*\\bread(?:ing)?\\b.*(?:" + LOCKED + ")"
            + "|^turn (?:off )?lock ?screen reading(?: off)?$|^(?:turn|switch) off lock ?screen messages$");
    private static final Pattern ON = Pattern.compile("^(?:turn on |switch on |enable |allow |start |you can |please )?read(?:ing)? (?:my |the )?(?:messages|chats|texts)(?: aloud| out)? (?:" + LOCKED + ")$"
            + "|^(?:turn|switch) on lock ?screen (?:reading|messages)$|^turn lock ?screen reading on$");
    private static final Pattern STATUS = Pattern.compile("^(?:is|are) (?:lock ?screen reading|(?:you )?reading (?:messages )?(?:" + LOCKED + ")) (?:on|off|allowed)$"
            + "|^can you read (?:my )?messages (?:" + LOCKED + ")$");
    private static final Pattern HELP = Pattern.compile("^what can (?:you|i|jarvis) do (?:on|from) the lock ?screen$|^lock ?screen help$");

    @Override
    public String id() {
        return "lockscreen";
    }

    @Override
    public boolean matches(String command) {
        if (command == null) return false;
        String c = command.trim();
        return OFF.matcher(c).find() || ON.matcher(c).find() || STATUS.matcher(c).find() || HELP.matcher(c).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        String cmd = command.trim();
        if (HELP.matcher(cmd).find()) {
            c.reply(c.t("லாக் ஸ்கிரீனிலேயே நேரம், வானிலை, கணக்குகள், பொது கேள்விகள், அலாரம், டைமர், பேட்டரி கேட்கலாம். "
                            + "செய்திகள் எத்தனை, யாரிடமிருந்து என்று சொல்வேன். அனுப்புவது, அழைப்பது, ஆப் திறப்பது, தனிப்பட்டவை படிப்பது அன்லாக் செய்த பிறகு.",
                    "On the lock screen I can tell you the time, weather, sums, general questions, alarms, timers and battery, "
                            + "and how many messages you have and who from. Sending, calling, opening apps or reading anything private waits until you unlock."));
            return;
        }
        if (STATUS.matcher(cmd).find()) {
            boolean on = LockSettings.readMessagesOnLock(c.context());
            c.reply(on ? c.t("ஆம், லாக் ஸ்கிரீனில் செய்திகளைப் படிப்பேன்.", "Yes, I read messages aloud on the lock screen.")
                    : c.t("இல்லை. லாக் ஸ்கிரீனில் எத்தனை செய்திகள், யாரிடமிருந்து என்று மட்டும் சொல்வேன்.",
                    "No. On the lock screen I only say how many messages and who from."));
            return;
        }
        if (OFF.matcher(cmd).find()) {
            LockSettings.setReadMessagesOnLock(c.context(), false);
            c.reply(c.t("சரி, லாக் ஸ்கிரீனில் செய்திகளைப் படிக்க மாட்டேன். யாரிடமிருந்து என்று மட்டும் சொல்வேன்.",
                    "Done. On the lock screen I'll only say who messaged, not what they said."));
            return;
        }
        if (LockSettings.readMessagesOnLock(c.context())) {
            c.reply(c.t("அது ஏற்கனவே இயக்கத்தில் உள்ளது.", "That's already on."));
            return;
        }
        c.ask(c.t("போன் லாக் ஆக இருக்கும்போதும் செய்திகளைச் சத்தமாகப் படிக்கட்டுமா? அருகில் இருப்பவர்களுக்கும் கேட்கும்.",
                "Read your messages aloud even while the phone is locked? Anyone nearby could hear them."), reply -> {
            if (c.isYes(reply)) {
                LockSettings.setReadMessagesOnLock(c.context(), true);
                c.reply(c.t("சரி, இயக்கினேன். மின்னஞ்சல்களுக்கு இன்னும் அன்லாக் தேவை.",
                        "Okay, it's on. Emails still need you to unlock."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே இருக்கட்டும்.", "Okay, I'll leave it off."));
                return true;
            }
            return false;
        });
    }
}
