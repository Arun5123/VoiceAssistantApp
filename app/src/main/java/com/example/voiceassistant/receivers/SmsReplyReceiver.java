package com.example.voiceassistant.receivers;

import android.content.Context;

import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.assist.InboxStore;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * SMS handler (called by {@link SmsInbox}, no longer a receiver of its own): saves SMS replies from callers the assistant texted
 * back. Other messages are ignored.
 */
public final class SmsReplyReceiver {
    private SmsReplyReceiver() {}

    static void onSms(Context context, String from, String body) {
        if (!ConfigManager.isCallAssistantEnabled(context)) return;
        InboxStore.Entry entry = InboxStore.addReply(context, from, null, body, "SMS");
        if (entry != null) CallAssistant.notifyReply(context, entry.displayName(), body);
    }
}
