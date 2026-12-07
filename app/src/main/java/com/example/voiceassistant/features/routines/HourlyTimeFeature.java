package com.example.voiceassistant.features.routines;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "Announce the time every hour" / "stop hourly announcements": 7 AM to 10 PM, only while listening. */
public class HourlyTimeFeature implements Feature {
    @Override
    public String id() {
        return "routines.hourly";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;   // "stop hourly announcements" would otherwise hit the short "stop" command
    }

    @Override
    public boolean matches(String command) {
        ReminderCommands.Action a = ReminderCommands.classify(command);
        return a == ReminderCommands.Action.HOURLY_ON || a == ReminderCommands.Action.HOURLY_OFF;
    }

    @Override
    public void handle(Conversation c, String command) {
        boolean on = ReminderCommands.classify(command) == ReminderCommands.Action.HOURLY_ON;
        boolean was = RoutineStore.isHourlyOn(c.context());
        RoutineScheduler.setHourly(c.context(), on);
        if (on) {
            c.reply(was
                    ? c.t("ஒவ்வொரு மணி நேர அறிவிப்பு ஏற்கனவே இயக்கத்தில் உள்ளது.",
                            "Hourly time announcements are already on.")
                    : c.t("சரி, நான் கேட்டுக்கொண்டிருக்கும்போது காலை 7 முதல் இரவு 10 மணி வரை ஒவ்வொரு மணி நேரமும் நேரத்தைச் சொல்கிறேன்.",
                            "Okay. While I'm listening, I'll announce the time every hour from 7 AM to 10 PM."));
        } else {
            c.reply(was
                    ? c.t("சரி, ஒவ்வொரு மணி நேர அறிவிப்பை நிறுத்திவிட்டேன்.", "Okay, hourly time announcements are off.")
                    : c.t("ஒவ்வொரு மணி நேர அறிவிப்பு ஏற்கனவே நிறுத்தப்பட்டுள்ளது.", "Hourly time announcements are already off."));
        }
    }
}
