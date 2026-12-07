package com.example.voiceassistant.features.companion;

import com.example.voiceassistant.features.companion.store.MsgRecord;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Companion mode's one-time announcements: which new messages are worth saying, and the line. Pure. */
public final class Announce {
    private Announce() {}

    /** Important, not promotional, not hidden away. Promotions are never announced. */
    public static List<MsgRecord> worthSaying(List<MsgRecord> added, PromoRules rules) {
        List<MsgRecord> out = new ArrayList<>();
        for (MsgRecord r : added) {
            if (r.has(MsgRecord.DELETED) || !r.has(MsgRecord.IMPORTANT)) continue;
            if (rules != null && rules.isPromo(r)) continue;
            out.add(r);
        }
        return out;
    }

    /**
     * Whether to speak now: companion mode on, phone unlocked (message text is never read on a locked phone), and nothing else
     * wants quiet (driving, busy, focus, a call, Do Not Disturb, night: the friend gate and the focus filter).
     */
    public static boolean mayAnnounce(boolean modeOn, boolean locked, boolean quietReason, boolean heldByFocus) {
        return modeOn && !locked && !quietReason && !heldByFocus;
    }

    public static String line(List<MsgRecord> say, boolean tamil) {
        if (say.isEmpty()) return "";
        if (say.size() == 1) {
            MsgRecord r = say.get(0);
            if (r.text.equals(Capture.HIDDEN_CODE)) {
                return tamil ? r.source.tamil + "-இல் ஒரு OTP வந்தது." : "A one-time code came on " + r.source.english + ".";
            }
            String who = CompanionReport.displayName(r);
            return tamil ? r.source.tamil + "-இல் " + who + " செய்தி: " + CompanionReport.gist(r.text, 100)
                    : "New " + r.source.english + " from " + who + ": " + CompanionReport.gist(r.text, 100);
        }
        Set<String> who = new LinkedHashSet<>();
        for (MsgRecord r : say) who.add(CompanionReport.displayName(r));
        List<String> names = new ArrayList<>(who);
        String list = names.size() <= 3 ? String.join(", ", names) : String.join(", ", names.subList(0, 3)) + (tamil ? " மற்றும் சிலர்" : " and others");
        return tamil ? say.size() + " புதிய முக்கிய செய்திகள்: " + list + "." : say.size() + " new important messages, from " + list + ".";
    }
}
