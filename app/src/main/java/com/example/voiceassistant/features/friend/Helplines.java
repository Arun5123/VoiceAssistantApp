package com.example.voiceassistant.features.friend;

/**
 * Indian helplines for someone in distress. Each one was checked on {@link #AS_OF}; re-check them
 * (and update the date) whenever this file is touched.
 *
 * <ul>
 *   <li>Tele-MANAS 14416 / 1-800-891-4416: Government of India tele-mental-health line, free, 24x7,
 *       20 languages including Tamil (PIB pages list both numbers, with call counts up to Oct 2025).</li>
 *   <li>Sneha, Chennai, 044-2464 0050 / 0060: suicide-prevention centre; "24-hours helpline" on
 *       snehaindia.org.</li>
 *   <li>104: Tamil Nadu health helpline with counsellors, 24x7.</li>
 *   <li>112: the national emergency number.</li>
 * </ul>
 * Deliberately left out: KIRAN 1800-599-0019 (merged into Tele-MANAS and being phased out).
 */
public final class Helplines {
    private Helplines() {}

    public static final String AS_OF = "2026-11-13";

    public static final String TELE_MANAS = "14416";
    public static final String TELE_MANAS_TOLL_FREE = "18008914416";
    public static final String SNEHA_CHENNAI = "04424640050";
    public static final String TN_HEALTH = "104";
    public static final String EMERGENCY = "112";

    /** "14416" -> "1 4 4 1 6", so the voice reads digits instead of "fourteen thousand...". */
    static String spoken(String number) {
        return number.replaceAll("(\\d)(?=\\d)", "$1 ");
    }

    /** Sneha's number in the groups people say it in: "0 4 4, 2 4 6 4, 0 0 5 0". */
    static String sneha() {
        return "0 4 4, 2 4 6 4, 0 0 5 0";
    }
}
