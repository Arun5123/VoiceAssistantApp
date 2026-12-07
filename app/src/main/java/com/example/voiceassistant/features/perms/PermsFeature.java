package com.example.voiceassistant.features.perms;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Fix my permissions", "check my permissions", "open the permissions centre", "which permissions are missing": opens the
 * Permissions centre (one checklist with why and live status for everything Jarvis uses). Nothing is allowed by voice: the owner ticks
 * and taps, and Android's own screens make the final tap.
 */
public class PermsFeature implements Feature {
    private static final Pattern OPEN = Pattern.compile("^(?:please )?(?:fix|check|sort out|open|show|review|set up|grant|allow) (?:all )?"
            + "(?:my |the |jarvis |jarvis s )?(?:permissions|permission centre|permission center|permissions centre|permissions center)"
            + "(?: centre| center| screen| list)?$"
            + "|^(?:which|what) permissions (?:are|is) (?:missing|off|not allowed|not on)$"
            + "|^(?:which|what) permissions (?:do|does) (?:you|jarvis) need$");

    @Override
    public String id() {
        return "perms";
    }

    @Override
    public boolean overridesBuiltIns() {
        return false;
    }

    @Override
    public boolean matches(String command) {
        return command != null && OPEN.matcher(command.toLowerCase(Locale.ROOT).trim()).matches();
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        try {
            int off = PermStatus.offRecommended(ctx);
            ctx.startActivity(PermissionsActivity.intent(ctx));
            if (off == 0) {
                c.launchAndEnd(true, c.t("எல்லா அனுமதிகளும் உள்ளன. பட்டியலைத் திறந்துள்ளேன்.",
                        "Everything I need is allowed. I've opened the list anyway."));
            } else {
                c.launchAndEnd(true, c.t(off + " விஷயங்கள் தேவை. பட்டியலைத் திறந்துள்ளேன்; தேர்ந்தெடுத்து அனுமதி என்பதைத் தட்டுங்கள்.",
                        (off == 1 ? "One thing is off. " : off + " things are off. ")
                                + "I've opened the list. Tick what you want and tap Allow selected."));
            }
        } catch (RuntimeException e) {
            c.reply(c.t("மன்னிக்கவும், இப்போது திறக்க முடியவில்லை.", "Sorry, I couldn't open that just now."));
        }
    }
}
