package com.example.voiceassistant.features.companion.wadelete;

import java.util.List;

/** A screen element, as far as the WhatsApp delete steps need it. Android-free so the logic runs on the JVM. */
interface UiNode {
    String text();

    String desc();

    /** The view id (for example "com.whatsapp:id/message_text"), or null. */
    String id();

    String className();

    int left();

    int top();

    int right();

    int bottom();

    boolean clickable();

    boolean longClickable();

    boolean checkable();

    boolean checked();

    boolean scrollable();

    boolean editable();

    boolean visible();

    List<UiNode> children();

    UiNode parent();
}
