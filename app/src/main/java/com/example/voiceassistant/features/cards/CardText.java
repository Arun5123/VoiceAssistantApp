package com.example.voiceassistant.features.cards;

/** Plain-text forms of a card (notification fallback, "show that again" text) and the lock-screen stand-in. Pure. */
public final class CardText {
    private CardText() {}

    /** The whole card as lines: title, subtitle, "SECTION" headings, "label: value" rows, notes. */
    public static String plain(Card card) {
        StringBuilder sb = new StringBuilder();
        if (!card.subtitle.isEmpty()) sb.append(card.subtitle);
        for (Card.Item i : card.items) {
            if (sb.length() > 0) sb.append('\n');
            switch (i.kind) {
                case SECTION:
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(i.a.toUpperCase(java.util.Locale.ROOT));
                    break;
                case ROW:
                    sb.append(i.a).append(": ").append(i.b);
                    break;
                default:
                    sb.append(i.a);
            }
        }
        return sb.toString().trim();
    }

    /** What a notification says instead of a sensitive card while the phone is locked. */
    public static String lockedNotice(Card card) {
        return card.tamil ? "விவரங்கள் போனை திறந்த பிறகு கிடைக்கும்." : "Details are available after you unlock the phone.";
    }

    /** Body text for a notification: the full card, or the locked notice for a sensitive card on the lock screen. */
    public static String notificationBody(Card card, boolean locked) {
        return card.sensitive && locked ? lockedNotice(card) : plain(card);
    }

    /** A bare reply turned into a one-section card; the first line becomes the subtitle only when it is short. */
    public static Card fromText(String title, String text, boolean tamil) {
        Card.Builder b = Card.builder(title == null || title.trim().isEmpty() ? "Jarvis" : title).tamil(tamil);
        if (text == null) return b.build();
        for (String para : text.replace("\r", "").split("\n+")) b.note(para);
        return b.build();
    }
}
