package com.example.voiceassistant.features.shop;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;

import java.util.function.BiConsumer;

/**
 * "Add number 2 to the cart" (spoken or tapped on the compare screen): opens that row's app on that product and presses only
 * Add to cart ({@link ShopEngine#addToCartChecked}), then reports what the screen showed. Shared by the voice flow and the tap.
 */
public final class ShopCart {
    private ShopCart() {}

    /**
     * Runs the add for list number {@code number}. {@code done} gets the row's offer and the sentence to speak; the result is
     * null when nothing was tried (stale list, phone locked, accessibility off), in which case the sentence says why.
     */
    public static void add(Context ctx, int number, boolean ta, BiConsumer<CartCheck.Result, String> done) {
        if (!CartGate.on(ctx)) {
            done.accept(null, CartGate.offLine(ta));
            return;
        }
        if (!ShopSession.fresh() || ShopSession.numbered().isEmpty()) {
            done.accept(null, ta ? "முதலில் ஒரு பொருளைத் தேடச் சொல்லுங்கள்." : "Ask me to look something up first.");
            return;
        }
        Compare.Row row = ShopSession.row(number);
        if (row == null) {
            done.accept(null, AddReport.outOfRange(number, ShopSession.numbered().size(), ta));
            return;
        }
        final Offer o = row.offer;
        if (o.isFood()) {
            done.accept(null, ta ? "உணவை நீங்களே உணவு ஆப்பில் சேர்க்க வேண்டும்." : "For food, add it in the food app yourself.");
            return;
        }
        final Context c = ctx.getApplicationContext();
        if (ShopEngine.isBusy()) {
            done.accept(null, ta ? "இன்னும் தேடிக்கொண்டிருக்கிறேன்." : "I'm still checking.");
            return;
        }
        if (ShopEngine.phoneLocked(c)) {
            done.accept(null, ta ? "முதலில் போனை அன்லாக் செய்யுங்கள்." : "Unlock your phone first.");
            return;
        }
        if (!ShopScreen.available()) {
            boolean opened = ShopEngine.open(c, o.platform, Ranker.shortTitle(o.title));
            done.accept(null, ta ? "அணுகல்தன்மை இயக்கப்படவில்லை, அதனால் நான் பட்டனை அழுத்த முடியாது. " + o.platform.label + " ஐத் திறந்தேன்; நீங்களே சேர்க்கவும்."
                    : "Accessibility isn't on, so I can't press the button. " + (opened ? "I opened " + o.platform.label + "; please add it yourself." : "I couldn't open " + o.platform.label + "."));
            return;
        }
        ShopEngine.addToCartChecked(c, o, r -> done.accept(r, AddReport.say(r, o, ta)));
    }

    /** The tap on a row's "Add to cart" button: same steps, the answer is spoken as one line. */
    public static void addFromTap(Context ctx, int number) {
        final boolean ta = Jarvis.tamil(ctx);
        add(ctx, number, ta, (r, say) -> Jarvis.announce(say));
    }
}
