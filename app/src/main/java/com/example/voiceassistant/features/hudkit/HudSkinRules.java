package com.example.voiceassistant.features.hudkit;

/**
 * How the HUD skin recolours a screen that was drawn with its own palette (light or dark). Pure, so it is tested on the JVM.
 * Greys become HUD text (bright or dim); saturated colours keep their meaning (red stays red, green stays green) in the HUD hue;
 * page backgrounds clear so the backdrop shows; cards become bracketed panels; bright fills become solid glowing fills.
 */
public final class HudSkinRules {
    private HudSkinRules() {}

    /** Fill verdicts. */
    public static final int KEEP = 0;
    public static final int CLEAR = 1;
    public static final int PANEL = 2;
    public static final int SOLID = 3;

    /** Outline-button text: a pale cyan that reads on the dark glass. */
    public static final int BUTTON_TEXT = 0xFFBFF6FF;

    static int alpha(int c) {
        return c >>> 24;
    }

    /** HSV saturation, 0..1. */
    static float sat(int c) {
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return max == 0 ? 0f : (max - min) / (float) max;
    }

    /** Relative brightness, 0..1. */
    static float lum(int c) {
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
    }

    /** Hue in degrees, 0..360. */
    static float hue(int c) {
        float r = ((c >> 16) & 0xFF) / 255f;
        float g = ((c >> 8) & 0xFF) / 255f;
        float b = (c & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        if (d <= 0f) return 0f;
        float h;
        if (max == r) h = ((g - b) / d) % 6f;
        else if (max == g) h = (b - r) / d + 2f;
        else h = (r - g) / d + 4f;
        h *= 60f;
        return h < 0 ? h + 360f : h;
    }

    static boolean grey(int c) {
        // Dark navy/blue-grey surfaces count as grey too (e.g. #26324A table heads).
        return sat(c) < 0.3f || (lum(c) < 0.22f && sat(c) < 0.5f);
    }

    /** The HUD colour with the same meaning as a saturated colour. */
    public static int accentFor(int c) {
        float h = hue(c);
        int out;
        if (h < 18f || h >= 330f) out = HudKit.RED;
        else if (h < 68f) out = HudKit.AMBER;
        else if (h < 165f) out = HudKit.GREEN;
        else if (h < 262f) out = HudKit.CYAN;
        else out = HudKit.PURPLE;
        return out;
    }

    /** Text colour on the dark HUD glass. Keeps the original alpha. */
    public static int text(int c) {
        int a = alpha(c);
        if (a == 0) return c;
        int out;
        if (grey(c)) {
            float l = lum(c);
            out = l > 0.22f && l < 0.8f ? HudKit.TEXT_DIM : HudKit.TEXT;
        } else {
            out = accentFor(c);
        }
        return HudKit.withAlpha(out, a);
    }

    /**
     * What to do with a solid background colour. {@code page}: the view fills the screen (or is the screen's root), so a grey
     * page colour clears to show the backdrop.
     */
    public static int fill(int c, boolean page) {
        if (alpha(c) < 0x20) return KEEP;
        if (grey(c)) return page ? CLEAR : PANEL;
        if (page) return CLEAR;
        return lum(c) > 0.42f ? SOLID : PANEL;
    }

    /** The accent for a panel or solid fill made from {@code c}: grey cards get the dim cyan edge. */
    public static int fillAccent(int c) {
        return grey(c) ? HudKit.CYAN_DIM : accentFor(c);
    }

    /** A button's look: saturated fills (a green "Call", a red "Delete") stay solid in their HUD hue; the rest are cyan outlines. */
    public static int buttonFill(int c) {
        if (alpha(c) < 0x20 || grey(c)) return PANEL;
        int acc = accentFor(c);
        return acc == HudKit.CYAN ? PANEL : SOLID;
    }
}
