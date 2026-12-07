package com.example.voiceassistant.features.readaloud;

/** Something Jarvis can read aloud, summarise or read again: a message, an email, or other text. */
public final class ReadItem {
    public enum Kind { MESSAGE, EMAIL, OTHER }

    final Kind kind;
    /** Who wrote it ("Ravi", "the Family group"), or "". */
    final String sender;
    /** "WhatsApp", "Gmail", or "". */
    final String app;
    /** An email's subject, or "". */
    final String subject;
    final String text;
    final long time;

    public ReadItem(Kind kind, String sender, String app, String subject, String text, long time) {
        this.kind = kind == null ? Kind.OTHER : kind;
        this.sender = sender == null ? "" : sender.trim();
        this.app = app == null ? "" : app.trim();
        this.subject = subject == null ? "" : subject.trim();
        this.text = text == null ? "" : text.trim();
        this.time = time;
    }

    int words() {
        return TextChunker.wordCount(text);
    }
}
