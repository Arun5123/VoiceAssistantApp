package com.example.voiceassistant.features.payguard;

import java.util.ArrayList;
import java.util.List;

/**
 * The spoken answer to "why can't I pay in GPay": what is switched on right now that can get in a payment app's way.
 * Pure: the facts are read by {@link PayGuard} and passed in.
 */
public final class PayChecklist {
    private PayChecklist() {}

    /** What is on right now. {@code appName} is the app the owner named, or null. */
    public static final class Facts {
        public final boolean accessibilityOn;
        public final boolean overlayOn;
        public final boolean bubbleOn;
        public final boolean developerOn;
        public final boolean usbDebugOn;
        public final boolean stepAsideOn;
        public final String appName;

        public Facts(boolean accessibilityOn, boolean overlayOn, boolean bubbleOn, boolean developerOn,
                     boolean usbDebugOn, boolean stepAsideOn, String appName) {
            this.accessibilityOn = accessibilityOn;
            this.overlayOn = overlayOn;
            this.bubbleOn = bubbleOn;
            this.developerOn = developerOn;
            this.usbDebugOn = usbDebugOn;
            this.stepAsideOn = stepAsideOn;
            this.appName = appName;
        }
    }

    /** The reply, in English or Tamil. Never empty. Short enough to hear in one go. */
    public static String build(Facts f, boolean tamil) {
        List<String> items = items(f, tamil);
        String who = f.appName == null || f.appName.isEmpty() ? "" : (tamil ? f.appName + " க்கு " : " for " + f.appName);
        if (items.isEmpty()) {
            return tamil
                    ? "ஜார்விஸிலிருந்து பணம் செலுத்தலைத் தடுக்கக்கூடியவை எதுவும் ஆன் ஆக இல்லை. "
                    + "இன்னும் மறுத்தால், திரையில் வரும் பிழிச் செய்தியை அப்படியே சொல்லுங்கள்."
                    : "Nothing from Jarvis that I can see should block payments" + who + ". "
                    + "If it still refuses, tell me the exact error text.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(tamil ? "இப்போது ஆன் ஆக உள்ளவை" + who + ": " : "Right now, these are on" + who + ". ");
        for (String item : items) sb.append(item).append(' ');
        sb.append(tamil
                ? "அவற்றை அணைத்துவிட்டு மீண்டும் முயலுங்கள். படிகள் PAYMENT_APPS வழிகாட்டியில் உள்ளன."
                : "Switch those off and try again. The steps are in the payment apps guide.");
        return sb.toString().trim();
    }

    /** The lines for what is on, in the order the owner should switch them off. Empty when nothing blocks. */
    static List<String> items(Facts f, boolean tamil) {
        List<String> out = new ArrayList<>();
        if (f.accessibilityOn) {
            out.add(tamil
                    ? (f.stepAsideOn ? "ஜார்விஸின் திரை வாசிப்பு ஆன். பணம் செலுத்தும் ஆப் திறந்ததும் நான் அதை அணைப்பேன்."
                    : "ஜார்விஸின் திரை வாசிப்பு (அணுகல்) ஆன். பணம் செலுத்தும் முன் அதை அணையுங்கள்.")
                    : (f.stepAsideOn
                    ? "Jarvis's screen reading is on. Because step-aside is on, I switch it off myself when a payment app opens."
                    : "Jarvis's screen reading, the accessibility service, is on. Switch it off before you pay."));
        }
        if (f.overlayOn) {
            out.add(tamil ? "மற்ற ஆப்களின் மேல் வரைய ஜார்விஸுக்கு அனுமதி ஆன். அதை அணையுங்கள்."
                    : "Jarvis may draw over other apps. Switch that off before you pay.");
        }
        if (f.bubbleOn) {
            out.add(tamil ? "ஜார்விஸ் மிதக்கும் பட்டன் ஆன். அதை அணையுங்கள்."
                    : "The floating Jarvis bubble is on. Turn it off before you pay.");
        }
        if (f.developerOn) {
            out.add(tamil ? "டெவலப்பர் விருப்பங்கள் ஆன். சோதனை முடிந்ததும் அணையுங்கள்."
                    : "Developer options are on. Turn them off after testing.");
        }
        if (f.usbDebugOn) {
            out.add(tamil ? "USB பிழைதிருத்தம் ஆன். சோதனை முடிந்ததும் அணையுங்கள்."
                    : "USB debugging is on. Turn it off after testing.");
        }
        return out;
    }
}
