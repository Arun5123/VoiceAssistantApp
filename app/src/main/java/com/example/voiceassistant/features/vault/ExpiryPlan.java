package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * When to remind about expiring documents: 30, 7 and 1 day before the expiry, at 10:20 in the
 * morning. A reminder missed while the phone was off still comes within 36 hours; older ones are
 * skipped. Pure Java.
 */
public final class ExpiryPlan {
    private ExpiryPlan() {}

    public static final int[] MARKS = {30, 7, 1};
    public static final LocalTime AT = LocalTime.of(10, 20);
    static final long GRACE_MS = 36L * 60 * 60 * 1000;

    /** A reminder that's due now. */
    public static final class Due {
        public final VaultDoc doc;
        public final int mark;
        public final long daysLeft;

        Due(VaultDoc doc, int mark, long daysLeft) {
            this.doc = doc;
            this.mark = mark;
            this.daysLeft = daysLeft;
        }

        public String key() {
            return ExpiryPlan.key(doc, mark);
        }
    }

    public static String key(VaultDoc doc, int mark) {
        return doc.id + ":" + doc.expiry + ":" + mark;
    }

    public static long markTime(LocalDate expiry, int mark, ZoneId zone) {
        return expiry.minusDays(mark).atTime(AT).atZone(zone).toInstant().toEpochMilli();
    }

    /** Reminders due at {@code now} that haven't been given yet (one per document, the nearest mark). */
    public static List<Due> due(List<VaultDoc> docs, long now, Set<String> fired, ZoneId zone) {
        List<Due> out = new ArrayList<>();
        LocalDate today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        for (VaultDoc d : docs) {
            if (d.expiry == null) continue;
            Due pick = null;
            for (int mark : MARKS) {
                long t = markTime(d.expiry, mark, zone);
                if (now >= t && now < t + GRACE_MS && !fired.contains(key(d, mark))) {
                    pick = new Due(d, mark, ChronoUnit.DAYS.between(today, d.expiry));
                }
            }
            if (pick != null && pick.daysLeft >= 0) out.add(pick);
        }
        return out;
    }

    /** The next reminder time after {@code now}, or -1 when nothing is coming. */
    public static long next(List<VaultDoc> docs, long now, Set<String> fired, ZoneId zone) {
        long best = -1;
        for (VaultDoc d : docs) {
            if (d.expiry == null) continue;
            for (int mark : MARKS) {
                long t = markTime(d.expiry, mark, zone);
                if (t > now && !fired.contains(key(d, mark)) && (best < 0 || t < best)) best = t;
            }
        }
        return best;
    }

    /** What the reminder says (no numbers: it may show on the lock screen). */
    public static String text(VaultSpeech.Lang L, Due due) {
        VaultDoc d = due.doc;
        String when = VaultSpeech.date(d.expiry);
        String days = due.daysLeft == 0 ? L.t("இன்று", "today") : due.daysLeft == 1 ? L.t("நாளை", "tomorrow")
                : L.t(due.daysLeft + " நாட்களில்", "in " + due.daysLeft + " days");
        if (d.type == DocType.WARRANTY) {
            return L.t("உங்கள் " + d.label + " " + days + " (" + when + ") முடிகிறது. ஏதாவது பழுது இருந்தால் இப்போதே சரி செய்யுங்கள்.",
                    "Your " + d.label + " ends " + days + ", on " + when + ". If anything needs fixing, now's the time.");
        }
        return L.t("உங்கள் " + VaultSpeech.tamilLabel(d) + " " + days + " (" + when + ") காலாவதியாகிறது. புதுப்பிக்க மறக்காதீர்கள்.",
                "Your " + d.label + " expires " + days + ", on " + when + ". Don't forget to renew it.");
    }
}
