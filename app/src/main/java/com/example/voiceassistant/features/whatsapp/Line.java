package com.example.voiceassistant.features.whatsapp;

/** One unread message in a chat: who wrote it ("" when the notification doesn't say), what and when. */
final class Line {
    final String sender;
    final String text;
    final long time;

    Line(String sender, String text, long time) {
        this.sender = sender == null ? "" : sender.trim();
        this.text = text == null ? "" : text.trim();
        this.time = time;
    }

    /** Same message seen twice (two notifications of one chat). */
    boolean sameAs(Line o) {
        return o != null && text.equals(o.text) && sender.equalsIgnoreCase(o.sender) && Math.abs(time - o.time) < 60_000L;
    }
}
