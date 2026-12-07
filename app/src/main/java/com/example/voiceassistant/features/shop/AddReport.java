package com.example.voiceassistant.features.shop;

/** What Jarvis says after an add-to-cart attempt, worded so it never claims more than the screen showed. Pure Java. */
public final class AddReport {
    private AddReport() {}

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    public static String say(CartCheck.Result r, Offer o, boolean ta) {
        String app = o.platform.label;
        String what = Ranker.shortTitle(o.title);
        switch (r) {
            case ADDED:
                return t(ta, what + " ஐ " + app + " கார்ட்டில் சேர்த்துவிட்டேன். நான் கார்ட்டில் சேர் பட்டனை மட்டுமே அழுத்தினேன்.",
                        "Added to your " + app + " cart: " + what + ". I pressed only Add to cart.");
            case PRESSED:
                return t(ta, app + " இல் கார்ட்டில் சேர் பட்டனை அழுத்தினேன், ஆனால் கார்ட் மாறியதை திரையில் உறுதிசெய்ய முடியவில்லை. கார்ட்டைப் பாருங்கள்.",
                        "I pressed Add to cart on " + app + ", but the screen didn't show that the cart changed. Please check your cart.");
            case UNAVAILABLE:
                return t(ta, app + " இந்தப் பொருள் உங்கள் இடத்துக்கு கிடைக்காது அல்லது இருப்பில்லை என்கிறது, அதனால் சேர்க்கவில்லை.",
                        app + " says this one can't be delivered to you or isn't available, so I didn't add it.");
            case NEEDS_CHOICE:
                return t(ta, app + " முதலில் அளவு அல்லது நிறத்தைத் தேர்வு செய்யச் சொல்கிறது. நான் திறந்து வைத்துள்ளேன்; நீங்கள் தேர்வு செய்யுங்கள்.",
                        app + " wants you to pick a size or option first. I've left it open; please choose, then add it.");
            case NO_BUTTON:
                return t(ta, app + " இல் கார்ட்டில் சேர் பட்டனைக் கண்டுபிடிக்க முடியவில்லை; எதுவும் சேர்க்கப்படவில்லை.",
                        "I couldn't find an Add to cart button on " + app + "; nothing was added.");
            default:
                return t(ta, app + " இல் அந்தப் பொருளைத் திறக்க முடியவில்லை; எதுவும் சேர்க்கப்படவில்லை.",
                        "I couldn't open that item on " + app + "; nothing was added.");
        }
    }

    public static boolean wentThrough(CartCheck.Result r) {
        return r == CartCheck.Result.ADDED || r == CartCheck.Result.PRESSED;
    }

    /** "I only listed 6 items. Say a number from 1 to 6." */
    public static String outOfRange(int n, int count, boolean ta) {
        return t(ta, "நான் " + count + " பொருட்களை மட்டுமே காட்டினேன். 1 முதல் " + count + " வரை ஒரு எண்ணைச் சொல்லுங்கள்.",
                "I only listed " + count + " items. Say a number from 1 to " + count + ".");
    }
}
