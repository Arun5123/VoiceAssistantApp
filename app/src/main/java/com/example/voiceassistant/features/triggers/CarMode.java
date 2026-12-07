package com.example.voiceassistant.features.triggers;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.comms.DrivingModeFeature;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * Car mode: when the car's Bluetooth connects, the existing driving mode (features/comms) goes on and
 * new messages are offered aloud ("New WhatsApp message from Ravi. Shall I read it?", then reply by voice);
 * when it disconnects, driving mode goes off and the user hears who messaged.
 *
 * <p>Driving mode is switched through {@link DrivingModeFeature}'s public voice entry with a
 * {@link Conversations.Headless} conversation: its "Shall I turn it on?" is answered yes, because the user
 * agreed to exactly this when setting up car mode ("when I connect to my car, start driving mode").
 */
final class CarMode {
    private CarMode() {}

    /** Turns driving mode on; returns what to say, or null when it was already started by the car. */
    static String start(Context context) {
        Context app = context.getApplicationContext();
        if (BtStore.startedDriving(app)) return null;
        // Offer new messages aloud while driving (Jarvis's own "announce notifications" setting), restored afterwards.
        BtStore.setPrevAnnounce(app, ConfigManager.isAnnounceNotifications(app));
        ConfigManager.setAnnounceNotifications(app, true);
        Conversations.Headless h = new Conversations.Headless(app);
        new DrivingModeFeature().handle(h, "turn on driving mode");
        BtStore.setStartedDriving(app, true);
        boolean tamil = Jarvis.tamil(app);
        String line = tamil ? "டிரைவிங் மோட் ஆன். மெசேஜ்களைப் படித்துச் சொல்கிறேன், குரலிலேயே பதில் சொல்லலாம்."
                : "Driving mode on. I'll read messages and you can reply by voice.";
        if (!NotificationReaderService.isEnabled(app)) {
            line += tamil ? " ஆனால் மெசேஜ்களைப் படிக்க Notification access வேண்டும்; வண்டியை நிறுத்தியதும் அதை ஆன் செய்யுங்கள்."
                    : " But I need notification access to see messages; please switch it on when you've parked.";
        }
        return line;
    }

    /**
     * Turns driving mode off if the car turned it on; returns "Driving mode is off. Ravi messaged you."
     * or null when there was nothing to turn off.
     */
    static String stop(Context context) {
        Context app = context.getApplicationContext();
        if (!BtStore.startedDriving(app)) return null;
        BtStore.setStartedDriving(app, false);
        ConfigManager.setAnnounceNotifications(app, BtStore.prevAnnounce(app));
        Conversations.Headless h = new Conversations.Headless(app);
        new DrivingModeFeature().handle(h, "turn off driving mode");
        String said = h.last == null ? "" : h.last;
        // The user already turned it off by voice: nothing to report.
        if (said.contains("wasn't on") || said.contains("எதுவும் ஆனில் இல்லை")) return null;
        return said;
    }
}
