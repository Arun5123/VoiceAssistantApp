package com.example.voiceassistant.features.irremote;

import android.content.Context;
import android.hardware.ConsumerIrManager;
import android.util.Log;

/** The phone's IR blaster (ConsumerIrManager). Most phones since about 2016 don't have one. */
final class IrTransmitter {
    private static final String TAG = "IrTransmitter";

    private IrTransmitter() {}

    static boolean hasEmitter(Context context) {
        ConsumerIrManager ir = manager(context);
        try {
            return ir != null && ir.hasIrEmitter();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Sends the signal {@code times} times (blocking: call off the main thread). False when it failed. */
    static boolean send(Context context, IrCodes.Signal s, int times) {
        ConsumerIrManager ir = manager(context);
        if (ir == null) return false;
        try {
            for (int i = 0; i < times; i++) {
                ir.transmit(s.frequency, s.pattern);
                if (i < times - 1) Thread.sleep(120);
            }
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (RuntimeException e) { // SecurityException without TRANSMIT_IR, IllegalArgumentException for a bad frequency
            Log.w(TAG, "IR transmit failed: " + e.getMessage());
            return false;
        }
    }

    private static ConsumerIrManager manager(Context context) {
        return (ConsumerIrManager) context.getApplicationContext().getSystemService(Context.CONSUMER_IR_SERVICE);
    }
}
