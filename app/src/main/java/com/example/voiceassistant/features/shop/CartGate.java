package com.example.voiceassistant.features.shop;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

/**
 * Batch 15 (D6): pressing Add to cart is OFF by default until it passes a phone test. The owner switches it with
 * "turn on add to cart" / "turn off add to cart"; "is add to cart on" says which. Price checks and opening an item or the cart
 * keep working while it is off. Turning it on never weakens the rules: Jarvis still presses only Add to cart, after a spoken
 * number or yes, and never Buy, Place order or Pay. Store "shop", key "cart_on"; no older key existed, so every install starts off.
 */
public final class CartGate {
    private CartGate() {}

    static final String STORE = "shop";
    static final String KEY = "cart_on";

    /** JVM tests only (no Context there): null uses the saved switch. */
    static volatile Boolean testOverride;

    public static boolean on(Context ctx) {
        Boolean t = testOverride;
        if (t != null) return t;
        try {
            return ctx != null && JsonStore.of(ctx.getApplicationContext(), STORE).flag(KEY, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void set(Context ctx, boolean on) {
        try {
            JsonStore.of(ctx.getApplicationContext(), STORE).put(KEY, on);
        } catch (RuntimeException ignored) {
            // stays as it was; the reply below still says what was asked
        }
    }

    /** The one honest sentence when the owner asks for an add while the switch is off. */
    static String offLine(boolean ta) {
        return ta ? "கார்ட்டில் சேர்ப்பது போனில் சோதிக்கப்படும் வரை அணைந்திருக்கிறது; இயக்க \"turn on add to cart\" என்று சொல்லுங்கள்."
                : "Adding to the cart is off until it passes a phone test; say \"turn on add to cart\" to switch it on.";
    }

    static String onLine(boolean ta) {
        return ta ? "சரி, கார்ட்டில் சேர்ப்பது இயங்குகிறது. நீங்கள் எண் அல்லது ஆம் சொன்ன பிறகே Add to cart மட்டும் அழுத்துவேன்; வாங்கு, ஆர்டர், பணம் செலுத்து பட்டன்களை ஒருபோதும் அழுத்த மாட்டேன்."
                : "Okay, adding to the cart is on. I'll press only Add to cart, and only after you say the number or yes; I never press Buy, Place order or Pay.";
    }

    static String offDoneLine(boolean ta) {
        return ta ? "சரி, கார்ட்டில் சேர்ப்பதை அணைத்தேன். விலை ஒப்பீடும் திறப்பதும் தொடரும்."
                : "Okay, adding to the cart is off. Price checks and opening items still work.";
    }

    static String statusLine(boolean on, boolean ta) {
        if (on) return ta ? "ஆம், கார்ட்டில் சேர்ப்பது இயங்குகிறது." : "Yes, adding to the cart is on.";
        return offLine(ta);
    }
}
