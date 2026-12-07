package com.example.voiceassistant.features.chatread;

/** One message read off a chat screen. */
final class ChatMessage {
    /** The name shown above it (group chats), or null when the screen doesn't say. */
    final String sender;
    final String text;
    /** True when the screen marks it as the owner's own (a "Read"/"Delivered" status after it). */
    final boolean fromMe;

    ChatMessage(String sender, String text, boolean fromMe) {
        this.sender = sender;
        this.text = text;
        this.fromMe = fromMe;
    }

    ChatMessage mine() {
        return new ChatMessage(null, text, true);
    }

    @Override
    public String toString() {
        return (fromMe ? "me" : sender == null ? "?" : sender) + ": " + text;
    }
}
