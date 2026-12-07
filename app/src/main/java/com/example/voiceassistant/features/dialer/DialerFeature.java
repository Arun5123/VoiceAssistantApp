package com.example.voiceassistant.features.dialer;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "make Jarvis my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer". */
public final class DialerFeature implements Feature {
    @Override
    public String id() {
        return "dialer";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return DialerCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        DialerCommand.Kind kind = DialerCommand.parse(command);
        Context app = c.context().getApplicationContext();
        boolean ta = c.tamil();
        if (kind == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        boolean held = DialerRole.held(app);
        try {
            switch (kind) {
                case STATUS:
                    c.reply(DialerText.roleStatus(held, ta));
                    return;
                case MAKE_DEFAULT:
                    if (held) {
                        c.reply(DialerText.roleAlready(ta));
                        return;
                    }
                    if (DialerRole.request(app) == null) {
                        app.startActivity(DialerRole.switchBack());
                        c.launchAndEnd(true, DialerText.roleUnavailable(ta));
                        return;
                    }
                    app.startActivity(DialerRoleActivity.intent(app));
                    c.launchAndEnd(true, DialerText.roleAsking(ta));
                    return;
                case SWITCH_BACK:
                    if (!held) {
                        c.reply(DialerText.switchBackSteps(false, ta));
                        return;
                    }
                    app.startActivity(DialerRole.switchBack());
                    c.launchAndEnd(true, DialerText.switchBackSteps(true, ta));
                    return;
                case OPEN:
                    app.startActivity(new Intent(app, DialerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    c.launchAndEnd(true, DialerText.openDialer(ta));
                    return;
                default:
                    c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            }
        } catch (RuntimeException e) {
            c.launchAndEnd(false, DialerText.openFailed(ta));
        }
    }
}
