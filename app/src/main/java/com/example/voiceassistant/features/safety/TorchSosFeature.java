package com.example.voiceassistant.features.safety;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "flash SOS with the torch" -> Morse SOS three times on the flashlight; "stop flashing" ends it. */
public class TorchSosFeature implements Feature {
    static final int REPEATS = 3;

    @Override
    public String id() {
        return "safety_torch_sos";
    }

    @Override
    public boolean matches(String command) {
        return SafetyText.isTorchSosCommand(command) || (SafetyText.isStopTorchSos(command) && TorchSos.isRunning());
    }

    // The torch built-in would treat "flash sos with the torch on" as a plain torch-on.
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        if (SafetyText.isStopTorchSos(command)) {
            TorchSos.stop();
            c.reply(c.t("SOS ஒளிச் சமிக்ஞையை நிறுத்தினேன்.", "Stopped the SOS flashing."));
            return;
        }
        if (!TorchSos.start(c.context(), MorseSos.pattern(REPEATS))) {
            c.reply(c.t("மன்னிக்கவும், டார்ச்சைப் பயன்படுத்த முடியவில்லை. கேமரா வேறு ஆப்பில் இயங்கிக்கொண்டிருக்கலாம்.",
                    "Sorry, I couldn't use the torch. The camera may be busy in another app."));
            return;
        }
        c.reply(c.t("டார்ச்சில் SOS மூன்று முறை ஒளிர்கிறது.", "Flashing SOS three times with the torch."));
    }
}
