package com.example.voiceassistant.features.readaloud;

import android.content.Context;

import com.example.voiceassistant.features.api.PhoneEvents;

/** Start-up hook: keeps the chat messages of the last day in memory for "read Ravi's last message". */
public final class ReadAloud {
    private ReadAloud() {}

    private static final PhoneEvents.MessageListener LISTENER = (context, app, sender, text, group, timeMs) -> {
        if (app == null || ReadSources.isMail(app)) return;
        ReadMemory.addMessage(ReadSources.fromEvent(app, sender, text, group, timeMs > 0 ? timeMs : System.currentTimeMillis()));
    };

    /** FeatureHooks.onAppStart. */
    public static void init(Context context) {
        PhoneEvents.onMessage(LISTENER);
    }
}
