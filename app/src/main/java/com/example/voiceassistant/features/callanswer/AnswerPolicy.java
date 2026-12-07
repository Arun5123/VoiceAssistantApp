package com.example.voiceassistant.features.callanswer;

/** Whether Jarvis should answer this ringing call now. Pure: every fact comes in through {@link Input}. */
public final class AnswerPolicy {
    private AnswerPolicy() {}

    public enum Reason {
        OK, OFF, NOT_RINGING, AUTO_DECLINE, FOCUS, IN_USE, OTHER_CALL, CONTACT, FAVOURITE
    }

    public static final class Input {
        public AnswerConfig config = AnswerConfig.defaults();
        /** The phone is still ringing (the owner has not answered, declined or the caller hung up). */
        public boolean stillRinging = true;
        public boolean autoDeclineOn;
        public boolean focusOn;
        public boolean inActiveUse;
        public boolean onAnotherCall;
        public boolean isContact;
        public boolean isFavourite;
    }

    public static final class Decision {
        public final boolean answer;
        public final Reason reason;

        Decision(boolean answer, Reason reason) {
            this.answer = answer;
            this.reason = reason;
        }
    }

    public static Decision decide(Input in) {
        if (!in.config.enabled) return new Decision(false, Reason.OFF);
        if (!in.stillRinging) return new Decision(false, Reason.NOT_RINGING);
        if (in.autoDeclineOn) return new Decision(false, Reason.AUTO_DECLINE);
        if (in.focusOn) return new Decision(false, Reason.FOCUS);
        if (in.onAnotherCall) return new Decision(false, Reason.OTHER_CALL);
        if (in.inActiveUse) return new Decision(false, Reason.IN_USE);
        switch (in.config.who) {
            case UNKNOWN_ONLY:
                if (in.isContact) return new Decision(false, Reason.CONTACT);
                break;
            case EXCEPT_FAVOURITES:
                if (in.isFavourite) return new Decision(false, Reason.FAVOURITE);
                break;
            default:
                break;
        }
        return new Decision(true, Reason.OK);
    }

    /**
     * The phone is in use: screen on, unlocked, and an app other than the launcher, Jarvis or the keyboard is in front.
     * Unlocked on the home screen does not count as use.
     */
    public static boolean inActiveUse(boolean screenOn, boolean locked, String foregroundPkg, String ownPkg, String launcherPkg) {
        if (!screenOn || locked) return false;
        if (foregroundPkg == null || foregroundPkg.isEmpty()) return false;
        if (foregroundPkg.equals(ownPkg) || foregroundPkg.equals(launcherPkg)) return false;
        String p = foregroundPkg.toLowerCase(java.util.Locale.ROOT);
        return !(p.contains("launcher") || p.contains("inputmethod") || p.contains("keyboard") || p.equals("com.android.systemui"));
    }

    /** What the log and "how did it go" say for a skipped call. */
    public static String explain(Reason r, boolean ta) {
        switch (r) {
            case OFF:
                return ta ? "அழைப்பு பதிலளிப்பு அணைந்திருந்தது" : "call answering was off";
            case NOT_RINGING:
                return ta ? "அதற்குள் நீங்கள் எடுத்தீர்கள் அல்லது அழைப்பு முடிந்தது" : "you answered, declined, or the caller hung up first";
            case AUTO_DECLINE:
                return ta ? "அழைப்பு நிராகரிப்பு இயங்கியது" : "auto-decline was on";
            case FOCUS:
                return ta ? "கவனப் பயன்முறை இயங்கியது" : "focus mode was on";
            case OTHER_CALL:
                return ta ? "நீங்கள் வேறு அழைப்பில் இருந்தீர்கள்" : "you were on another call";
            case IN_USE:
                return ta ? "நீங்கள் போனைப் பயன்படுத்திக் கொண்டிருந்தீர்கள்" : "you were using the phone";
            case CONTACT:
                return ta ? "அது உங்கள் தொடர்பில் உள்ள எண்" : "the caller is in your contacts";
            case FAVOURITE:
                return ta ? "அது உங்கள் பிடித்த தொடர்பு" : "the caller is a favourite contact";
            default:
                return "";
        }
    }
}
