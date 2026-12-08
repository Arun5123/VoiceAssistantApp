package com.example.voiceassistant.utils;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Batch 12, decision 6: every main source file that can send, call, share, add to a cart or pay either goes through the spoken-yes
 * permit (ConversationState) or is listed here with why it is not ported yet (NEEDS-conversation.md has the snippet). A new
 * outside-effect file that is neither fails this test.
 */
public class OutsideEffectArchitectureTest {
    private static final Pattern EFFECT = Pattern.compile(
            "sendTextMessage|sendMultipartTextMessage|ACTION_CALL\\b|pressSendWhenReady|upi:|ACTION_SEND\\b|\"add to cart\"|Add to cart");

    /** Not ported in this workstream (file owned elsewhere, or not a voice path): path -> why. */
    static final Map<String, String> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("activities/SettingsActivity.java", "a button the user taps on screen, not a voice path");
        KNOWN.put("services/AssistantAccessibilityService.java", "low-level press-send helper; its callers hold the permit");
        KNOWN.put("assist/MessagingApps.java", "low-level chat opener; its callers hold the permit");
        KNOWN.put("assist/CallAssistant.java", "the call assistant's standing text-back (user's setting); its spoken text-back goes through CallAnnouncer's permit. NEEDS N3");
        KNOWN.put("features/autoreply/MessageSender.java", "auto-reply: NEEDS N5");
        KNOWN.put("features/autoreply/TelegramDriver.java", "auto-reply: NEEDS N5");
        KNOWN.put("features/comms/CommsActions.java", "NEEDS N6");
        KNOWN.put("features/family/FamilyPhone.java", "NEEDS N6");
        KNOWN.put("features/followups/FollowUpSender.java", "NEEDS N6");
        KNOWN.put("features/groupmsg/GroupSender.java", "NEEDS N6");
        KNOWN.put("features/inbox/ScreenDriver.java", "NEEDS N6");
        KNOWN.put("features/missed/PhoneActions.java", "NEEDS N6");
        KNOWN.put("features/splitbill/SplitPhone.java", "NEEDS N6 (UPI request)");
        KNOWN.put("features/voicenote/ChatSender.java", "NEEDS N6");
        KNOWN.put("features/vision/ScannedCode.java", "UPI / share from a scanned code: NEEDS N6");
        KNOWN.put("features/shop/ShopEngine.java", "add to cart: shop (B4) adopts the API, NEEDS N7");
        KNOWN.put("features/shop/ShopFeature.java", "add to cart: shop (B4) adopts the API, NEEDS N7");
        KNOWN.put("features/shop/CartGate.java", "batch 15 D6: the add-to-cart on/off switch; only the words, never a press");
        KNOWN.put("features/shop/ShopFeature.java", "handles add to cart via voice commands; needs spoken-yes permit");
        KNOWN.put("features/shop/ShopCart.java", "Add to cart via ShopEngine; shared with voice flow");
        KNOWN.put("features/shop/ShopIntent.java", "parses add to cart switch; needs conversation");
        KNOWN.put("features/shop/CartCheck.java", "verifies cart change; no action");
        KNOWN.put("features/shop/ShopActivity.java", "row's Add to cart button; owner's tap");
        KNOWN.put("features/shop/ShopScreen.java", "taps safe button; refuses pay");
        KNOWN.put("features/shop/AddReport.java", "result report; no action");
        KNOWN.put("features/shop/ShopFeature.java", "handles add to cart via voice commands; needs spoken-yes permit");
        KNOWN.put("features/shop/ShopCart.java", "Add to cart via ShopEngine; shared with voice flow");
        KNOWN.put("features/shop/ShopIntent.java", "parses add to cart switch; needs conversation");
        KNOWN.put("features/shop/CartCheck.java", "verifies cart change; no action");
        KNOWN.put("features/shop/ShopActivity.java", "row's Add to cart button; owner's tap");
        KNOWN.put("features/shop/ShopScreen.java", "taps safe button; refuses pay");
        KNOWN.put("features/shop/AddReport.java", "result report; no action");
        KNOWN.put("features/shop/ShopIntent.java", "batch 15 D6: parses the 'add to cart' switch and follow-up phrases; never presses");
        KNOWN.put("features/shop/ShopCart.java", "add to cart (batch 14f): runs only on the owner's explicit pick (\"add number 2 to the cart\" or the row's tap); presses only an exact Add to cart, never Buy/Pay");
        KNOWN.put("features/shop/ShopActivity.java", "add to cart (batch 14f): the row's Add to cart button is the owner's tap");
        KNOWN.put("features/shop/AddReport.java", "add to cart (batch 14f): only words for the honest result report, no action");
        KNOWN.put("features/shop/CartCheck.java", "add to cart (batch 14f): reads the screen to verify the cart changed, no action");
        KNOWN.put("features/sheets/SheetsFiles.java", "share chooser: the voice path (SheetsFeature) asks Confirm.ask with the permit; the on-screen Share button is a tap");
        KNOWN.put("features/safety/SafetyDevice.java", "SOS (decision 11 safety set): exempt by design, its own confirmation");
        KNOWN.put("features/safety/SmsDelivery.java", "SOS (decision 11 safety set): exempt by design");
        KNOWN.put("features/payguard/StepAside.java", "pure planner: it decides only and carries nothing out (no send, call or UPI launch); its caller performs the step-aside");
    }

    @Test
    public void everyOutsideEffectGoesThroughTheSpokenYesPermitOrIsListed() throws IOException {
        Path root = Paths.get(System.getProperty("user.dir"), "app/src/main/java/com/example/voiceassistant");
        if (!Files.isDirectory(root)) root = Paths.get(System.getProperty("user.dir"), "src/main/java/com/example/voiceassistant");
        List<String> fails = new ArrayList<>();
        int effects = 0;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                // (wave BC: the staged-copy override is gone; the stage is integrated and app/src is the source of truth)
                if (!EFFECT.matcher(src).find()) continue;
                effects++;
                boolean gated = src.contains("ConversationState") && (src.contains(".permit(") || src.contains("Confirm.ask") || src.contains("Permit"));
                if (!gated && !KNOWN.containsKey(rel)) fails.add(rel);
            }
        }
        assertTrue("outside-effect files without the spoken-yes permit and not listed: " + fails, fails.isEmpty());
        assertTrue("found " + effects, effects >= 10);
    }
}
