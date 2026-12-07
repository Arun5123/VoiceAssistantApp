package com.example.voiceassistant.features.briefing;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "Turn on rain alerts" / "turn off rain alerts" / "are rain alerts on". */
public class RainAlertFeature implements Feature {
    @Override
    public String id() {
        return "rain_alerts";
    }

    @Override
    public boolean matches(String command) {
        return BriefingCommands.rainToggle(command) != null;
    }

    /** Before built-ins: "rain notifications" / "rain alarm" / "stop rain alerts" would go to them. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context();
        BriefingCommands.RainToggle toggle = BriefingCommands.rainToggle(command);
        if (toggle == BriefingCommands.RainToggle.OFF) {
            RainAlerts.setEnabled(ctx, false);
            c.reply(c.t("சரி, மழை எச்சரிக்கைகள் நிறுத்தப்பட்டன.", "Okay, rain alerts are off."));
            return;
        }
        if (toggle == BriefingCommands.RainToggle.STATUS) {
            boolean on = RainAlerts.isEnabled(ctx);
            c.reply(on ? c.t("மழை எச்சரிக்கைகள் இயக்கத்தில் உள்ளன. தினமும் காலை 7 மணிக்கு வானிலையைப் பார்க்கிறேன்.",
                            "Rain alerts are on. I check the forecast every morning at 7.")
                    : c.t("மழை எச்சரிக்கைகள் அணைக்கப்பட்டுள்ளன. இயக்க, மழை எச்சரிக்கையை ஆன் செய் என்று சொல்லுங்கள்.",
                            "Rain alerts are off. Say \"turn on rain alerts\" to start them."));
            return;
        }
        RainAlerts.setEnabled(ctx, true);
        StringBuilder sb = new StringBuilder(c.t(
                "சரி, மழை எச்சரிக்கைகள் இயக்கப்பட்டன. தினமும் காலை 7 மணிக்கு வானிலையைப் பார்த்து, மழை வாய்ப்பு இருந்தால் சொல்கிறேன்.",
                "Done. Rain alerts are on. Every morning at 7 I'll check the forecast and tell you if rain is likely."));
        if (!RainAlerts.hasLocationOrCity(ctx)) {
            sb.append(' ').append(c.t("இருப்பிட அனுமதி இல்லாததால் சென்னை வானிலையைப் பயன்படுத்துவேன்; Settings-ல் உங்கள் ஊரை அமைக்கலாம்.",
                    "Without location access I'll use Chennai's forecast; you can set your home city in Settings."));
        }
        if (!RainAlerts.canNotify(ctx)) {
            sb.append(' ').append(c.t("அறிவிப்புகளுக்கு அனுமதி கொடுத்தால் எச்சரிக்கையை அறிவிப்பாகவும் காட்டுவேன்.",
                    "If you allow notifications in the app's Settings, I'll also show the alert as a notification."));
        }
        c.reply(sb.toString());
    }
}
