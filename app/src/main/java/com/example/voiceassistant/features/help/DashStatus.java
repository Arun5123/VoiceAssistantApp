package com.example.voiceassistant.features.help;

import android.content.Context;

import com.example.voiceassistant.features.callanswer.AnswerConfig;
import com.example.voiceassistant.features.callanswer.AnswerMode;
import com.example.voiceassistant.features.callanswer.AnswerPrefs;
import com.example.voiceassistant.features.companion.Companion;
import com.example.voiceassistant.features.dialer.DialerRole;
import com.example.voiceassistant.features.payguard.PayGuardPrefs;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.VoiceAssistantService;

import java.util.ArrayList;
import java.util.List;

/** Reads the phone's current switches into the "At a glance" rows. Each read is guarded so one failure never hides the card. */
public final class DashStatus {
    private DashStatus() {}

    public static List<StatusModel.Item> read(Context c) {
        List<StatusModel.Item> out = new ArrayList<>();
        out.add(callAnswer(c));
        out.add(phoneApp(c));
        out.add(screen(c));
        out.add(notifs(c));
        out.add(pay(c));
        out.add(companion(c));
        out.add(wake());
        return out;
    }

    private static StatusModel.Item callAnswer(Context c) {
        boolean on = false;
        String en = "Off. Tap to set up.", ta = "நிறுத்தம். அமைக்கத் தட்டவும்.";
        try {
            AnswerConfig cfg = AnswerPrefs.config(c);
            on = cfg.enabled;
            if (on) {
                String mode = cfg.mode == AnswerMode.ALWAYS_TEXT ? "texts back" : "smart";
                String modeTa = cfg.mode == AnswerMode.ALWAYS_TEXT ? "குறுஞ்செய்தி" : "ஸ்மார்ட்";
                en = "Answers " + cfg.who.label(false) + " after " + cfg.delaySec + " s (" + mode + ")";
                ta = cfg.who.label(true) + " அழைப்புகளை " + cfg.delaySec + " வி பின் எடுக்கும் (" + modeTa + ")";
            }
        } catch (RuntimeException e) {
            on = false;
        }
        return new StatusModel.Item(StatusModel.Key.CALL_ANSWER, on, "Call answering", "அழைப்பு பதில்", en, ta);
    }

    private static StatusModel.Item phoneApp(Context c) {
        boolean on = DialerRole.held(c);
        return new StatusModel.Item(StatusModel.Key.PHONE_APP, on, "Phone app", "போன் ஆப்",
                on ? "Jarvis is your phone app" : "Samsung phone app. Tap to choose.",
                on ? "ஜார்விஸ் உங்கள் போன் ஆப்" : "சாம்சங் போன் ஆப். தேர்வு செய்யத் தட்டவும்.");
    }

    private static StatusModel.Item screen(Context c) {
        boolean on = false;
        try {
            on = AssistantAccessibilityService.isEnabled(c);
        } catch (RuntimeException e) {
            on = false;
        }
        return new StatusModel.Item(StatusModel.Key.SCREEN, on, "Screen reading", "திரை வாசிப்பு",
                on ? "Jarvis can read and tap in other apps" : "Off. Tap to switch on in Accessibility.",
                on ? "பிற ஆப்களில் படிக்கவும் தட்டவும் முடியும்" : "நிறுத்தம். அணுகல்தன்மையில் இயக்கத் தட்டவும்.");
    }

    private static StatusModel.Item notifs(Context c) {
        boolean on = false;
        try {
            on = NotificationReaderService.isEnabled(c);
        } catch (RuntimeException e) {
            on = false;
        }
        return new StatusModel.Item(StatusModel.Key.NOTIFS, on, "Notification access", "அறிவிப்பு அணுகல்",
                on ? "Jarvis can see new messages and alerts" : "Off. Tap to allow.",
                on ? "புதிய செய்திகளையும் அறிவிப்புகளையும் பார்க்கலாம்" : "நிறுத்தம். அனுமதிக்கத் தட்டவும்.");
    }

    private static StatusModel.Item pay(Context c) {
        boolean on = false;
        try {
            on = PayGuardPrefs.isStepAside(c);
        } catch (RuntimeException e) {
            on = false;
        }
        return new StatusModel.Item(StatusModel.Key.PAY, on, "Payment step-aside", "பணம் செலுத்தும்போது விலகல்",
                on ? "Jarvis steps aside in GPay and bank apps" : "Off: payment apps may refuse to pay. Tap to switch on.",
                on ? "GPay, வங்கி ஆப்களில் ஜார்விஸ் விலகி இருக்கும்" : "நிறுத்தம்: பணம் செலுத்த ஆப்கள் மறுக்கலாம். இயக்கத் தட்டவும்.");
    }

    private static StatusModel.Item companion(Context c) {
        boolean saving = false, mode = false;
        try {
            saving = Companion.isCapturing(c);
            mode = Companion.isModeOn(c);
        } catch (RuntimeException e) {
            saving = false;
        }
        String en = saving ? "Saving incoming messages" + (mode ? ", companion mode on" : "") : "Not saving messages. Tap to switch on.";
        String ta = saving ? "வரும் செய்திகளைச் சேமிக்கிறது" + (mode ? ", துணை முறை இயக்கத்தில்" : "") : "செய்திகளைச் சேமிக்கவில்லை. இயக்கத் தட்டவும்.";
        return new StatusModel.Item(StatusModel.Key.COMPANION, saving, "Companion and message saving", "துணை மற்றும் செய்தி சேமிப்பு", en, ta);
    }

    private static StatusModel.Item wake() {
        VoiceAssistantService.State s = VoiceAssistantService.getState();
        boolean on = s != VoiceAssistantService.State.STOPPED && s != VoiceAssistantService.State.PAUSED;
        return new StatusModel.Item(StatusModel.Key.WAKE, on, "Wake word listening", "விழிப்புச் சொல் கேட்டல்",
                on ? "Listening for the wake word" : "Paused or stopped. Tap to start.",
                on ? "விழிப்புச் சொல்லுக்காகக் கேட்கிறது" : "நிறுத்தம். தொடங்கத் தட்டவும்.");
    }

    /** Tap on a payment or message-saving row flips the switch; returns the toast text, or null when the row opens a screen instead. */
    public static String toggle(Context c, StatusModel.Key key, boolean ta) {
        try {
            if (key == StatusModel.Key.PAY) {
                boolean now = !PayGuardPrefs.isStepAside(c);
                PayGuardPrefs.setStepAside(c, now);
                return now ? (ta ? "பணம் செலுத்தும்போது விலகல் இயக்கம்" : "Payment step-aside is on")
                        : (ta ? "பணம் செலுத்தும்போது விலகல் நிறுத்தம்" : "Payment step-aside is off");
            }
            if (key == StatusModel.Key.COMPANION) {
                boolean now = !Companion.isCapturing(c);
                Companion.setCapturing(c, now);
                return now ? (ta ? "செய்தி சேமிப்பு இயக்கம்" : "Message saving is on")
                        : (ta ? "செய்தி சேமிப்பு நிறுத்தம்" : "Message saving is off");
            }
        } catch (RuntimeException e) {
            return ta ? "மாற்ற முடியவில்லை" : "Could not change that";
        }
        return null;
    }
}
