package com.example.voiceassistant.features.chatread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What {@link ChatParser} made of a chat screen. */
final class ChatScreen {
    enum App { WHATSAPP, TELEGRAM, SMS, UNKNOWN }

    /** The chat's name from the header (contact or group), or null. */
    final String title;
    final App app;
    /** A group chat: sender names or a member list were seen. */
    final boolean group;
    /** The app's list of chats is showing, not one chat. */
    final boolean chatList;
    /** WhatsApp said the number isn't on WhatsApp. */
    final boolean notOnApp;
    final List<ChatMessage> messages;

    ChatScreen(String title, App app, boolean group, boolean chatList, boolean notOnApp, List<ChatMessage> messages) {
        this.title = title;
        this.app = app;
        this.group = group;
        this.chatList = chatList;
        this.notOnApp = notOnApp;
        this.messages = Collections.unmodifiableList(new ArrayList<>(messages));
    }

    /** The last {@code n} messages (all when there are fewer). */
    List<ChatMessage> last(int n) {
        return messages.subList(Math.max(0, messages.size() - n), messages.size());
    }
}
