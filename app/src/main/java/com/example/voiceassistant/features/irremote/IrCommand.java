package com.example.voiceassistant.features.irremote;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the TV / AC remote phrases. Whole-sentence patterns only, so plain "volume up" stays the
 * phone's volume and "turn off" stays with the switches. Pure Java.
 * <ul>
 *   <li>TV: "turn off the TV", "switch on the TV", "TV off", "TV volume up", "turn the TV down",
 *       "volume up on the TV by 5", "mute the TV", "TV channel up", "next channel on the TV", "change the channel on the TV";</li>
 *   <li>AC: "turn off the AC", "switch on the air conditioner", "turn on the AC at 24 degrees", "set the AC to 22";</li>
 *   <li>brand: "my TV is a Samsung", "my AC is LG", "set my TV brand to Sony";</li>
 *   <li>can it: "does my phone have an IR blaster", "can you control my TV", "use my phone as a TV remote".</li>
 * </ul>
 */
final class IrCommand {
    enum Kind { TV, AC, TV_BRAND, AC_BRAND, CAPABILITY, NONE }

    final Kind kind;
    /** TV: which button. */
    final IrCodes.Key key;
    /** TV volume: presses (1..10). */
    final int count;
    /** AC: on (true) or off; TV power: what the user asked for (the button itself is a toggle). */
    final boolean on;
    /** AC on: temperature, 0 = not said. */
    final int temp;
    /** *_BRAND: the brand word as said ("samsung", "voltas"). */
    final String brand;

    private IrCommand(Kind kind, IrCodes.Key key, int count, boolean on, int temp, String brand) {
        this.kind = kind;
        this.key = key;
        this.count = count;
        this.on = on;
        this.temp = temp;
        this.brand = brand;
    }

    static final IrCommand NONE = new IrCommand(Kind.NONE, null, 0, false, 0, null);

    private static final String TV = "(?:the |my |our )?(?:tv|television|telly|t v)";
    private static final String AC = "(?:the |my |our )?(?:ac|a c|air conditioner|air conditioning|aircon|air con)";
    private static final String TURN = "(?:please )?(?:turn|switch|power|put)";
    private static final String COUNT = "(?: by (\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten)(?: steps?| notches?| points?)?"
            + "| (\\d{1,2}|two|three|four|five|six|seven|eight|nine|ten) times)?";
    private static final String TEMP = "(?: (?:at|to) (\\d{2})(?: degrees?)?(?: celsius| c)?)?";

    private static Pattern p(String regex) {
        return Pattern.compile("^" + regex + "$");
    }

    private static final Pattern TV_POWER_A = p(TURN + " (on|off) " + TV);
    private static final Pattern TV_POWER_B = p(TURN + " " + TV + " (on|off)");
    private static final Pattern TV_POWER_C = p(TV + " (on|off)");
    private static final Pattern TV_VOL_A = p("(?:please )?(?:turn|crank|bring) (up|down) " + TV + "(?: volume)?" + COUNT);
    private static final Pattern TV_VOL_B = p("(?:please )?(?:turn|crank|bring) " + TV + "(?: volume)? (up|down)" + COUNT);
    private static final Pattern TV_VOL_C = p("(?:please )?(increase|raise|reduce|decrease|lower) " + TV + " volume" + COUNT);
    private static final Pattern TV_VOL_D = p(TV + " volume (up|down)" + COUNT);
    private static final Pattern TV_VOL_E = p("(?:please )?(?:turn )?(?:the )?volume (up|down) (?:on|of) " + TV + COUNT);
    private static final Pattern TV_VOL_F = p("(?:please )?(increase|raise|reduce|decrease|lower) (?:the )?volume (?:on|of) " + TV + COUNT);
    private static final Pattern TV_MUTE = p("(?:please )?(?:mute|unmute) " + TV + "|" + TV + " (?:mute|unmute)");
    private static final Pattern TV_CH_A = p(TV + " channel (up|down)|channel (up|down) on " + TV);
    private static final Pattern TV_CH_B = p("(?:go to |switch to )?(?:the )?(next|previous) channel on " + TV);
    private static final Pattern TV_CH_C = p("change (?:the )?channel on " + TV + "|change " + TV + " channel");
    private static final Pattern AC_A = p(TURN + " (on|off) " + AC + TEMP);
    private static final Pattern AC_B = p(TURN + " " + AC + " (on|off)" + TEMP);
    private static final Pattern AC_C = p(AC + " (on|off)" + TEMP);
    private static final Pattern AC_SET = p("(?:please )?set " + AC + " (?:to|at) (\\d{2})(?: degrees?)?(?: celsius| c)?");
    private static final Pattern BRAND = p("(?:my |our |the )(tv|television|ac|a c|air conditioner) is (?:a |an )?(l g|[a-z]+)(?: tv| television| ac| one| brand)?");
    private static final Pattern BRAND_SET = p("(?:set|change) (?:my |the )?(tv|television|ac|air conditioner) brand (?:to|as) (l g|[a-z]+)");
    private static final Pattern CAN = p("(?:does|do|can) (?:my |this )?phone (?:have|has) (?:an |a )?(?:ir|i r|infrared)(?: blaster| emitter| remote| sensor)?"
            + "|(?:is there|do i have) (?:an |a )?(?:ir|i r|infrared) (?:blaster|emitter)(?: on (?:my|this) phone)?"
            + "|can you (?:control|operate|turn off|turn on) (?:my |the )?(?:tv|television|ac|air conditioner)"
            + "|(?:can i )?use (?:my |this )?phone as (?:a |the )?(?:tv |ac )?remote");

    static IrCommand parse(String command) {
        String c = normalise(command);
        if (c.isEmpty()) return NONE;
        Matcher m;
        for (Pattern pt : new Pattern[]{TV_POWER_A, TV_POWER_B, TV_POWER_C}) {
            m = pt.matcher(c);
            if (m.matches()) return tv(IrCodes.Key.POWER, 1, "on".equals(m.group(1)));
        }
        for (Pattern pt : new Pattern[]{TV_VOL_A, TV_VOL_B, TV_VOL_C, TV_VOL_D, TV_VOL_E, TV_VOL_F}) {
            m = pt.matcher(c);
            if (m.matches()) {
                String dir = m.group(1);
                boolean up = dir.equals("up") || dir.equals("increase") || dir.equals("raise");
                return tv(up ? IrCodes.Key.VOLUME_UP : IrCodes.Key.VOLUME_DOWN, count(m.group(2), m.group(3)), true);
            }
        }
        if (TV_MUTE.matcher(c).matches()) return tv(IrCodes.Key.MUTE, 1, true);
        m = TV_CH_A.matcher(c);
        if (m.matches()) {
            String dir = m.group(1) != null ? m.group(1) : m.group(2);
            return tv("up".equals(dir) ? IrCodes.Key.CHANNEL_UP : IrCodes.Key.CHANNEL_DOWN, 1, true);
        }
        m = TV_CH_B.matcher(c);
        if (m.matches()) return tv("next".equals(m.group(1)) ? IrCodes.Key.CHANNEL_UP : IrCodes.Key.CHANNEL_DOWN, 1, true);
        if (TV_CH_C.matcher(c).matches()) return tv(IrCodes.Key.CHANNEL_UP, 1, true);
        for (Pattern pt : new Pattern[]{AC_A, AC_B, AC_C}) {
            m = pt.matcher(c);
            if (m.matches()) {
                boolean on = "on".equals(m.group(1));
                int t = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
                return new IrCommand(Kind.AC, null, 1, on, on ? validTemp(t) : 0, null);
            }
        }
        m = AC_SET.matcher(c);
        if (m.matches()) return new IrCommand(Kind.AC, null, 1, true, validTemp(Integer.parseInt(m.group(1))), null);
        for (Pattern pt : new Pattern[]{BRAND, BRAND_SET}) {
            m = pt.matcher(c);
            if (m.matches()) {
                boolean tv = m.group(1).startsWith("t");
                String b = m.group(2);
                if (b.matches("on|off|not|broken|old|new|big|small|working|too|very|loud|off|here|there")) return NONE;
                return new IrCommand(tv ? Kind.TV_BRAND : Kind.AC_BRAND, null, 0, false, 0, b);
            }
        }
        if (CAN.matcher(c).matches()) return new IrCommand(Kind.CAPABILITY, null, 0, false, 0, null);
        return NONE;
    }

    /** "samsung" → SAMSUNG; null for a brand without built-in TV codes. */
    static IrCodes.Brand tvBrand(String word) {
        if (word == null) return null;
        switch (word.toLowerCase(Locale.ROOT)) {
            case "samsung": return IrCodes.Brand.SAMSUNG;
            case "lg": case "l g": return IrCodes.Brand.LG;
            case "sony": case "bravia": return IrCodes.Brand.SONY;
            default: return null;
        }
    }

    /** True for the AC brands with built-in codes (LG only for now). */
    static boolean acSupported(String word) {
        return word != null && word.toLowerCase(Locale.ROOT).matches("lg|l g");
    }

    private static IrCommand tv(IrCodes.Key key, int count, boolean on) {
        return new IrCommand(Kind.TV, key, count, on, 0, null);
    }

    private static int validTemp(int t) {
        return t >= IrCodes.AC_MIN_C && t <= IrCodes.AC_MAX_C ? t : 0;
    }

    private static final String[] WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    static int count(String by, String times) {
        String s = by != null ? by : times;
        if (s == null) return 1;
        int n = -1;
        for (int i = 0; i < WORDS.length; i++) if (WORDS[i].equals(s)) n = i;
        if (n < 0) {
            try {
                n = Integer.parseInt(s);
            } catch (NumberFormatException e) {
                n = 1;
            }
        }
        return Math.max(1, Math.min(10, n));
    }

    static String normalise(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}&&[^']]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
