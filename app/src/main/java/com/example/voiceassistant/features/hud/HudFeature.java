package com.example.voiceassistant.features.hud;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "use the HUD look", "use the friendly look": switches the main screen and the floating bubble between the technical HUD and the buddy mascot. */
public class HudFeature implements Feature {
    private static final String TAG = "HudFeature";

    @Override
    public String id() {
        return "hud";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return HudCommands.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        try {
            HudCommands.Look look = HudCommands.parse(command);
            Context ctx = ApplicationClass.getAppContext();
            if (look == null || ctx == null) {
                c.reply(c.t("மன்னிக்கவும், தோற்றத்தை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the look."));
                return;
            }
            boolean hud = look == HudCommands.Look.HUD;
            HudLook.set(ctx, hud);
            c.reply(hud
                    ? c.t("சரி, தொழில்நுட்ப HUD தோற்றத்துக்கு மாறிவிட்டேன்.", "Okay, switched to the technical HUD look.")
                    : c.t("சரி, நட்பு நண்பன் தோற்றத்துக்கு மாறிவிட்டேன்.", "Okay, switched to the friendly buddy look."));
        } catch (RuntimeException e) {
            Log.w(TAG, "handle failed: " + e.getMessage());
            c.reply(c.t("மன்னிக்கவும், தோற்றத்தை மாற்ற முடியவில்லை.", "Sorry, I couldn't change the look."));
        }
    }
}
