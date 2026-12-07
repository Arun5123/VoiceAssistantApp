package com.example.voiceassistant.features.meds;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.autoreply.MessageSender;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.function.Consumer;

/**
 * The phone's way to reach the pharmacy: SMS through {@link MessageSender} (or WhatsApp when the
 * pharmacy was saved "on WhatsApp"), only after the user said yes to the drafted message.
 */
final class PhoneRefillSender implements RefillSender {
    private final Context context;

    PhoneRefillSender(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String owner() {
        return Jarvis.ownerName(context);
    }

    @Override
    public String lookupNumber(String name) {
        if (name == null || !ContactHelper.hasPermission(context)) return null;
        try {
            Contact c = ContactHelper.findContactByName(context, name);
            return c == null || c.getPhoneNumber() == null || c.getPhoneNumber().isEmpty() ? null : c.getPhoneNumber();
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public void send(String name, String number, boolean whatsapp, String text, Consumer<String> done) {
        MessageSender.send(context, whatsapp ? "com.whatsapp" : "sms", name == null ? "" : name, number, text, false,
                (outcome, how) -> done.accept(outcome == MessageSender.Outcome.SENT ? null : how));
    }
}
