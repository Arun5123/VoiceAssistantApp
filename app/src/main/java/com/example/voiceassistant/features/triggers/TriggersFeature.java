package com.example.voiceassistant.features.triggers;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Bluetooth reminders and car mode (place reminders themselves are features/geo). The user can say:
 * <ul>
 *   <li>"remind me to buy milk when I connect to the car Bluetooth", "when my earbuds connect remind me to call Amma",
 *       "remind me to lock the car when I disconnect from the car", "remind me to stretch when I get in the car";</li>
 *   <li>"remind me to take my umbrella when I leave here" (names this spot, then features/geo watches it);</li>
 *   <li>"what reminders do I have for places" (place and Bluetooth), "what are my Bluetooth reminders",
 *       "cancel the milk reminder", "delete all Bluetooth reminders";</li>
 *   <li>"which Bluetooth devices do I have", "what's connected to Bluetooth";</li>
 *   <li>"this is my car Bluetooth", "my car Bluetooth is MH Car Kit", "when I connect to my car Bluetooth, start driving mode",
 *       "turn off auto driving mode", "forget my car Bluetooth", "what is my car Bluetooth".</li>
 * </ul>
 * In the car (with car mode on): "Driving mode on. I'll read messages and you can reply by voice."; when it
 * disconnects: "Driving mode is off. Ravi messaged you. Want to hear what else you missed?".
 * Early pass: the Bluetooth built-in would otherwise open Bluetooth settings for any sentence with "Bluetooth".
 */
public class TriggersFeature implements Feature {
    @Override
    public String id() {
        return "triggers";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return TriggerCommand.parse(command, BtStore.cached()).kind != TriggerCommand.Kind.NONE;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        BtStore.warmUp(ctx);
        TriggerCommand t = TriggerCommand.parse(command, BtStore.cached());
        switch (t.kind) {
            case BT_ADD: TriggerFlows.add(c, t.task, t.device, t.connect); break;
            case LEAVE_HERE: TriggerFlows.leaveHere(c, t.task, t.connect); break;
            case LIST_ALL: TriggerFlows.listAll(c); break;
            case LIST_BT: TriggerFlows.listBt(c); break;
            case CANCEL: TriggerFlows.cancel(c, t.text); break;
            case CANCEL_ALL: TriggerFlows.cancelAll(c); break;
            case DEVICES: TriggerFlows.devices(c, t.connect); break;
            case CAR_SET: TriggerFlows.carSet(c, t.device); break;
            case CAR_AUTO_ON: TriggerFlows.autoOn(c, t.device); break;
            case CAR_AUTO_OFF: TriggerFlows.autoOff(c, TriggerCommand.normalise(command).startsWith("forget")); break;
            case CAR_STATUS: TriggerFlows.carStatus(c); break;
            default:
                c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that. Try: remind me to buy milk when I connect to the car."));
        }
    }

    /** Application start (FeatureHooks.onAppStart): fills the matcher caches. */
    public static void onAppStart(Context context) {
        BtStore.warmUp(context.getApplicationContext());
    }
}
