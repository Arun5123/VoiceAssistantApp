package com.example.voiceassistant.features.schedmsg;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

/** The spoken and notification wording for scheduled messages (English and Tamil). Pure Java. */
final class SchedMsgText {
    private SchedMsgText() {}

    /** Why a send was put off, finishing "The message to Ravi is waiting ...". */
    static String waitReason(String how, boolean ta) {
        switch (how == null ? "" : how) {
            case "screen_off":
            case "locked":
                return ta ? "போன் லாக் ஆக இருப்பதால் காத்திருக்கிறது; திறந்தவுடன் அனுப்புவேன்." : "until you unlock the phone.";
            case "in_call":
                return ta ? "நீங்கள் அழைப்பில் இருப்பதால் காத்திருக்கிறது." : "until your call ends.";
            default:
                return ta ? "நீங்கள் வேறு ஆப் பயன்படுத்துவதால் காத்திருக்கிறது." : "because another app is open on the screen.";
        }
    }

    /** Why a send failed, in a few words. */
    static String failReason(String how, boolean ta) {
        switch (how == null ? "" : how) {
            case "no_sms_permission": return ta ? "SMS அனுப்ப அனுமதி இல்லை" : "Jarvis has no permission to send SMS";
            case "no_number": return ta ? "அவரது எண் கிடைக்கவில்லை" : "I don't have their number";
            case "no_accessibility": return ta ? "Accessibility அனுமதி இல்லை" : "Jarvis's accessibility access is off";
            case "app_not_drivable": return ta ? "அந்த ஆப்பை இயக்க முடியாது" : "I can't drive that app";
            case "chat_not_confirmed": return ta ? "சரியான அரட்டையைத் திறக்க முடியவில்லை" : "I couldn't open the right chat";
            case "send_button_not_found": return ta ? "Send பொத்தான் கிடைக்கவில்லை" : "I couldn't find the Send button";
            case "open_failed": return ta ? "ஆப் திறக்கவில்லை" : "the app didn't open";
            case "screen_off": case "locked": case "in_call": case "screen_in_use": case "unknown_screen":
                return ta ? "போன் நீண்ட நேரம் பிஸியாக இருந்தது" : "the phone stayed locked or busy for too long";
            default: return ta ? "ஏதோ தவறு நடந்தது" : "something went wrong";
        }
    }

    /** "to Ravi on Friday at 10 AM on WhatsApp: "..."" lines for "what messages are scheduled?". */
    static String list(List<ScheduledMessage> all, boolean ta, LongFunction<String> when) {
        if (all.isEmpty()) {
            return ta ? "திட்டமிட்ட மெசேஜ்கள் எதுவும் இல்லை." : "You don't have any scheduled messages.";
        }
        List<String> parts = new ArrayList<>();
        for (ScheduledMessage m : all) {
            String app = ScheduledMessage.appLabel(m.app, ta);
            parts.add(ta ? m.person + " அவர்களுக்கு " + when.apply(m.at) + ", " + app + "-இல்: \"" + m.text + "\""
                    : "to " + m.person + " " + when.apply(m.at) + " on " + app + ": \"" + m.text + "\"");
        }
        String head = all.size() == 1
                ? (ta ? "ஒரு மெசேஜ் திட்டமிடப்பட்டுள்ளது: " : "One message is scheduled, ")
                : (ta ? all.size() + " மெசேஜ்கள் திட்டமிடப்பட்டுள்ளன. " : "You have " + all.size() + " scheduled messages. ");
        if (all.size() == 1) return head + parts.get(0) + (ta ? "." : ".");
        StringBuilder sb = new StringBuilder(head);
        for (int i = 0; i < parts.size(); i++) {
            String p = parts.get(i);
            sb.append(ta ? p : Character.toUpperCase(p.charAt(0)) + p.substring(1)).append(". ");
        }
        return sb.toString().trim();
    }
}
