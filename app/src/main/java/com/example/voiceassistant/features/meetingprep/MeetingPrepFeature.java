package com.example.voiceassistant.features.meetingprep;

import android.content.Context;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Meeting prep: ten minutes before each calendar meeting Jarvis says what it is, when, who's in it
 * and where, and reads the related recent messages and emails (from the attendees, naming them, or
 * about the meeting's subject), then offers to look for that person's emails. Plain reminders with
 * nothing related ("Dentist") stay quiet. On by default.
 *
 * <p>Say: "prep me for my next meeting", "meeting prep now", "turn off meeting prep",
 * "turn on meeting prep", "is meeting prep on?".
 */
public class MeetingPrepFeature implements Feature {
    @Override
    public String id() {
        return "meetingprep";
    }

    @Override
    public boolean matches(String command) {
        return MeetingPrepCommands.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        MeetingPrepCommands.Type type = MeetingPrepCommands.parse(command);
        Context app = c.context().getApplicationContext();
        if (type == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        boolean calendar = CalendarHelper.hasPermission(app);
        switch (type) {
            case OFF:
                MeetingPrepSchedule.setOn(app, false);
                c.reply(c.t("சரி, கூட்டத்துக்கு முன் இனி சொல்ல மாட்டேன். அதற்காக வைத்திருந்த செய்திகளையும் அழித்துவிட்டேன்.",
                        "Okay, meeting prep is off. I've also cleared the messages I was keeping for it."));
                return;
            case ON:
                MeetingPrepSchedule.setOn(app, true);
                c.reply(calendar
                        ? c.t("சரி! ஒவ்வொரு கூட்டத்துக்கும் 10 நிமிடம் முன் அதைப் பற்றியும் தொடர்புடைய செய்திகளையும் சொல்கிறேன்.",
                        "Done! Ten minutes before each meeting I'll tell you about it and read any related messages.")
                        : c.t("சரி. ஆனால் நாட்காட்டியைப் படிக்க அனுமதி தேவை. அமைப்புகளில் Calendar அனுமதியை இயக்குங்கள்.",
                        "Okay. I'll need calendar access for it, so please allow Calendar for Jarvis in Settings."));
                return;
            case STATUS:
                boolean on = MeetingPrepSchedule.isOn(app);
                c.reply(!on ? c.t("கூட்டத் தயாரிப்பு நிறுத்தப்பட்டுள்ளது. 'meeting prep ஐ இயக்கு' என்று சொல்லுங்கள்.",
                        "Meeting prep is off. Say 'turn on meeting prep' to start it.")
                        : calendar ? c.t("ஆம், ஒவ்வொரு கூட்டத்துக்கும் 10 நிமிடம் முன் சொல்கிறேன்.", "Yes, I prep you ten minutes before each meeting.")
                        : c.t("இயக்கத்தில் உள்ளது, ஆனால் நாட்காட்டி அனுமதி இல்லை.", "It's on, but I can't read your calendar yet. Please allow Calendar in Settings."));
                return;
            default:
                c.progress(c.t("ஒரு நொடி...", "One moment..."), null);
                MeetingPrepSchedule.prepNow(c);
        }
    }
}
