package com.example.voiceassistant.features.music;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whole-phrase voice commands for the player's sound effects and transport extras. Pure Java.
 * Effect phrases match only while Jarvis's music is playing or paused, except "equalizer" and "karaoke mode".
 */
public final class FxCommands {
    private FxCommands() {}

    public enum Kind {
        BASS_ON, BASS_OFF, EQ_SET, VOCAL_BOOST_ON, VOCAL_BOOST_OFF, PITCH_UP, PITCH_DOWN, PITCH_RESET,
        FASTER, SLOWER, NORMAL_SPEED, SURROUND_ON, SURROUND_OFF, RESET_FX, REPEAT_ONE, REPEAT_ALL, REPEAT_OFF,
        SHUFFLE_ON, SHUFFLE_OFF, SEEK_FORWARD, SEEK_BACK, KARAOKE_QUICK, KARAOKE_AI, KARAOKE_OFF, WHAT_EFFECTS
    }

    public static final class Parsed {
        public final Kind kind;
        /** EQ_SET: canonical preset name; "" otherwise. */
        public final String preset;
        /** SEEK_*: seconds; 0 otherwise. */
        public final int seconds;

        Parsed(Kind kind, String preset, int seconds) {
            this.kind = kind;
            this.preset = preset;
            this.seconds = seconds;
        }

        @Override
        public String toString() {
            return kind + (preset.isEmpty() ? "" : "/" + preset) + (seconds > 0 ? "/" + seconds + "s" : "");
        }
    }

    private static final String THE = "(?:the |my |this )?";
    private static final String ON = "(?:on|enabled?)";
    private static final String OFF = "(?:off|disabled?)";

    private static final Pattern BASS_ON = Pattern.compile(
            "^(?:bass boost " + ON + "|bass " + ON + "|(?:turn|switch|put) on " + THE + "bass(?: boost(?:er)?)?"
            + "|(?:turn|switch|put) " + THE + "bass(?: boost(?:er)?)? on|(?:enable|activate) " + THE + "bass(?: boost(?:er)?)?"
            + "|boost " + THE + "bass|more bass|add bass)$");
    private static final Pattern BASS_OFF = Pattern.compile(
            "^(?:bass boost " + OFF + "|bass " + OFF + "|(?:turn|switch|put) off " + THE + "bass(?: boost(?:er)?)?"
            + "|(?:turn|switch|put) " + THE + "bass(?: boost(?:er)?)? off|(?:disable|stop) " + THE + "bass(?: boost(?:er)?)?"
            + "|less bass|no bass)$");
    private static final Pattern VOCAL_ON = Pattern.compile(
            "^(?:vocal boost " + ON + "|(?:turn|switch|put) on " + THE + "vocal boost|(?:turn|switch|put) " + THE
            + "vocal boost on|(?:enable|activate) " + THE + "vocal boost|boost " + THE + "vocals?)$");
    private static final Pattern VOCAL_OFF = Pattern.compile(
            "^(?:vocal boost " + OFF + "|(?:turn|switch|put) off " + THE + "vocal boost|(?:turn|switch|put) " + THE
            + "vocal boost off|(?:disable|stop) " + THE + "vocal boost)$");
    private static final Pattern EQ = Pattern.compile(
            "^(?:(?:set|change|switch|put|make) " + THE + "(?:equalizer|equaliser|eq)(?: preset)? (?:to|as) (.+)"
            + "|(?:equalizer|equaliser|eq)(?: preset)? (.+)|use (.+?) (?:equalizer|equaliser|eq)(?: preset)?)$");
    private static final Pattern PITCH_UP = Pattern.compile(
            "^(?:(?:increase|raise|up|higher|bump up) " + THE + "pitch|pitch up|make (?:it|the pitch|this) higher)$");
    private static final Pattern PITCH_DOWN = Pattern.compile(
            "^(?:(?:decrease|lower|reduce|drop) " + THE + "pitch|pitch down|make (?:it|the pitch|this) lower)$");
    private static final Pattern PITCH_RESET = Pattern.compile(
            "^(?:reset " + THE + "pitch|normal pitch|pitch normal|default pitch|pitch reset)$");
    private static final Pattern FASTER = Pattern.compile(
            "^(?:play (?:it |this |the song )?faster|speed (?:it |the song |this )?up|faster|increase " + THE + "speed)$");
    private static final Pattern SLOWER = Pattern.compile(
            "^(?:play (?:it |this |the song )?slower|slow (?:it |the song |this )?down|slower|decrease " + THE + "speed)$");
    private static final Pattern NORMAL_SPEED = Pattern.compile(
            "^(?:normal speed|play (?:at )?normal speed|reset " + THE + "speed|speed normal|default speed)$");
    private static final Pattern SURROUND_ON = Pattern.compile(
            "^(?:surround(?: sound)? " + ON + "|(?:turn|switch|put) on " + THE + "surround(?: sound)?"
            + "|(?:turn|switch|put) " + THE + "surround(?: sound)? on|(?:enable|activate) " + THE + "surround(?: sound)?)$");
    private static final Pattern SURROUND_OFF = Pattern.compile(
            "^(?:surround(?: sound)? " + OFF + "|(?:turn|switch|put) off " + THE + "surround(?: sound)?"
            + "|(?:turn|switch|put) " + THE + "surround(?: sound)? off|(?:disable|stop) " + THE + "surround(?: sound)?)$");
    private static final Pattern RESET_FX = Pattern.compile(
            "^(?:reset|clear|remove) (?:all |the |my )?(?:sound |audio |music )?effects$|^reset (?:the )?sound$");
    private static final Pattern REPEAT_ONE = Pattern.compile(
            "^(?:repeat (?:this|the current|that) (?:song|track|one)|repeat (?:it|one|song)|loop (?:this|the) (?:song|track)"
            + "|repeat mode one|keep repeating (?:this|the) (?:song|track))$");
    private static final Pattern REPEAT_ALL = Pattern.compile(
            "^(?:repeat all|repeat everything|repeat (?:the )?(?:playlist|queue|group|list)|loop (?:the )?(?:playlist|queue|group))$");
    private static final Pattern REPEAT_OFF = Pattern.compile(
            "^(?:repeat (?:off|none)|(?:turn|switch) off (?:the )?repeat|stop repeating(?: (?:this|the) (?:song|track))?"
            + "|no repeat|disable repeat)$");
    private static final Pattern SHUFFLE_ON = Pattern.compile(
            "^(?:shuffle " + ON + "|(?:turn|switch|put) on (?:the )?shuffle|(?:turn|switch|put) shuffle on"
            + "|shuffle (?:the |these |my )?(?:songs|music|queue|playlist)|enable shuffle)$");
    private static final Pattern SHUFFLE_OFF = Pattern.compile(
            "^(?:shuffle " + OFF + "|(?:turn|switch|put) off (?:the )?shuffle|(?:turn|switch|put) shuffle off"
            + "|stop shuffling|no shuffle|disable shuffle)$");
    private static final Pattern SEEK_FORWARD = Pattern.compile(
            "^(?:(?:go |skip |jump |fast )?forward|(?:go |skip |jump )?ahead|fast forward) (?:by )?(.+?) seconds?$");
    private static final Pattern SEEK_BACK = Pattern.compile(
            "^(?:rewind|(?:go |skip |jump )?back(?:ward)?|go back by|rewind by) (?:by )?(.+?) seconds?$");
    private static final Pattern KARAOKE_QUICK = Pattern.compile(
            "^(?:karaoke mode(?: on)?|(?:turn|switch|put) on (?:the )?(?:quick )?karaoke(?: mode)?"
            + "|(?:turn|switch|put) (?:the )?(?:quick )?karaoke(?: mode)? on|quick karaoke(?: mode)?(?: on)?"
            + "|(?:start|enable) (?:the )?(?:quick )?karaoke(?: mode)?)$");
    private static final Pattern KARAOKE_AI = Pattern.compile(
            "^(?:ai karaoke(?: mode)?(?: on)?|(?:turn|switch|put) on (?:the )?ai karaoke(?: mode)?|(?:start|enable) (?:the )?ai karaoke(?: mode)?)$");
    private static final Pattern KARAOKE_OFF = Pattern.compile(
            "^(?:karaoke mode off|(?:turn|switch|put) off (?:the )?(?:quick |ai )?karaoke(?: mode)?"
            + "|(?:turn|switch|put) (?:the )?(?:quick |ai )?karaoke(?: mode)? off|(?:stop|disable|exit|end) (?:the )?(?:quick |ai )?karaoke(?: mode)?"
            + "|karaoke off)$");
    private static final Pattern WHAT_EFFECTS = Pattern.compile(
            "^(?:what|which) (?:sound |audio |music )?effects? (?:are|is) (?:on|active|enabled|set|there)"
            + "|^what(?:'s| is) (?:the )?(?:sound|equalizer|equaliser) (?:set to|setting|settings|preset)"
            + "|^(?:what|which) (?:sound |audio )?effects? (?:am i using|do i have on)$");

    /** True when the phrase is one of the always-on ones (works with no music playing). */
    private static boolean alwaysOn(Kind k) {
        return k == Kind.EQ_SET || k == Kind.KARAOKE_QUICK || k == Kind.KARAOKE_AI || k == Kind.KARAOKE_OFF;
    }

    /**
     * @param command spoken command (cleaned here)
     * @param active whether Jarvis's own music is playing or paused
     * @return the parsed command or null
     */
    public static Parsed parse(String command, boolean active) {
        String s = MusicCommands.clean(command);
        if (s.isEmpty()) return null;
        Parsed p = parseAny(s);
        if (p == null) return null;
        return active || alwaysOn(p.kind) ? p : null;
    }

    private static Parsed parseAny(String s) {
        if (KARAOKE_OFF.matcher(s).matches()) return of(Kind.KARAOKE_OFF);
        if (KARAOKE_AI.matcher(s).matches()) return of(Kind.KARAOKE_AI);
        if (KARAOKE_QUICK.matcher(s).matches()) return of(Kind.KARAOKE_QUICK);
        if (BASS_OFF.matcher(s).matches()) return of(Kind.BASS_OFF);
        if (BASS_ON.matcher(s).matches()) return of(Kind.BASS_ON);
        if (VOCAL_OFF.matcher(s).matches()) return of(Kind.VOCAL_BOOST_OFF);
        if (VOCAL_ON.matcher(s).matches()) return of(Kind.VOCAL_BOOST_ON);
        if (SURROUND_OFF.matcher(s).matches()) return of(Kind.SURROUND_OFF);
        if (SURROUND_ON.matcher(s).matches()) return of(Kind.SURROUND_ON);
        if (PITCH_RESET.matcher(s).matches()) return of(Kind.PITCH_RESET);
        if (PITCH_UP.matcher(s).matches()) return of(Kind.PITCH_UP);
        if (PITCH_DOWN.matcher(s).matches()) return of(Kind.PITCH_DOWN);
        if (NORMAL_SPEED.matcher(s).matches()) return of(Kind.NORMAL_SPEED);
        if (FASTER.matcher(s).matches()) return of(Kind.FASTER);
        if (SLOWER.matcher(s).matches()) return of(Kind.SLOWER);
        if (RESET_FX.matcher(s).matches()) return of(Kind.RESET_FX);
        if (WHAT_EFFECTS.matcher(s).find()) return of(Kind.WHAT_EFFECTS);
        if (REPEAT_OFF.matcher(s).matches()) return of(Kind.REPEAT_OFF);
        if (REPEAT_ALL.matcher(s).matches()) return of(Kind.REPEAT_ALL);
        if (REPEAT_ONE.matcher(s).matches()) return of(Kind.REPEAT_ONE);
        if (SHUFFLE_OFF.matcher(s).matches()) return of(Kind.SHUFFLE_OFF);
        if (SHUFFLE_ON.matcher(s).matches()) return of(Kind.SHUFFLE_ON);
        Matcher m = SEEK_FORWARD.matcher(s);
        if (m.matches()) {
            int n = seconds(m.group(1));
            if (n > 0) return new Parsed(Kind.SEEK_FORWARD, "", n);
        }
        m = SEEK_BACK.matcher(s);
        if (m.matches()) {
            int n = seconds(m.group(1));
            if (n > 0) return new Parsed(Kind.SEEK_BACK, "", n);
        }
        m = EQ.matcher(s);
        if (m.matches()) {
            String name = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            String preset = FxPresets.canonical(name);
            if (preset != null) return new Parsed(Kind.EQ_SET, preset, 0);
        }
        return null;
    }

    private static Parsed of(Kind k) {
        return new Parsed(k, "", 0);
    }

    /** "30", "thirty", "ten", "a minute"... as seconds; 0 when not understood. */
    static int seconds(String text) {
        String t = text.trim();
        if (t.matches("\\d{1,3}")) return Integer.parseInt(t);
        switch (t) {
            case "five": return 5;
            case "ten": return 10;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "thirty": return 30;
            case "forty five": case "forty-five": return 45;
            case "sixty": return 60;
            default: return 0;
        }
    }

    /** A short list of what is on, for "what effects are on". Empty settings read as "No sound effects are on." */
    public static String describe(FxState f) {
        java.util.List<String> on = new java.util.ArrayList<>();
        if (!"flat".equals(f.preset)) on.add("equalizer " + f.preset);
        if (f.bass > 0) on.add("bass boost");
        if (f.vocalBoost) on.add("vocal boost");
        if (f.virtualizer > 0) on.add("surround");
        if (f.loudnessMb > 0) on.add("extra loudness");
        if (f.pitchSemitones != 0f) {
            int st = Math.round(f.pitchSemitones);
            on.add("pitch " + (st > 0 ? "+" : "") + st);
        }
        if (Math.abs(f.speed - 1f) > 0.01f) on.add("speed " + Math.round(f.speed * 100) + " percent");
        if (f.vocalMode == FxState.VOCAL_QUICK_KARAOKE) on.add("quick karaoke");
        if (f.vocalMode == FxState.VOCAL_AI_KARAOKE) on.add("AI karaoke");
        if (on.isEmpty()) return "No sound effects are on.";
        return "On now: " + String.join(", ", on) + ".";
    }
}
