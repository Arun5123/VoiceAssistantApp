package com.example.voiceassistant.features.vision;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/** "scan a QR code", "read this text", "read this document", "translate this sign": opens {@link VisionActivity}. */
public class VisionFeature implements Feature {
    private static final String TAG = "VisionFeature";

    @Override
    public String id() {
        return "vision";
    }

    @Override
    public boolean matches(String command) {
        return VisionCommand.matches(command);
    }

    /** "scan the Wi-Fi QR code" would otherwise toggle Wi-Fi; the phrases matched are camera-specific. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        VisionCommand vc = VisionCommand.parse(command);
        if (vc == null) vc = VisionCommand.parse("read this text");
        if (vc.tamilScript) {
            // ML Kit's on-device recogniser only reads Latin letters; don't open a camera that can't help.
            c.reply(c.t("மன்னிக்கவும், என் கேமரா உரை வாசிப்பான் தற்போது ஆங்கில எழுத்துகளை மட்டுமே படிக்கும், தமிழ் எழுத்துகளை இன்னும் படிக்க முடியாது.",
                    "Sorry, my on-device text reader only understands English letters for now. It can't read Tamil script yet."));
            return;
        }
        Context ctx = c.context();
        boolean launched;
        try {
            ctx.startActivity(VisionActivity.intent(ctx, vc.mode, c.tamil()));
            launched = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open the camera screen", e);
            launched = false;
        }
        c.launchAndEnd(launched, message(c, vc.mode));
    }

    private static String message(Conversation c, VisionCommand.Mode mode) {
        switch (mode) {
            case CODES:
                return c.t("கேமராவைத் திறக்கிறேன். QR குறியீடு அல்லது பார்கோடை நோக்கி காட்டுங்கள்.",
                        "Opening the camera. Point it at the QR code or barcode.");
            case DOCUMENT:
                return c.t("கேமராவைத் திறக்கிறேன். பக்கத்தை நோக்கி நிலையாகப் பிடித்து Read அழுத்துங்கள்.",
                        "Opening the camera. Point it at the page, hold steady and tap Read.");
            case TRANSLATE:
                return c.t("கேமராவைத் திறக்கிறேன். பலகையை நோக்கி காட்டி Translate அழுத்துங்கள், தமிழில் படித்துச் சொல்கிறேன்.",
                        "Opening the camera. Point it at the sign and tap Translate, and I'll read it in Tamil.");
            default:
                return c.t("கேமராவைத் திறக்கிறேன். எழுத்துகளை நோக்கி காட்டி Read அழுத்துங்கள்.",
                        "Opening the camera. Point it at the text and tap Read.");
        }
    }
}
