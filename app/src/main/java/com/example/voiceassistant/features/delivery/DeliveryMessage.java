package com.example.voiceassistant.features.delivery;

/** One message that may be about an order: an SMS, a saved WhatsApp / Gmail / notification text. Pure. */
public final class DeliveryMessage {
    /** Sender name or SMS header ("VK-FLPKRT"); for chats, the chat's name. */
    public final String sender;
    public final String body;
    /** "SMS", "WhatsApp", "Gmail", "Mail", "Notification". */
    public final String source;
    public final long at;

    public DeliveryMessage(String sender, String body, String source, long at) {
        this.sender = sender == null ? "" : sender;
        this.body = body == null ? "" : body;
        this.source = source == null ? "" : source;
        this.at = at;
    }
}
