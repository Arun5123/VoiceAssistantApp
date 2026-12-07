package com.example.voiceassistant.features.companion.wadelete;

import java.util.List;

/** The short spoken result of a delete run. Plain English; the caller routes it through its own language helpers. */
final class WaSummary {
    private WaSummary() {}

    static String build(boolean messages, String chatTitle, int total, int deleted, List<String> failed, String reason) {
        String noun = messages ? (deleted == 1 ? "message" : "messages") : (deleted == 1 ? "chat" : "chats");
        String where = messages && chatTitle != null && !chatTitle.isEmpty() ? " from " + chatTitle : "";
        StringBuilder sb = new StringBuilder();
        if (total == 0) return "There was nothing to delete.";
        if (deleted == total) {
            sb.append("Deleted ").append(deleted == 1 && !messages ? "the chat" : deleted + " " + noun).append(where).append(".");
            if (messages) sb.append(" Only for you, not for everyone.");
            return sb.toString();
        }
        if (deleted == 0) {
            boolean unsure = reason != null && reason.contains("confirm");
            sb.append(unsure ? "I could not confirm the deletion of " : "I could not delete ").append(total == 1 ? "it" : "any").append(where).append(".");
        } else {
            sb.append("Deleted ").append(deleted).append(" of ").append(total).append(" ").append(messages ? "messages" : "chats")
                    .append(where).append(".");
        }
        if (!messages && !failed.isEmpty()) {
            sb.append(" Not deleted: ");
            int shown = Math.min(3, failed.size());
            for (int i = 0; i < shown; i++) sb.append(i == 0 ? "" : ", ").append(shorten(failed.get(i)));
            if (failed.size() > shown) sb.append(" and ").append(failed.size() - shown).append(" more");
            sb.append(".");
        } else if (!failed.isEmpty()) {
            sb.append(" ").append(failed.size()).append(failed.size() == 1 ? " message was" : " messages were").append(" not deleted.");
        }
        if (reason != null && !reason.isEmpty()) sb.append(" Reason: ").append(reason).append(".");
        return sb.toString();
    }

    static String shorten(String s) {
        String t = s == null ? "" : s.trim();
        return t.length() <= 30 ? t : t.substring(0, 29).trim() + "...";
    }
}
