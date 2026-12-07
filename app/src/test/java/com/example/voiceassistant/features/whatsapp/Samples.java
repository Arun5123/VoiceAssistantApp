package com.example.voiceassistant.features.whatsapp;

import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.NotificationReaderService.Item;
import com.example.voiceassistant.services.NotificationReaderService.Message;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Realistic WhatsApp notifications for the tests (times in minutes before "now"). */
final class Samples {
    private Samples() {}

    static final long NOW = 1_800_000_000_000L;
    private static int next;

    static long ago(int minutes) {
        return NOW - minutes * 60_000L;
    }

    static Message m(String sender, String text, int minutesAgo) {
        return new Message(sender, text, ago(minutesAgo), false);
    }

    static Message mine(String text, int minutesAgo) {
        return new Message("", text, ago(minutesAgo), true);
    }

    /** A one-to-one chat notification (MessagingStyle). */
    static Item person(String name, Message... messages) {
        Message last = messages[messages.length - 1];
        return NotificationReaderService.testItem("k" + (next++), "com.whatsapp", "WhatsApp", name, last.text, last.time,
                Arrays.asList(messages), "", false);
    }

    static Item business(String name, Message... messages) {
        Message last = messages[messages.length - 1];
        return NotificationReaderService.testItem("k" + (next++), "com.whatsapp.w4b", "WhatsApp Business", name, last.text,
                last.time, Arrays.asList(messages), "", false);
    }

    static Item group(String name, Message... messages) {
        Message last = messages[messages.length - 1];
        return NotificationReaderService.testItem("k" + (next++), "com.whatsapp", "WhatsApp", name + ": " + last.sender,
                last.text, last.time, Arrays.asList(messages), name, true);
    }

    /** An old-style notification with only title and text. */
    static Item plain(String title, String text, int minutesAgo) {
        return NotificationReaderService.testItem("k" + (next++), "com.whatsapp", "WhatsApp", title, text, ago(minutesAgo),
                Collections.emptyList(), "", false);
    }

    /** The example from the request: Ravi, Amma, the Family group, promotions. */
    static List<Item> evening() {
        List<Item> items = new ArrayList<>();
        items.add(person("Ravi", m("Ravi", "Hey", 40), m("Ravi", "Party at Karthik's place", 35),
                m("Ravi", "Are you coming tonight?", 5)));
        items.add(person("Amma", m("Amma", "Call me when you're free", 20)));
        items.add(group("Family", m("Priya", "Lunch on Sunday at our place?", 60), m("Appa", "Sunday lunch is fine", 50),
                m("Priya", "I'll make biryani for Sunday lunch", 45), m("Appa", "Bring the kids", 30),
                m("Priya", "See you all at 1", 25)));
        items.add(person("Zomato", m("Zomato", "Flat 50% OFF on your next order! Use code FEAST50. Order now: zoma.to/x", 15)));
        items.add(person("Myntra", m("Myntra", "End of Season Sale is LIVE 🔥 Up to 70% off. Shop now https://myntr.it/abc", 90)));
        items.add(person("+91 98400 12345", m("+91 98400 12345",
                "Congratulations! You have won a free gift. Claim now at bit.ly/win123. Reply STOP to opt out", 120)));
        items.add(person("Sri Murugan Stores", m("Sri Murugan Stores", "Diwali special offers on all sweets, visit us today!", 200)));
        // WhatsApp's own roll-up must be ignored.
        items.add(plain("WhatsApp", "14 messages from 6 chats", 1));
        return items;
    }
}
