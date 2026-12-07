package com.example.voiceassistant.features.alarms;

import android.app.AlarmManager;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.DeviceControlHelper;

/**
 * BUG-34: "what alarms do I have" went to the web. Says the next alarm (the only one Android lets an app read)
 * and offers to open the alarms; opens them only after a yes. Whole-sentence phrases only.
 */
public class AlarmListFeature implements Feature {
    @Override
    public String id() {
        return "alarms.list";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // the built-in alarm command grabs anything containing "alarm"
    }

    @Override
    public boolean matches(String command) {
        return AlarmQuery.matches(command);
    }

    @Override
    public void handle(Conversation c, String command) {
        long next = 0;
        try {
            AlarmManager am = (AlarmManager) c.context().getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock(); // API 21
            if (info != null) next = info.getTriggerTime();
        } catch (RuntimeException e) {
            next = 0;
        }
        String said = AlarmQuery.sentence(next, System.currentTimeMillis(), c.tamil()) + AlarmQuery.limit(c.tamil());
        c.ask(said, reply -> {
            if (c.isYes(reply)) {
                c.launchAndEnd(DeviceControlHelper.openAlarmApp(c.context()), c.t("உங்கள் அலாரங்களைத் திறக்கிறேன்.", "Here are your alarms."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }
}
