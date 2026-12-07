package com.example.voiceassistant.features.friend;

/** Something coming up or going on in the user's life, kept so Jarvis can ask about it later. */
final class LifeEvent {
    enum Kind { INTERVIEW, EXAM, RESULTS, SURGERY, DOCTOR, SICK, TRIP, WEDDING, PRESENTATION, MATCH, START, FIRST_DAY, MOVE,
        /** Batch 12 (decision 12): serious news (a death, a lost job, lost money, a bad result, a failing business), asked about gently next day. */
        HARD_NEWS }

    final Kind kind;
    /** Who it is about ("father", "ravi") or "". */
    final String person;
    /** What it is, ready to say: "your interview", "your father's surgery" / the Tamil twin. */
    final String en;
    final String ta;
    /** ISO date it happens ("" when it is ongoing or unknown). */
    final String date;
    /** When Jarvis may first ask about it (epoch millis). */
    long followAt;
    /** How many times it was asked about already. */
    int asks;
    /** Whether the morning "good luck" went out. */
    boolean lucked;
    final long created;

    LifeEvent(Kind kind, String person, String en, String ta, String date, long followAt, int asks, boolean lucked, long created) {
        this.kind = kind;
        this.person = person == null ? "" : person;
        this.en = en;
        this.ta = ta;
        this.date = date == null ? "" : date;
        this.followAt = followAt;
        this.asks = asks;
        this.lucked = lucked;
        this.created = created;
    }

    String subject(boolean tamil) {
        return tamil ? ta : en;
    }

    String encode() {
        return String.join("\t", kind.name(), clean(person), clean(en), clean(ta), date, String.valueOf(followAt), String.valueOf(asks),
                lucked ? "1" : "0", String.valueOf(created));
    }

    static LifeEvent decode(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 9) return null;
        try {
            return new LifeEvent(Kind.valueOf(p[0]), p[1], p[2], p[3], p[4], Long.parseLong(p[5]), Integer.parseInt(p[6]), p[7].equals("1"),
                    Long.parseLong(p[8]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ');
    }
}
