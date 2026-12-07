package com.example.voiceassistant.features.companion.wadelete;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Which WhatsApp button words are safe to press, and which are never pressed. Pure text logic. */
final class WaLabels {
    private WaLabels() {}

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200b\\u200e\\u200f\\u2066-\\u2069\\ufeff]");
    private static final Pattern ODD_SPACE = Pattern.compile("[\\u00a0\\u2007\\u2009\\u202f]");
    private static final Pattern FORBIDDEN = Pattern.compile(
            ".*\\b(?:everyone|everybody|clear|block|report|exit|leave|archive|cancel|export|forward|star|pin)\\b.*");
    private static final Pattern FOR_ME = Pattern.compile("^delete (?:for|from) me(?: only)?$");
    private static final Pattern PLAIN_DELETE = Pattern.compile("^delete$");
    private static final Pattern CHAT_CONFIRM = Pattern.compile("^delete(?: \\d+)? chats?$");
    private static final Pattern CHAT_TITLE = Pattern.compile("^delete (?:this |\\d+ )?chats?\\??$");
    private static final Pattern MESSAGE_TITLE = Pattern.compile("^delete (?:this |\\d+ )?messages?\\??$");

    /** Lower case, invisible marks removed, spaces collapsed, trailing ellipsis kept. */
    static String norm(String s) {
        if (s == null) return "";
        String t = ODD_SPACE.matcher(INVISIBLE.matcher(s).replaceAll("")).replaceAll(" ");
        return t.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    static boolean forbidden(String label) {
        return FORBIDDEN.matcher(norm(label)).matches();
    }

    static boolean isDeleteForMe(String label) {
        return FOR_ME.matcher(norm(label)).matches();
    }

    static boolean isChatConfirm(String label) {
        return CHAT_CONFIRM.matcher(norm(label)).matches();
    }

    static boolean isChatDialogTitle(String label) {
        return CHAT_TITLE.matcher(norm(label)).matches();
    }

    static boolean isMessageDialogTitle(String label) {
        return MESSAGE_TITLE.matcher(norm(label)).matches();
    }

    static boolean isPlainDelete(String label) {
        return PLAIN_DELETE.matcher(norm(label)).matches();
    }

    /**
     * The button that deletes the selected messages for the owner only: "Delete for me". A plain
     * "Delete" is taken only when no button mentions everyone (the dialog for someone else's message).
     */
    static UiNode chooseMessageButton(List<UiNode> buttons) {
        boolean everyoneOffered = false;
        for (UiNode b : buttons) if (norm(WaScreens.label(b)).contains("everyone")) everyoneOffered = true;
        for (UiNode b : buttons) if (isDeleteForMe(WaScreens.label(b))) return b;
        if (everyoneOffered) return null;
        for (UiNode b : buttons) {
            String l = WaScreens.label(b);
            if (isPlainDelete(l) && !forbidden(l)) return b;
        }
        return null;
    }

    /** The "Delete chat" confirm button. A plain "Delete" counts only when nothing risky is offered. */
    static UiNode chooseChatConfirm(List<UiNode> buttons) {
        for (UiNode b : buttons) {
            String l = WaScreens.label(b);
            if (isChatConfirm(l) && !forbidden(l)) return b;
        }
        for (UiNode b : buttons) if (forbidden(WaScreens.label(b)) && !norm(WaScreens.label(b)).equals("cancel")) return null;
        for (UiNode b : buttons) if (isPlainDelete(WaScreens.label(b))) return b;
        return null;
    }

    /**
     * Whether a message bubble's text is the wanted message. Equal after normalising; a wanted text
     * ending in an ellipsis (a notification cut it) matches by its start; a long wanted text also
     * matches a bubble that is its beginning ("Read more" folding).
     */
    static boolean sameMessage(String wanted, String bubble) {
        String w = norm(wanted);
        String b = norm(bubble);
        if (w.isEmpty() || b.isEmpty()) return false;
        if (w.equals(b)) return true;
        String wc = w.replaceAll("(?:\\u2026|\\.{3})$", "").trim();
        if (wc.length() >= 8 && b.startsWith(wc) && !wc.equals(w)) return true;
        return b.length() >= 40 && w.length() > b.length() && w.startsWith(b.replaceAll("(?:\\u2026|\\.{3})$", "").trim());
    }
}
